package org.dseelis.sc_qeusts.client.integration;

import org.dseelis.sc_qeusts.client.QuestClient;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class RecipeViewer {
    private static final Logger LOGGER = LogUtils.getLogger();

    public enum Result { OPENED, MISSING, UNAVAILABLE, NO_RECIPE }

    public enum Viewer {
        AUTO(""), EMI("emi"), JEI("jei"), REI("roughlyenoughitems");

        private final String mod;

        Viewer(String mod) {
            this.mod = mod;
        }

        boolean isLoaded() {
            return this != AUTO && FabricLoader.getInstance().isModLoaded(mod);
        }
    }

    static List<Viewer> choices() {
        List<Viewer> choices = new ArrayList<>();
        choices.add(Viewer.AUTO);
        for (Viewer viewer : Viewer.values()) {
            if (viewer.isLoaded()) {
                choices.add(viewer);
            }
        }
        return choices;
    }

    public static Result show(ItemStack stack, Screen journal) {
        List<Viewer> choices = choices();
        if (choices.size() == 1) {
            return Result.MISSING;
        }
        Viewer setting = QuestClient.VIEWER.get();
        Viewer viewer = choices.contains(setting) && setting != Viewer.AUTO ? setting : choices.get(1);
        try {
            return switch (viewer) {
                case EMI -> emi(stack, journal);
                case JEI -> jei(stack, journal);
                case REI -> rei(stack);
                default -> throw new IllegalStateException("No recipe viewer selected");
            };
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            LOGGER.warn("Could not open {} recipes from SC Quests", viewer, exception);
            return Result.UNAVAILABLE;
        }
    }

    // Resolve optional viewer classes when used, so the mod can load without them.
    private static Result emi(ItemStack item, Screen journal) throws ReflectiveOperationException {
        Class<?> api = Class.forName("dev.emi.emi.api.EmiApi");
        Class<?> stack = Class.forName("dev.emi.emi.api.stack.EmiStack");
        Class<?> ingredient = Class.forName("dev.emi.emi.api.stack.EmiIngredient");
        Object entry = stack.getMethod("of", ItemStack.class).invoke(null, item);
        Minecraft minecraft = Minecraft.getInstance();
        var display = api.getMethod("displayRecipes", ingredient);
        try {
            display.invoke(null, entry);
            if (minecraft.screen == journal) {
                return Result.NO_RECIPE;
            }

            // EMI creates an inventory as its parent when opened from a non-container screen.
            Screen parent = (Screen) api.getMethod("getHandledScreen").invoke(null);
            if (parent instanceof InventoryScreen) {
                QuestClient.returnFromEmi(parent);
            }
            return Result.OPENED;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            if (minecraft.screen != journal) {
                minecraft.setScreen(journal);
            }
            throw exception;
        }
    }

    static Optional<?> jeiRuntime() throws ReflectiveOperationException {
        Class<?> internal = Class.forName("mezz.jei.common.Internal");
        try {
            return (Optional<?>) internal.getMethod("getOptionalJeiRuntime").invoke(null);
        } catch (NoSuchMethodException ignored) {
            return Optional.ofNullable(internal.getMethod("getJeiRuntime").invoke(null));
        }
    }

    private static Result jei(ItemStack stack, Screen journal) throws ReflectiveOperationException {
        Class<?> runtimeType = Class.forName("mezz.jei.api.runtime.IJeiRuntime");
        Class<?> helpersType = Class.forName("mezz.jei.api.helpers.IJeiHelpers");
        Class<?> factoryType = Class.forName("mezz.jei.api.recipe.IFocusFactory");
        Class<?> roleType = Class.forName("mezz.jei.api.recipe.RecipeIngredientRole");
        Class<?> ingredientType = Class.forName("mezz.jei.api.ingredients.IIngredientType");
        Class<?> guiType = Class.forName("mezz.jei.api.runtime.IRecipesGui");
        Optional<?> available = jeiRuntime();
        if (available.isEmpty()) {
            return Result.UNAVAILABLE;
        }
        Object runtime = available.get();
        Object helpers = runtimeType.getMethod("getJeiHelpers").invoke(runtime);
        Object factory = helpersType.getMethod("getFocusFactory").invoke(helpers);
        Object role = roleType.getField("OUTPUT").get(null);
        Object itemType = Class.forName("mezz.jei.api.constants.VanillaTypes").getField("ITEM_STACK").get(null);
        Object focus = factoryType.getMethod("createFocus", roleType, ingredientType, Object.class)
                .invoke(factory, role, itemType, stack);
        Object gui = runtimeType.getMethod("getRecipesGui").invoke(runtime);
        guiType.getMethod("show", List.class).invoke(gui, List.of(focus));
        return Minecraft.getInstance().screen == journal ? Result.NO_RECIPE : Result.OPENED;
    }

    private static Result rei(ItemStack stack) throws ReflectiveOperationException {
        Class<?> entries = Class.forName("me.shedaniel.rei.api.common.util.EntryStacks");
        Class<?> entryStack = Class.forName("me.shedaniel.rei.api.common.entry.EntryStack");
        Class<?> search = Class.forName("me.shedaniel.rei.api.client.view.ViewSearchBuilder");
        Object entry = entries.getMethod("of", ItemStack.class).invoke(null, stack);
        Object builder = search.getMethod("builder").invoke(null);
        search.getMethod("addRecipesFor", entryStack).invoke(builder, entry);
        return (boolean) search.getMethod("open").invoke(builder) ? Result.OPENED : Result.NO_RECIPE;
    }
}
