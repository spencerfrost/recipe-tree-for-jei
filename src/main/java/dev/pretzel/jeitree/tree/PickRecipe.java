package dev.pretzel.jeitree.tree;

import java.util.List;

/**
 * Not a real recipe: it resolves a multi-stack ingredient (a tag such as any planks)
 * to one concrete stack. Port of EMI's EmiResolutionRecipe.
 */
public final class PickRecipe implements TreeRecipe {
    public static final String KEY_PREFIX = "pick|";

    private final Ingredient ingredient;
    private final Stack pick;

    public PickRecipe(Ingredient ingredient, Stack pick) {
        this.ingredient = ingredient.withAmount(1);
        this.pick = pick;
    }

    public Stack pick() { return pick; }
    public Ingredient ingredient() { return ingredient; }

    @Override public String key() { return KEY_PREFIX + pick.uid(); }
    @Override public List<Ingredient> inputs() { return List.of(Ingredient.of(pick, 1)); }
    @Override public List<Ingredient> catalysts() { return List.of(); }
    @Override public List<Ingredient> outputs() { return List.of(ingredient); }

    @Override public boolean equals(Object o) {
        return o instanceof PickRecipe p && p.pick.equals(pick) && p.ingredient.equals(ingredient);
    }
    @Override public int hashCode() { return 31 * ingredient.hashCode() + pick.hashCode(); }
}
