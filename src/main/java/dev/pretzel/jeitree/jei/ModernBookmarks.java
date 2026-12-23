package dev.pretzel.jeitree.jei;

import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IBookmarkManager;
import mezz.jei.api.runtime.IJeiRuntime;

/** JEI's public bookmark API. Only loaded when {@link JeiCompat#BOOKMARK_API}. */
final class ModernBookmarks {
    private ModernBookmarks() {}

    static boolean contains(IJeiRuntime runtime, ITypedIngredient<?> ingredient) {
        return manager(runtime).contains(ingredient);
    }

    static boolean add(IJeiRuntime runtime, ITypedIngredient<?> ingredient) {
        return manager(runtime).add(ingredient);
    }

    static boolean remove(IJeiRuntime runtime, ITypedIngredient<?> ingredient) {
        return manager(runtime).remove(ingredient);
    }

    private static IBookmarkManager manager(IJeiRuntime runtime) {
        return runtime.getBookmarkManager();
    }
}
