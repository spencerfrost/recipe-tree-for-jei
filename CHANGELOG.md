# Changelog

## 0.2.0

- **Craft mode**: the pickaxe button next to **Total cost** shows what your inventory already covers. Items you have all of turn green, items you have some of turn purple, and the total cost shows `have/needed` in red for what's still missing. It updates as your inventory changes. Items you hold count toward everything below them in the tree: holding planks means no logs are needed for them.
- **Shift+left-click** a node, a raw material or a tag picks for you, based on your inventory, without opening JEI. For an item, it uses a recipe you can craft right now if there is one (your default recipe first), else your default recipe, else JEI's first recipe. For a tag, it uses an item you have, else one already in the tree.
- **JEI bookmarks**: the bookmark button next to **Total cost** adds every raw material to JEI's bookmarks (in craft mode, only what's still missing). Your JEI bookmark key (A by default) adds or removes a bookmark for the item under the mouse in the tree.
- Amounts of non-item, non-fluid ingredients are read when the ingredient has an amount: Mekanism chemicals now count in mB instead of as 1.

## 0.1.0

First release.

- EMI-style recipe tree (bill of materials) for JEI on Forge 1.18.2.
- Tree and star buttons on every recipe in JEI: open a recipe as a tree, or make it the default recipe.
- Click a node to choose its recipe in JEI; tag ingredients let you pick which item to use.
- Total raw materials and leftovers, including container items (empty buckets), tools and other items that are not used up, and byproducts.
- Batch count, with right-click for the batch count that wastes the least.
- Pan, zoom, fold nodes, and press R/U on anything for JEI's recipes and uses.
- Recipe loops are stopped and marked red; Shift+right-click a red node to break the loop.
- The tree and default recipes are saved in `config/jeitree.json`.
- Works with JEI 10.2.1 to 10.81 for 1.18.2. Client-side only, no mixins.
