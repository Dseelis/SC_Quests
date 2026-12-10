package org.dseelis.sc_qeusts.client.config;

import org.dseelis.sc_qeusts.client.QuestClient;
import org.dseelis.sc_qeusts.client.integration.RecipeViewer;
import org.dseelis.sc_qeusts.client.ui.QuestTheme;
import org.dseelis.sc_qeusts.client.ui.QuestLinkStyle;
import org.dseelis.sc_qeusts.config.QuestSettings;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.dseelis.sc_qeusts.config.QuestConfig;

import java.util.Locale;
import java.util.Optional;

public final class QuestConfigScreen {
    public static Screen create(Screen parent) {
        var builder = ConfigBuilder.create().setParentScreen(parent)
                .setTitle(Component.translatable("config.sc_qeusts.title"));
        var book = builder.getOrCreateCategory(Component.translatable("config.sc_qeusts.book"));
        var client = builder.getOrCreateCategory(Component.translatable("config.sc_qeusts.client"));
        var entries = builder.entryBuilder();
        toggle(book, entries, "first_join", QuestSettings.GIVE_ON_FIRST_JOIN);
        toggle(book, entries, "after_death", QuestSettings.GIVE_AFTER_DEATH);
        toggle(client, entries, "inventory_button", QuestClient.SHOW_INVENTORY);
        toggle(client, entries, "quest_labels", QuestClient.SHOW_QUEST_LABELS);
        toggle(client, entries, "quest_hover_title", QuestClient.SHOW_QUEST_HOVER_TITLE);
        toggle(client, entries, "journeymap_territory", QuestClient.JOURNEYMAP_TERRITORY);
        territory(builder, entries);
        client.addEntry(entries.startEnumSelector(Component.translatable("config.sc_qeusts.recipe_viewer"),
                        RecipeViewer.Viewer.class, QuestClient.VIEWER.get())
                .setEnumNameProvider(viewer -> Component.translatable("config.sc_qeusts.viewer_" + viewer.name().toLowerCase(Locale.ROOT)))
                .setDefaultValue(QuestClient.VIEWER.getDefault())
                .setSaveConsumer(QuestClient.VIEWER::set)
                .build());
        client.addEntry(entries.startEnumSelector(Component.translatable("config.sc_qeusts.link_style"),
                        QuestLinkStyle.Style.class, QuestClient.LINK_STYLE.get())
                .setEnumNameProvider(style -> ((QuestLinkStyle.Style) style).label())
                .setDefaultValue(QuestClient.LINK_STYLE.getDefault())
                .setSaveConsumer(QuestClient.LINK_STYLE::set)
                .build());
        appearance(builder, entries);
        builder.setSavingRunnable(() -> {
            QuestSettings.SPEC.save();
            QuestClient.VIEWER.save();
        });
        return builder.build();
    }

    private static void territory(ConfigBuilder builder, ConfigEntryBuilder entries) {
        var category = builder.getOrCreateCategory(territoryText("category"));
        category.addEntry(entries.startTextDescription(territoryText("server_hint")).build());
        toggle(category, entries, "territory.enabled", QuestSettings.TERRITORY_ENABLED);
        limit(category, entries, "claim_limit", QuestSettings.CLAIM_LIMIT);
        toggle(category, entries, "territory.force_enabled", QuestSettings.FORCE_LOAD_ENABLED);
        toggle(category, entries, "territory.force_online_only", QuestSettings.FORCE_ONLINE_ONLY);
        limit(category, entries, "force_limit", QuestSettings.FORCE_LOAD_LIMIT);
        limit(category, entries, "server_force_limit", QuestSettings.SERVER_FORCE_LOAD_LIMIT);
        for (var permission : org.dseelis.sc_qeusts.network.TerritoryNetwork.Permission.values()) {
            var value = QuestSettings.TERRITORY_ACCESS.get(permission);
            category.addEntry(entries.startEnumSelector(territoryText("policy_" + permission.key()),
                            QuestSettings.AccessPolicy.class, value.get())
                    .setEnumNameProvider(policy -> territoryText("policy_" + policy.name().toLowerCase(Locale.ROOT)))
                    .setDefaultValue(value.getDefault()).setSaveConsumer(value::set).build());
        }
    }

    private static void limit(ConfigCategory category, ConfigEntryBuilder entries, String key, QuestConfig.Value<Integer> setting) {
        category.addEntry(entries.startIntField(territoryText(key), setting.get()).setMin(0)
                .setDefaultValue(setting.getDefault()).setSaveConsumer(setting::set).build());
    }

    private static Component territoryText(String key) {
        return Component.translatable("config.sc_qeusts.territory." + key);
    }

    private static void appearance(ConfigBuilder builder, ConfigEntryBuilder entries) {
        var options = QuestClient.THEME;
        var appearance = builder.getOrCreateCategory(theme("category"));
        appearance.addEntry(entries.startSelector(theme("preset"), QuestTheme.Preset.choices(), options.preset.get().canonical())
                .setNameProvider(value -> theme(value.key()))
                .setDefaultValue(options.preset.getDefault())
                .setSaveConsumer(options.preset::set)
                .build());

        var custom = builder.getOrCreateCategory(theme("custom"));
        custom.addEntry(entries.startTextDescription(theme("custom_hint")).build());
        var colors = entries.startSubCategory(theme("colors"));
        for (QuestTheme.Color color : QuestTheme.Color.values()) {
            var value = options.colors.get(color);
            colors.add(entries.startAlphaColorField(theme("color." + color.key()), QuestTheme.decode(value.get()))
                    .setDefaultValue(color.gruvebox)
                    .setSaveConsumer(argb -> value.set(QuestTheme.encode(argb)))
                    .build());
        }
        custom.addEntry(colors.build());

        var icons = entries.startSubCategory(theme("icons"));
        for (QuestTheme.Icon icon : QuestTheme.Icon.values()) {
            var value = options.icons.get(icon);
            icons.add(entries.startStrField(theme("icon." + icon.key()), value.get())
                    .setDefaultValue(value.getDefault())
                    .setTooltip(theme("icon_path"))
                    .setErrorSupplier(text -> QuestTheme.validIcon(text) ? Optional.empty() : Optional.of(theme("invalid_icon")))
                    .setSaveConsumer(text -> value.set(text.strip()))
                    .build());
        }
        custom.addEntry(icons.build());
    }

    private static Component theme(String key) {
        return Component.translatable("config.sc_qeusts.theme." + key);
    }

    private static void toggle(ConfigCategory category, ConfigEntryBuilder entries,
                               String key, QuestConfig.Value<Boolean> value) {
        category.addEntry(entries.startBooleanToggle(Component.translatable("config.sc_qeusts." + key), value.get())
                .setDefaultValue(value.getDefault()).setSaveConsumer(value::set).build());
    }
}
