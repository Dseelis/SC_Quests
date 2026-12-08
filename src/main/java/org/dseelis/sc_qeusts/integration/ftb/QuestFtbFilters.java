package org.dseelis.sc_qeusts.integration.ftb;

import org.dseelis.sc_qeusts.quest.QuestDataException;
import org.dseelis.sc_qeusts.quest.QuestBook;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.InvocationTargetException;
import java.util.function.Predicate;

public final class QuestFtbFilters {
    public static final String PREFIX = "ftb:";

    private QuestFtbFilters() {}

    static String itemTag(String filter) {
        var match = java.util.regex.Pattern.compile("(?:ftbfiltersystem:)?item_tag\\(\\s*#?([a-z0-9_.-]+:[a-z0-9_./-]+)\\s*\\)").matcher(filter.strip());
        return match.matches() && QuestBook.validId(match.group(1)) ? "#" + match.group(1) : "";
    }

    @SuppressWarnings("unchecked")
    public static Predicate<ItemStack> parse(String expression, HolderLookup.Provider registries) {
        if (!FabricLoader.getInstance().isModLoaded("ftbfiltersystem")) {
            return stack -> false;
        }
        try {
            String className = "dev.ftb.mods.ftbfiltersystem.api.FTBFilterSystemAPI";
            var entry = Class.forName(className);
            Object api = entry.getMethod("api").invoke(null);
            var parse = Class.forName(className + "$API").getMethod("parseFilter", String.class, HolderLookup.Provider.class);
            return (Predicate<ItemStack>) parse.invoke(api, expression, registries);
        } catch (InvocationTargetException exception) {
            throw new IllegalArgumentException(exception.getCause().getMessage(), exception.getCause());
        } catch (ReflectiveOperationException | LinkageError exception) {
            var error = new QuestDataException("ftb_filter_api");
            error.initCause(exception);
            throw error;
        }
    }
}
