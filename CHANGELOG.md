# Changelog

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
