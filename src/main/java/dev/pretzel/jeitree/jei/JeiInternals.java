package dev.pretzel.jeitree.jei;

import com.mojang.logging.LogUtils;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.common.deprecated.gui.recipes.layout.RecipeLayoutLegacyAdapter;
import mezz.jei.common.gui.recipes.RecipesGui;
import mezz.jei.common.gui.recipes.layout.IRecipeLayoutInternal;
import mezz.jei.common.gui.recipes.layout.RecipeLayout;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The only class that touches JEI internals (JEI 10.2.1.x). Everything here fails
 * safely: on any error it logs once and returns an empty result.
 *
 * JEI 10's API has no way to (a) list the recipe layouts shown in the recipe
 * screen, or (b) read a recipe's slots with their roles (the legacy adapter merges
 * CATALYST into inputs and RENDER_ONLY into outputs). Both are private fields.
 */
public final class JeiInternals {
    private static final Logger LOG = LogUtils.getLogger();

    private static Field recipeLayoutsField;
    private static Field adapterLayoutField;
    private static boolean layoutsBroken, slotsBroken;

    private JeiInternals() {}

    public static boolean isRecipesGui(Screen screen) {
        try {
            return screen instanceof RecipesGui;
        } catch (LinkageError e) {
            return false;
        }
    }

    /** The recipe layouts on the current page of JEI's recipe screen. */
    @SuppressWarnings("unchecked")
    public static List<RecipeLayout<?>> recipeLayouts(Screen screen) {
        if (layoutsBroken || !isRecipesGui(screen)) return List.of();
        try {
            if (recipeLayoutsField == null) {
                recipeLayoutsField = RecipesGui.class.getDeclaredField("recipeLayouts");
                recipeLayoutsField.setAccessible(true);
            }
            return new ArrayList<>((List<RecipeLayout<?>>) recipeLayoutsField.get(screen));
        } catch (Throwable t) {
            layoutsBroken = true;
            LOG.error("JEI Recipe Tree: can't read JEI's recipe layouts, so recipe screen buttons are off. Is this JEI 10.2.1?", t);
            return List.of();
        }
    }

    /** All slots of a recipe, in JEI's order, or empty if they can't be read. */
    public static <T> Optional<List<IRecipeSlotView>> slots(IRecipeManager recipeManager, IRecipeCategory<T> category, T recipe) {
        if (slotsBroken) return Optional.empty();
        try {
            IRecipeLayoutDrawable drawable = recipeManager.createRecipeLayoutDrawable(category, recipe, null);
            if (!(drawable instanceof RecipeLayoutLegacyAdapter<?> adapter)) return Optional.empty();
            if (adapterLayoutField == null) {
                adapterLayoutField = RecipeLayoutLegacyAdapter.class.getDeclaredField("recipeLayout");
                adapterLayoutField.setAccessible(true);
            }
            IRecipeLayoutInternal<?> layout = (IRecipeLayoutInternal<?>) adapterLayoutField.get(adapter);
            return Optional.of(new ArrayList<>(layout.getRecipeSlots().getSlots()));
        } catch (NoSuchFieldException | IllegalAccessException | LinkageError | ClassCastException e) {
            slotsBroken = true;
            LOG.error("JEI Recipe Tree: can't read recipe slots from JEI internals. Is this JEI 10.2.1?", e);
            return Optional.empty();
        }
    }

    /** Slots of a layout shown in the recipe screen. */
    public static List<IRecipeSlotView> slots(RecipeLayout<?> layout) {
        try {
            return new ArrayList<>(layout.getRecipeSlots().getSlots());
        } catch (Throwable t) {
            return List.of();
        }
    }
}
