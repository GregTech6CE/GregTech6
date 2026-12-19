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

Tall **3×9×3** fractionation tower powered by heat (**HU**, 1–1,024 HU/t, nominal 512 HU/t).

<gt6ce:MultiblockScene id="gt6ce:distillation_tower_main" />

## Build

- **Base layer:** 3×3 of **9** Heat Transmitter beneath the tower.
- **Tower body:** solid 3×8×3 of **71** Distillation Tower Part resting directly on the Heat Transmitter base, minus the controller.
- **Controller:** centered on the front edge of the bottom tower layer, directly above the Heat Transmitter base, facing outwards.

## Input & Output Ports

- **Heat input:** the 9 Heat Transmitter blocks on the base layer accept **HU**.
- **Input:** bottom layer of the tower (the controller's layer) accepts items and fluids.
- **Solid output:** exits automatically from the back-center hatch on the bottom tower layer.
- **Fluid output:** fractions exit automatically from the back-center hatches on the upper 7 tower layers.
