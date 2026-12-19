---
navigation:
  title: "Von da Graagg Generator"
  icon: "gt6ce:von_da_graagg_generator"
  parent: "multiblocks/index.md"
  position: 460
item_ids:
  - gt6ce:von_da_graagg_generator
---

# Von da Graagg Generator

Electrostatic **5×8×5** tower (8 layers tall) that suppresses hostile mob spawns within range (except on Mossy Cobblestone). Higher **EU** input increases the protected radius (up to **255** blocks; min 256 EU, recommended 2,048 EU, capacity 4,096 EU).

<gt6ce:MultiblockScene id="gt6ce:von_da_graagg_generator" />

## Build

- **Base:** bottom 2 layers forming a cornerless 5×5×2 of **41** Dense Galvanized Steel Wall around the controller.
- **Column:** 5-block vertical pillar of **5** Large Copper Coil across layers 3 to 7 from the bottom, rising from the center of the base.
- **Top cap:** top 3 layers forming a 3×3×3 shell of **17** Dense Steel Wall wrapping the top of the coil pillar — only the bottom cap layer (4 blocks around the coil) and the top cap layer (5 blocks forming a plus) omit their corners, while the middle cap layer is a full **8-block ring with all four corners**.
- **Controller:** placed at the center of the bottom layer.

## Input & Output Ports

- **Energy input:** all 41 Dense Galvanized Steel Wall blocks on the base and the bottom of the controller accept **EU** input.
