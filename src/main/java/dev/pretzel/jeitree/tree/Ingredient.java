package dev.pretzel.jeitree.tree;

import java.util.List;
import java.util.stream.Collectors;

/**
 * A recipe slot: one or more interchangeable stacks (for example a tag) and an amount.
 * Two ingredients are equal when they accept the same set of stacks; the amount is ignored.
 */
public final class Ingredient {
    private final List<Stack> stacks;
    private final long amount;
    private final String key;

    public Ingredient(List<Stack> stacks, long amount) {
        if (stacks.isEmpty()) throw new IllegalArgumentException("empty ingredient");
        this.stacks = List.copyOf(stacks);
        this.amount = Math.max(1, amount);
        this.key = this.stacks.size() == 1
            ? this.stacks.get(0).uid()
            : this.stacks.stream().map(Stack::uid).sorted().distinct().collect(Collectors.joining(",", "[", "]"));
    }

    public static Ingredient of(Stack stack, long amount) {
        return new Ingredient(List.of(stack), amount);
    }

    public List<Stack> stacks() { return stacks; }
    public long amount() { return amount; }
    /** Identity: the sorted stack uids (one uid for a single-stack ingredient). */
    public String key() { return key; }
    public boolean isSingle() { return stacks.size() == 1; }
    public Stack first() { return stacks.get(0); }

    public Ingredient withAmount(long amount) {
        return amount == this.amount ? this : new Ingredient(stacks, amount);
    }

    public boolean accepts(Stack stack) {
        for (Stack s : stacks) if (s.equals(stack)) return true;
        return false;
    }

    @Override public boolean equals(Object o) { return o instanceof Ingredient i && i.key.equals(key); }
    @Override public int hashCode() { return key.hashCode(); }
    @Override public String toString() { return amount + "x" + key; }
}
