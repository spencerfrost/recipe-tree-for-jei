# JEI Recipe Tree

A client-side Forge 1.18.2 addon for JEI 10.2.1 that adds EMI's **recipe tree** (bill of materials): pick a recipe for each ingredient, and see the total raw materials and the leftovers. It's built for the Wold's Vaults pack (Forge 40.3.11, JEI 10.2.1.1006). The tree maths is a port of EMI's `bom` package (MIT).

## Using it

In JEI's recipe screen, every recipe gets two small buttons above the **+** button:

- **Tree**: opens a recipe tree with that recipe as the goal.
- **Star**: makes the recipe the default for its outputs. Trees use default recipes on their own. Click again to remove it.

In the tree screen:

| Action | What it does |
|---|---|
| Left-click a node or a raw material | Opens JEI for that item. A green tick button appears on each recipe: click it to use that recipe in the tree. |
| Left-click a tag ingredient (`#`) | Pick which item to use (for example oak planks for any planks) |
| Right-click a node | Fold or unfold it |
| Shift+right-click | Treat it as a raw material; on a raw node, go back to the default recipe |
| Scroll / drag | Zoom / move |
| Scroll on `xN` | Change the batch count (Shift: ×10). Right-click it for the batch count with the least waste. |
| R / U | JEI recipes / uses of the hovered item |
| Ctrl+C | Clear the tree |

**Open recipe tree** reopens the last tree. It's unbound by default, so bind it in Controls (or Controlling). Nodes marked `C` are catalysts: needed once, not used up. Dimmed nodes are fully covered by leftovers from elsewhere in the tree.

Defaults and the current tree are saved in `config/jeitree.json`.

## Not done yet

There's no inventory progress or "craft mode" colours yet, and no shift-click auto-resolve. Chance outputs count as certain (JEI 10 has no chance data). There's no way to send items to JEI bookmarks (JEI 10 has no API for it). Amounts of non-item, non-fluid ingredients (for example Mekanism chemicals) count as 1.

## How it hooks into JEI

JEI 10's API can't add buttons to the recipe screen, and it can't read a recipe's slots with their roles. So [`JeiInternals`](src/main/java/dev/pretzel/jeitree/jei/JeiInternals.java) reads two private JEI fields with reflection (`RecipesGui.recipeLayouts` and `RecipeLayoutLegacyAdapter.recipeLayout`), and the buttons are drawn and clicked through Forge screen events. The mod has **no mixins**, so it can't clash with the pack's own JEI mixins (Wold's Vaults, JEMM, draggable bookmarks, Controllable, …). If a JEI update breaks the reflection, the mod logs one error and turns its buttons off; it doesn't crash. `mods.toml` limits JEI to `[10.2.1,10.3)`.

## Build and test

```sh
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew build   # -> build/libs/jeitree-<version>-mc1.18.2.jar
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew test    # tree maths unit tests (no Minecraft)
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew runClient  # dev client with JEI only
scripts/deploy-test.sh --launch   # build, copy into the "Wold's Vaults - JEI Tree Test" Prism instance, start it
scripts/deploy-test.sh --log      # jeitree and error lines from that instance's latest.log
```

The test instance is a copy of the real pack instance, without saves, screenshots, logs or backups. The real instance is never touched.

The build uses Architectury Loom 1.5 with Mojang mappings, so names match JEI's source. JEI is pinned to `10.2.1.1006` from maven.blamejared.com.

## Layout

- `tree/`: pure Java, no Minecraft. `RecipeTree`, `TreeNode`, `TreeCost`, `Resolutions` and `PickRecipe` are ports of EMI's `MaterialTree`, `MaterialNode`, `TreeCost`, `BoM` defaults and `EmiResolutionRecipe`.
- `jei/`: the JEI side. `RecipeIndex` finds recipes by output or by saved key. `JeiRecipe` wraps a recipe. `JeiStacks` handles ingredient identity using JEI uids. `JeiInternals` holds the reflection.
- `gui/`: `RecipeTreeScreen` (port of EMI's `BoMScreen` and `TreeVolume`), `RecipesGuiButtons`, `ResolveState`, `GuiDraw`.
- `data/TreeStorage`: saving to JSON.
- `reference/` (gitignored): EMI at `1.18.2` (`18fc619`) and JEI at `0218099f6`, the exact source of 10.2.1.1006.

Recipe keys are `recipeTypeUid|recipeId`. Recipes without an id (some custom modded categories) get a content hash, so a saved choice for one of those is lost if its contents change.
