---
navigation:
  title: "Large Fermenter"
  icon: "gt6ce:largefermenter_stainless_steel"
  parent: "multiblocks/index.md"
  position: 300
item_ids:
  - gt6ce:largefermenter_stainless_steel
---

# Large Fermenter

Bulk **5×3×5** fermentation chamber powered by heat (**HU**, 1–4,096 HU/t, nominal 512 HU/t, parallel limit **256**).

<gt6ce:MultiblockScene id="gt6ce:largefermenter_stainless_steel" />

## Build

- **Base layer:** 5×5 of **25** Heat Transmitter beneath the chamber.
- **Chamber body:** solid 5×2×5 of **49** Stainless Steel Wall resting directly on the base, minus the controller.
- **Controller:** centered on the front-bottom edge of the wall body, directly above the Heat Transmitter base, facing outwards.

## Input & Output Ports

- **Heat input:** the 25 Heat Transmitter blocks on the base layer accept **HU**.
- **Item & fluid ports:** all 49 walls accept item and fluid input/output.
- **Auto-output:** the back-center hatch on the lower body layer (the controller's layer) emits **fluids**, and the back-center hatch on the top layer emits **items**.
