package dev.pretzel.jeitree.tree;

import java.util.Objects;

/**
 * One concrete ingredient (an item, a fluid, ...), with its amount stripped off.
 * Identity is {@link #uid()}. {@code handle} is the platform object (a JEI
 * ITypedIngredient) and is opaque to the tree maths.
 */
public final class Stack {
    private final String uid;
    private final Object handle;
    private final Stack remainder;
    private final long remainderAmount;

    public Stack(String uid, Object handle, Stack remainder, long remainderAmount) {
        this.uid = Objects.requireNonNull(uid);
        this.handle = handle;
        this.remainder = remainder;
        this.remainderAmount = remainder == null ? 0 : Math.max(1, remainderAmount);
    }

    public static Stack of(String uid) {
        return new Stack(uid, null, null, 0);
    }

    public String uid() { return uid; }
    public Object handle() { return handle; }
    /** What is left in the grid after this stack is used (for example an empty bucket), or null. */
    public Stack remainder() { return remainder; }
    public long remainderAmount() { return remainderAmount; }

    /** A stack whose remainder is itself (a tool that only loses durability) is never used up. */
    public boolean isSelfRemaining() {
        return remainder != null && remainder.uid.equals(uid);
    }

    @Override public boolean equals(Object o) { return o instanceof Stack s && s.uid.equals(uid); }
    @Override public int hashCode() { return uid.hashCode(); }
    @Override public String toString() { return uid; }
}
