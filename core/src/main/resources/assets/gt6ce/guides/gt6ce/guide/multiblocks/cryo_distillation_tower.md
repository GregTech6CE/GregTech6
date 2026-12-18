---
navigation:
  title: "Cryo Distillation Tower"
  icon: "gt6ce:cryo_distillation_main"
  parent: "multiblocks/index.md"
  position: 220
item_ids:
  - gt6ce:cryo_distillation_main
---

# Cryo Distillation Tower

Tall **3×9×3** cryogenic fractionation tower (`y = -1` to `7`) sharing the same geometry as the [Distillation Tower](distillation_tower.md), powered by cold energy (**CU**, 1–1,024 CU/t, nominal 512 CU/t).

<gt6ce:MultiblockScene id="gt6ce:cryo_distillation_main" />

## Assembly & Ports

- **Base layer (`y = -1`):** 3×3 of **9** Heat Transmitter (accepts **CU** as well as heat).
- **Tower (`y = 0..7`):** solid 3×8×3 of **71** Distillation Tower Part plus the controller.
- **Controller:** centered on the front-bottom of the tower (`y = 0`), facing outwards.
- **Input:** bottom layer of the tower (`y = 0`).
- **Outputs:** fluid fractions output automatically from the back-center hatches on `y = 1..7`; solid byproducts exit from the back-center hatch on `y = 0`.
