package org.dseelis.sc_qeusts.config;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.io.WritingMode;
import com.mojang.logging.LogUtils;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

public final class QuestConfig {
    private final Path path;
    private final CommentedFileConfig file;
    private final List<Value<?>> options = new ArrayList<>();
    private FileTime timestamp;

    public QuestConfig(String name) {
        path = FabricLoader.getInstance().getConfigDir().resolve("sc_qeusts-" + name + ".toml");
        file = CommentedFileConfig.builder(path).sync().writingMode(WritingMode.REPLACE_ATOMIC).build();
    }

    public Value<Boolean> bool(String key, boolean fallback) {
        return define(key, fallback, raw -> raw instanceof Boolean value ? value : fallback);
    }

    public Value<Integer> integer(String key, int fallback, int min, int max) {
        return define(key, fallback, raw -> raw instanceof Number value ? (int) Math.clamp(value.longValue(), min, max) : fallback);
    }

    public <E extends Enum<E>> Value<E> enumeration(String key, E fallback) {
        return define(key, fallback, raw -> {
            if (fallback.getDeclaringClass().isInstance(raw)) return fallback.getDeclaringClass().cast(raw);
            if (raw instanceof String name) {
                for (E choice : fallback.getDeclaringClass().getEnumConstants()) {
                    if (choice.name().equals(name)) return choice;
                }
            }
            return fallback;
        });
    }

    public Value<String> string(String key, String fallback, Predicate<String> valid) {
        return define(key, fallback, raw -> raw instanceof String text && valid.test(text) ? text : fallback);
    }

    private <T> Value<T> define(String key, T fallback, Function<Object, T> parse) {
        var value = new Value<>(key, fallback, parse);
        options.add(value);
        return value;
    }

    public synchronized void load() {
        timestamp = lastModified();
        try {
            Files.createDirectories(path.getParent());
            file.load();
            boolean missing = false;
            for (Value<?> value : options) {
                if (!file.contains(value.key)) missing = true;
                value.read(file.get(value.key));
            }
            timestamp = lastModified();
            if (missing) save();
        } catch (Exception exception) {
            LogUtils.getLogger().error("Could not read SC Quests settings from {}", path, exception);
        }
    }

    public synchronized void reloadIfChanged() {
        FileTime changed = lastModified();
        if (!Objects.equals(changed, timestamp)) load();
    }

    public synchronized void save() {
        try {
            for (Value<?> option : options) {
                Object value = option.get();
                file.set(option.key, value instanceof Enum<?> choice ? choice.name() : value);
            }
            file.save();
            timestamp = lastModified();
        } catch (RuntimeException exception) {
            LogUtils.getLogger().error("Could not save SC Quests settings to {}", path, exception);
        }
    }

    private FileTime lastModified() {
        try {
            return Files.getLastModifiedTime(path);
        } catch (java.io.IOException exception) {
            return null;
        }
    }

    public final class Value<T> {
        private final String key;
        private final T fallback;
        private final Function<Object, T> parse;
        private volatile T value;

        private Value(String key, T fallback, Function<Object, T> parse) {
            this.key = key;
            this.fallback = fallback;
            this.parse = parse;
            value = fallback;
        }

        private void read(Object raw) { value = parse.apply(raw); }

        public T get() { return value; }
        public T getDefault() { return fallback; }
        public void set(T updated) { read(updated); }
        public void save() { QuestConfig.this.save(); }
    }
}
