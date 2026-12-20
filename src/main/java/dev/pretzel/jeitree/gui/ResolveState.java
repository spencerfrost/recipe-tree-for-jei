package dev.pretzel.jeitree.gui;

import dev.pretzel.jeitree.tree.Ingredient;
import dev.pretzel.jeitree.tree.Stack;

/**
 * "Pick a recipe for this ingredient" mode. Set when you click a node in the tree and
 * JEI's recipe screen opens; while set, each recipe that makes the ingredient gets a
 * "use this recipe" button. Cleared when you leave JEI's recipe screen.
 */
public final class ResolveState {
    private static Ingredient target;
    private static RecipeTreeScreen returnTo;

    private ResolveState() {}

    public static void start(RecipeTreeScreen screen, Ingredient ingredient) {
        target = ingredient;
        returnTo = screen;
    }

    public static void clear() {
        target = null;
        returnTo = null;
    }

    public static boolean active() { return target != null; }
    public static Ingredient target() { return target; }
    public static RecipeTreeScreen returnTo() { return returnTo; }

    public static boolean matches(Iterable<Ingredient> outputs) {
        if (target == null) return false;
        for (Ingredient out : outputs) {
            for (Stack s : target.stacks()) if (out.accepts(s)) return true;
        }
        return false;
    }
}
