package dev.pretzel.jeitree.jei;

import com.mojang.logging.LogUtils;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IJeiRuntime;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Adds ingredients to JEI's bookmarks. Newer JEI has a public bookmark manager
 * ({@link ModernBookmarks}). JEI 10.2 has none, so this reaches its
 * {@code BookmarkOverlay#bookmarkList} by name and calls the public
 * {@code BookmarkList.add/remove}, which also save the bookmarks file.
 * If neither works, bookmarking logs once and is turned off.
 */
public final class Bookmarks {
    private static final Logger LOG = LogUtils.getLogger();

    private static Object legacyList;
    private static Method legacyAdd, legacyRemove;
    private static boolean broken;

    private Bookmarks() {}

    /** Forget the cached 10.2 list: JEI made a new one (for example on rejoining a world). */
    public static void reset() {
        legacyList = null;
    }

    public static boolean available() {
        return !broken;
    }

    /** Adds a bookmark. Returns false if it was already there or bookmarks can't be reached. */
    public static boolean add(IJeiRuntime runtime, ITypedIngredient<?> ingredient) {
        if (broken || ingredient == null) return false;
        try {
            if (JeiCompat.BOOKMARK_API) return ModernBookmarks.add(runtime, ingredient);
            return (Boolean) legacyAdd.invoke(legacyList(runtime), ingredient);
        } catch (Throwable t) {
            fail(t);
            return false;
        }
    }

    /** Adds the bookmark, or removes it if it was there already (like JEI's bookmark key). Returns true if added. */
    public static boolean toggle(IJeiRuntime runtime, ITypedIngredient<?> ingredient) {
        if (broken || ingredient == null) return false;
        try {
            if (JeiCompat.BOOKMARK_API) {
                if (ModernBookmarks.contains(runtime, ingredient)) {
                    ModernBookmarks.remove(runtime, ingredient);
                    return false;
                }
                return ModernBookmarks.add(runtime, ingredient);
            }
            Object list = legacyList(runtime);
            if ((Boolean) legacyAdd.invoke(list, ingredient)) return true;
            legacyRemove.invoke(list, ingredient);
            return false;
        } catch (Throwable t) {
            fail(t);
            return false;
        }
    }

    private static Object legacyList(IJeiRuntime runtime) throws ReflectiveOperationException {
        if (legacyList == null) {
            Object overlay = runtime.getBookmarkOverlay();
            Field f = findField(overlay.getClass(), "bookmarkList");
            f.setAccessible(true);
            Object list = f.get(overlay);
            legacyAdd = findMethod(list.getClass(), "add");
            legacyRemove = findMethod(list.getClass(), "remove");
            legacyList = list;
        }
        return legacyList;
    }

    private static void fail(Throwable t) {
        broken = true;
        LOG.error("Recipe Tree for JEI: can't reach JEI's bookmarks, so bookmarking from the tree is off", t);
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + name);
    }

    private static Method findMethod(Class<?> type, String name) throws NoSuchMethodException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == 1
                        && m.getParameterTypes()[0] == ITypedIngredient.class && m.getReturnType() == boolean.class) {
                    m.setAccessible(true);
                    return m;
                }
            }
        }
        throw new NoSuchMethodException(type.getName() + "." + name);
    }
}
