package dev.pretzel.jeitree.jei;

import com.mojang.logging.LogUtils;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Works out what the running JEI can do, once, and picks a code path.
 *
 * <ul>
 *   <li><b>JEI 10.61+</b> (2026 backports): recipe slots through the public
 *   {@code IRecipeLayoutDrawable.getRecipeSlotsView()} and recipe screen buttons
 *   through {@code IAdvancedRegistration.addRecipeButtonFactory}. No internals.</li>
 *   <li><b>JEI 10.2.x</b> (what Vault Hunters / Wold's Vaults ship): neither exists,
 *   so {@link LegacyJei} reads two private fields and the buttons are drawn
 *   through Forge screen events ({@code RecipesGuiButtons}).</li>
 * </ul>
 *
 * The mod compiles against the 10.81 API. Methods that are newer than 10.2 are only
 * called after the matching flag here says they exist.
 */
public final class JeiCompat {
    private static final Logger LOG = LogUtils.getLogger();

    /** {@code IRecipeLayoutDrawable.getRecipeSlotsView()} exists. */
    public static final boolean SLOTS_VIEW = hasMethod(IRecipeLayoutDrawable.class, "getRecipeSlotsView");
    /** Recipe button factories exist (JEI 10.61+). */
    public static final boolean BUTTON_API = classExists("mezz.jei.api.recipe.advanced.IRecipeButtonControllerFactory")
        && hasMethod(IAdvancedRegistration.class, "addRecipeButtonFactory");

    /** {@code IJeiRuntime.getBookmarkManager()} exists (JEI 10.7x+); else {@link Bookmarks} uses 10.2 internals. */
    public static final boolean BOOKMARK_API = classExists("mezz.jei.api.runtime.IBookmarkManager")
        && hasMethod(IJeiRuntime.class, "getBookmarkManager");

    private JeiCompat() {}

    public static void logOnce() {
        String version = ModList.get().getModContainerById("jei")
            .map(c -> c.getModInfo().getVersion().toString()).orElse("?");
        LOG.info("Recipe Tree for JEI: JEI {}: recipe slots via {}, recipe buttons via {}, bookmarks via {}", version,
            SLOTS_VIEW ? "API" : "internals", BUTTON_API ? "API" : "screen events", BOOKMARK_API ? "API" : "internals");
    }

    public static boolean isRecipesGui(Screen screen) {
        return screen instanceof IRecipesGui;
    }

    /** All slots of a recipe (with roles), or empty if they can't be read. Throws if JEI fails to lay it out. */
    public static <T> Optional<List<IRecipeSlotView>> slots(IRecipeManager recipeManager, IRecipeCategory<T> category, T recipe) {
        IRecipeLayoutDrawable drawable = recipeManager.createRecipeLayoutDrawable(category, recipe, (IFocus<?>) null); // the 10.2-compatible overload
        if (drawable == null) return Optional.empty();
        if (SLOTS_VIEW) return Optional.of(new ArrayList<>(drawable.getRecipeSlotsView().getSlotViews()));
        return LegacyJei.slots(drawable);
    }

    private static boolean hasMethod(Class<?> type, String name) {
        try {
            for (var m : type.getMethods()) if (m.getName().equals(name)) return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean classExists(String name) {
        try {
            Class.forName(name, false, JeiCompat.class.getClassLoader());
            return true;
        } catch (Throwable e) {
            return false;
        }
    }
}
