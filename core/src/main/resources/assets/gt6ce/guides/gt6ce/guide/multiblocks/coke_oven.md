---
navigation:
  title: "Coke Oven"
  icon: "gt6ce:coke_oven_main"
  parent: "multiblocks/index.md"
  position: 20
item_ids:
  - gt6ce:coke_oven_main
---

# Coke Oven

Early-game **3×3×3** hollow structure for coking coal and charring wood into charcoal and creosote.

<gt6ce:MultiblockScene id="gt6ce:coke_oven_main" />

## Assembly & Ports

- **Size:** 3×3×3 hollow — **25** Fire Bricks plus the controller, with the single center cell kept empty (air).
- **Controller:** centered on any side face, facing outwards.
- **Ports:** all 25 Fire Bricks accept item and fluid input/output (no external energy input or output).
- **Processing:** runs on time energy (**TU**) with parallel limit **16** (40-tick ignition window).
