package dev.pretzel.jeitree.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.pretzel.jeitree.TreeManager;
import dev.pretzel.jeitree.jei.JeiRecipe;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.buttons.IButtonState;
import mezz.jei.api.gui.buttons.IIconButtonController;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.api.recipe.advanced.IRecipeButtonControllerFactory;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IAdvancedRegistration;
import net.minecraft.client.Minecraft;

/**
 * JEI 10.61+: the recipe screen buttons through JEI's own recipe button API. JEI
 * places them in the side slots above "+" and the bookmark button, draws them and
 * routes clicks. Only loaded when {@code JeiCompat.BUTTON_API} is true.
 */
public final class ModernButtons {
    private ModernButtons() {}

    public static void register(IAdvancedRegistration registration) {
        registration.addRecipeButtonFactory(layout -> controller(layout, false));
        registration.addRecipeButtonFactory(layout -> controller(layout, true));
    }

    private static IIconButtonController controller(IRecipeLayoutDrawable layout, boolean star) {
        if (!TreeManager.ready()) return null;
        JeiRecipe<?> recipe;
        try {
            recipe = wrap(layout.getRecipeCategory(), layout.getRecipe());
            if (!recipe.usable()) return null;
        } catch (Throwable t) {
            return null;
        }
        return star ? new StarButton(recipe) : new TreeButton(recipe);
    }

    @SuppressWarnings("unchecked")
    private static <T> JeiRecipe<T> wrap(IRecipeCategory<?> category, Object recipe) {
        return TreeManager.index().wrap((IRecipeCategory<T>) category, (T) recipe);
    }

    private record TreeButton(JeiRecipe<?> recipe) implements IIconButtonController {
        @Override
        public boolean onPress(IJeiUserInput input) {
            if (!input.isSimulate()) {
                RecipeActions.treeButton(recipe, Minecraft.getInstance().screen);
            }
            return true;
        }

        @Override
        public void updateState(IButtonState state) {
            state.setIcon(RecipeActions.firstKindIsUse(recipe) ? Icons.USE : Icons.TREE);
        }

        @Override
        public void getTooltips(ITooltipBuilder tooltip) {
            tooltip.addAll(RecipeActions.treeTooltip(recipe));
        }
    }

    private record StarButton(JeiRecipe<?> recipe) implements IIconButtonController {
        @Override
        public boolean onPress(IJeiUserInput input) {
            if (!input.isSimulate()) TreeManager.toggleDefault(recipe);
            return true;
        }

        @Override
        public void updateState(IButtonState state) {
            boolean on = TreeManager.defaults().isDefault(recipe);
            state.setIcon(on ? Icons.STAR_ON : Icons.STAR_OFF);
        }

        @Override
        public void getTooltips(ITooltipBuilder tooltip) {
            tooltip.addAll(RecipeActions.defaultTooltip(recipe));
        }
    }

    /** Our 9x9 pixel icons as JEI drawables. */
    private static final class Icons {
        static final IDrawable TREE = of(GuiDraw.Icon.TREE, 0xFF2B2B2B);
        static final IDrawable USE = of(GuiDraw.Icon.CHECK, 0xFF1E7A1E);
        static final IDrawable STAR_ON = of(GuiDraw.Icon.STAR, 0xFFFFC21A);
        static final IDrawable STAR_OFF = of(GuiDraw.Icon.STAR, 0xFF555555);

        static IDrawable of(GuiDraw.Icon icon, int color) {
            return new IDrawable() {
                @Override public int getWidth() { return 9; }
                @Override public int getHeight() { return 9; }
                @Override public void draw(PoseStack poseStack, int x, int y) { icon.draw(poseStack, x, y, color); }
            };
        }
    }
}
