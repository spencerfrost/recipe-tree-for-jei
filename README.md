# Recipe Tree for JEI

A client-side Forge 1.18.2 addon for JEI that adds EMI's **recipe tree** (bill of materials): pick a recipe for each ingredient, and see the total raw materials and the leftovers. The tree maths is a port of EMI's `bom` package (MIT).

It works with every JEI build for 1.18.2 from **10.2.1** on: the 10.2.x builds that packs like Vault Hunters and Wold's Vaults ship, and the current builds (10.81 at the time of writing).

## Using it

In JEI's recipe screen, every recipe gets two small buttons above the **+** button:

- **Tree**: opens a recipe tree with that recipe as the goal.
- **Star**: makes the recipe the default for its outputs. Trees use default recipes on their own. Click again to remove it.

In the tree screen:

| Action | What it does |
|---|---|
| Left-click a node or a raw material | Opens JEI for that item. A green tick button appears on each recipe: click it to use that recipe in the tree. |
| Left-click a tag ingredient (`#`) | Pick which item to use (for example oak planks for any planks) |
| Shift+left-click | Choose for you, from your inventory: a recipe you can craft now (default first), else the default, else JEI's first; for a tag, an item you have |
| Right-click a node | Fold or unfold it |
| Shift+right-click | Treat it as a raw material; on a raw node, go back to the default recipe; on a red loop node, make the node above it raw to break the loop |
| Scroll / drag | Zoom / move |
| Scroll on `xN` | Change the batch count (Shift: ×10). Right-click it for the batch count with the least waste. |
| R / U | JEI recipes / uses of the hovered item |
| A (JEI's bookmark key) | Add or remove a JEI bookmark for the hovered item |
| Pickaxe button (by Total cost) | Craft mode on/off |
| Bookmark button (by Total cost) | Add the raw materials to JEI's bookmarks (in craft mode, only what's missing) |
| Ctrl+C | Clear the tree |

**Open recipe tree** reopens the last tree. It's unbound by default, so bind it in Controls (or Controlling). Nodes marked `C` are catalysts: needed once, not used up. Dimmed nodes are fully covered by leftovers from elsewhere in the tree.

**Craft mode** (port of EMI's) uses your main inventory, hotbar and offhand. Nodes you have all of turn green and nodes you have some of turn purple. Total cost shows `have/needed` in red for what's still missing. What you hold counts first, then the rest is worked out as usual, so holding planks means no logs for them. The screen rechecks the inventory every half second.

Defaults, craft mode and the current tree are saved in `config/jeitree.json`.

## Not done yet

Chance outputs count as certain (JEI 10 has no chance data). Bookmarks have no amounts (JEI's don't). EMI's "synthetic favorites" (crafting steps in the sidebar) aren't there, since JEI bookmarks can only hold ingredients. Non-item, non-fluid ingredients without a `getAmount()` method count as 1.

## How it hooks into JEI

The mod has **no mixins**, so it can't clash with other mods' JEI mixins (Wold's Vaults, JEMM, draggable bookmarks, Controllable, …). [`JeiCompat`](src/main/java/dev/pretzel/jeitree/jei/JeiCompat.java) checks once what the running JEI offers:

| JEI | Recipe slots | Recipe screen buttons |
|---|---|---|
| 10.61 and later | public `IRecipeLayoutDrawable.getRecipeSlotsView()` | public recipe button API (`IAdvancedRegistration.addRecipeButtonFactory`), in [`ModernButtons`](src/main/java/dev/pretzel/jeitree/gui/ModernButtons.java) |
| 10.2.x | [`LegacyJei`](src/main/java/dev/pretzel/jeitree/jei/LegacyJei.java) reads `RecipeLayoutLegacyAdapter.recipeLayout` by reflection | drawn and clicked through Forge screen events ([`RecipesGuiButtons`](src/main/java/dev/pretzel/jeitree/gui/RecipesGuiButtons.java)), reading `RecipesGui.recipeLayouts` by reflection |

Bookmarks use the public `IJeiRuntime.getBookmarkManager()` on newer JEI ([`ModernBookmarks`](src/main/java/dev/pretzel/jeitree/jei/ModernBookmarks.java)). On 10.2, [`Bookmarks`](src/main/java/dev/pretzel/jeitree/jei/Bookmarks.java) reads `BookmarkOverlay.bookmarkList` by reflection and calls its public `add`/`remove`.

The mod compiles against the newest 1.18.2 JEI API. `LegacyJei` only ever touches JEI internals by name, so nothing links against internal classes. If the reflection fails, the mod logs one error and turns that feature off; it doesn't crash. The JEI log line `Recipe Tree for JEI: JEI <version>: recipe slots via …, recipe buttons via …, bookmarks via …` shows which path is in use.

`./gradlew check` runs [`scripts/check-jei-compat.py`](scripts/check-jei-compat.py). It reads our compiled classes, lists every JEI class, method and field they reference, and fails if any is missing from JEI 10.2.1.1006 or the newest build, unless it's in code behind a `JeiCompat` check.

## Build and test

```sh
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew build   # -> build/libs/jeitree-<version>-mc1.18.2.jar
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew check   # tree maths unit tests + JEI compatibility check
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew runClient                      # dev client with the newest JEI
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew runClient -Pjei=10.2.1.1006    # dev client with JEI 10.2
scripts/deploy-test.sh --launch   # build, copy into the "Wold's Vaults - JEI Tree Test" Prism instance, start it
scripts/deploy-test.sh --log      # jeitree and error lines from that instance's latest.log
```

The test instance is a copy of the real pack instance, without saves, screenshots, logs or backups. The real instance is never touched.

The build uses Architectury Loom 1.5 with Mojang mappings, so names match JEI's source. JEI comes from maven.blamejared.com.

## Layout

- `tree/`: pure Java, no Minecraft. `RecipeTree`, `TreeNode`, `TreeCost`, `Resolutions` and `PickRecipe` are ports of EMI's `MaterialTree`, `MaterialNode`, `TreeCost`, `BoM` defaults and `EmiResolutionRecipe`.
- `jei/`: the JEI side. `RecipeIndex` finds recipes by output or by saved key. `JeiRecipe` wraps a recipe. `JeiStacks` handles ingredient identity using JEI uids. `JeiCompat` picks the code path. `LegacyJei` holds the 10.2 reflection. `Bookmarks` / `ModernBookmarks` add JEI bookmarks. `PlayerInventory` snapshots the inventory by stack uid.
- `gui/`: `RecipeTreeScreen` (port of EMI's `BoMScreen` and `TreeVolume`), `ModernButtons` and `RecipesGuiButtons` (the two button implementations), `RecipeActions` (what the buttons do), `AutoResolve` (Shift+click), `ResolveState`, `GuiDraw`.
- `data/TreeStorage`: saving to JSON.
- `reference/` (gitignored): EMI at `1.18.2` (`18fc619`); JEI at `0218099f6`, the exact source of 10.2.1.1006; and `jei-latest`, the JEI `1.18` branch (10.81).

Recipe keys are `recipeTypeUid|recipeId`. Recipes without an id (some custom modded categories) get a content hash, so a saved choice for one of those is lost if its contents change.
