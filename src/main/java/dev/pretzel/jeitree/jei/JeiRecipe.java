package dev.pretzel.jeitree.jei;

import dev.pretzel.jeitree.tree.Ingredient;
import dev.pretzel.jeitree.tree.TreeRecipe;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** A JEI recipe seen as a {@link TreeRecipe}. Slots are read lazily and cached. */
public final class JeiRecipe<T> implements TreeRecipe {
    private final RecipeIndex index;
    private final IRecipeCategory<T> category;
    private final T recipe;
    private final ResourceLocation id;
    private List<Ingredient> inputs, catalysts, outputs;
    private String key;

    JeiRecipe(RecipeIndex index, IRecipeCategory<T> category, T recipe) {
        this.index = index;
        this.category = category;
        this.recipe = recipe;
        ResourceLocation rl = null;
        try {
            rl = category.getRegistryName(recipe);
        } catch (Throwable ignored) {
        }
        this.id = rl;
    }

    public IRecipeCategory<T> category() { return category; }
    public T recipe() { return recipe; }
    public RecipeType<T> type() { return category.getRecipeType(); }
    public ResourceLocation id() { return id; }
    @Override public Object handle() { return recipe; }

    static String idKey(RecipeType<?> type, ResourceLocation id) {
        return type.getUid() + "|" + id;
    }

    @Override
    public String key() {
        if (key == null) {
            if (id != null) {
                key = idKey(type(), id);
            } else {
                // No recipe id: hash what goes in and out. Stable while the recipe doesn't change.
                TreeSet<String> parts = new TreeSet<>();
                for (Ingredient i : outputs()) parts.add("o" + i.amount() + i.key());
                for (Ingredient i : inputs()) parts.add("i" + i.amount() + i.key());
                for (Ingredient i : catalysts()) parts.add("c" + i.amount() + i.key());
                key = type().getUid() + "|#" + Integer.toHexString(String.join(";", parts).hashCode());
            }
        }
        return key;
    }

    private void read() {
        if (outputs != null) return;
        List<Ingredient> in = new ArrayList<>(), cat = new ArrayList<>(), out = new ArrayList<>();
        for (IRecipeSlotView slot : index.slots(category, recipe)) {
            List<Ingredient> target = switch (slot.getRole()) {
                case INPUT -> in;
                case CATALYST -> cat;
                case OUTPUT -> out;
                default -> null; // RENDER_ONLY
            };
            if (target == null) continue;
            index.stacks().ingredient(slot.getAllIngredients().toList()).ifPresent(target::add);
        }
        inputs = List.copyOf(in);
        catalysts = List.copyOf(cat);
        outputs = List.copyOf(out);
    }

    @Override public List<Ingredient> inputs() { read(); return inputs; }
    @Override public List<Ingredient> catalysts() { read(); return catalysts; }
    @Override public List<Ingredient> outputs() { read(); return outputs; }

    /** Has at least one output slot (so it can be put in a tree). */
    public boolean usable() { return !outputs().isEmpty(); }

    @Override public boolean equals(Object o) {
        return o instanceof JeiRecipe<?> r && r.recipe == recipe && r.type().getUid().equals(type().getUid());
    }
    @Override public int hashCode() { return System.identityHashCode(recipe); }
    @Override public String toString() { return key(); }

}
