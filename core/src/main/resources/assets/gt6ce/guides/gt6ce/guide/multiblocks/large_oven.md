---
navigation:
  title: "Large Electric Oven"
  icon: "gt6ce:largeoven_invar"
  parent: "multiblocks/index.md"
  position: 310
item_ids:
  - gt6ce:largeoven_invar
---

# Large Electric Oven

High-speed **3×3×3** hollow electric furnace powered by **EU** (512–4,096 EU/t, parallel limit **64**).

<gt6ce:MultiblockScene id="gt6ce:largeoven_invar" />

## Build

- **Bottom layer:** solid 3×3 of **8** Invar Wall around the controller.
- **Middle layer:** 3×3 hollow ring of **8** coils with the center block kept empty (air).
- **Top layer:** solid 3×3 of **9** Invar Wall (**17** Invar Wall total).
- **Controller:** centered on the front-bottom edge, facing outwards.
- **Coil rule:** each coil cell accepts either Large Nichrome Coil or Large Carborundum Coil, **and all 8 coils must be the exact same block type (no mixing)**.

## Input & Output Ports

- **Energy, item & fluid ports:** all 17 Invar Wall blocks accept **EU** energy **input** only (no energy output), along with item and fluid input/output; auto-outputs below the controller. Coils do not accept any input or output.
