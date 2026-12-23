package dev.pretzel.jeitree.tree;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TreeCostTest {
    // --- tiny recipe DSL ---
    record R(String key, List<Ingredient> inputs, List<Ingredient> catalysts, List<Ingredient> outputs) implements TreeRecipe {}

    static final Stack LOG = Stack.of("log");
    static final Stack OAK = Stack.of("oak_planks");
    static final Stack BIRCH = Stack.of("birch_planks");
    static final Stack STICK = Stack.of("stick");
    static final Stack COAL = Stack.of("coal");
    static final Stack TORCH = Stack.of("torch");
    static final Stack TABLE = Stack.of("crafting_table");
    static final Stack BUCKET = Stack.of("bucket");
    static final Stack WATER_BUCKET = new Stack("water_bucket", null, BUCKET, 1);
    static final Stack HAMMER = new Stack("hammer", null, Stack.of("hammer"), 1);
    static final Stack INGOT = Stack.of("ingot");
    static final Stack BLOCK = Stack.of("block");

    static Ingredient i(Stack s, long n) { return Ingredient.of(s, n); }
    static Ingredient tag(long n, Stack... s) { return new Ingredient(List.of(s), n); }

    static final R PLANKS = new R("planks", List.of(i(LOG, 1)), List.of(), List.of(i(OAK, 4)));
    static final R STICKS = new R("sticks", List.of(i(OAK, 1), i(OAK, 1)), List.of(), List.of(i(STICK, 4)));
    static final R TABLE_R = new R("table", List.of(i(OAK, 1), i(OAK, 1), i(OAK, 1), i(OAK, 1)), List.of(), List.of(i(TABLE, 1)));
    static final R TORCH_R = new R("torch", List.of(i(COAL, 1), i(STICK, 1)), List.of(), List.of(i(TORCH, 4)));

    static Resolutions defaults(TreeRecipe... rs) {
        Resolutions d = new Resolutions();
        for (TreeRecipe r : rs) d.add(r);
        return d;
    }

    @Test
    void craftingTableNeedsOneLogNoLeftovers() {
        RecipeTree tree = new RecipeTree(TABLE_R, defaults(PLANKS));
        TreeCost c = tree.cost();
        assertEquals(1, tree.goal.children.size(), "4 equal plank inputs merge into one node");
        assertEquals(4, tree.goal.children.get(0).amount);
        assertEquals(1, c.costOf("log"));
        assertEquals(1, c.costs().size());
        assertTrue(c.remainders().isEmpty());
        assertEquals(0, c.waste());
    }

    @Test
    void unresolvedInputIsRawMaterial() {
        RecipeTree tree = new RecipeTree(TABLE_R, new Resolutions());
        assertEquals(4, tree.cost().costOf("oak_planks"));
    }

    @Test
    void torchesShareLeftoverPlanksAndSticks() {
        // One torch craft makes 4 torches: 1 coal + 1 stick. Sticks come 4 at a time.
        RecipeTree tree = new RecipeTree(TORCH_R, defaults(PLANKS, STICKS));
        TreeCost c = tree.cost();
        assertEquals(1, c.costOf("coal"));
        assertEquals(1, c.costOf("log"));
        assertEquals(3, c.remainderOf("stick"));
        assertEquals(2, c.remainderOf("oak_planks"));
        assertTrue(c.waste() > 0);

        tree.setBatches(4); // 16 torches: 4 sticks (exactly one stick craft), 2 planks
        c = tree.cost();
        assertEquals(4, c.costOf("coal"));
        assertEquals(1, c.costOf("log"));
        assertEquals(0, c.remainderOf("stick"));
        assertEquals(2, c.remainderOf("oak_planks"));
    }

    @Test
    void idealBatchRemovesAllOverproduction() {
        RecipeTree tree = new RecipeTree(TORCH_R, defaults(PLANKS, STICKS));
        long ideal = tree.idealBatches(512);
        // 8 torch crafts -> 8 sticks (2 stick crafts) -> 4 planks (1 log). No waste.
        assertEquals(8, ideal);
        tree.setBatches(ideal);
        assertEquals(0, tree.cost().waste());
    }

    @Test
    void containerItemBecomesLeftover() {
        R cake = new R("cake", List.of(i(WATER_BUCKET, 3)), List.of(), List.of(i(Stack.of("cake"), 1)));
        TreeCost c = new RecipeTree(cake, new Resolutions()).cost();
        assertEquals(3, c.costOf("water_bucket"));
        assertEquals(3, c.remainderOf("bucket"));
    }

    @Test
    void catalystCountedOnceAndGivenBack() {
        R plate = new R("plate", List.of(i(INGOT, 1)), List.of(i(HAMMER, 1)), List.of(i(Stack.of("plate"), 1)));
        RecipeTree tree = new RecipeTree(plate, new Resolutions());
        tree.setBatches(10);
        TreeCost c = tree.cost();
        assertEquals(10, c.costOf("ingot"));
        assertEquals(1, c.costOf("hammer"));
        assertEquals(1, c.remainderOf("hammer"));
        assertTrue(c.remainders().get(0).catalyst);
    }

    @Test
    void selfRemainingInputActsAsCatalyst() {
        // Hammer in the crafting grid (not the CATALYST role) that only loses durability.
        R plate = new R("plate2", List.of(i(INGOT, 1), i(HAMMER, 1)), List.of(), List.of(i(Stack.of("plate"), 1)));
        RecipeTree tree = new RecipeTree(plate, new Resolutions());
        tree.setBatches(5);
        assertEquals(1, tree.cost().costOf("hammer"));
    }

    @Test
    void recipeLoopStops() {
        R toBlock = new R("to_block", List.of(i(INGOT, 9)), List.of(), List.of(i(BLOCK, 1)));
        R toIngot = new R("to_ingot", List.of(i(BLOCK, 1)), List.of(), List.of(i(INGOT, 9)));
        RecipeTree tree = new RecipeTree(toBlock, defaults(toBlock, toIngot));
        TreeNode ingot = tree.goal.children.get(0);
        assertEquals("to_ingot", ingot.recipe.key());
        TreeNode block = ingot.children.get(0);
        assertNull(block.recipe);
        assertTrue(block.cycle);
        assertEquals(1, tree.cost().costOf("block"));
    }

    @Test
    void tagNeedsPickThenUsesDefaultOfPickedStack() {
        R table = new R("table_tag", List.of(tag(4, OAK, BIRCH)), List.of(), List.of(i(TABLE, 1)));
        RecipeTree tree = new RecipeTree(table, defaults(PLANKS));
        Ingredient planksTag = tree.goal.children.get(0).ingredient;
        assertEquals(4, tree.cost().costOf(planksTag.key()), "tags have no default");

        tree.resolve(planksTag, new PickRecipe(planksTag, OAK));
        TreeCost c = tree.cost();
        assertEquals(1, c.costOf("log"));
        assertEquals(0, c.costOf(planksTag.key()));
    }

    @Test
    void unresolveOverridesDefaultAndResetRestoresIt() {
        RecipeTree tree = new RecipeTree(TABLE_R, defaults(PLANKS));
        Ingredient planks = tree.goal.children.get(0).ingredient;
        tree.unresolve(planks);
        assertEquals(4, tree.cost().costOf("oak_planks"));
        tree.reset(planks);
        assertEquals(1, tree.cost().costOf("log"));
    }

    @Test
    void byproductIsLeftover() {
        R smelt = new R("ore", List.of(i(Stack.of("ore"), 1)), List.of(), List.of(i(INGOT, 2), i(Stack.of("slag"), 1)));
        R gear = new R("gear", List.of(i(INGOT, 4)), List.of(), List.of(i(Stack.of("gear"), 1)));
        TreeCost c = new RecipeTree(gear, defaults(smelt)).cost();
        assertEquals(2, c.costOf("ore"));
        assertEquals(2, c.remainderOf("slag"));
    }

    @Test
    void defaultsSaveAndLoadByKey() {
        Resolutions d = defaults(PLANKS, STICKS);
        assertEquals(List.of("planks", "sticks"), d.keys());
        Resolutions loaded = new Resolutions();
        int missing = loaded.load(List.of("planks", "gone"), k -> k.equals("planks") ? PLANKS : null);
        assertEquals(1, missing);
        assertTrue(loaded.isDefault(PLANKS));
        assertFalse(loaded.isDefault(STICKS));
    }

    @Test
    void pendingPickAppliesWhenIngredientAppears() {
        R table = new R("table_tag2", List.of(tag(4, OAK, BIRCH)), List.of(), List.of(i(TABLE, 1)));
        RecipeTree tree = new RecipeTree(table, defaults(PLANKS));
        tree.addPendingPick(tag(1, OAK, BIRCH).key(), "oak_planks");
        tree.recalculate();
        assertEquals(1, tree.cost().costOf("log"));
        assertTrue(tree.pendingPicks().isEmpty());
    }

    @Test
    void equalInputsMergeIntoOneNode() {
        R twoSticks = new R("two", List.of(i(STICK, 1), i(COAL, 1), i(STICK, 1)), List.of(), List.of(i(TORCH, 1)));
        RecipeTree tree = new RecipeTree(twoSticks, defaults(PLANKS, STICKS));
        TreeCost c = tree.cost();
        TreeNode stick = tree.goal.children.get(0);
        assertEquals(2, stick.amount, "equal inputs merged");
        assertEquals(2, stick.needed);
        assertEquals(1, stick.crafts);
        assertEquals(2, c.remainderOf("stick"));
    }

    @Test
    void secondUseTakesLeftoversAndZeroesSubtree() {
        // Goal needs a stick twice through two different parents; sticks come 4 per craft.
        R handleA = new R("handle_a", List.of(i(STICK, 1)), List.of(), List.of(i(Stack.of("handle_a"), 1)));
        R handleB = new R("handle_b", List.of(i(STICK, 1)), List.of(), List.of(i(Stack.of("handle_b"), 1)));
        R tool = new R("tool", List.of(i(Stack.of("handle_a"), 1), i(Stack.of("handle_b"), 1)), List.of(), List.of(i(Stack.of("tool"), 1)));
        RecipeTree tree = new RecipeTree(tool, defaults(handleA, handleB, STICKS, PLANKS));
        TreeCost c = tree.cost();
        TreeNode stickB = tree.goal.children.get(1).children.get(0);
        assertEquals(1, stickB.needed);
        assertEquals(1, stickB.fromLeftovers);
        assertEquals(0, stickB.crafts);
        assertEquals(0, stickB.children.get(0).needed, "planks under a covered node show 0");
        assertEquals(1, c.costOf("log"));
        assertEquals(2, c.remainderOf("stick"));
    }

    // --- craft mode (inventory progress) ---

    @Test
    void inventoryCoversPartOfAnIntermediate() {
        // 16 torches need 4 sticks (1 craft, 2 planks). Holding 2 planks: no log needed.
        RecipeTree tree = new RecipeTree(TORCH_R, defaults(PLANKS, STICKS));
        tree.setBatches(4);
        TreeCost p = tree.progress(java.util.Map.of("oak_planks", 2L, "coal", 1L));
        TreeNode coal = tree.goal.children.get(0), stick = tree.goal.children.get(1);
        TreeNode planks = stick.children.get(0);
        assertEquals(Progress.PARTIAL, coal.progress);
        assertEquals(1, coal.have);
        assertEquals(3, coal.missing);
        assertEquals(Progress.NONE, stick.progress);
        assertEquals(Progress.DONE, planks.progress);
        assertEquals(Progress.DONE, planks.children.get(0).progress, "log under covered planks counts as done");
        assertEquals(3, p.costOf("coal"), "costs are what's still missing");
        assertEquals(0, p.costOf("log"));
        // The plain pass is untouched.
        assertEquals(4, tree.cost().costOf("coal"));
        assertEquals(2, planks.needed);
    }

    @Test
    void inventoryHoldingTheGoalCompletesEverything() {
        RecipeTree tree = new RecipeTree(TABLE_R, defaults(PLANKS));
        TreeCost p = tree.progress(java.util.Map.of("crafting_table", 1L));
        assertEquals(Progress.DONE, tree.goal.progress);
        assertEquals(Progress.DONE, tree.goal.children.get(0).progress);
        assertTrue(p.costs().isEmpty());
    }

    @Test
    void inventoryCatalystIsNotUsedUp() {
        R plate = new R("plate3", List.of(i(INGOT, 1)), List.of(i(HAMMER, 1)), List.of(i(Stack.of("plate"), 1)));
        R plates = new R("plates", List.of(i(Stack.of("plate"), 1)), List.of(i(HAMMER, 1)), List.of(i(Stack.of("plates"), 1)));
        RecipeTree tree = new RecipeTree(plates, defaults(plate));
        tree.progress(java.util.Map.of("hammer", 1L));
        TreeNode hammerTop = tree.goal.children.get(1);
        TreeNode hammerLow = tree.goal.children.get(0).children.get(1);
        assertEquals(Progress.DONE, hammerTop.progress);
        assertEquals(Progress.DONE, hammerLow.progress, "one hammer serves both steps");
    }

    @Test
    void inventoryCountsForAnyStackOfATag() {
        R table = new R("table_tag3", List.of(tag(4, OAK, BIRCH)), List.of(), List.of(i(TABLE, 1)));
        RecipeTree tree = new RecipeTree(table, new Resolutions());
        TreeCost p = tree.progress(java.util.Map.of("birch_planks", 3L));
        TreeNode planks = tree.goal.children.get(0);
        assertEquals(Progress.PARTIAL, planks.progress);
        assertEquals(1, p.costOf(planks.ingredient.key()));
    }
}
