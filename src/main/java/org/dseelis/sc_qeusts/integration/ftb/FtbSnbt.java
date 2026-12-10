package org.dseelis.sc_qeusts.integration.ftb;

import org.dseelis.sc_qeusts.quest.QuestDataException;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;

public final class FtbSnbt {
    private final String source;
    private int index;

    private FtbSnbt(String source) {
        this.source = source;
    }

    public static CompoundTag parse(String text) {
        var reader = new FtbSnbt(text);
        reader.space();
        Tag tag = reader.value(0);
        reader.space();
        if (tag instanceof CompoundTag compound && reader.index == text.length()) {
            return compound;
        }
        throw reader.error("compound");
    }

    private Tag value(int depth) {
        if (depth > 96 || end()) throw error("value");
        return switch (source.charAt(index)) {
            case '{' -> compound(depth + 1);
            case '[' -> list(depth + 1);
            case '"', '\'' -> StringTag.valueOf(quoted());
            default -> scalar();
        };
    }

    private CompoundTag compound(int depth) {
        index++;
        var result = new CompoundTag();
        space();
        while (!take('}')) {
            String key = current('"') || current('\'') ? quoted() : token(true);
            space();
            if (!take(':')) throw error("colon");
            space();
            result.put(key, value(depth));
            separator('}');
        }
        return result;
    }

    private Tag list(int depth) {
        int start = index++;
        space();
        if (index + 1 < source.length() && "BIL".indexOf(source.charAt(index)) >= 0 && source.charAt(index + 1) == ';') {
            int end = source.indexOf(']', index);
            if (end < 0) throw error("unclosed_array");
            index = end + 1;
            try {
                return TagParser.parseCompoundFully("{v:" + source.substring(start, index) + "}").get("v");
            } catch (CommandSyntaxException exception) {
                throw error("invalid_array");
            }
        }
        var result = new ListTag();
        while (!take(']')) {
            if (!result.addTag(result.size(), value(depth))) throw error("mixed_list");
            separator(']');
        }
        return result;
    }

    private void separator(char closing) {
        int start = index;
        space();
        if (take(',')) {
            space();
        } else if (!current(closing) && (start == index || end())) {
            throw error("separator");
        }
    }

    private Tag scalar() {
        String text = token(false);
        try {
            return TagParser.parseCompoundFully("{v:" + text + "}").get("v");
        } catch (CommandSyntaxException exception) {
            return StringTag.valueOf(text);
        }
    }

    private String token(boolean key) {
        int start = index;
        while (!end()) {
            char c = source.charAt(index);
            if (Character.isWhitespace(c) || c == ',' || c == '}' || c == ']' || key && c == ':') break;
            index++;
        }
        if (index == start) throw error("token");
        return source.substring(start, index);
    }

    private String quoted() {
        char quote = source.charAt(index++);
        StringBuilder out = new StringBuilder();
        while (!end()) {
            char c = source.charAt(index++);
            if (c == quote) return out.toString();
            if (c == '\\' && !end()) {
                char escaped = source.charAt(index++);
                c = switch (escaped) {
                    case 'n' -> '\n';
                    case 'r' -> '\r';
                    case 't' -> '\t';
                    default -> escaped;
                };
            }
            out.append(c);
        }
        throw error("string");
    }

    private void space() {
        while (!end()) {
            char c = source.charAt(index);
            if (Character.isWhitespace(c) || c == '\uFEFF') {
                index++;
            } else if (source.startsWith("//", index) || c == '#'
                    && (index + 1 == source.length() || Character.isWhitespace(source.charAt(index + 1)))) {
                while (!end() && source.charAt(index) != '\n') index++;
            } else {
                return;
            }
        }
    }

    private boolean end() { return index == source.length(); }
    private boolean current(char c) { return !end() && source.charAt(index) == c; }
    private boolean take(char c) {
        if (!current(c)) return false;
        index++;
        return true;
    }

    private IllegalArgumentException error(String key) {
        return new QuestDataException("snbt." + key, index + 1);
    }
}
