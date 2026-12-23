# Recipe Tree for JEI

EMI's recipe tree, for JEI. Pick a recipe for each ingredient of an item and see everything it takes: the raw materials, how many crafts of each step, and what's left over.

Made for Minecraft 1.18.2 packs that use JEI, such as Vault Hunters and Wold's Vaults. Works with every 1.18.2 JEI build from 10.2.1 to the latest.

![A recipe tree for an enchanting table](https://raw.githubusercontent.com/spencerfrost/recipe-tree-for-jei/main/docs/screenshots/tree.png)

## How to use it

Every recipe in JEI gets two small buttons next to the **+** button:

- **Tree**: opens a recipe tree for that recipe.
- **Star**: makes it the default recipe for that item. Trees use your default recipes on their own.

![The tree and star buttons on a JEI recipe](https://raw.githubusercontent.com/spencerfrost/recipe-tree-for-jei/main/docs/screenshots/buttons.png)

In the tree:

- **Click an item** to choose its recipe in JEI, then click the tick button on the recipe you want.
- **Click a tag ingredient** (for example any planks) to pick which item to use.
- **Shift+click** anything to choose a recipe for you from your inventory: a recipe you can craft right now if there is one.
- **Scroll on `x1`** to change how many you want to make (Shift: ×10). **Right-click it** for the amount that wastes the least.
- **Right-click** an item to fold it. **Shift+right-click** to treat it as a raw material.
- **R / U** on anything shows its recipes or uses in JEI. **A** (your JEI bookmark key) bookmarks it.
- **Drag** to move, **scroll** to zoom, **Ctrl+C** to clear the tree.

The bottom of the tree shows the **total cost** in raw materials and the **leftovers**: extra output, byproducts, empty buckets and other container items. Tools and machines that a recipe doesn't use up are counted once and given back. Recipe loops (like ingot ⇄ block) are stopped and shown in red; Shift+right-click a red item to break the loop.

**Craft mode** (the pickaxe button next to Total cost) shows what you already have: green for items you have all of, purple for items you have some of, and `have/needed` in red on the total cost for what's still missing. It updates as you gather and craft. The **bookmark button** next to it puts the raw materials (in craft mode, only what's missing) into JEI's bookmarks.

Your tree and default recipes are saved between sessions. **Open recipe tree** reopens your last tree: bind a key for it in Controls.

![A larger tree in Wold's Vaults](https://raw.githubusercontent.com/spencerfrost/recipe-tree-for-jei/main/docs/screenshots/modpack-tree.png)

## Details

- **Client-side only.** Not needed on servers.
- **Requires** JEI 10.2.1 or later for Minecraft 1.18.2 (Forge).
- **No mixins**, so it doesn't clash with other mods that change JEI's screens.
- Not done yet: chance outputs (counted as certain, since JEI 10 has no chance data).

The tree maths is a port of [EMI](https://modrinth.com/mod/emi)'s recipe tree (MIT licence). Thanks to Emi for the original design.

Source and issues: [GitHub](https://github.com/spencerfrost/recipe-tree-for-jei). MIT licence.
