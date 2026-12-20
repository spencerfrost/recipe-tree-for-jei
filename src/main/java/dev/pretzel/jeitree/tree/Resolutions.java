package dev.pretzel.jeitree.tree;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Default recipes, chosen by the user and kept across trees and restarts.
 * Port of EMI's BoM.addedRecipes. Defaults apply to single-stack ingredients only,
 * like EMI: a tag needs a pick first.
 */
public final class Resolutions {
    private final Map<String, TreeRecipe> byStack = new LinkedHashMap<>();

    public TreeRecipe get(Ingredient ingredient) {
        if (!ingredient.isSingle()) return null;
        return byStack.get(ingredient.first().uid());
    }

    public boolean isDefault(TreeRecipe recipe) {
        for (TreeRecipe r : byStack.values()) if (r.key().equals(recipe.key())) return true;
        return false;
    }

    /** Makes the recipe the default for every stack it outputs. */
    public void add(TreeRecipe recipe) {
        for (Ingredient out : recipe.outputs()) {
            for (Stack s : out.stacks()) byStack.put(s.uid(), recipe);
        }
    }

    public void remove(TreeRecipe recipe) {
        byStack.values().removeIf(r -> r.key().equals(recipe.key()));
    }

    public void toggle(TreeRecipe recipe) {
        if (isDefault(recipe)) remove(recipe); else add(recipe);
    }

    public void clear() { byStack.clear(); }

    public List<String> keys() {
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        for (TreeRecipe r : byStack.values()) keys.add(r.key());
        return new ArrayList<>(keys);
    }

    /** Loads saved keys. Returns how many could not be found. */
    public int load(List<String> keys, Function<String, TreeRecipe> resolver) {
        byStack.clear();
        int missing = 0;
        for (String key : keys) {
            TreeRecipe r = resolver.apply(key);
            if (r == null) missing++; else add(r);
        }
        return missing;
    }
}
