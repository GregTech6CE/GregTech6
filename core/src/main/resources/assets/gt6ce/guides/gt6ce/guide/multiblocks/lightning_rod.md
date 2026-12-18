---
navigation:
  title: "Lightning Rod Electric Output"
  icon: "gt6ce:lightning_rod_electric_output"
  parent: "multiblocks/index.md"
  position: 450
item_ids:
  - gt6ce:lightning_rod_electric_output
---

# Lightning Rod Electric Output

Vertical **3×5×3** base with an extendable central rod column that harvests lightning strikes into **32,768 EU** packets (16 A, emitted downwards from the controller).

<gt6ce:MultiblockScene id="gt6ce:lightning_rod_electric_output" />

## Assembly & Ports

- **Base (5 layers tall):** alternating solid 3×3 layers of Tungsten Wall (1st, 3rd, and 5th layers from the bottom, **26** blocks total) and Large Niobium-Titanium Coil (2nd and 4th layers, **18** blocks total).
- **Controller:** centered on the bottom layer, outputs **EU** downwards.
- **Extendable rod column:** stack Lightning Rod blocks vertically above the center of the top base layer (no fixed upper limit). The structure itself forms even with no rod blocks installed (and the 3D scene shows **1** example segment), though at least **1** rod block is needed to capture strikes.
- **Height & spacing:** the rod tip must reach world height **Y ≥ 104** with unobstructed sky above it (equivalent to controller altitude plus rod length ≥ 100, because the top of the 5-block base is 4 blocks above the controller), with at least **1** rod block placed. Optimum efficiency is reached at a **100-block** rod length, and placing another rod within **256 blocks** lowers efficiency.
