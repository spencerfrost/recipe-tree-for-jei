package dev.pretzel.jeitree.gui;

import dev.pretzel.jeitree.TreeManager;
import dev.pretzel.jeitree.jei.JeiRecipe;
import dev.pretzel.jeitree.tree.Ingredient;
import dev.pretzel.jeitree.tree.PickRecipe;
import dev.pretzel.jeitree.tree.Stack;
import dev.pretzel.jeitree.tree.TreeCost;
import dev.pretzel.jeitree.tree.TreeRecipe;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shift+click: choose a recipe without opening JEI, based on the inventory. Port of
 * EMI's BoMScreen.getAutoResolutions and EmiUtil.getRecipeResolution.
 *
 * <ul>
 *   <li>A tag: the first stack in the inventory, else one already in the total cost, else the first.</li>
 *   <li>A stack: a recipe whose inputs are all in the inventory, else any recipe. Among those, the
 *   default recipe if one of them is, else JEI's first.</li>
 * </ul>
 */
final class AutoResolve {
    private AutoResolve() {}

    /** The recipe to use for the ingredient, or null if nothing makes it. */
    static TreeRecipe pick(Ingredient ingredient, Map<String, Long> inventory, TreeCost cost) {
        if (!ingredient.isSingle()) {
            for (Stack s : ingredient.stacks()) {
                if (inventory.getOrDefault(s.uid(), 0L) > 0) return new PickRecipe(ingredient, s);
            }
            if (cost != null) {
                for (Stack s : ingredient.stacks()) {
                    if (cost.costOf(s.uid()) > 0) return new PickRecipe(ingredient, s);
                }
            }
            return new PickRecipe(ingredient, ingredient.first());
        }
        List<JeiRecipe<?>> recipes = TreeManager.index().producing(ingredient.first());
        recipes.removeIf(r -> !r.usable());
        TreeRecipe craftable = preferred(recipes.stream().filter(r -> canCraft(r, inventory)).toList());
        return craftable != null ? craftable : preferred(recipes);
    }

    private static TreeRecipe preferred(List<JeiRecipe<?>> recipes) {
        if (recipes.isEmpty()) return null;
        for (JeiRecipe<?> r : recipes) if (TreeManager.defaults().isDefault(r)) return r;
        return recipes.get(0);
    }

    /** Every input of one craft is in the inventory (catalysts are not checked, as in EMI). */
    static boolean canCraft(TreeRecipe recipe, Map<String, Long> inventory) {
        Map<String, Long> used = new HashMap<>();
        outer:
        for (Ingredient in : recipe.inputs()) {
            for (Stack s : in.stacks()) {
                long free = inventory.getOrDefault(s.uid(), 0L) - used.getOrDefault(s.uid(), 0L);
                if (free >= in.amount()) {
                    used.merge(s.uid(), in.amount(), Long::sum);
                    continue outer;
                }
            }
            return false;
        }
        return true;
    }
}
