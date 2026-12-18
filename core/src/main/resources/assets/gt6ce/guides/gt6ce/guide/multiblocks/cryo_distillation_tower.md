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

Tall **3×9×3** cryogenic fractionation tower sharing the same geometry as the [Distillation Tower](distillation_tower.md), powered by cold energy (**CU**, 1–1,024 CU/t, nominal 512 CU/t; does not accept heat).

<gt6ce:MultiblockScene id="gt6ce:cryo_distillation_main" />

## Assembly & Ports

- **Base layer:** 3×3 of **9** Heat Transmitter beneath the tower (accepts **CU** cold energy only; does not accept heat).
- **Tower:** solid 3×8×3 of **71** Distillation Tower Part plus the controller, resting directly on the Heat Transmitter base.
- **Controller:** centered on the front edge of the bottom tower layer (directly above the Heat Transmitter base), facing outwards.
- **Input:** bottom layer of the tower (the controller's layer).
- **Outputs:** fluid fractions output automatically from the back-center hatches on the upper 7 tower layers; solid byproducts exit from the back-center hatch on the bottom tower layer.
