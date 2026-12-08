package org.dseelis.sc_qeusts.client.journal;

import org.dseelis.sc_qeusts.quest.QuestBook;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

public final class QuestChapterRows {
    private QuestChapterRows() {}

    public static List<Row> build(Collection<QuestBook.Chapter> chapters, Set<String> collapsed) {
        var groups = new LinkedHashMap<String, List<QuestBook.Chapter>>();
        var sorted = chapters.stream().sorted(Comparator.comparingInt(QuestBook.Chapter::order)
                .thenComparing(QuestBook.Chapter::id)).toList();
        for (var chapter : sorted) {
            groups.computeIfAbsent(chapter.look().group(), ignored -> new ArrayList<>()).add(chapter);
        }
        var rows = new ArrayList<Row>();
        var ordered = groups.entrySet().stream().sorted(Comparator.comparingInt(
                group -> group.getValue().getFirst().look().groupStyle().order())).toList();
        for (var group : ordered) {
            String name = group.getKey();
            var entries = group.getValue();
            if (!name.isBlank()) {
                var look = entries.getFirst().look();
                String icon = look.groupStyle().icon().isEmpty() ? look.icon() : look.groupStyle().icon();
                rows.add(new Row(name, null, icon, look.groupStyle().texts()));
            }
            if (!collapsed.contains(name)) {
                entries.forEach(entry -> rows.add(new Row(name, entry, entry.look().icon(), entry.texts())));
            }
        }
        return rows;
    }

    public static void toggle(Set<String> collapsed, String group) {
        if (!collapsed.add(group)) {
            collapsed.remove(group);
        }
    }

    public record Row(String group, QuestBook.Chapter chapter, String icon, QuestBook.Texts texts) {}
}
