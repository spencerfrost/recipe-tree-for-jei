package dev.pretzel.jeitree.tree;

/** How much of a node the player already has, in craft mode. Port of EMI's ProgressState. */
public enum Progress {
    /** None of it in the inventory. */
    NONE,
    /** Some of it in the inventory. */
    PARTIAL,
    /** All of it in the inventory (or everything above it is). */
    DONE
}
