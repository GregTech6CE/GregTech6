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

## Build

- **Structure:** 3×3×3 hollow shell of **25** Fire Bricks around the controller, keeping the single center block empty (air).
- **Controller:** centered on any side face, facing outwards.

## Input & Output Ports

- **Item & fluid ports:** all 25 Fire Bricks accept item and fluid input/output (no external energy input or output).

## Operation

- **Processing:** runs on time energy (**TU**) with parallel limit **16** and a 40-tick ignition window.
