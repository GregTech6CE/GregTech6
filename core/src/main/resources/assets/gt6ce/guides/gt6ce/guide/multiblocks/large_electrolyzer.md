---
navigation:
  title: "Large Electrolyzer"
  icon: "gt6ce:largeelectrolyzer_stainless_steel"
  parent: "multiblocks/index.md"
  position: 250
item_ids:
  - gt6ce:largeelectrolyzer_stainless_steel
---

# Large Electrolyzer

High-throughput **3×2×3** electrolyzer powered by electrical energy (**EU**, 512–4,096 EU/t, parallel limit **16**).

<gt6ce:MultiblockScene id="gt6ce:largeelectrolyzer_stainless_steel" />

## Assembly & Ports

- **Size:** solid 3×2×3 — **17** Electrolyzer Part plus the controller.
- **Controller:** centered on the front-bottom edge, facing outwards.
- **Bottom layer (`y = 0`):** item, fluid, and **EU** input (also checks **EU** from below the bottom center).
- **Top layer (`y = 1`):** item and fluid output (also auto-outputs below controller).
