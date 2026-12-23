package dev.pretzel.jeitree.tree;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** A recipe tree for one goal. Port of EMI's MaterialTree. */
public final class RecipeTree {
    public static final int MAX_DEPTH = 32;

    public final TreeNode goal;
    private TreeRecipe goalRecipe;
    private final Resolutions defaults;
    /** Choices made in this tree, by ingredient key. A null value means "leave unresolved". */
    private final Map<String, TreeRecipe> resolutions = new LinkedHashMap<>();
    /** Saved tag picks (ingredient key to stack uid) waiting for their ingredient to show up. */
    private final Map<String, String> pendingPicks = new LinkedHashMap<>();
    /** Ingredient keys folded in the view. */
    public final Set<String> collapsed = new HashSet<>();
    private long batches = 1;

    public RecipeTree(TreeRecipe recipe, Ingredient goalOutput, Resolutions defaults) {
        this.goal = new TreeNode(goalOutput, goalOutput.amount(), false);
        this.goalRecipe = recipe;
        this.defaults = defaults;
        recalculate();
    }

    /** The goal is the recipe's first output. */
    public RecipeTree(TreeRecipe recipe, Resolutions defaults) {
        this(recipe, recipe.outputs().get(0), defaults);
    }

    public TreeRecipe goalRecipe() { return goalRecipe; }
    public long batches() { return batches; }
    public void setBatches(long batches) { this.batches = Math.max(1, Math.min(batches, 1_000_000)); }
    public Map<String, TreeRecipe> resolutions() { return resolutions; }
    public Resolutions defaults() { return defaults; }

    /** The recipe used for an ingredient: this tree's choice first, then the defaults. */
    public TreeRecipe recipeFor(Ingredient ingredient) {
        String key = ingredient.key();
        String pick = pendingPicks.remove(key);
        if (pick != null) {
            for (Stack s : ingredient.stacks()) {
                if (s.uid().equals(pick)) {
                    resolutions.put(key, new PickRecipe(ingredient, s));
                    break;
                }
            }
        }
        if (resolutions.containsKey(key)) return resolutions.get(key);
        return defaults.get(ingredient);
    }

    /** Restores a saved pick; applied when the ingredient appears. Call {@link #recalculate()} after. */
    public void addPendingPick(String ingredientKey, String stackUid) {
        pendingPicks.put(ingredientKey, stackUid);
    }

    public Map<String, String> pendingPicks() { return pendingPicks; }

    public boolean hasOwnResolution(Ingredient ingredient) {
        return resolutions.containsKey(ingredient.key());
    }

    public void resolve(Ingredient ingredient, TreeRecipe recipe) {
        if (ingredient.equals(goal.ingredient)) {
            if (recipe != null) goalRecipe = recipe;
        } else {
            resolutions.put(ingredient.key(), recipe);
        }
        recalculate();
    }

    /** Makes the ingredient a raw material in this tree, even if it has a default. */
    public void unresolve(Ingredient ingredient) {
        if (ingredient.equals(goal.ingredient)) return;
        resolutions.put(ingredient.key(), null);
        recalculate();
    }

    /** Forgets this tree's choice, so the default (if any) applies again. */
    public void reset(Ingredient ingredient) {
        resolutions.remove(ingredient.key());
        recalculate();
    }

    public void toggleCollapsed(Ingredient ingredient) {
        if (!collapsed.remove(ingredient.key())) collapsed.add(ingredient.key());
    }

    public boolean isCollapsed(TreeNode node) {
        return collapsed.contains(node.ingredient.key());
    }

    public void recalculate() {
        build(goal, goalRecipe, new ArrayDeque<>(), 0);
    }

    private void build(TreeNode node, TreeRecipe recipe, Deque<String> path, int depth) {
        if (recipe == null) {
            node.clearRecipe(false);
            return;
        }
        if (path.contains(recipe.key()) || depth >= MAX_DEPTH) {
            node.clearRecipe(true);
            return;
        }
        node.define(recipe);
        path.push(recipe.key());
        for (TreeNode child : node.children) {
            build(child, recipeFor(child.ingredient), path, depth + 1);
        }
        path.pop();
    }

    public TreeCost cost() {
        TreeCost cost = new TreeCost();
        cost.calculate(this);
        return cost;
    }

    /** Craft mode: what the inventory ({@code stack uid -> count}) covers. See {@link TreeCost#calculateProgress}. */
    public TreeCost progress(Map<String, Long> inventory) {
        TreeCost cost = new TreeCost();
        cost.calculateProgress(this, inventory);
        return cost;
    }

    /** Smallest batch count (up to {@code limit}) with no overproduction, or 1. */
    public long idealBatches(long limit) {
        long saved = batches;
        try {
            for (long b = 1; b <= limit; b++) {
                batches = b;
                if (cost().waste() == 0) return b;
            }
            return 1;
        } finally {
            batches = saved;
            cost(); // restore node.needed / node.crafts
        }
    }
}
