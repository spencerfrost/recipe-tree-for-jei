package dev.pretzel.jeitree.tree;

import java.util.ArrayList;
import java.util.List;

/** One ingredient in the tree. Port of EMI's MaterialNode, without chances. */
public final class TreeNode {
    /** The ingredient, amount normalised to 1. */
    public final Ingredient ingredient;
    /** How many the parent needs per craft (or the goal amount for the root). */
    public long amount;
    /** Needed but not used up: counted once, never multiplied by crafts. */
    public boolean catalyst;

    public TreeRecipe recipe;
    /** How many one craft of {@link #recipe} makes of this ingredient. */
    public long divisor = 1;
    /** The output of {@link #recipe} that matches this ingredient. */
    public Stack produced;
    public List<TreeNode> children = List.of();
    /** True when a recipe was dropped here to stop a loop or the depth cap. */
    public boolean cycle;

    /** Filled in by {@link TreeCost}: amount asked of this node, how much of it came from leftovers, and crafts run. */
    public long needed, fromLeftovers, crafts;

    /**
     * Filled in by {@link TreeCost#calculateProgress}: what the inventory already covers.
     * {@link #have} is how much of this node came from the inventory, {@link #missing} how
     * much still has to be made or gathered after that.
     */
    public Progress progress = Progress.NONE;
    public long have, missing;

    public TreeNode(Ingredient ingredient, long amount, boolean catalyst) {
        this.ingredient = ingredient.withAmount(1);
        this.amount = Math.max(1, amount);
        this.catalyst = catalyst;
    }

    void clearRecipe(boolean cycle) {
        this.recipe = null;
        this.children = List.of();
        this.divisor = 1;
        this.produced = null;
        this.cycle = cycle;
    }

    /** Sets the recipe and rebuilds the children from its inputs, merging equal ones. */
    void define(TreeRecipe recipe) {
        this.recipe = recipe;
        this.cycle = false;
        this.divisor = 1;
        this.produced = ingredient.first();
        outer:
        for (Ingredient out : recipe.outputs()) {
            for (Stack s : out.stacks()) {
                if (ingredient.accepts(s)) {
                    divisor = out.amount();
                    produced = s;
                    break outer;
                }
            }
        }
        List<TreeNode> list = new ArrayList<>();
        if (recipe instanceof PickRecipe pick) {
            TreeNode child = new TreeNode(Ingredient.of(pick.pick(), 1), catalyst ? amount : 1, catalyst);
            list.add(child);
        } else {
            addChildren(list, recipe.inputs(), false);
            addChildren(list, recipe.catalysts(), true);
        }
        this.children = list;
    }

    private static void addChildren(List<TreeNode> list, List<Ingredient> ingredients, boolean catalyst) {
        outer:
        for (Ingredient in : ingredients) {
            for (TreeNode n : list) {
                if (n.catalyst == catalyst && n.ingredient.equals(in)) {
                    n.amount += in.amount();
                    continue outer;
                }
            }
            list.add(new TreeNode(in, in.amount(), catalyst));
        }
    }

    public boolean hasRecipe() { return recipe != null; }
}
