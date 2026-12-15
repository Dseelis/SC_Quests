package org.dseelis.sc_qeusts.quest;

import org.dseelis.sc_qeusts.Sc_qeusts;
import org.dseelis.sc_qeusts.integration.ftb.QuestFtbFilters;
import org.dseelis.sc_qeusts.server.QuestTeams;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public record QuestBook(PackInfo pack, List<Chapter> chapters, List<Quest> quests) {
    public static final String CHECKMARK_ICON = "sc_qeusts:checkmark";

    public static final Gson JSON = new GsonBuilder().registerTypeAdapter(boolean.class, new TypeAdapter<Boolean>() {
        @Override
        public void write(JsonWriter writer, Boolean value) throws IOException {
            writer.value(value);
        }

        @Override
        public Boolean read(JsonReader reader) throws IOException {
            if (reader.peek() == JsonToken.NUMBER) {
                int value = reader.nextInt();
                if (value == 0 || value == 1) return value == 1;
                throw new QuestDataException("snbt_boolean");
            }
            return reader.nextBoolean();
        }
    }).create();
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final QuestBook EMPTY = new QuestBook(List.of(), List.of());

    public QuestBook {
        if (pack == null) {
            pack = PackInfo.DEFAULT;
        }
    }

    public QuestBook(List<Chapter> chapters, List<Quest> quests) {
        this(PackInfo.DEFAULT, chapters, quests);
    }

    public record Texts(Map<String, String> titles, Map<String, String> descriptions, String titleItem) {
        public static final Texts EMPTY = new Texts(Map.of(), Map.of(), "");

        public Texts {
            titles = titles == null ? Map.of() : Map.copyOf(titles);
            descriptions = descriptions == null ? Map.of() : Map.copyOf(descriptions);
            if (titleItem == null) titleItem = "";
        }

        public String title(String locale, String fallback) {
            return titles.getOrDefault(locale, fallback);
        }

        public String description(String locale, String fallback) {
            return descriptions.getOrDefault(locale, fallback);
        }
    }

    public record RewardGroup(String name, List<Reward> items, String sourceId) {
        public RewardGroup {
            items = items == null ? List.of() : List.copyOf(items);
            if (sourceId == null) sourceId = "";
        }

        public RewardGroup(String name, List<Reward> items) {
            this(name, items, "");
        }
    }

    public record PackInfo(String name, String icon, Texts texts, List<RewardGroup> rewardGroups) {
        public static final int MAX_NAME_LENGTH = 120;
        public static final PackInfo DEFAULT = new PackInfo("", Sc_qeusts.MODID + ":quest_book");

        public PackInfo {
            if (texts == null) texts = Texts.EMPTY;
            rewardGroups = rewardGroups == null ? List.of() : List.copyOf(rewardGroups);
        }

        public PackInfo(String name, String icon, Texts texts) {
            this(name, icon, texts, List.of());
        }

        public PackInfo withRewardGroups(List<RewardGroup> groups) {
            return new PackInfo(name, icon, texts, groups);
        }

        public PackInfo(String name, String icon) {
            this(name, icon, Texts.EMPTY);
        }

        public boolean usesDefaultHeader() {
            return "".equals(name) && (DEFAULT.icon.equals(icon) || "minecraft:book".equals(icon)) && texts.equals(Texts.EMPTY);
        }
    }

    public record Chapter(String id, String title, int order, ChapterLook look, Texts texts) {
        public Chapter {
            if (look == null) look = ChapterLook.DEFAULT;
            if (texts == null) texts = Texts.EMPTY;
        }

        public Chapter(String id, String title, int order, ChapterLook look) {
            this(id, title, order, look, Texts.EMPTY);
        }

        public Chapter(String id, String title, int order) {
            this(id, title, order, ChapterLook.DEFAULT);
        }
    }

    public enum MapStyle { GRID, DOTS, PLAIN }

    public enum MarkerKind { TEXT, IMAGE, LINK }

    public enum MarkerLayer { BEHIND, BETWEEN, FRONT }

    public record Marker(MarkerKind kind, String value, int x, int y, int size, int tint, boolean locked, MarkerLayer layer) {
        public Marker {
            if (layer == null) layer = MarkerLayer.BEHIND;
        }

        public Marker(MarkerKind kind, String value, int x, int y, int size, int tint, boolean locked) {
            this(kind, value, x, y, size, tint, locked, MarkerLayer.BEHIND);
        }

        public Marker at(int x, int y) {
            return new Marker(kind, value, x, y, size, tint, locked, layer);
        }
    }

    public record GroupStyle(int order, String icon, Texts texts) {
        public static final GroupStyle DEFAULT = new GroupStyle(0, "");
        public GroupStyle {
            if (icon == null) icon = "";
            if (texts == null) texts = Texts.EMPTY;
        }

        public GroupStyle(int order, String icon) {
            this(order, icon, Texts.EMPTY);
        }
    }

    public record ChapterLook(String group, String icon, String focus, MapStyle style, List<Marker> markers, GroupStyle groupStyle, boolean hidden, int fontSize, boolean guide) {
        public static final ChapterLook DEFAULT = new ChapterLook("", "", "", MapStyle.DOTS);
        public ChapterLook {
            if (group == null) group = "";
            if (icon == null) icon = "";
            if (focus == null) focus = "";
            if (style == null) style = MapStyle.DOTS;
            markers = markers == null ? List.of() : List.copyOf(markers);
            if (groupStyle == null) groupStyle = GroupStyle.DEFAULT;
            if (fontSize == 0) fontSize = 100;
        }

        public ChapterLook(String group, String icon, String focus, MapStyle style) {
            this(group, icon, focus, style, List.of(), GroupStyle.DEFAULT);
        }

        public ChapterLook(String group, String icon, String focus, MapStyle style, List<Marker> markers) {
            this(group, icon, focus, style, markers, GroupStyle.DEFAULT);
        }

        public ChapterLook(String group, String icon, String focus, MapStyle style, List<Marker> markers, GroupStyle groupStyle) {
            this(group, icon, focus, style, markers, groupStyle, false);
        }

        public ChapterLook(String group, String icon, String focus, MapStyle style, List<Marker> markers, GroupStyle groupStyle, boolean hidden) {
            this(group, icon, focus, style, markers, groupStyle, hidden, 100, false);
        }

        public ChapterLook(String group, String icon, String focus, MapStyle style, List<Marker> markers,
                           GroupStyle groupStyle, boolean hidden, int fontSize) {
            this(group, icon, focus, style, markers, groupStyle, hidden, fontSize, false);
        }

        public ChapterLook withGuide(boolean guide) {
            return new ChapterLook(group, icon, focus, style, markers, groupStyle, hidden, fontSize, guide);
        }

        public ChapterLook withFocus(String focus) {
            return new ChapterLook(group, icon, focus, style, markers, groupStyle, hidden, fontSize, guide);
        }

        public ChapterLook withMarkers(List<Marker> markers) {
            return new ChapterLook(group, icon, focus, style, markers, groupStyle, hidden, fontSize, guide);
        }

        public ChapterLook withHidden(boolean hidden) {
            return new ChapterLook(group, icon, focus, style, markers, groupStyle, hidden, fontSize, guide);
        }
    }

    public record LinkLines(boolean hideIncoming, boolean hideOutgoing) {
        public static final LinkLines DEFAULT = new LinkLines(false, false);

        public boolean showsFrom(LinkLines prerequisite) {
            return !hideIncoming && !prerequisite.hideOutgoing;
        }
    }

    public record Quest(String id, String chapter, String title, String description, String icon,
                 int x, int y, List<String> requires, List<Task> tasks, List<Reward> rewards, int xp, Rules rules, int levels,
                 Texts texts, boolean automaticIcon, int iconSize, LinkLines linkLines) {
        public Quest {
            if (rules == null) rules = Rules.DEFAULT;
            if (texts == null) texts = Texts.EMPTY;
            if (linkLines == null) linkLines = LinkLines.DEFAULT;
        }

        public Quest(String id, String chapter, String title, String description, String icon, int x, int y,
                     List<String> requires, List<Task> tasks, List<Reward> rewards, int xp, Rules rules, int levels,
                     Texts texts, boolean automaticIcon, int iconSize) {
            this(id, chapter, title, description, icon, x, y, requires, tasks, rewards, xp, rules, levels,
                    texts, automaticIcon, iconSize, LinkLines.DEFAULT);
        }

        public Quest(String id, String chapter, String title, String description, String icon, int x, int y,
                     List<String> requires, List<Task> tasks, List<Reward> rewards, int xp, Rules rules, int levels,
                     Texts texts, boolean automaticIcon) {
            this(id, chapter, title, description, icon, x, y, requires, tasks, rewards, xp, rules, levels, texts, automaticIcon, 0);
        }

        public Quest(String id, String chapter, String title, String description, String icon, int x, int y,
              List<String> requires, List<Task> tasks, List<Reward> rewards, int xp, Rules rules, int levels) {
            this(id, chapter, title, description, icon, x, y, requires, tasks, rewards, xp, rules, levels, Texts.EMPTY, false);
        }

        public Quest(String id, String chapter, String title, String description, String icon, int x, int y,
              List<String> requires, List<Task> tasks, List<Reward> rewards, int xp, Rules rules) {
            this(id, chapter, title, description, icon, x, y, requires, tasks, rewards, xp, rules, 0);
        }

        public Quest(String id, String chapter, String title, String description, String icon, int x, int y,
              List<String> requires, List<Task> tasks, List<Reward> rewards, int xp) {
            this(id, chapter, title, description, icon, x, y, requires, tasks, rewards, xp, Rules.DEFAULT);
        }
    }

    public enum RewardMode { ALL, CHOICE, WEIGHTED }
    public enum Shape { SQUARE, ROUNDED_SQUARE, ROUND, DIAMOND, HEXAGON }
    public enum FrameStyle { THEME, CLASSIC, STEAM_CORE }
    public enum Visibility { VISIBLE, UNTIL_UNLOCKED, ALWAYS_HIDDEN }

    public record Rules(boolean hidden, boolean sequential, int minimumDependencies, RewardMode rewardMode,
                 boolean autoClaim, Shape shape, int nodeSize, int repeatSeconds, boolean excludeFromBulk, FrameStyle frameStyle,
                 Visibility visibility) {
        public static final Rules DEFAULT = new Rules(false, false, 0, RewardMode.ALL, false, Shape.SQUARE, 14);
        public Rules {
            if (rewardMode == null) rewardMode = RewardMode.ALL;
            if (shape == null) shape = Shape.SQUARE;
            if (nodeSize == 0) nodeSize = 14;
            if (frameStyle == null) frameStyle = FrameStyle.THEME;
            if (visibility == null) visibility = hidden ? Visibility.UNTIL_UNLOCKED : Visibility.VISIBLE;
            hidden = visibility == Visibility.UNTIL_UNLOCKED;
        }

        public Rules(boolean hidden, boolean sequential, int minimumDependencies, RewardMode rewardMode,
              boolean autoClaim, Shape shape, int nodeSize) {
            this(hidden, sequential, minimumDependencies, rewardMode, autoClaim, shape, nodeSize, 0);
        }

        public Rules(boolean hidden, boolean sequential, int minimumDependencies, RewardMode rewardMode,
              boolean autoClaim, Shape shape, int nodeSize, int repeatSeconds) {
            this(hidden, sequential, minimumDependencies, rewardMode, autoClaim, shape, nodeSize, repeatSeconds, false);
        }

        public Rules(boolean hidden, boolean sequential, int minimumDependencies, RewardMode rewardMode,
              boolean autoClaim, Shape shape, int nodeSize, int repeatSeconds, boolean excludeFromBulk) {
            this(hidden, sequential, minimumDependencies, rewardMode, autoClaim, shape, nodeSize, repeatSeconds,
                    excludeFromBulk, FrameStyle.THEME);
        }

        public Rules(boolean hidden, boolean sequential, int minimumDependencies, RewardMode rewardMode,
              boolean autoClaim, Shape shape, int nodeSize, int repeatSeconds, boolean excludeFromBulk, FrameStyle frameStyle) {
            this(hidden, sequential, minimumDependencies, rewardMode, autoClaim, shape, nodeSize, repeatSeconds,
                    excludeFromBulk, frameStyle, null);
        }

        public Rules withVisibility(Visibility visibility) {
            return new Rules(hidden, sequential, minimumDependencies, rewardMode, autoClaim, shape, nodeSize,
                    repeatSeconds, excludeFromBulk, frameStyle, visibility);
        }

        public boolean permanentlyHidden() {
            return visibility == Visibility.ALWAYS_HIDDEN;
        }

        public boolean visibleWhen(boolean unlocked) {
            return visibility == Visibility.VISIBLE || visibility == Visibility.UNTIL_UNLOCKED && unlocked;
        }

        public Rules frame(Shape shape, FrameStyle style) {
            return new Rules(hidden, sequential, minimumDependencies, rewardMode, autoClaim, shape, nodeSize,
                    repeatSeconds, excludeFromBulk, style, visibility);
        }

        public Rules manualRewards() {
            return autoClaim ? new Rules(hidden, sequential, minimumDependencies, rewardMode, false, shape, nodeSize,
                    repeatSeconds, excludeFromBulk, frameStyle, visibility) : this;
        }

        public Rules repeat(int seconds) {
            return new Rules(hidden, sequential, minimumDependencies, rewardMode, autoClaim, shape, nodeSize, seconds, excludeFromBulk, frameStyle, visibility);
        }

        public Rules excludeFromBulk(boolean exclude) {
            return new Rules(hidden, sequential, minimumDependencies, rewardMode, autoClaim, shape, nodeSize, repeatSeconds, exclude, frameStyle, visibility);
        }
    }

    public enum Reveal { VISIBLE, WHEN_UNLOCKED, AFTER_PREVIOUS, ON_COMPLETION }

    public record Task(String id, TaskType type, String target, int count, Reveal reveal, boolean optional, boolean consume,
                String components, String label, Map<String, String> labels) {
        public Task {
            if (reveal == null) reveal = Reveal.VISIBLE;
            if (components == null) components = "";
            if (label == null) label = "";
            labels = labels == null ? Map.of() : Map.copyOf(labels);
        }

        public Task(String id, TaskType type, String target, int count) {
            this(id, type, target, count, Reveal.VISIBLE, false, false);
        }

        public Task(String id, TaskType type, String target, int count, Reveal reveal, boolean optional, boolean consume) {
            this(id, type, target, count, reveal, optional, consume, "");
        }

        public Task(String id, TaskType type, String target, int count, Reveal reveal, boolean optional, boolean consume,
                    String components) {
            this(id, type, target, count, reveal, optional, consume, components, "", Map.of());
        }

        public Task options(Reveal mode, boolean optional, boolean consume) {
            return new Task(id, type, target, count, mode, optional, consume, components, label, labels);
        }

        public Task withLabel(String label, Map<String, String> labels) {
            return new Task(id, type, target, count, reveal, optional, consume, components, label, labels);
        }

        public String displayLabel(String locale) {
            return labels.getOrDefault(locale, label);
        }

        public boolean ftbFilter() {
            return components.startsWith(QuestFtbFilters.PREFIX);
        }
    }

    public enum TaskType { ITEM, CRAFT, KILL, ADVANCEMENT, CHECK, BIOME, STRUCTURE, AREA, DIMENSION, BOX, XP, LEVEL, STAT }

    public record Reward(String item, int count, int weight, String id, boolean autoClaim, String components) {
        public Reward {
            if (weight == 0) weight = 1;
            if (id == null) id = "";
            if (components == null) components = "";
        }
        public Reward(String item, int count, int weight, String id, boolean autoClaim) {
            this(item, count, weight, id, autoClaim, "");
        }

        public Reward(String item, int count, int weight) {
            this(item, count, weight, "", false);
        }
        public Reward(String item, int count) {
            this(item, count, 1);
        }
    }

    public record Status(boolean unlocked, boolean complete, boolean claimed, Map<String, Integer> counts,
                  Set<String> concealed, Set<String> active, int hiddenTasks, int repeatWait) {
        public Status(boolean unlocked, boolean complete, boolean claimed, Map<String, Integer> counts) {
            this(unlocked, complete, claimed, counts, Set.of(), Set.of(), 0, -1);
        }
        public Status(boolean unlocked, boolean complete, boolean claimed, Map<String, Integer> counts,
               Set<String> concealed, Set<String> active, int hiddenTasks) {
            this(unlocked, complete, claimed, counts, concealed, active, hiddenTasks, -1);
        }
    }

    public record View(QuestBook book, Map<String, Status> status, QuestTeams.View team, boolean editable, long revision) {}

    public static boolean hasRewards(Quest quest) {
        return quest.xp() > 0 || quest.levels() > 0 || !quest.rewards().isEmpty();
    }

    public static ItemStack stack(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)).getDefaultInstance();
    }

    public static String iconItem(String icon) {
        int bracket = icon.indexOf('[');
        return bracket < 0 ? icon : icon.substring(0, bracket);
    }

    public static boolean validIcon(String icon) {
        if (icon == null || icon.length() > 1152) return false;
        String id = iconItem(icon);
        return validId(id) && !id.equals("minecraft:air") && (icon.length() == id.length() || icon.endsWith("]"));
    }

    public static ItemStack iconStack(String icon, net.minecraft.core.HolderLookup.Provider registries) {
        String id = iconItem(icon);
        if (!validItem(id)) {
            return Items.BOOK.getDefaultInstance();
        }
        try {
            return rewardStack(new Reward(id, 1, 1, "", false, icon.substring(id.length())), registries);
        } catch (IllegalArgumentException ignored) {
            return stack(id);
        }
    }

    public static ItemStack rewardStack(Reward reward, net.minecraft.core.HolderLookup.Provider registries) {
        if (reward.components.isEmpty() || registries == null) {
            return stack(reward.item);
        }
        var parser = new net.minecraft.commands.arguments.item.ItemParser(registries);
        var reader = new com.mojang.brigadier.StringReader(reward.item + reward.components);
        try {
            var result = parser.parse(reader);
            if (reader.canRead()) throw new QuestDataException("reward_components_trailing");
            return new net.minecraft.commands.arguments.item.ItemInput(result.item(), result.components()).createItemStack(1, false);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException exception) {
            var error = new QuestDataException("reward_components", reward.item);
            error.initCause(exception);
            throw error;
        }
    }

    public static QuestBook load(ResourceManager manager) {
        Map<String, Chapter> chapters = new LinkedHashMap<>();
        Map<String, Quest> quests = new LinkedHashMap<>();
        PackInfo pack = PackInfo.DEFAULT;
        var resources = manager.listResources("sc_quests", id -> id.getPath().endsWith(".json"));
        for (var entry : resources.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            try (var reader = entry.getValue().openAsReader()) {
                QuestBook file = JSON.fromJson(reader, QuestBook.class);
                validate(file, chapters.keySet(), quests.keySet());
                if (pack.equals(PackInfo.DEFAULT) && !file.pack.equals(PackInfo.DEFAULT)) {
                    pack = file.pack;
                }
                file.chapters.forEach(chapter -> chapters.put(chapter.id, chapter));
                file.quests.forEach(quest -> quests.put(quest.id, quest));
            } catch (IOException | RuntimeException exception) {
                LOGGER.error("Could not load quest book file {}: {}", entry.getKey(), exception.getMessage());
            }
        }

        List<Chapter> chapterList = chapters.values().stream()
                .sorted(Comparator.comparingInt(Chapter::order).thenComparing(Chapter::id)).toList();
        return new QuestBook(pack, chapterList, dependencyOrder(chapters, quests));
    }

    public static QuestBook readEdit(String json, PackInfo existingPack) {
        var data = JsonParser.parseString(json);
        QuestBook book = JSON.fromJson(data, QuestBook.class);
        if (book != null && data.isJsonObject() && !data.getAsJsonObject().has("pack")) {
            book = new QuestBook(existingPack, book.chapters, book.quests);
        }
        return validateEdited(book);
    }

    public static QuestBook validateEdited(QuestBook file) {
        validate(file, Set.of(), Set.of());
        Map<String, Chapter> chapters = new LinkedHashMap<>();
        file.chapters.forEach(chapter -> chapters.put(chapter.id, chapter));
        Map<String, Quest> quests = new LinkedHashMap<>();
        file.quests.forEach(quest -> quests.put(quest.id, quest));
        List<Quest> ordered = dependencyOrder(chapters, quests);
        require(ordered.size() == quests.size(), "dependency_order");
        for (Chapter chapter : chapters.values()) {
            require(chapter.look.markers.stream().allMatch(marker -> marker.kind != MarkerKind.LINK || quests.containsKey(marker.value)),
                    "marker_link", chapter.id);
        }
        return new QuestBook(file.pack, chapters.values().stream()
                .sorted(Comparator.comparingInt(Chapter::order).thenComparing(Chapter::id)).toList(), ordered);
    }

    private static void validate(QuestBook file, Set<String> chapterIds, Set<String> questIds) {
        require(file != null && file.chapters != null && file.quests != null, "book_format");
        require(file.pack.name != null && file.pack.name.length() <= PackInfo.MAX_NAME_LENGTH
                && file.pack.name.codePoints().noneMatch(Character::isISOControl), "pack_name");
        require(validIcon(file.pack.icon), "pack_icon");
        require(validTexts(file.pack.texts, PackInfo.MAX_NAME_LENGTH), "pack_translations");
        Set<String> groups = new HashSet<>();
        Set<String> groupSources = new HashSet<>();
        require(file.pack.rewardGroups.size() <= 128, "reward_groups");
        for (RewardGroup group : file.pack.rewardGroups) {
            require(group.name != null && !group.name.isBlank() && group.name.length() <= 80
                    && group.name.codePoints().noneMatch(Character::isISOControl)
                    && groups.add(group.name.toLowerCase(java.util.Locale.ROOT))
                    && (group.sourceId.isEmpty() || validId(group.sourceId) && groupSources.add(group.sourceId))
                    && !group.items.isEmpty() && group.items.size() <= 64
                    && group.items.stream().allMatch(reward -> validReward(reward) && !reward.autoClaim && reward.id.isEmpty()),
                    "reward_groups");
        }
        Set<String> chapters = new HashSet<>(chapterIds);
        for (Chapter chapter : file.chapters) {
            require(validId(chapter.id) && chapters.add(chapter.id), "chapter_id", chapter.id);
            require(chapter.title != null && !chapter.title.isBlank(), "chapter_title", chapter.id);
            require(chapter.look.group.length() <= 80 && chapter.look.group.codePoints().noneMatch(Character::isISOControl)
                    && (chapter.look.icon.isEmpty() || validIcon(chapter.look.icon))
                    && (chapter.look.groupStyle.icon.isEmpty() || validIcon(chapter.look.groupStyle.icon))
                    && chapter.look.fontSize >= 50 && chapter.look.fontSize <= 200
                    && (chapter.look.focus.isEmpty() || validId(chapter.look.focus)), "chapter_appearance", chapter.id);
            require(validTexts(chapter.texts, 512) && validTexts(chapter.look.groupStyle.texts, 512),
                    "chapter_translations", chapter.id);
            require(chapter.look.markers.size() <= 128 && chapter.look.markers.stream().allMatch(QuestBook::validMarker),
                    "chapter_marker", chapter.id);
        }

        Set<String> quests = new HashSet<>(questIds);
        for (Quest quest : file.quests) {
            require(validId(quest.id) && quests.add(quest.id), "quest_id", quest.id);
            require(validId(quest.chapter) && quest.title != null && !quest.title.isBlank()
                    && quest.description != null && validIcon(quest.icon) && quest.iconSize >= 0 && quest.iconSize <= 64, "quest_details", quest.id);
            require(validTexts(quest.texts, 512), "quest_translations", quest.id);
            require(Math.abs((long) quest.x) <= 100_000 && Math.abs((long) quest.y) <= 100_000,
                    "quest_position", quest.id);
            require(quest.requires != null && quest.requires.stream().allMatch(QuestBook::validId)
                    && Set.copyOf(quest.requires).size() == quest.requires.size(), "quest_dependencies", quest.id);
            require(quest.tasks != null && quest.tasks.stream().anyMatch(task -> !task.optional), "quest_tasks", quest.id);
            require(quest.rules.minimumDependencies >= 0 && quest.rules.minimumDependencies <= quest.requires.size()
                    && quest.rules.nodeSize >= 8 && quest.rules.nodeSize <= 32
                    && quest.rules.repeatSeconds >= 0 && quest.rules.repeatSeconds <= 604800
                    && !(quest.rules.autoClaim && quest.rules.rewardMode == RewardMode.CHOICE), "quest_rules", quest.id);
            require(quest.rules.rewardMode == RewardMode.ALL || quest.rewards != null && !quest.rewards.isEmpty(),
                    "quest_reward_mode", quest.id);
            Set<String> tasks = new HashSet<>();
            for (Task task : quest.tasks) {
                require(task.id != null && task.id.matches("[a-z0-9_.-]{1,64}") && tasks.add(task.id)
                        && validTask(task), "task", task.id, quest.id);
            }
            Set<String> rewardIds = new HashSet<>();
            require(quest.xp >= 0 && quest.xp <= 10_000 && quest.levels >= 0 && quest.levels <= 1000 && quest.rewards != null
                    && quest.rewards.stream().allMatch(reward -> validReward(reward)
                            && (!reward.autoClaim || quest.rules.rewardMode == RewardMode.ALL && !reward.id.isEmpty())
                            && (reward.id.isEmpty() || reward.id.matches("[a-z0-9_.-]{1,64}") && rewardIds.add(reward.id))),
                    "quest_rewards", quest.id);
        }
    }

    private static boolean validReward(Reward reward) {
        return validItem(reward.item) && reward.count > 0 && reward.count <= 2304
                && reward.weight > 0 && reward.weight <= 10000
                && (reward.components.isEmpty() || reward.components.length() <= 1024
                && reward.components.startsWith("[") && reward.components.endsWith("]"));
    }

    private static boolean validTexts(Texts texts, int titleLength) {
        return validTranslations(texts.titles, titleLength) && validTranslations(texts.descriptions, 32_768)
                && (texts.titleItem.isEmpty() || validIcon(texts.titleItem));
    }

    public static boolean validLocale(String locale) {
        return locale != null && locale.matches("[a-z0-9]{2,16}(?:_[a-z0-9]{2,16})+");
    }

    private static boolean validTranslations(Map<String, String> translations, int length) {
        return translations.size() <= 256 && translations.entrySet().stream().allMatch(entry ->
                validLocale(entry.getKey()) && !entry.getValue().isBlank() && entry.getValue().length() <= length);
    }

    private static boolean validMarker(Marker marker) {
        if (marker.kind == null || marker.value == null || marker.value.isBlank() || marker.value.length() > 240
                || marker.size < 4 || marker.size > 256 || marker.tint < 0 || marker.tint > 0xFFFFFF
                || Math.abs((long) marker.x) > 100_000 || Math.abs((long) marker.y) > 100_000
                || marker.value.codePoints().anyMatch(Character::isISOControl)) {
            return false;
        }
        return switch (marker.kind) {
            case TEXT -> true;
            case IMAGE -> validId(marker.value) && ResourceLocation.parse(marker.value).getPath().startsWith("textures/")
                    && marker.value.endsWith(".png");
            case LINK -> validId(marker.value);
        };
    }

    public static boolean validTask(Task task) {
        if (task.type == null || task.count <= 0 || task.consume && task.type != TaskType.ITEM && task.type != TaskType.XP && task.type != TaskType.LEVEL
                || task.reveal == Reveal.ON_COMPLETION && (task.type == TaskType.CHECK || task.consume)) {
            return false;
        }
        if (task.label.length() > 512 || !validTranslations(task.labels, 512)) {
            return false;
        }
        if (!task.components.isEmpty() && (task.components.length() > 1024
                || task.type != TaskType.ITEM && task.type != TaskType.CRAFT || isTag(task.target)
                || !(task.components.startsWith("[") && task.components.endsWith("]")
                || task.ftbFilter() && task.components.length() > QuestFtbFilters.PREFIX.length()))) {
            return false;
        }
        return switch (task.type) {
            case CHECK -> task.count == 1;
            case ITEM, CRAFT -> validItemTarget(task.target);
            case KILL -> isTag(task.target) ? validId(task.target.substring(1))
                    : validId(task.target) && BuiltInRegistries.ENTITY_TYPE.containsKey(ResourceLocation.parse(task.target));
            case ADVANCEMENT -> task.count == 1 && AdvancementGoal.parse(task.target) != null;
            case BIOME, STRUCTURE, DIMENSION -> task.count == 1 && validId(task.target);
            case AREA -> task.count == 1 && Area.parse(task.target) != null;
            case BOX -> task.count == 1 && Box.parse(task.target) != null;
            case XP, LEVEL -> true;
            case STAT -> validId(task.target) && BuiltInRegistries.CUSTOM_STAT.containsKey(ResourceLocation.parse(task.target));
        };
    }

    public record AdvancementGoal(ResourceLocation id, String criterion) {
        public static AdvancementGoal parse(String value) {
            if (value == null) return null;
            String[] parts = value.split("#", 2);
            if (!validId(parts[0]) || parts.length == 2 && parts[1].isBlank()) return null;
            return new AdvancementGoal(ResourceLocation.parse(parts[0]), parts.length == 2 ? parts[1] : "");
        }
    }

    public record Box(String dimension, int x, int y, int z, int width, int height, int depth) {
        public static Box parse(String value) {
            if (value == null) return null;
            String[] halves = value.split("@", -1);
            if (halves.length != 2 || !(halves[0].equals("*") || validId(halves[0]))) return null;
            String[] parts = halves[1].split(",", -1);
            if (parts.length != 6) return null;
            try {
                int[] numbers = java.util.Arrays.stream(parts).mapToInt(Integer::parseInt).toArray();
                if (numbers[3] < 1 || numbers[4] < 1 || numbers[5] < 1) return null;
                return new Box(halves[0], numbers[0], numbers[1], numbers[2], numbers[3], numbers[4], numbers[5]);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }

        public boolean contains(ResourceLocation dim, net.minecraft.core.BlockPos pos) {
            return (dimension.equals("*") || dimension.equals(dim.toString()))
                    && inside(pos.getX(), x, width) && inside(pos.getY(), y, height) && inside(pos.getZ(), z, depth);
        }

        private static boolean inside(int position, int start, int size) {
            return position >= start && position < (long) start + size;
        }
    }

    public record Area(ResourceLocation dimension, net.minecraft.core.BlockPos center, int radius) {
        public static Area parse(String text) {
            if (text == null) return null;
            String[] halves = text.split("@", -1);
            if (halves.length != 2 || !validId(halves[0])) return null;
            String[] numbers = halves[1].split(",", -1);
            if (numbers.length != 4) return null;
            try {
                int x = Integer.parseInt(numbers[0]), y = Integer.parseInt(numbers[1]), z = Integer.parseInt(numbers[2]);
                int r = Integer.parseInt(numbers[3]);
                if (r <= 0 || r > 100_000 || Math.abs((long) x) > 30_000_000 || Math.abs((long) z) > 30_000_000) return null;
                return new Area(ResourceLocation.parse(halves[0]), new net.minecraft.core.BlockPos(x, y, z), r);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
    }

    public static View visibleView(View view) {
        Set<String> hiddenChapters = new HashSet<>();
        view.book.chapters.stream().filter(chapter -> chapter.look.hidden).forEach(chapter -> hiddenChapters.add(chapter.id));
        Map<String, Status> visible = new LinkedHashMap<>();
        for (Quest quest : view.book.quests) {
            Status status = view.status.get(quest.id);
            if (!hiddenChapters.contains(quest.chapter) && quest.rules.visibleWhen(status.unlocked)) {
                visible.put(quest.id, status);
            }
        }
        List<Quest> quests = new ArrayList<>();
        for (Quest quest : view.book.quests) {
            Status status = visible.get(quest.id);
            if (status == null) continue;
            if (status.concealed.isEmpty() && quest.requires.stream().allMatch(visible::containsKey)) {
                quests.add(quest);
                continue;
            }
            var tasks = quest.tasks.stream().filter(task -> !status.concealed.contains(task.id)).toList();
            var counts = new LinkedHashMap<>(status.counts);
            status.concealed.forEach(counts::remove);
            var active = new HashSet<>(status.active);
            active.removeAll(status.concealed);
            visible.put(quest.id, new Status(status.unlocked, status.complete, status.claimed, counts,
                    Set.of(), active, status.hiddenTasks + status.concealed.size(), status.repeatWait));
            boolean hideDerived = !quest.tasks.isEmpty() && status.concealed.contains(quest.tasks.getFirst().id);
            Texts texts = hideDerived && !quest.texts.titleItem.isEmpty()
                    ? new Texts(quest.texts.titles, quest.texts.descriptions, "") : quest.texts;
            String icon = hideDerived && quest.automaticIcon ? "minecraft:book" : quest.icon;
            quests.add(new Quest(quest.id, quest.chapter, quest.title, quest.description, icon, quest.x, quest.y,
                    quest.requires.stream().filter(visible::containsKey).toList(), tasks, quest.rewards, quest.xp, quest.rules,
                    quest.levels, texts, quest.automaticIcon, quest.iconSize, quest.linkLines));
        }
        var chapters = view.book.chapters.stream().filter(chapter -> !chapter.look.hidden).map(chapter -> {
            var look = chapter.look;
            String focus = visible.containsKey(look.focus) ? look.focus : "";
            var markers = look.markers.stream().filter(marker -> marker.kind != MarkerKind.LINK
                    || visible.containsKey(marker.value)).toList();
            if (focus.equals(look.focus) && markers.size() == look.markers.size()) {
                return chapter;
            }
            return new Chapter(chapter.id, chapter.title, chapter.order,
                    look.withFocus(focus).withMarkers(markers), chapter.texts);
        }).toList();
        return new View(new QuestBook(view.book.pack.withRewardGroups(List.of()), chapters, quests), visible, view.team, view.editable, view.revision);
    }

    public static boolean validItemTarget(String value) {
        return isTag(value) ? validId(value.substring(1)) : validItem(value);
    }

    public static boolean isTag(String value) {
        return value != null && value.startsWith("#");
    }

    public static Optional<HolderSet.Named<Item>> itemTag(String value) {
        return BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, ResourceLocation.parse(value.substring(1))));
    }

    public static boolean validItem(String value) {
        return validId(value) && BuiltInRegistries.ITEM.get(ResourceLocation.parse(value)) != Items.AIR;
    }

    public static boolean validId(String value) {
        return value != null && value.length() <= 128 && value.contains(":") && ResourceLocation.tryParse(value) != null;
    }

    private static void require(boolean condition, String key, Object... args) {
        if (!condition) {
            throw new QuestDataException(key, args);
        }
    }

    private static List<Quest> dependencyOrder(Map<String, Chapter> chapters, Map<String, Quest> quests) {
        Map<String, List<Quest>> dependents = new HashMap<>();
        Map<String, Integer> pending = new HashMap<>();
        var ready = new ArrayDeque<Quest>();
        for (Quest quest : quests.values()) {
            if (!chapters.containsKey(quest.chapter)) {
                LOGGER.error("Quest {} references missing chapter {}", quest.id, quest.chapter);
                continue;
            }
            pending.put(quest.id, quest.requires.size());
            if (quest.requires.isEmpty()) {
                ready.add(quest);
            }
            for (String dependency : quest.requires) {
                dependents.computeIfAbsent(dependency, key -> new ArrayList<>()).add(quest);
            }
        }

        List<Quest> ordered = new ArrayList<>();
        while (!ready.isEmpty()) {
            Quest quest = ready.remove();
            pending.remove(quest.id);
            ordered.add(quest);
            for (Quest dependent : dependents.getOrDefault(quest.id, List.of())) {
                if (pending.merge(dependent.id, -1, Integer::sum) == 0) {
                    ready.add(dependent);
                }
            }
        }
        pending.keySet().stream().sorted().forEach(id ->
                LOGGER.error("Quest {} has a missing or cyclic dependency", id));
        return List.copyOf(ordered);
    }
}
