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

## Build

- **Base:** 5 alternating solid 3×3 layers from bottom to top — Tungsten Wall on the 1st, 3rd, and 5th layers (**26** blocks total, minus the controller) and Large Niobium-Titanium Coil on the 2nd and 4th layers (**18** blocks total).
- **Controller:** placed at the center of the bottom layer.
- **Extendable rod column:** vertical stack of Lightning Rod blocks above the center of the top base layer, with no fixed upper limit.

## Input & Output Ports

- **Energy output:** emits **32,768 EU** packets (16 A) downwards from the controller's bottom face.

## Operation

- **Minimum rod:** the structure itself forms even with no rod blocks installed (the 3D scene shows **1** example segment), though at least **1** rod block is needed to capture strikes.
- **Height requirement:** the rod tip must reach world height **Y ≥ 104** with unobstructed sky above it (equivalent to controller altitude plus rod length ≥ 100, because the top of the 5-block base is 4 blocks above the controller).
- **Efficiency & spacing:** optimum efficiency is reached at a **100-block** rod length, and placing another rod within **256 blocks** lowers efficiency.
