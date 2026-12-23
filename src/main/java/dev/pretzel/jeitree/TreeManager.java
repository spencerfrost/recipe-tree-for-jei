package dev.pretzel.jeitree;

import com.mojang.logging.LogUtils;
import dev.pretzel.jeitree.data.TreeStorage;
import dev.pretzel.jeitree.jei.Bookmarks;
import dev.pretzel.jeitree.jei.RecipeIndex;
import dev.pretzel.jeitree.tree.Ingredient;
import dev.pretzel.jeitree.tree.RecipeTree;
import dev.pretzel.jeitree.tree.Resolutions;
import dev.pretzel.jeitree.tree.TreeRecipe;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

/** Client-side state: the JEI index, the defaults and the current tree. */
public final class TreeManager {
    private static final Logger LOG = LogUtils.getLogger();
    private static final TreeStorage STORAGE = new TreeStorage(FMLPaths.CONFIGDIR.get().resolve("jeitree.json"));

    private static RecipeIndex index;
    private static final Resolutions DEFAULTS = new Resolutions();
    private static RecipeTree tree;
    private static boolean craftMode;

    private TreeManager() {}

    /** JEI (re)started, for example on joining a world: rebuild everything from the file. */
    public static void onRuntime(IJeiRuntime runtime) {
        index = new RecipeIndex(runtime);
        Bookmarks.reset();
        long start = System.nanoTime();
        try {
            tree = STORAGE.load(DEFAULTS, index::byKey);
            craftMode = STORAGE.craftMode();
        } catch (Throwable t) {
            LOG.error("Recipe Tree for JEI: failed to load saved data", t);
            tree = null;
        }
        LOG.info("Recipe Tree for JEI: loaded {} default(s){} in {} ms", DEFAULTS.keys().size(),
            tree != null ? " and a saved tree" : "", (System.nanoTime() - start) / 1_000_000);
    }

    public static void onRuntimeGone() {
        index = null;
        tree = null;
    }

    public static boolean ready() { return index != null; }
    public static RecipeIndex index() { return index; }
    public static Resolutions defaults() { return DEFAULTS; }
    public static RecipeTree tree() { return tree; }

    /** Craft mode: the tree shows what the inventory already covers (port of EMI's BoM.craftingMode). */
    public static boolean craftMode() { return craftMode; }

    public static void setCraftMode(boolean on) {
        craftMode = on;
        save();
    }

    public static void setGoal(TreeRecipe recipe, Ingredient goal) {
        tree = new RecipeTree(recipe, goal, DEFAULTS);
        save();
    }

    public static void clearTree() {
        tree = null;
        save();
    }

    public static void toggleDefault(TreeRecipe recipe) {
        DEFAULTS.toggle(recipe);
        if (tree != null) tree.recalculate();
        save();
    }

    public static void save() {
        if (index == null) return;
        STORAGE.save(DEFAULTS, tree, craftMode);
    }
}
