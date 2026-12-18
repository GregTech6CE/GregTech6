---
navigation:
  title: "Distillation Tower"
  icon: "gt6ce:distillation_tower_main"
  parent: "multiblocks/index.md"
  position: 210
item_ids:
  - gt6ce:distillation_tower_main
---

# Distillation Tower

Tall **3×9×3** fractionation tower (`y = -1` to `7`) powered by heat (**HU**, 1–1,024 HU/t, nominal 512 HU/t).

<gt6ce:MultiblockScene id="gt6ce:distillation_tower_main" />

## Assembly & Ports

- **Base layer (`y = -1`):** 3×3 of **9** Heat Transmitter (heat input).
- **Tower (`y = 0..7`):** solid 3×8×3 of **71** Distillation Tower Part plus the controller.
- **Controller:** centered on the front-bottom of the tower (`y = 0`), facing outwards.
- **Input:** bottom layer of the tower (`y = 0`) accepts items and fluids.
- **Outputs:** fluid fractions output automatically from the back-center hatches on `y = 1..7`; solid byproducts exit from the back-center hatch on `y = 0`.
