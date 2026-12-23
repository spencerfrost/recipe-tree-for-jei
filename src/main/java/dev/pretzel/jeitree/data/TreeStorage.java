package dev.pretzel.jeitree.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import dev.pretzel.jeitree.tree.Ingredient;
import dev.pretzel.jeitree.tree.PickRecipe;
import dev.pretzel.jeitree.tree.RecipeTree;
import dev.pretzel.jeitree.tree.Resolutions;
import dev.pretzel.jeitree.tree.TreeRecipe;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Saves defaults and the current tree to a JSON file:
 * <pre>
 * { "version": 1,
 *   "defaults": ["minecraft:crafting|minecraft:oak_planks", ...],
 *   "craftMode": false,
 *   "tree": { "goalRecipe": key, "goal": ingredientKey, "batches": 1,
 *             "resolutions": { ingredientKey: recipeKey | "pick|uid" | "none" },
 *             "collapsed": [ingredientKey, ...] } }
 * </pre>
 */
public final class TreeStorage {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String NONE = "none";

    private final Path file;

    public TreeStorage(Path file) {
        this.file = file;
    }

    /** Craft mode as read by the last {@link #load}. */
    private boolean craftMode;

    public boolean craftMode() { return craftMode; }

    public void save(Resolutions defaults, RecipeTree tree, boolean craftMode) {
        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        JsonArray d = new JsonArray();
        defaults.keys().forEach(d::add);
        root.add("defaults", d);
        root.addProperty("craftMode", craftMode);
        if (tree != null) {
            JsonObject t = new JsonObject();
            t.addProperty("goalRecipe", tree.goalRecipe().key());
            t.addProperty("goal", tree.goal.ingredient.key());
            t.addProperty("batches", tree.batches());
            JsonObject res = new JsonObject();
            for (Map.Entry<String, TreeRecipe> e : tree.resolutions().entrySet()) {
                res.addProperty(e.getKey(), e.getValue() == null ? NONE : e.getValue().key());
            }
            for (Map.Entry<String, String> e : tree.pendingPicks().entrySet()) {
                res.addProperty(e.getKey(), PickRecipe.KEY_PREFIX + e.getValue());
            }
            t.add("resolutions", res);
            JsonArray c = new JsonArray();
            tree.collapsed.forEach(c::add);
            t.add("collapsed", c);
            root.add("tree", t);
        }
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(root, w);
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            LOG.error("Recipe Tree for JEI: failed to save {}", file, e);
        }
    }

    /** Loads defaults into {@code defaults} and returns the saved tree, or null. */
    public RecipeTree load(Resolutions defaults, Function<String, TreeRecipe> resolver) {
        if (!Files.exists(file)) {
            defaults.clear();
            return null;
        }
        JsonObject root;
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            root = GSON.fromJson(r, JsonObject.class);
        } catch (Exception e) {
            LOG.error("Recipe Tree for JEI: can't read {}, starting empty", file, e);
            defaults.clear();
            return null;
        }
        if (root == null) {
            defaults.clear();
            return null;
        }
        craftMode = root.has("craftMode") && root.get("craftMode").getAsBoolean();

        List<String> keys = new ArrayList<>();
        if (root.has("defaults")) {
            for (JsonElement e : root.getAsJsonArray("defaults")) keys.add(e.getAsString());
        }
        int missing = defaults.load(keys, resolver);
        if (missing > 0) LOG.info("Recipe Tree for JEI: {} saved default recipe(s) no longer exist and were dropped", missing);

        if (!root.has("tree") || !root.get("tree").isJsonObject()) return null;
        try {
            JsonObject t = root.getAsJsonObject("tree");
            TreeRecipe goalRecipe = resolver.apply(t.get("goalRecipe").getAsString());
            if (goalRecipe == null || goalRecipe.outputs().isEmpty()) {
                LOG.info("Recipe Tree for JEI: the saved tree's recipe no longer exists");
                return null;
            }
            String goalKey = t.has("goal") ? t.get("goal").getAsString() : null;
            Ingredient goal = goalRecipe.outputs().stream()
                .filter(o -> o.key().equals(goalKey)).findFirst()
                .orElse(goalRecipe.outputs().get(0));
            RecipeTree tree = new RecipeTree(goalRecipe, goal, defaults);
            if (t.has("batches")) tree.setBatches(t.get("batches").getAsLong());
            if (t.has("resolutions")) {
                int lost = 0;
                for (Map.Entry<String, JsonElement> e : t.getAsJsonObject("resolutions").entrySet()) {
                    String v = e.getValue().getAsString();
                    if (v.equals(NONE)) {
                        tree.resolutions().put(e.getKey(), null);
                    } else if (v.startsWith(PickRecipe.KEY_PREFIX)) {
                        tree.addPendingPick(e.getKey(), v.substring(PickRecipe.KEY_PREFIX.length()));
                    } else {
                        TreeRecipe r = resolver.apply(v);
                        if (r != null) tree.resolutions().put(e.getKey(), r); else lost++;
                    }
                }
                if (lost > 0) LOG.info("Recipe Tree for JEI: {} recipe choice(s) in the saved tree no longer exist", lost);
            }
            if (t.has("collapsed")) {
                for (JsonElement e : t.getAsJsonArray("collapsed")) tree.collapsed.add(e.getAsString());
            }
            tree.recalculate();
            return tree;
        } catch (Exception e) {
            LOG.error("Recipe Tree for JEI: saved tree is broken, ignoring it", e);
            return null;
        }
    }
}
