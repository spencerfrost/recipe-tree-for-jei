package dev.pretzel.jeitree.tree;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Total raw materials and leftovers for a tree. Port of EMI's TreeCost, without
 * chances (JEI 10 has no output-chance data).
 *
 * Walk the tree depth first. A node first uses leftovers of its own stack. What is
 * still needed is crafted (crafts = ceil(needed / per-craft output)) or, with no
 * recipe, counted as a raw material. Overproduction, byproducts and container items
 * (empty buckets) become leftovers for later nodes. Catalysts are needed once and
 * given back after use.
 */
public final class TreeCost {
    public static final class Amount {
        public final Ingredient ingredient;
        public long amount;
        /** A catalyst given back after use (a tool you still hold). */
        public boolean catalyst;

        Amount(Ingredient ingredient, long amount) {
            this.ingredient = ingredient.withAmount(1);
            this.amount = amount;
        }
    }

    private final Map<String, Amount> costs = new LinkedHashMap<>();
    private final Map<String, Amount> remainders = new LinkedHashMap<>();
    private final Set<String> overproduced = new HashSet<>();
    /** Craft mode only: what is left of the inventory (stack uid to count). Null otherwise. */
    private Map<String, Long> inventory;

    public void calculate(RecipeTree tree) {
        reset(null);
        calc(tree, tree.goal, tree.batches() * tree.goal.amount);
    }

    /**
     * Craft mode: the same walk, but the inventory ({@code stack uid -> count}) is used
     * before anything is crafted or gathered. Fills {@link TreeNode#progress},
     * {@link TreeNode#have} and {@link TreeNode#missing} and leaves the plain amounts alone,
     * so a tree can hold both. {@link #costs()} is then what is still missing.
     * Port of EMI's TreeCost.calculateProgress.
     */
    public void calculateProgress(RecipeTree tree, Map<String, Long> inventory) {
        reset(new HashMap<>(inventory));
        calc(tree, tree.goal, tree.batches() * tree.goal.amount);
        this.inventory = null;
    }

    private void reset(Map<String, Long> inventory) {
        costs.clear();
        remainders.clear();
        overproduced.clear();
        this.inventory = inventory;
    }

    public List<Amount> costs() { return new ArrayList<>(costs.values()); }

    /** Everything left over, catalysts included (see {@link Amount#catalyst}). */
    public List<Amount> remainders() { return new ArrayList<>(remainders.values()); }

    public long costOf(String key) {
        Amount a = costs.get(key);
        return a == null ? 0 : a.amount;
    }

    public long remainderOf(String uid) {
        Amount a = remainders.get(uid);
        return a == null ? 0 : a.amount;
    }

    /** Leftovers that come from making more than needed. */
    public long waste() {
        long w = 0;
        for (String uid : overproduced) w += remainderOf(uid);
        return w;
    }

    private static boolean isCatalyst(TreeNode node) {
        return node.catalyst || (node.ingredient.isSingle() && node.ingredient.first().isSelfRemaining());
    }

    private void calc(RecipeTree tree, TreeNode node, long amount) {
        boolean progress = inventory != null;
        boolean catalyst = isCatalyst(node);
        if (catalyst) amount = node.amount;
        if (progress) {
            node.progress = Progress.NONE;
            node.have = 0;
            node.missing = amount;
        } else {
            node.needed = amount;
            node.fromLeftovers = 0;
            node.crafts = 0;
        }

        if (node.recipe instanceof PickRecipe && node.children.size() == 1) {
            TreeNode child = node.children.get(0);
            calc(tree, child, amount);
            if (progress) {
                node.progress = child.progress;
                node.have = child.have;
                node.missing = child.missing;
            }
            return;
        }

        long asked = amount;
        for (Stack s : node.ingredient.stacks()) {
            if (amount == 0) break;
            amount -= take(remainders, s, amount, catalyst);
        }
        if (progress) {
            long afterLeftovers = amount;
            for (Stack s : node.ingredient.stacks()) {
                if (amount == 0) break;
                amount -= takeInventory(s, amount, catalyst);
            }
            node.have = afterLeftovers - amount;
            node.missing = amount;
            if (node.have > 0) node.progress = amount == 0 ? Progress.DONE : Progress.PARTIAL;
        } else {
            node.fromLeftovers = asked - amount;
        }
        if (amount == 0) {
            // Nothing to make: the subtree is skipped. In craft mode, a node the inventory
            // covers counts as done all the way down.
            for (TreeNode child : node.children) skip(child, node.progress == Progress.DONE, progress);
            return;
        }

        if (node.recipe != null) {
            long crafts = (amount + node.divisor - 1) / node.divisor;
            if (!progress) node.crafts = crafts;
            for (TreeNode child : node.children) {
                calc(tree, child, crafts * child.amount);
            }
            Stack made = node.produced != null ? node.produced : node.ingredient.first();
            long over = crafts * node.divisor - amount;
            if (over > 0) {
                addRemainder(made, over, false);
                overproduced.add(made.uid());
            }
            boolean skippedMain = false;
            for (Ingredient out : node.recipe.outputs()) {
                if (!skippedMain && out.accepts(made)) {
                    skippedMain = true;
                    continue;
                }
                addRemainder(out.first(), crafts * out.amount(), false);
            }
            for (TreeNode child : node.children) {
                if (isCatalyst(child) || !child.ingredient.isSingle()) continue;
                Stack in = child.ingredient.first();
                if (in.remainder() != null) {
                    addRemainder(in.remainder(), crafts * child.amount * in.remainderAmount(), false);
                }
            }
            if (catalyst) addRemainder(made, amount, true);
        } else {
            addCost(node.ingredient, amount);
            if (catalyst) addRemainder(node.ingredient.first(), amount, true);
        }
    }

    private static void skip(TreeNode node, boolean done, boolean progress) {
        if (progress) {
            node.progress = done ? Progress.DONE : Progress.NONE;
            node.have = node.missing = 0;
        } else {
            node.needed = node.fromLeftovers = node.crafts = 0;
        }
        for (TreeNode child : node.children) skip(child, done, progress);
    }

    private static long take(Map<String, Amount> from, Stack stack, long desired, boolean catalyst) {
        Amount r = from.get(stack.uid());
        if (r == null) return 0;
        long given = Math.min(r.amount, desired);
        if (!catalyst) {
            r.amount -= given;
            if (r.amount == 0) from.remove(stack.uid());
        }
        return given;
    }

    private long takeInventory(Stack stack, long desired, boolean catalyst) {
        Long have = inventory.get(stack.uid());
        if (have == null || have <= 0) return 0;
        long given = Math.min(have, desired);
        if (!catalyst) inventory.put(stack.uid(), have - given);
        return given;
    }

    private void addCost(Ingredient ingredient, long amount) {
        if (amount <= 0) return;
        costs.computeIfAbsent(ingredient.key(), k -> new Amount(ingredient, 0)).amount += amount;
    }

    private void addRemainder(Stack stack, long amount, boolean catalyst) {
        if (amount <= 0) return;
        Amount a = remainders.computeIfAbsent(stack.uid(), k -> new Amount(Ingredient.of(stack, 1), 0));
        a.amount += amount;
        a.catalyst |= catalyst;
    }
}
