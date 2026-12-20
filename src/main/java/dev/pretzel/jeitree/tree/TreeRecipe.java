package dev.pretzel.jeitree.tree;

import java.util.List;

/** A recipe as the tree sees it. Implemented over JEI recipes, and by {@link PickRecipe}. */
public interface TreeRecipe {
    /** Stable key used to save choices: "recipeTypeUid|recipeId" or a content hash. */
    String key();

    /** Inputs that are used up. Equal ingredients may appear more than once. */
    List<Ingredient> inputs();

    /** Inputs that are needed but not used up (JEI's CATALYST slot role). */
    List<Ingredient> catalysts();

    /** Everything the recipe produces, with amounts per craft. */
    List<Ingredient> outputs();

    /** The platform recipe object, for drawing. May be null. */
    default Object handle() { return null; }
}
