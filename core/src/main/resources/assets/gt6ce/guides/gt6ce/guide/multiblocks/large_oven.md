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

## Assembly & Ports

- **Bottom & top layers:** solid 3×3 layers of **17** Invar Wall total plus the controller centered on the front-bottom edge, facing outwards.
- **Middle layer:** 3×3 hollow ring of **8** coils with the center cell kept empty (air).
- **Coil rule:** each coil cell accepts either Large Nichrome Coil or Large Carborundum Coil, **and all 8 coils must be the exact same block type (no mixing)**.
- **Ports:** Invar Wall blocks accept **EU** energy **input** only (no energy output), along with item and fluid input/output (auto-outputs below controller). Coils do not accept any I/O.
