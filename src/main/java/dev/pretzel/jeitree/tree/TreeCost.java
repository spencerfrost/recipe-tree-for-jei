package dev.pretzel.jeitree.tree;

import java.util.ArrayList;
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

    public void calculate(RecipeTree tree) {
        costs.clear();
        remainders.clear();
        overproduced.clear();
        calc(tree, tree.goal, tree.batches() * tree.goal.amount);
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
        boolean catalyst = isCatalyst(node);
        if (catalyst) amount = node.amount;
        node.needed = amount;
        node.fromLeftovers = 0;
        node.crafts = 0;

        if (node.recipe instanceof PickRecipe && node.children.size() == 1) {
            calc(tree, node.children.get(0), amount);
            return;
        }

        for (Stack s : node.ingredient.stacks()) {
            if (amount == 0) break;
            amount -= take(s, amount, catalyst);
        }
        node.fromLeftovers = node.needed - amount;
        if (amount == 0) {
            for (TreeNode child : node.children) zero(child);
            return;
        }

        if (node.recipe != null) {
            long crafts = (amount + node.divisor - 1) / node.divisor;
            node.crafts = crafts;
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

    private static void zero(TreeNode node) {
        node.needed = node.fromLeftovers = node.crafts = 0;
        for (TreeNode child : node.children) zero(child);
    }

    private long take(Stack stack, long desired, boolean catalyst) {
        Amount r = remainders.get(stack.uid());
        if (r == null) return 0;
        long given = Math.min(r.amount, desired);
        if (!catalyst) {
            r.amount -= given;
            if (r.amount == 0) remainders.remove(stack.uid());
        }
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
