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

- **Base (`y = 0..4`):** alternating solid 3×3 layers of Tungsten Wall (`y = 0, 2, 4`, **26** blocks total) and Large Niobium-Titanium Coil (`y = 1, 3`, **18** blocks total).
- **Controller:** bottom center (`y = 0`), outputs **EU** downwards.
- **Repeatable rod column (`y = 5+`):** stack Lightning Rod blocks vertically above the top center. This section is **optional** in the structure check (`min = 0`, unbounded upward), and the 3D scene shows **1** example segment.
- **Height & spacing:** the rod tip must reach **Y ≥ 100** (and see the sky); optimum efficiency is at a **100-block** rod length, and placing another rod within **256 blocks** lowers efficiency.
