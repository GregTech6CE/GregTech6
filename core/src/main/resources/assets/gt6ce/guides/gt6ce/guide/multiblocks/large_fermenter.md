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

Bulk **5×3×5** fermentation chamber (`y = -1` to `1`) powered by heat (**HU**, 1–4,096 HU/t, nominal 512 HU/t, parallel limit **256**).

<gt6ce:MultiblockScene id="gt6ce:largefermenter_stainless_steel" />

## Assembly & Ports

- **Base layer (`y = -1`):** 5×5 of **25** Heat Transmitter (heat input).
- **Body (`y = 0..1`):** solid 5×2×5 of **49** Stainless Steel Wall plus the controller.
- **Controller:** centered on the front-bottom of the wall body (`y = 0`), facing outwards.
- **Item & fluid I/O:** all 49 walls accept item and fluid I/O. The back-center hatches auto-emit **items** from the upper layer (`y = 1`) and **fluids** from the lower layer (`y = 0`).
