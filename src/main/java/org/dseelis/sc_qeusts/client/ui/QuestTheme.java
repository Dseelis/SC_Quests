package org.dseelis.sc_qeusts.client.ui;

import org.dseelis.sc_qeusts.client.QuestClient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

public final class QuestTheme {
    private static final Pattern HEX = Pattern.compile("#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})");
    private static final Map<Identifier, Optional<TextureSize>> textureSizes = new HashMap<>();

    public enum Preset {
        GRUVEBOX, OCEAN, STANDARD, CUSTOM, STEAM_CORE;

        public static Preset[] choices() {
            return new Preset[]{GRUVEBOX, OCEAN, STANDARD, CUSTOM};
        }

        public Preset canonical() {
            return this == STEAM_CORE ? GRUVEBOX : this;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum Color {
        BACKGROUND_TOP(0xff19272b, 0xff373431, 0xff172b4d),
        BACKGROUND_BOTTOM(0xff101a1d, 0xff242220, 0xff0d1730),
        BORDER(0xff33444b, 0xff1d2021, 0xff304f77),
        PANEL(0xff1a292e, 0xff3c3836, 0xff152542),
        MAP(0xff111e22, 0xff282522, 0xff121d36),
        GRID(0xff304346, 0xff504945, 0xff274366),
        TEXT(0xfff1ebd7, 0xffebdbb2, 0xffe4f3ff),
        MUTED(0xffa3b6b7, 0xffd5c4a1, 0xff9ab8d9),
        ACCENT(0xfff5ca71, 0xfff8bd1c, 0xff75ceff),
        ERROR(0xffff9393, 0xfffb4934, 0xffff8e9b),
        LIST_ROW(0xff223339, 0xff3c3836, 0xff1c3050),
        LIST_HOVER(0xff446663, 0xff66534a, 0xff2b4a72),
        LIST_SELECTED(0xff38514f, 0xff5d4b37, 0xff315e89),
        TASK(0xff23363a, 0xff453d36, 0xff243e60),
        TASK_HOVER(0xff354b4d, 0xff5f5042, 0xff34587c),
        TASK_DONE(0xff8ccab0, 0xff9bc600, 0xff65dcd6),
        REWARD_HOVER(0xff354b4d, 0xff60513b, 0xff31567e),
        REWARD_READY(0xfff5ca71, 0xfffabd2f, 0xff8bceff),
        REWARD_BUTTON(0xfff5ca71, 0xffd79921, 0xff3794ca),
        REWARD_BUTTON_HOVER(0xffffdd8f, 0xfffabd2f, 0xff51bced),
        REWARD_BUTTON_DISABLED(0xff283a3e, 0xff45403b, 0xff24344e),
        REWARD_BUTTON_TEXT(0xff202820, 0xff282522, 0xff101b31),
        NODE_BACKGROUND(0xff23393e, 0xff504945, 0xff1d365d),
        NODE_LOCKED_BACKGROUND(0xff202b30, 0xff35302b, 0xff1c2946),
        NODE_SELECTED(0xfff1ebd7, 0xffffd268, 0xffb8edff),
        NODE_LABEL_BACKGROUND(0xdd111e22, 0xdd1d2021, 0xdd0e1930),
        NODE_LOCKED(0xff77888c, 0xff999999, 0xff63799f),
        NODE_AVAILABLE(0xff91bde0, 0xff66cccc, 0xff7eb9ff),
        NODE_COMPLETED(0xff8ccab0, 0xff93cf67, 0xff69d5c5),
        LINK(0xff536367, 0xff938778, 0xff45678a),
        LINK_COMPLETED(0xff7fb89f, 0xff64dc64, 0xff53baa8),
        LINK_SELECTED(0xfff5ca71, 0xffd79921, 0xff81d2ff),
        SCROLLBAR(0xff648284, 0xffaf7a18, 0xff528fbe),
        MENU(0xff243438, 0xff282522, 0xff182942),
        MENU_BORDER(0xff779596, 0xff7c6f64, 0xff476d9c),
        MENU_HOVER(0xff38514f, 0xff504945, 0xff305277),
        NOTICE(0xf019272b, 0xf0282522, 0xf016294a),
        PICKER_SELECTED(0xff524f39, 0xff685231, 0xff315f83),
        BUTTON(0xff34484d, 0xff504945, 0xff274668),
        BUTTON_HOVER(0xff476063, 0xff685849, 0xff365b81),
        BUTTON_DISABLED(0xff233136, 0xff393431, 0xff21334d),
        BUTTON_BORDER(0xff647b7d, 0xff7c6f64, 0xff4a70a0),
        BUTTON_TEXT(0xfff1ebd7, 0xffebdbb2, 0xffe4f3ff),
        BUTTON_HOVER_TEXT(0xffffeead, 0xffffffb0, 0xfff1faff),
        BUTTON_DISABLED_TEXT(0xffa3b6b7, 0xffa89984, 0xff8da7c5),
        INPUT(0xff101d22, 0xff1d2021, 0xff101c33),
        INPUT_TEXT(0xfff1ebd7, 0xffebdbb2, 0xffe4f3ff),
        INPUT_BORDER(0xff516c70, 0xff7c6f64, 0xff416488),
        INPUT_FOCUS(0xfff5ca71, 0xffd79921, 0xff83cfff),
        TOOLTIP_BACKGROUND(0xf0182427, 0xf0282522, 0xf0111e37),
        TOOLTIP_BORDER(0xff627f80, 0xffaf7a18, 0xff5480b0);

        final int standard;
        public final int gruvebox;
        final int ocean;

        Color(int standard, int gruvebox, int ocean) {
            this.standard = standard;
            this.gruvebox = gruvebox;
            this.ocean = ocean;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public int value() {
            return switch (QuestClient.THEME.preset.get()) {
                case STANDARD -> standard;
                case GRUVEBOX, STEAM_CORE -> gruvebox;
                case OCEAN -> ocean;
                case CUSTOM -> decode(QuestClient.THEME.colors.get(this).get());
            };
        }
    }

    public enum Icon {
        SHORTCUT("sc_qeusts:textures/item/quest_book.png"),
        CLOSE, TEAM("sc_qeusts:textures/gui/team.png"), SETTINGS("sc_qeusts:textures/gui/settings.png"), EDITOR("sc_qeusts:textures/gui/editor.png"), CLAIM, CLAIM_ALL("sc_qeusts:textures/gui/claim_all.png"), SAVE("sc_qeusts:textures/gui/save.png"), RELOAD("sc_qeusts:textures/gui/reload.png"), BACK, DELETE, ADD, SEARCH,
        ARROW_LEFT, ARROW_RIGHT, ARROW_UP, ARROW_DOWN, LOCKED, AVAILABLE, COMPLETED, REWARD_READY;

        final Identifier fallback;

        Icon() {
            fallback = null;
        }

        Icon(String fallback) {
            this.fallback = Identifier.parse(fallback);
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        private Identifier texture() {
            if (QuestClient.THEME.preset.get() == Preset.CUSTOM) {
                String custom = QuestClient.THEME.icons.get(this).get().strip();
                if (!custom.isEmpty()) {
                    Identifier id = Identifier.tryParse(custom);
                    if (id != null && size(id).isPresent()) {
                        return id;
                    }
                }
            }
            return fallback;
        }

        public boolean isVisible() {
            return this == SEARCH || texture() != null;
        }

        public void draw(GuiGraphicsExtractor graphics, int x, int y, int edge) {
            draw(graphics, x, y, edge, 0xFFFFFFFF);
        }

        public void draw(GuiGraphicsExtractor graphics, int x, int y, int edge, int tint) {
            Identifier id = texture();
            if (id == null) {
                if (this == SEARCH) {
                    int lens = Math.max(5, edge * 2 / 3);
                    int color = Color.BUTTON_TEXT.value();
                    graphics.outline(x, y, lens, lens, color);
                    for (int i = lens - 1; i < edge; i++) graphics.fill(x + i, y + i, x + i + 1, y + i + 1, color);
                }
                return;
            }
            drawFittedTexture(graphics, id, x, y, edge, tint);
        }
    }

    public static final class Options {
        public final ModConfigSpec.EnumValue<Preset> preset;
        public final Map<Color, ModConfigSpec.ConfigValue<String>> colors = new EnumMap<>(Color.class);
        public final Map<Icon, ModConfigSpec.ConfigValue<String>> icons = new EnumMap<>(Icon.class);

        public Options(ModConfigSpec.Builder builder) {
            builder.push("appearance");
            preset = builder.defineEnum("theme", Preset.GRUVEBOX);
            builder.push("colors");
            for (Color color : Color.values()) {
                colors.put(color, builder.define(color.key(), encode(color.gruvebox),
                        value -> value instanceof String text && HEX.matcher(text).matches()));
            }
            builder.pop().push("icons");
            for (Icon icon : Icon.values()) {
                icons.put(icon, builder.define(icon.key(), "", value -> value instanceof String text && validIcon(text)));
            }
            builder.pop(2);
        }
    }

    public static boolean validIcon(String value) {
        String text = value.strip();
        return text.isEmpty() || text.contains(":") && text.endsWith(".png") && Identifier.tryParse(text) != null;
    }

    public static int decode(String hex) {
        int value = Integer.parseUnsignedInt(hex.substring(1), 16);
        return hex.length() == 7 ? value | 0xff000000 : value;
    }

    public static String encode(int color) {
        return String.format(Locale.ROOT, "#%08X", color);
    }

    public static void clearTextures() {
        textureSizes.clear();
    }

    public static void drawFittedTexture(GuiGraphicsExtractor graphics, Identifier id, int x, int y, int edge) {
        drawFittedTexture(graphics, id, x, y, edge, 0xFFFFFFFF);
    }

    public static void drawFittedTexture(GuiGraphicsExtractor graphics, Identifier id, int x, int y, int edge, int tint) {
        size(id).ifPresent(size -> {
            float scale = (float) edge / Math.max(size.width, size.height);
            int width = Math.max(1, Math.round(size.width * scale));
            int height = Math.max(1, Math.round(size.height * scale));
            graphics.blit(RenderPipelines.GUI_TEXTURED, id, x + (edge - width) / 2, y + (edge - height) / 2,
                    0, 0, width, height, size.width, size.height, size.width, size.height, tint);
        });
    }

    public static boolean drawTexture(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int edge, int tint) {
        var dimensions = size(texture).orElse(null);
        if (dimensions == null) {
            return false;
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0, edge, edge,
                dimensions.width, dimensions.height, dimensions.width, dimensions.height, tint);
        return true;
    }

    private static Optional<TextureSize> size(Identifier texture) {
        return textureSizes.computeIfAbsent(texture, id -> Minecraft.getInstance().getResourceManager().getResource(id)
                .flatMap(resource -> {
                    try (var stream = new DataInputStream(resource.open())) {
                        if (stream.readLong() != 0x89504e470d0a1a0aL || stream.readInt() != 13 || stream.readInt() != 0x49484452) {
                            return Optional.empty();
                        }
                        int width = stream.readInt();
                        int height = stream.readInt();
                        return width > 0 && height > 0 ? Optional.of(new TextureSize(width, height)) : Optional.empty();
                    } catch (IOException exception) {
                        return Optional.empty();
                    }
                }));
    }

    private record TextureSize(int width, int height) {}
}
