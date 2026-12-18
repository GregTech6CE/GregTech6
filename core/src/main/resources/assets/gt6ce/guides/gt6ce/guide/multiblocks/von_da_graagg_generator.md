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

Electrostatic **5×8×5** tower (`y = 0` to `7`, world-axis aligned) that suppresses hostile mob spawns within range (except on Mossy Cobblestone). Higher **EU** input increases the protected radius (up to **255** blocks; min 256 EU, recommended 2,048 EU, capacity 4,096 EU).

<gt6ce:MultiblockScene id="gt6ce:von_da_graagg_generator" />

## Assembly & Ports

- **Base (`y = 0..1`):** cornerless 5×5×2 of **41** Dense Galvanized Steel Wall with the controller at the bottom center (`y = 0`).
- **Column (`y = 2..6`):** 5-block vertical pillar of **5** Large Copper Coil.
- **Dome (`y = 5..7`):** cornerless 3×3×3 shell of **17** Dense Steel Wall wrapping the top of the coil pillar (including the cap block at `y = 7`).
- **Energy input:** all 41 Dense Galvanized Steel Wall blocks on the base and the bottom of the controller accept **EU** input.
