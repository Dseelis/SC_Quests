package org.dseelis.sc_qeusts.client.editor;

import org.dseelis.sc_qeusts.quest.QuestDataException;
import org.dseelis.sc_qeusts.Sc_qeusts;
import org.dseelis.sc_qeusts.quest.QuestBook;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class QuestDraft {
    QuestBook.PackInfo pack;
    final Map<String, QuestBook.Chapter> chapters = new LinkedHashMap<>();
    final Map<String, Node> nodes = new LinkedHashMap<>();

    QuestDraft(QuestBook book) {
        pack = book.pack();
        book.chapters().forEach(chapter -> chapters.put(chapter.id(), chapter));
        book.quests().forEach(quest -> nodes.put(quest.id(), new Node(quest)));
    }

    static String id(String type) {
        return Sc_qeusts.id(type + "/" + UUID.randomUUID()).toString();
    }

    boolean isStartingQuest(Node quest) {
        return chapters.get(quest.chapter).look().focus().equals(quest.id);
    }

    void toggleStartingQuest(Node quest) {
        setFocus(quest.chapter, isStartingQuest(quest) ? "" : quest.id);
    }

    void moveQuest(Node quest, String destination) {
        if (destination.equals(quest.chapter)) return;
        if (isStartingQuest(quest)) setFocus(quest.chapter, "");
        quest.chapter = destination;
    }

    private void setFocus(String chapterId, String questId) {
        var chapter = chapters.get(chapterId);
        chapters.put(chapterId, new QuestBook.Chapter(chapterId, chapter.title(), chapter.order(),
                chapter.look().withFocus(questId), chapter.texts()));
    }

    void removeChapter(String id) {
        chapters.remove(id);
        nodes.values().stream().filter(node -> node.chapter.equals(id)).map(node -> node.id)
                .toList().forEach(this::removeQuest);
    }

    void removeQuest(String id) {
        nodes.remove(id);
        chapters.replaceAll((key, chapter) -> {
            var look = chapter.look();
            var markers = look.markers().stream().filter(marker -> marker.kind() != QuestBook.MarkerKind.LINK
                    || !marker.value().equals(id)).toList();
            return new QuestBook.Chapter(key, chapter.title(), chapter.order(), new QuestBook.ChapterLook(look.group(),
                    look.icon(), look.focus().equals(id) ? "" : look.focus(), look.style(), markers, look.groupStyle(), look.hidden(), look.fontSize(), look.guide()), chapter.texts());
        });
        nodes.values().forEach(node -> {
            if (node.requires.remove(id)) {
                node.clampThreshold();
            }
        });
    }

    void marker(String chapter, int index, QuestBook.Marker marker) {
        var entry = chapters.get(chapter);
        var look = entry.look();
        var markers = new ArrayList<>(look.markers());
        if (index < 0) {
            markers.add(marker);
        } else if (marker != null) {
            markers.set(index, marker);
        } else {
            markers.remove(index);
        }
        chapters.put(chapter, new QuestBook.Chapter(chapter, entry.title(), entry.order(), look.withMarkers(markers), entry.texts()));
    }

    boolean link(Node dependent, Node prerequisite) {
        if (dependent.requires.remove(prerequisite.id)) {
            dependent.clampThreshold();
            return true;
        }
        var pending = new ArrayDeque<String>();
        Set<String> visited = new HashSet<>();
        pending.add(prerequisite.id);
        while (!pending.isEmpty()) {
            String id = pending.remove();
            if (id.equals(dependent.id)) {
                return false;
            }
            Node node = nodes.get(id);
            if (node != null && visited.add(id)) {
                pending.addAll(node.requires);
            }
        }
        dependent.requires.add(prerequisite.id);
        return true;
    }

    QuestBook exportChapter(String id) {
        return new QuestBook(List.of(chapters.get(id)),
                nodes.values().stream().filter(node -> node.chapter.equals(id)).map(Node::quest).toList());
    }

    QuestBook.GroupStyle groupStyle(String group, QuestBook.GroupStyle fallback) {
        return chapters.values().stream().filter(chapter -> chapter.look().group().equals(group))
                .map(chapter -> chapter.look().groupStyle()).findFirst().orElse(fallback);
    }

    String importChapter(QuestBook file) {
        if (file == null || file.chapters() == null || file.chapters().size() != 1 || file.quests() == null) {
            throw new QuestDataException("chapter_count");
        }
        var source = file.chapters().getFirst();
        String chapterId = id("chapter");
        Map<String, String> ids = new LinkedHashMap<>();
        for (var quest : file.quests()) {
            if (!source.id().equals(quest.chapter()) || ids.putIfAbsent(quest.id(), id("quest")) != null) {
                throw new QuestDataException("chapter_contents");
            }
        }
        var look = source.look();
        var markers = look.markers().stream().map(marker -> marker.kind() == QuestBook.MarkerKind.LINK
                ? new QuestBook.Marker(marker.kind(), ids.getOrDefault(marker.value(), marker.value()), marker.x(), marker.y(),
                        marker.size(), marker.tint(), marker.locked(), marker.layer()) : marker).toList();
        var incoming = new QuestBook.Chapter(chapterId, source.title(), source.order(), new QuestBook.ChapterLook(
                look.group(), look.icon(), ids.getOrDefault(look.focus(), ""), look.style(), markers, groupStyle(look.group(), look.groupStyle()), look.hidden(), look.fontSize(), look.guide()), source.texts());
        List<QuestBook.Quest> imported = new ArrayList<>();
        for (var quest : file.quests()) {
            var requires = quest.requires().stream().map(link -> ids.getOrDefault(link, link)).toList();
            imported.add(new QuestBook.Quest(ids.get(quest.id()), chapterId, quest.title(), quest.description(),
                    quest.icon(), quest.x(), quest.y(), requires, quest.tasks(), quest.rewards(), quest.xp(), quest.rules(), quest.levels(), quest.texts(), quest.automaticIcon(), quest.iconSize(), quest.linkLines()));
        }
        var candidateChapters = new ArrayList<>(chapters.values());
        candidateChapters.add(incoming);
        var candidateQuests = new ArrayList<>(nodes.values().stream().map(Node::quest).toList());
        candidateQuests.addAll(imported);
        QuestBook.validateEdited(new QuestBook(pack, candidateChapters, candidateQuests));
        chapters.put(chapterId, incoming);
        imported.forEach(quest -> nodes.put(quest.id(), new Node(quest)));
        return chapterId;
    }

    QuestBook book() {
        return new QuestBook(pack, List.copyOf(chapters.values()), nodes.values().stream().map(Node::quest).toList());
    }

    static final class Node {
        final String id;
        String chapter;
        String title;
        String description;
        String icon;
        QuestBook.Texts texts;
        boolean automaticIcon;
        int iconSize;
        QuestBook.LinkLines linkLines;
        int x;
        int y;
        int xp;
        int levels;
        QuestBook.Rules rules;
        final Set<String> requires;
        final List<QuestBook.Task> tasks;
        final List<QuestBook.Reward> rewards;

        Node(QuestBook.Quest quest) {
            id = quest.id();
            chapter = quest.chapter();
            title = quest.title();
            description = quest.description();
            icon = quest.icon();
            texts = quest.texts();
            automaticIcon = quest.automaticIcon();
            iconSize = quest.iconSize();
            linkLines = quest.linkLines();
            x = quest.x();
            y = quest.y();
            xp = quest.xp();
            levels = quest.levels();
            rules = quest.rules();
            requires = new LinkedHashSet<>(quest.requires());
            tasks = new ArrayList<>(quest.tasks());
            rewards = new ArrayList<>(quest.rewards());
        }

        void clampThreshold() {
            if (rules.minimumDependencies() > requires.size()) {
                rules = new QuestBook.Rules(rules.hidden(), rules.sequential(), requires.size(), rules.rewardMode(),
                        rules.autoClaim(), rules.shape(), rules.nodeSize(), rules.repeatSeconds(), rules.excludeFromBulk(), rules.frameStyle(), rules.visibility());
            }
        }

        QuestBook.Quest quest() {
            return new QuestBook.Quest(id, chapter, title, description, icon, x, y,
                    List.copyOf(requires), List.copyOf(tasks), List.copyOf(rewards), xp, rules, levels, texts, automaticIcon, iconSize, linkLines);
        }
    }
}
