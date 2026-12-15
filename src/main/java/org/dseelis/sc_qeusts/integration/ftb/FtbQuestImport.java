package org.dseelis.sc_qeusts.integration.ftb;

import net.minecraft.network.chat.Component;
import org.dseelis.sc_qeusts.quest.QuestDataException;
import org.dseelis.sc_qeusts.network.QuestNetwork;
import org.dseelis.sc_qeusts.quest.QuestBook;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class FtbQuestImport {
    private static final java.util.regex.Pattern FTB_TAG_IN_TITLE = java.util.regex.Pattern.compile("#[a-z0-9_.-]+:[a-z0-9_./-]+");
    private final Map<String, Map<String, Tag>> translations = new LinkedHashMap<>();
    private String preferredLocale;
    private final Map<String, CompoundTag> tables = new LinkedHashMap<>();
    private final Map<String, List<String>> chapterMembers = new LinkedHashMap<>();
    private final Map<String, CompoundTag> chapters = new LinkedHashMap<>();
    private final Map<String, CompoundTag> groups = new LinkedHashMap<>();
    private final Map<String, Integer> groupOrder = new LinkedHashMap<>();
    private final List<Component> warnings = new ArrayList<>();
    private CompoundTag defaults;
    private long bytesRead;

    public record Result(QuestBook book, List<Component> warnings, int refreshedChapters, int refreshedQuests) {}
    private record ImportedRewards(List<QuestBook.Reward> items, int xp, int levels, QuestBook.RewardMode mode, boolean exclude) {}

    public static Result read(Path directory, String locale, QuestBook current) throws IOException {
        return read(directory, locale, current, false);
    }

    public static Result read(Path directory, String locale, QuestBook current, boolean refresh) throws IOException {
        return new FtbQuestImport().convert(directory, locale, current, refresh);
    }

    private Result convert(Path directory, String locale, QuestBook current, boolean refresh) throws IOException {
        Path root = directory.toAbsolutePath().normalize();
        if (!Files.isDirectory(root.resolve("chapters")) && !Files.isDirectory(root.resolve("reward_tables"))
                && (Files.isDirectory(root.resolve("quests/chapters")) || Files.isDirectory(root.resolve("quests/reward_tables")))) {
            root = root.resolve("quests");
        }
        Path folder = root.resolve("chapters");
        if (!Files.isDirectory(folder) && !Files.isDirectory(root.resolve("reward_tables"))) {
            throw new QuestDataException("ftb_folder");
        }
        defaults = optional(root.resolve("data.snbt"));
        preferredLocale = locale.toLowerCase(Locale.ROOT);
        loadTranslations(root.resolve("lang"));
        Path groupsPath = root.resolve("chapter_groups.snbt");
        Path legacyGroupsPath = folder.resolve("chapter_groups.snbt");
        var groupFile = optional(Files.isRegularFile(groupsPath) ? groupsPath : legacyGroupsPath);
        for (var group : compounds(groupFile, "chapter_groups")) {
            String id = canonical(group.get("id"));
            if (!id.isEmpty()) {
                groupOrder.put(id, groupOrder.size() + 1);
                groups.put(id, group);
            }
        }
        for (Path path : snbtFiles(root.resolve("reward_tables"), 1)) {
            var table = read(path);
            String id = canonical(table.get("id"));
            if (!id.isEmpty()) tables.put(id, table);
        }
        var questIds = new LinkedHashSet<String>();
        for (Path path : snbtFiles(folder, 1)) {
            if (path.equals(legacyGroupsPath)) {
                continue;
            }
            var chapter = read(path);
            String chapterId = requireId(chapter, path.getFileName().toString());
            if (chapter.getStringOr("filename", "").isBlank()) chapter.putString("filename", path.getFileName().toString().replaceFirst("\\.snbt$", ""));
            if (chapters.putIfAbsent(chapterId, chapter) != null) throw new QuestDataException("ftb_duplicate_chapter", chapterId);
            var members = new ArrayList<String>();
            for (var quest : compounds(chapter, "quests")) {
                String questId = requireId(quest, chapterId);
                if (!questIds.add(questId)) throw new QuestDataException("ftb_duplicate_quest", questId);
                members.add(questId);
            }
            chapterMembers.put(chapterId, members);
        }
        if (chapters.isEmpty() && tables.isEmpty()) throw new QuestDataException("ftb_empty_source");
        var resultChapters = new LinkedHashMap<String, QuestBook.Chapter>();
        var resultQuests = new LinkedHashMap<String, QuestBook.Quest>();
        current.chapters().forEach(chapter -> resultChapters.put(chapter.id(), chapter));
        current.quests().forEach(quest -> resultQuests.put(quest.id(), quest));
        int refreshedChapters = 0;
        int refreshedQuests = 0;
        for (var entry : chapters.entrySet()) {
            String rawId = entry.getKey();
            var source = entry.getValue();
            var existingChapter = resultChapters.get(chapterId(rawId));
            if (existingChapter != null && !refresh) {
                warn(rawId, "chapter_exists");
                continue;
            }
            var importedChapter = chapter(rawId, source, questIds);
            if (existingChapter != null) {
                var look = existingChapter.look();
                var incoming = importedChapter.look();
                var group = new QuestBook.GroupStyle(look.groupStyle().order(), incoming.groupStyle().icon(),
                        incoming.groupStyle().texts());
                var updated = new QuestBook.ChapterLook(look.group(), incoming.icon(), look.focus(), look.style(), look.markers(), group, look.hidden(), look.fontSize(), look.guide());
                importedChapter = new QuestBook.Chapter(existingChapter.id(), importedChapter.title(),
                        existingChapter.order(), updated, importedChapter.texts());
                refreshedChapters++;
            }
            resultChapters.put(importedChapter.id(), importedChapter);
            for (var sourceQuest : compounds(source, "quests")) {
                String id = canonical(sourceQuest.get("id"));
                var existingQuest = resultQuests.get(questId(id));
                if (existingQuest == null) {
                    var imported = quest(rawId, source, id, sourceQuest, questIds);
                    resultQuests.put(imported.id(), imported);
                } else if (refresh) {
                    var presentation = questText(id, sourceQuest);
                    var rules = existingQuest.rules();
                    var sourceShape = readShape(sourceQuest, source);
                    if (sourceShape != null && rules.frameStyle() == QuestBook.FrameStyle.THEME) {
                        rules = rules.frame(sourceShape, rules.frameStyle());
                    }
                    var repaired = repairTasks(id, sourceQuest, existingQuest.tasks());
                    boolean tagged = repaired.stream().anyMatch(FtbQuestImport::isItemTag);
                    if (tagged) rules = rules.manualRewards();
                    resultQuests.put(existingQuest.id(), new QuestBook.Quest(existingQuest.id(), existingQuest.chapter(),
                            presentation.title(), presentation.description(), presentation.icon(), existingQuest.x(), existingQuest.y(),
                            existingQuest.requires(), repaired, tagged ? manualRewards(existingQuest.rewards()) : existingQuest.rewards(), existingQuest.xp(),
                            rules, existingQuest.levels(), presentation.texts(), presentation.automaticIcon(), existingQuest.iconSize(),
                            linkLines(sourceQuest, source)));
                    refreshedQuests++;
                } else {
                    warn(id, "quest_exists");
                }
            }
        }
        var pack = current.pack();
        int notesBeforeGroups = warnings.size();
        var rewardGroups = importRewardGroups(pack.rewardGroups());
        if (resultChapters.size() == current.chapters().size() && resultQuests.size() == current.quests().size()
                && refreshedChapters == 0 && refreshedQuests == 0 && rewardGroups.size() == pack.rewardGroups().size()) {
            if (warnings.size() == notesBeforeGroups) throw new QuestDataException("ftb_no_changes");
            return new Result(current, List.copyOf(warnings), 0, 0);
        }
        pack = pack.withRewardGroups(rewardGroups);
        if (pack.usesDefaultHeader() || refresh && refreshedChapters > 0) {
            var names = fieldTranslations("file", "1", "title", QuestBook.PackInfo.MAX_NAME_LENGTH);
            String name = text(names, literal(defaults.get("title")), pack.name()).replaceAll("\\p{Cntrl}", " ").strip();
            pack = new QuestBook.PackInfo(limit(name, QuestBook.PackInfo.MAX_NAME_LENGTH), icon(defaults.get("icon"), pack.icon()),
                    names.isEmpty() ? pack.texts() : new QuestBook.Texts(names, Map.of(), ""), pack.rewardGroups());
        }
        var merged = QuestBook.validateEdited(new QuestBook(pack, List.copyOf(resultChapters.values()),
                List.copyOf(resultQuests.values())));
        if (QuestBook.JSON.toJson(merged).getBytes(StandardCharsets.UTF_8).length > QuestNetwork.MAX_VIEW_SIZE) {
            throw new QuestDataException("ftb_size");
        }
        return new Result(merged, List.copyOf(warnings), refreshedChapters, refreshedQuests);
    }

    private QuestBook.Chapter chapter(String id, CompoundTag source, java.util.Set<String> questIds) {
        String groupId = canonical(source.get("group"));
        var group = groups.getOrDefault(groupId, new CompoundTag());
        var groupNames = fieldTranslations("chapter_group", groupId, "title", 120);
        String groupName = groupId.isEmpty() ? "" : text(groupNames, literal(group.get("title")), groupId);
        groupName = limit(groupName.replaceAll("\\p{Cntrl}", " "), 80);
        var groupStyle = new QuestBook.GroupStyle(groupOrder.getOrDefault(groupId, 0), icon(group.get("icon"), ""),
                new QuestBook.Texts(groupNames, Map.of(), ""));
        String focus = canonical(source.get("autofocus_id"));
        var markers = new ArrayList<QuestBook.Marker>();
        for (var link : compounds(source, "quest_links")) {
            String target = canonical(link.get("linked_quest"));
            if (questIds.contains(target)) {
                markers.add(new QuestBook.Marker(QuestBook.MarkerKind.LINK, questId(target),
                        coordinate(link.getDoubleOr("x", 0.0)), coordinate(link.getDoubleOr("y", 0.0)), 28, 0xFFFFFF, false));
            } else {
                warn(id, "map_link", target);
            }
        }
        for (var image : compounds(source, "images")) {
            String texture = image.getStringOr("image", "");
            if (image.getBooleanOr("dev", false) || image.contains("dependency") || !QuestBook.validId(texture)
                    || !texture.contains(":textures/") || !texture.endsWith(".png")) {
                warn(id, "image", texture);
                continue;
            }
            if (image.contains("rotation") && image.getDoubleOr("rotation", 0.0) != 0 || image.contains("alpha")
                    || image.contains("click_action") || image.getDoubleOr("width", 0.0) != image.getDoubleOr("height", 0.0)) {
                warn(id, "image_appearance", texture);
            }
            markers.add(new QuestBook.Marker(QuestBook.MarkerKind.IMAGE, texture, coordinate(image.getDoubleOr("x", 0.0)),
                    coordinate(image.getDoubleOr("y", 0.0)), Math.clamp((int) Math.round(image.getDoubleOr("width", 0.0) * 32), 4, 256),
                    image.contains("color") ? image.getIntOr("color", 0) & 0xFFFFFF : 0xFFFFFF, image.getBooleanOr("position_locked", false)));
        }
        if (markers.size() > 128) {
            warn(id, "marker_limit");
            markers.subList(128, markers.size()).clear();
        }
        var look = new QuestBook.ChapterLook(groupName, icon(source.get("icon"), ""),
                chapterMembers.get(id).contains(focus) ? questId(focus) : "", QuestBook.MapStyle.DOTS, markers, groupStyle, source.getBooleanOr("always_invisible", false));
        var names = fieldTranslations("chapter", id, "title", 120);
        var subtitles = fieldTranslations("chapter", id, "chapter_subtitle", 32_768);
        return new QuestBook.Chapter(chapterId(id), text(names, literal(source.get("title")), source.getStringOr("filename", "")),
                source.getIntOr("order_index", 0), look, new QuestBook.Texts(names, subtitles, ""));
    }

    private QuestBook.Quest quest(String chapterId, CompoundTag chapter, String id, CompoundTag source, java.util.Set<String> questIds) {
        var requires = new LinkedHashSet<String>();
        Tag dependencies = source.get("dependencies");
        if (dependencies instanceof net.minecraft.nbt.IntArrayTag array) {
            for (int value : array.getAsIntArray()) dependency(id, Integer.toHexString(value), questIds, requires);
        } else if (dependencies instanceof net.minecraft.nbt.ListTag list) {
            for (Tag value : list) dependency(id, canonical(value), questIds, requires);
        }
        String requirement = source.getStringOr("dependency_requirement", "");
        if (requirement.endsWith("_started")) warn(id, "started_dependency");
        if (source.getBooleanOr("optional", false) || source.getBooleanOr("invisible", false) || source.getIntOr("invisible_until_tasks", 0) > 0
                || on(source, "hide_text_until_complete", chapter.getBooleanOr("hide_text_until_complete", false))) {
            warn(id, "quest_visibility");
        }
        int threshold = source.getIntOr("min_required_dependencies", 0);
        if (threshold <= 0 && requirement.startsWith("one_")) threshold = 1;
        var reveal = on(source, "hide_details_until_startable", chapter.getBooleanOr("hide_quest_details_until_startable", false))
                ? QuestBook.Reveal.WHEN_UNLOCKED : QuestBook.Reveal.VISIBLE;
        var tasks = new ArrayList<QuestBook.Task>();
        for (var task : compounds(source, "tasks")) {
            tasks.add(task(id, task, reveal, tasks.size()));
        }
        if (tasks.stream().noneMatch(task -> !task.optional())) {
            tasks.add(new QuestBook.Task("import_review", QuestBook.TaskType.CHECK, null, 1, reveal, false, false));
            warn(id, "missing_tasks");
        }
        var rewards = rewards(id, source);
        var items = tasks.stream().anyMatch(FtbQuestImport::isItemTag) ? manualRewards(rewards.items()) : rewards.items();
        var nodeShape = java.util.Objects.requireNonNullElse(readShape(source, chapter), QuestBook.Shape.SQUARE);
        double scale = source.contains("size") ? source.getDoubleOr("size", 0.0) : chapter.getDoubleOr("default_quest_size", 0.0);
        boolean hidden = on(source, "hide_until_deps_complete", chapter.getBooleanOr("hide_quest_until_deps_complete", false));
        if (on(source, "hide_until_deps_visible", chapter.getBooleanOr("hide_quest_until_deps_visible", false))) {
            hidden = true;
            warn(id, "hide_until_visible");
        }
        boolean repeating = on(source, "can_repeat", chapter.getBooleanOr("default_repeatable_quest", false));
        int repeat = repeating ? Math.clamp(source.getIntOr("repeat_cooldown", 0), 1, 604800) : 0;
        var rules = new QuestBook.Rules(hidden, on(source, "require_sequential_tasks", chapter.getBooleanOr("require_sequential_tasks", false)),
                Math.clamp(threshold, 0, requires.size()), rewards.mode(), false, nodeShape,
                scale <= 0 ? 14 : Math.clamp((int) Math.round(scale * 14), 8, 32), repeat, rewards.exclude());
        var presentation = questText(id, source);
        return new QuestBook.Quest(questId(id), chapterId(chapterId), presentation.title(), presentation.description(),
                presentation.icon(), coordinate(source.getDoubleOr("x", 0.0)), coordinate(source.getDoubleOr("y", 0.0)),
                List.copyOf(requires), tasks, items, rewards.xp(), rules, rewards.levels(), presentation.texts(),
                presentation.automaticIcon(), 0, linkLines(source, chapter));
    }

    private static QuestBook.LinkLines linkLines(CompoundTag quest, CompoundTag chapter) {
        return new QuestBook.LinkLines(
                on(quest, "hide_dependency_lines", chapter.getBooleanOr("default_hide_dependency_lines", false)),
                on(quest, "hide_dependent_lines", false));
    }

    private QuestBook.Shape readShape(CompoundTag quest, CompoundTag chapter) {
        String shape = first(quest.getStringOr("shape", ""), chapter.getStringOr("default_quest_shape", ""), defaults.getStringOr("default_quest_shape", ""));
        return switch (shape) {
            case "square", "ssquare" -> QuestBook.Shape.SQUARE;
            case "rsquare" -> QuestBook.Shape.ROUNDED_SQUARE;
            case "circle", "round" -> QuestBook.Shape.ROUND;
            case "diamond" -> QuestBook.Shape.DIAMOND;
            case "hexagon" -> QuestBook.Shape.HEXAGON;
            default -> null;
        };
    }

    private void dependency(String id, String dependency, java.util.Set<String> questIds, java.util.Set<String> requires) {
        if (questIds.contains(dependency)) {
            requires.add(questId(dependency));
        } else if (chapterMembers.containsKey(dependency)) {
            chapterMembers.get(dependency).stream().map(FtbQuestImport::questId).forEach(requires::add);
            warn(id, "chapter_dependency");
        } else {
            warn(id, "unresolved_dependency", dependency);
        }
    }

    private QuestBook.Task task(String quest, CompoundTag source, QuestBook.Reveal reveal, int index) {
        String id = first(canonical(source.get("id")), "task_" + index);
        String kind = kind(source);
        boolean optional = source.getBooleanOr("optional_task", false);
        boolean consume = false;
        String target = null;
        String components = "";
        int count = 1;
        QuestBook.TaskType type = switch (kind) {
            case "checkmark" -> QuestBook.TaskType.CHECK;
            case "item" -> {
                boolean crafted = on(source, "only_from_crafting", false);
                consume = !crafted && on(source, "consume_items", defaults.getBooleanOr("default_consume_items", false));
                target = item(source.get("item"));
                count = positive(source.getLongOr("count", 0L));
                String tag = recoverTag(source, id);
                if (!tag.isEmpty()) {
                    target = tag;
                    consume = false;
                    yield crafted ? QuestBook.TaskType.CRAFT : QuestBook.TaskType.ITEM;
                }
                String filter = filter(source);
                if (!filter.isBlank()) {
                    target = "minecraft:paper";
                    components = QuestFtbFilters.PREFIX + filter;
                    warn(quest, "filter_mod");
                    yield crafted ? QuestBook.TaskType.CRAFT : QuestBook.TaskType.ITEM;
                }
                if (isFilterItem(source.get("item"))) {
                    warn(quest, "missing_tag", id);
                    target = "#sc_qeusts:missing_filter/" + id;
                    consume = false;
                    yield crafted ? QuestBook.TaskType.CRAFT : QuestBook.TaskType.ITEM;
                }
                String match = source.getStringOr("match_components", "");
                if (matchesComponents(source)) components = components(source.get("item"));
                if (match.equalsIgnoreCase("strict") && !components.isEmpty()) warn(quest, "strict_components");
                if (source.getBooleanOr("task_screen_only", false)) warn(quest, "task_screen");
                yield crafted ? QuestBook.TaskType.CRAFT : QuestBook.TaskType.ITEM;
            }
            case "kill" -> {
                target = source.getStringOr("entityTypeTag", "").isBlank() ? source.getStringOr("entity", "") : "#" + source.getStringOr("entityTypeTag", "");
                count = positive(source.getLongOr("value", 0L));
                if (!source.getStringOr("nbt_filter", "").isBlank() || !source.getStringOr("custom_name", "").isBlank()) warn(quest, "mob_filters");
                yield QuestBook.TaskType.KILL;
            }
            case "advancement" -> {
                target = source.getStringOr("advancement", "");
                if (!source.getStringOr("criterion", "").isBlank()) target += "#" + source.getStringOr("criterion", "");
                yield QuestBook.TaskType.ADVANCEMENT;
            }
            case "biome", "structure", "dimension" -> {
                target = source.getStringOr(kind, "");
                yield QuestBook.TaskType.valueOf(kind.toUpperCase(Locale.ROOT));
            }
            case "location" -> {
                int[] position = source.getIntArray("position").orElseGet(() -> new int[0]);
                int[] size = source.getIntArray("size").orElseGet(() -> new int[0]);
                if (position.length == 3 && size.length == 3) target = (source.getBooleanOr("ignore_dimension", false) ? "*" : source.getStringOr("dimension", ""))
                        + "@" + position[0] + "," + position[1] + "," + position[2] + "," + size[0] + "," + size[1] + "," + size[2];
                yield QuestBook.TaskType.BOX;
            }
            case "stat" -> {
                target = source.getStringOr("stat", "");
                count = positive(source.getLongOr("value", 0L));
                yield QuestBook.TaskType.STAT;
            }
            case "xp" -> {
                consume = true;
                count = positive(source.getLongOr("value", 0L));
                yield source.getBooleanOr("points", false) ? QuestBook.TaskType.XP : QuestBook.TaskType.LEVEL;
            }
            default -> null;
        };
        var result = new QuestBook.Task(id, type, target, count, reveal, optional, consume, components);
        if (QuestBook.validTask(result)) return result;
        warn(quest, "manual_task", id, kind);
        return new QuestBook.Task(id, QuestBook.TaskType.CHECK, null, 1, reveal, optional, false);
    }

    private static boolean isItemTag(QuestBook.Task task) {
        return (task.type() == QuestBook.TaskType.ITEM || task.type() == QuestBook.TaskType.CRAFT) && QuestBook.isTag(task.target());
    }

    private static List<QuestBook.Reward> manualRewards(List<QuestBook.Reward> items) {
        return items.stream().map(reward -> reward.autoClaim()
                ? new QuestBook.Reward(reward.item(), reward.count(), reward.weight(), reward.id(), false, reward.components()) : reward).toList();
    }

    private static boolean matchesComponents(CompoundTag source) {
        String mode = source.getStringOr("match_components", "").toLowerCase(Locale.ROOT);
        return mode.equals("fuzzy") || mode.equals("strict");
    }

    private List<QuestBook.Task> repairTasks(String quest, CompoundTag source, List<QuestBook.Task> current) {
        var items = new LinkedHashMap<String, CompoundTag>();
        for (var entry : compounds(source, "tasks")) {
            String id = canonical(entry.get("id"));
            if (kind(entry).equals("item")) items.put(id, entry);
        }
        return current.stream().map(task -> {
            var entry = items.get(task.id());
            if (entry == null) return task;
            boolean recoverableTag = task.type() == QuestBook.TaskType.CHECK
                    || "ftbfiltersystem:smart_filter".equals(task.target())
                    || "ftbquests:missing_item".equals(task.target())
                    || task.target() != null && task.target().startsWith("#sc_qeusts:missing_filter/");
            if (recoverableTag && !recoverTag(entry, task.id()).isEmpty()) {
                var repaired = task(quest, entry, task.reveal(), 0);
                return repaired.options(task.reveal(), task.optional(), false).withLabel(task.label(), task.labels());
            }
            if ((task.type() == QuestBook.TaskType.ITEM || task.type() == QuestBook.TaskType.CRAFT)
                    && !task.components().isEmpty() && !matchesComponents(entry)
                    && java.util.Objects.equals(task.target(), item(entry.get("item")))
                    && task.components().equals(components(entry.get("item")))) {
                return new QuestBook.Task(task.id(), task.type(), task.target(), task.count(),
                        task.reveal(), task.optional(), task.consume()).withLabel(task.label(), task.labels());
            }
            return task;
        }).toList();
    }

    private String recoverTag(CompoundTag source, String taskId) {
        String item = item(source.get("item"));
        if (QuestBook.isTag(item) && QuestBook.validItemTarget(item)) return item;
        String filter = filter(source);
        if (!filter.isBlank()) return QuestFtbFilters.itemTag(filter);
        if (!isFilterItem(source.get("item"))) return "";
        var hints = fieldTranslations("task", taskId, "title", 512).values().stream()
                .flatMap(title -> FTB_TAG_IN_TITLE.matcher(title).results())
                .map(match -> match.group()).filter(QuestBook::validItemTarget).distinct().limit(2).toList();
        return hints.size() == 1 ? hints.getFirst() : "";
    }

    private static boolean isFilterItem(Tag item) {
        return item(item).equals("ftbfiltersystem:smart_filter") || item instanceof CompoundTag stack
                && stack.getCompoundOrEmpty("components").getStringOr("ftbquests:missing_item", "").equals("ftbfiltersystem:smart_filter");
    }

    private static String filter(CompoundTag task) {
        return task.getCompoundOrEmpty("item").getCompoundOrEmpty("components").getStringOr("ftbfiltersystem:filter", "");
    }

    private List<QuestBook.RewardGroup> importRewardGroups(List<QuestBook.RewardGroup> existing) {
        var result = new ArrayList<>(existing);
        var imported = new LinkedHashSet<String>();
        var names = new LinkedHashSet<String>();
        for (var group : existing) {
            imported.add(group.sourceId());
            names.add(group.name().toLowerCase(Locale.ROOT));
        }
        for (var entry : tables.entrySet()) {
            String id = entry.getKey();
            String sourceId = "ftb:" + id;
            if (imported.contains(sourceId)) continue;
            if (result.size() >= 128) {
                warn(id, "reward_group_limit");
                break;
            }
            var table = entry.getValue();
            var items = new ArrayList<QuestBook.Reward>();
            for (var option : compounds(table, "rewards")) {
                if (items.size() >= 64) {
                    warn(id, "reward_group_items_limit");
                    break;
                }
                if (!rewardKind(option).equals("item") || option.contains("weight") && !(option.getDoubleOr("weight", 0.0) > 0)) {
                    warn(id, "reward_table_entry", rewardKind(option));
                    continue;
                }
                addReward(id, option, tableWeight(option), items, false);
            }
            if (table.getDoubleOr("empty_weight", 0.0) > 0 || table.getIntOr("loot_size", 0) > 1) warn(id, "reward_table_rolls");
            if (items.isEmpty()) {
                warn(id, "reward_group_empty");
                continue;
            }
            String title = text(fieldTranslations("reward_table", id, "title", 80), literal(table.get("title")), sourceId)
                    .replaceAll("\\p{Cntrl}", " ").strip();
            title = limit(first(title, sourceId), 80);
            String name = title;
            for (int suffix = 2; !names.add(name.toLowerCase(Locale.ROOT)); suffix++) {
                String ending = " (" + suffix + ")";
                name = limit(title, 80 - ending.length()) + ending;
            }
            var contents = items.stream().map(item -> new QuestBook.Reward(
                    item.item(), item.count(), item.weight(), "", false, item.components())).toList();
            result.add(new QuestBook.RewardGroup(name, contents, sourceId));
        }
        return result;
    }

    private static int tableWeight(CompoundTag option) {
        double weight = option.contains("weight") ? option.getDoubleOr("weight", 0.0) : 1;
        return (int) Math.clamp(Math.round(weight * 100), 1, 10_000);
    }

    private static String rewardKind(CompoundTag reward) {
        String type = kind(reward);
        return type.isEmpty() && reward.contains("item") ? "item" : type;
    }

    private ImportedRewards rewards(String quest, CompoundTag source) {
        var entries = compounds(source, "rewards");
        var items = new ArrayList<QuestBook.Reward>();
        QuestBook.RewardMode mode = QuestBook.RewardMode.ALL;
        boolean exclude = false;
        int xp = 0;
        int levels = 0;
        boolean hasDirect = entries.stream().anyMatch(reward -> rewardKind(reward).equals("item"));
        long draws = entries.stream().filter(reward -> kind(reward).equals("choice") || kind(reward).equals("random")).count();
        for (var reward : entries) {
            exclude |= reward.getBooleanOr("exclude_from_claim_all", false);
            switch (rewardKind(reward)) {
                case "item" -> addReward(quest, reward, 1, items, true);
                case "xp" -> xp = Math.clamp((long) xp + reward.getIntOr("xp", 0), 0, 10000);
                case "xp_levels" -> levels = Math.clamp((long) levels + reward.getIntOr("xp_levels", 0), 0, 1000);
                case "choice", "random", "all_table" -> {
                    var table = reward.get("table_data") instanceof CompoundTag embedded ? embedded
                            : tables.get(canonical(reward.get("table_id")));
                    boolean all = kind(reward).equals("all_table");
                    if (table == null || !all && (hasDirect || draws != 1 || entries.stream().anyMatch(entry -> kind(entry).equals("all_table")))) {
                        warn(quest, "reward_table");
                        continue;
                    }
                    var tableRewards = compounds(table, "rewards");
                    int before = items.size();
                    for (var option : tableRewards) {
                        if (rewardKind(option).equals("item") && (!kind(reward).equals("random") || !option.contains("weight") || option.getDoubleOr("weight", 0.0) > 0)) {
                            addReward(quest, option, all ? 1 : tableWeight(option), items, all);
                        } else {
                            warn(quest, "reward_table_entry", kind(option));
                        }
                    }
                    if (!all && items.size() > before) mode = kind(reward).equals("choice") ? QuestBook.RewardMode.CHOICE : QuestBook.RewardMode.WEIGHTED;
                    if (table.getDoubleOr("empty_weight", 0.0) > 0 || table.getIntOr("loot_size", 0) > 1) warn(quest, "reward_table_rolls");
                }
                default -> warn(quest, "unsupported_reward", kind(reward));
            }
        }
        return new ImportedRewards(items, xp, levels, mode, exclude);
    }

    private void addReward(String quest, CompoundTag source, int weight, List<QuestBook.Reward> items, boolean canAuto) {
        Tag itemTag = source.get("item");
        if (itemTag instanceof CompoundTag stack && stack.getStringOr("id", "").equals("ftbquests:missing_item")) {
            String original = stack.getCompoundOrEmpty("components").getStringOr("ftbquests:missing_item", "");
            if (!QuestBook.validItem(original)) {
                warn(quest, "missing_reward", first(original, stack.getStringOr("id", "")));
                return;
            }
            var restored = stack.copy();
            restored.putString("id", original);
            restored.getCompoundOrEmpty("components").remove("ftbquests:missing_item");
            itemTag = restored;
        }
        String item = item(itemTag);
        if (!QuestBook.validItem(item)) {
            warn(quest, "missing_reward", item);
            return;
        }
        int count = source.getIntOr("count", 0);
        if (count <= 0 && itemTag instanceof CompoundTag stack) count = stack.getIntOr("count", 0);
        if (count > 2304 || source.getIntOr("random_bonus", 0) > 0 || source.getBooleanOr("only_one", false)) {
            warn(quest, "reward_distribution", item);
        }
        String auto = first(source.getStringOr("auto", ""), defaults.getStringOr("default_autoclaim_rewards", ""));
        boolean automatic = canAuto && !defaults.getBooleanOr("suppress_all_autoclaiming", false)
                && (auto.equals("enabled") || auto.equals("invisible") || auto.equals("no_toast"));
        String components = components(itemTag);
        if (components.length() > 1024) {
            warn(quest, "reward_components_limit", item);
            return;
        }
        items.add(new QuestBook.Reward(item, Math.clamp(count, 1, 2304), weight, "ftb_" + items.size(), automatic, components));
    }

    private record QuestTextData(String title, String description, String icon, QuestBook.Texts texts,
                                 boolean automaticIcon) {}

    private QuestTextData questText(String id, CompoundTag source) {
        var names = fieldTranslations("quest", id, "title", 512);
        var descriptions = new LinkedHashMap<String, String>();
        String path = "quest." + id + ".";
        translations.forEach((locale, fields) -> {
            String value = combine(literal(fields.get(path + "quest_subtitle")), literal(fields.get(path + "quest_desc")));
            if (!value.isBlank()) descriptions.put(locale, limit(value, 32_768));
        });
        String rawTitle = literal(source.get("title"));
        String rawDescription = combine(first(literal(source.get("quest_subtitle")), literal(source.get("subtitle"))),
                first(literal(source.get("quest_desc")), literal(source.get("description"))));
        var tasks = compounds(source, "tasks");
        CompoundTag firstTask = tasks.isEmpty() ? new CompoundTag() : tasks.getFirst();
        boolean itemTask = kind(firstTask).equals("item") && recoverTag(firstTask, canonical(firstTask.get("id"))).isEmpty();
        String taskItem = icon(firstTask.get("item"), "");
        String title = text(names, rawTitle, id);
        String titleItem = rawTitle.isBlank() && names.isEmpty() && itemTask ? taskItem : "";
        String explicitIcon = icon(source.get("icon"), "");
        String tag = recoverTag(firstTask, canonical(firstTask.get("id")));
        String icon = explicitIcon.isEmpty() ? tag.isEmpty() ? taskIcon(firstTask) : tagIcon(tag) : explicitIcon;
        return new QuestTextData(title, text(descriptions, rawDescription, ""), icon,
                new QuestBook.Texts(names, descriptions, titleItem), explicitIcon.isEmpty() && !tasks.isEmpty());
    }

    private static String tagIcon(String tag) {
        if (tag.equals("#minecraft:logs")) return "minecraft:oak_log";
        if (tag.equals("#minecraft:planks")) return "minecraft:oak_planks";
        return QuestBook.itemTag(tag).filter(items -> items.size() > 0)
                .map(items -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(items.get(0).value()).toString())
                .orElse("minecraft:chest");
    }

    private static String taskIcon(CompoundTag task) {
        String explicitIcon = icon(task.get("icon"), "");
        if (!explicitIcon.isEmpty()) return explicitIcon;
        return switch (kind(task)) {
            case "item" -> icon(task.get("item"), "minecraft:chest");
            case "kill" -> "minecraft:iron_sword";
            case "checkmark" -> QuestBook.CHECKMARK_ICON;
            case "advancement" -> "minecraft:knowledge_book";
            case "biome", "structure", "dimension", "location" -> "minecraft:compass";
            case "xp" -> "minecraft:experience_bottle";
            default -> "minecraft:book";
        };
    }

    private void loadTranslations(Path folder) throws IOException {
        for (var path : snbtFiles(folder, 5)) {
            String filename = path.getFileName().toString().toLowerCase(Locale.ROOT).split("\\.", 2)[0];
            String directory = folder.relativize(path).getName(0).toString().toLowerCase(Locale.ROOT);
            String locale = QuestBook.validLocale(filename) ? filename : directory;
            if (!QuestBook.validLocale(locale)) continue;
            var fields = translations.computeIfAbsent(locale, key -> new LinkedHashMap<>());
            var data = read(path);
            for (String key : data.keySet()) {
                String[] parts = key.toLowerCase(Locale.ROOT).split("\\.", 3);
                if (parts.length == 3) {
                    String id = canonicalId(parts[1]);
                    if (!id.isEmpty()) fields.put(parts[0] + "." + id + "." + parts[2], data.get(key));
                }
            }
        }
    }

    private Map<String, String> fieldTranslations(String type, String id, String key, int length) {
        var variants = new LinkedHashMap<String, String>();
        translations.forEach((locale, fields) -> {
            String value = literal(fields.get(type + "." + id + "." + key));
            if (!value.isBlank()) variants.put(locale, limit(value, length));
        });
        return variants;
    }

    private String text(Map<String, String> variants, String inline, String fallback) {
        String configured = defaults.getStringOr("fallback_locale", "").toLowerCase(Locale.ROOT);
        return first(inline, variants.getOrDefault(configured, ""), variants.getOrDefault(preferredLocale, ""),
                variants.getOrDefault("en_us", ""), variants.values().stream().findFirst().orElse(""), fallback);
    }

    private static String combine(String first, String second) {
        return first.isBlank() ? second : second.isBlank() ? first : first + "\n\n" + second;
    }

    private static String literal(Tag tag) {
        if (tag instanceof net.minecraft.nbt.StringTag value) return value.value();
        if (tag instanceof net.minecraft.nbt.ListTag list) return String.join("\n", list.stream().map(FtbQuestImport::literal).toList());
        return "";
    }

    private List<Path> snbtFiles(Path directory, int depth) throws IOException {
        if (!Files.isDirectory(directory)) return List.of();
        try (var paths = Files.walk(directory, depth)) {
            var files = paths.filter(path -> Files.isRegularFile(path) && path.toString().endsWith(".snbt"))
                    .limit(513).sorted().toList();
            if (files.size() > 512) throw new QuestDataException("ftb_file_count", directory.toString());
            return files;
        }
    }

    private CompoundTag optional(Path file) throws IOException {
        return Files.isRegularFile(file) ? read(file) : new CompoundTag();
    }

    private CompoundTag read(Path file) throws IOException {
        long size = Files.size(file);
        bytesRead += size;
        if (size > 4_000_000 || bytesRead > 24_000_000) throw new QuestDataException("ftb_file_size", file.getFileName().toString());
        try {
            return FtbSnbt.parse(Files.readString(file));
        } catch (IllegalArgumentException exception) {
            var error = new QuestDataException("ftb_file", file.getFileName().toString(), QuestDataException.detail(exception));
            error.initCause(exception);
            throw error;
        }
    }

    private void warn(String id, String key, Object... args) {
        warnings.add(Component.translatable("screen.sc_qeusts.editor.ftb_warning.entry", id,
                Component.translatable("screen.sc_qeusts.editor.ftb_warning." + key, args)));
    }

    private static String requireId(CompoundTag source, String where) throws IOException {
        String id = canonical(source.get("id"));
        if (id.isEmpty()) throw new QuestDataException("ftb_missing_id", where);
        return id;
    }

    private static String canonical(Tag tag) {
        if (tag instanceof NumericTag value) return Long.toHexString(value.longValue());
        return canonicalId(literal(tag));
    }

    private static String canonicalId(String text) {
        String id = text.toLowerCase(Locale.ROOT);
        if (!id.matches("[0-9a-f]{1,16}")) return "";
        return id.replaceFirst("^0+(?!$)", "");
    }

    private static String item(Tag tag) {
        return tag instanceof CompoundTag stack ? stack.getStringOr("id", "") : literal(tag);
    }

    private static String icon(Tag tag, String fallback) {
        String icon = item(tag) + components(tag);
        return QuestBook.validIcon(icon) ? icon : fallback;
    }

    private static String components(Tag tag) {
        if (!(tag instanceof CompoundTag stack)) return "";
        var values = stack.getCompoundOrEmpty("components");
        if (values.isEmpty()) return "";
        return "[" + String.join(",", values.keySet().stream().sorted()
                .map(key -> key.startsWith("!") ? key : key + "=" + values.get(key)).toList()) + "]";
    }

    private static List<CompoundTag> compounds(CompoundTag parent, String key) {
        return parent.getListOrEmpty(key).stream().filter(CompoundTag.class::isInstance).map(CompoundTag.class::cast).toList();
    }

    private static String kind(CompoundTag tag) {
        String type = tag.getStringOr("type", "");
        return type.startsWith("ftbquests:") ? type.substring(10) : type;
    }

    private static boolean on(CompoundTag source, String key, boolean fallback) {
        return switch (source.getStringOr(key, "").toLowerCase(Locale.ROOT)) {
            case "true", "enabled" -> true;
            case "false", "disabled" -> false;
            default -> source.getBooleanOr(key, fallback);
        };
    }

    private static String first(String... entries) {
        for (String entry : entries) if (!entry.isBlank()) return entry;
        return "";
    }

    private static String limit(String value, int max) {
        if (value.length() <= max) return value;
        int end = Character.isHighSurrogate(value.charAt(max - 1)) ? max - 1 : max;
        return value.substring(0, end);
    }

    private static int positive(long value) { return Math.clamp(value, 1, Integer.MAX_VALUE); }
    private static int coordinate(double value) { return (int) Math.clamp(Math.round(value * 32), -100000, 100000); }
    private static String questId(String id) { return "ftb_import:quest/" + id; }
    private static String chapterId(String id) { return "ftb_import:chapter/" + id; }
}
