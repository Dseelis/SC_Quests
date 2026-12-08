package org.dseelis.sc_qeusts.client.integration;

import com.mojang.logging.LogUtils;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.util.Mth;
import org.slf4j.Logger;

import java.lang.reflect.InvocationTargetException;
import java.util.EnumSet;

public final class QuestViewerOverlay {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final EnumSet<RecipeViewer.Viewer> incompatible = EnumSet.noneOf(RecipeViewer.Viewer.class);

    record Bounds(int x, int y, int width, int height) {
        int right() {
            return x + width;
        }

        int bottom() {
            return y + height;
        }
    }

    public static boolean isRecipeScreen(Screen screen) {
        return screen != null && recipeScreenViewer(screen) != RecipeViewer.Viewer.AUTO;
    }

    private static RecipeViewer.Viewer recipeScreenViewer(Screen screen) {
        String name = screen.getClass().getName();
        if (name.equals("dev.emi.emi.screen.RecipeScreen")) {
            return RecipeViewer.Viewer.EMI;
        }
        if (name.startsWith("mezz.jei.gui.recipes.")) {
            return RecipeViewer.Viewer.JEI;
        }
        if (name.startsWith("me.shedaniel.rei.impl.client.gui.screen.") && name.contains("DisplayViewingScreen")) {
            return RecipeViewer.Viewer.REI;
        }
        return RecipeViewer.Viewer.AUTO;
    }

    static Bounds shortcut(Screen screen, int size) {
        RecipeViewer.Viewer screenViewer = recipeScreenViewer(screen);
        for (var viewer : RecipeViewer.Viewer.values()) {
            if (viewer == RecipeViewer.Viewer.AUTO || !viewer.isLoaded() || incompatible.contains(viewer)
                    || screenViewer != RecipeViewer.Viewer.AUTO && screenViewer != viewer) {
                continue;
            }
            try {
                Bounds search = switch (viewer) {
                    case EMI -> emi();
                    case JEI -> jei();
                    case REI -> rei();
                    case AUTO -> null;
                };
                if (search != null && search.width > 0 && search.height > 0
                        && search.x < screen.width && search.y < screen.height && search.right() > 0 && search.bottom() > 0) {
                    return besideSearch(screen, search, size);
                }
            } catch (InvocationTargetException exception) {
                // The viewer may still be initializing its overlay.
            } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
                incompatible.add(viewer);
                LOGGER.debug("Could not position the quest shortcut in {}", viewer, exception);
            }
        }
        return null;
    }

    private static Bounds besideSearch(Screen screen, Bounds search, int size) {
        int x = search.x;
        int y = search.y - size - 2;
        if (screen instanceof AbstractContainerScreen<?> container
                && search.x - size - 2 >= container.getLeftPos() + container.getImageWidth()) {
            x = search.x - size - 2;
            y = search.y + (search.height - size) / 2;
        } else if (y < 2) {
            y = search.bottom() + 2;
        }
        return new Bounds(Mth.clamp(x, 2, Math.max(2, screen.width - size - 2)),
                Mth.clamp(y, 2, Math.max(2, screen.height - size - 2)), size, size);
    }

    private static Bounds emi() throws ReflectiveOperationException {
        Class<?> manager = Class.forName("dev.emi.emi.screen.EmiScreenManager");
        if ((boolean) manager.getMethod("isDisabled").invoke(null)) {
            return null;
        }
        var search = (AbstractWidget) manager.getField("search").get(null);
        return search == null || !search.visible ? null
                : new Bounds(search.getX(), search.getY(), search.getWidth(), search.getHeight());
    }

    private static Bounds jei() throws ReflectiveOperationException {
        var available = RecipeViewer.jeiRuntime();
        if (available.isEmpty()) {
            return null;
        }
        Class<?> runtime = Class.forName("mezz.jei.api.runtime.IJeiRuntime");
        Object overlay = runtime.getMethod("getIngredientListOverlay").invoke(available.get());
        if (!(boolean) overlay.getClass().getMethod("isListDisplayed").invoke(overlay)) {
            return null;
        }
        try {
            var field = overlay.getClass().getDeclaredField("searchField");
            if (field.trySetAccessible()) {
                Object search = field.get(overlay);
                if (search instanceof AbstractWidget widget) {
                    return new Bounds(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight());
                }
                return rectangle(search.getClass().getMethod("getArea").invoke(search));
            }
        } catch (NoSuchFieldException | NoSuchMethodException ignored) {
            // Use the public overlay bounds when JEI does not expose its search widget.
        }
        return rectangle(overlay.getClass().getMethod("getBounds").invoke(overlay));
    }

    private static Bounds rei() throws ReflectiveOperationException {
        Class<?> runtime = Class.forName("me.shedaniel.rei.api.client.REIRuntime");
        Object rei = runtime.getMethod("getInstance").invoke(null);
        if (rei == null || !(boolean) runtime.getMethod("isOverlayVisible").invoke(rei)) {
            return null;
        }
        Object search = runtime.getMethod("getSearchTextField").invoke(rei);
        return search == null ? null : rectangle(search.getClass().getMethod("getBounds").invoke(search));
    }

    private static Bounds rectangle(Object value) throws ReflectiveOperationException {
        if (value instanceof ScreenRectangle rectangle) {
            return new Bounds(rectangle.left(), rectangle.top(), rectangle.width(), rectangle.height());
        }
        return value == null ? null : new Bounds(coordinate(value, "X"), coordinate(value, "Y"),
                coordinate(value, "Width"), coordinate(value, "Height"));
    }

    private static int coordinate(Object value, String property) throws ReflectiveOperationException {
        try {
            return ((Number) value.getClass().getMethod("get" + property).invoke(value)).intValue();
        } catch (NoSuchMethodException ignored) {
            var name = Character.toLowerCase(property.charAt(0)) + property.substring(1);
            try {
                return ((Number) value.getClass().getMethod(name).invoke(value)).intValue();
            } catch (NoSuchMethodException missingAccessor) {
                return ((Number) value.getClass().getField(name).get(value)).intValue();
            }
        }
    }
}
