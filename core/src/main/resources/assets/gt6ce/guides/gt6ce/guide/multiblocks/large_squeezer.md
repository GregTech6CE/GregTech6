---
navigation:
  title: "Large Squeezer"
  icon: "gt6ce:largesqueezer_steel"
  parent: "multiblocks/index.md"
  position: 350
item_ids:
  - gt6ce:largesqueezer_steel
---

# Large Squeezer

Bulk **5×3×5** hollow squeezer powered by rotational energy (**RU**, 512–4,096 RU/t, parallel limit **64**).

<gt6ce:MultiblockScene id="gt6ce:largesqueezer_steel" />

## Assembly & Ports

- **Size:** 5×3×5 hollow — **65** Steel Wall plus the controller, with the 3×3 interior on the middle layer (`y = 1`) kept empty (air).
- **Controller:** centered on the front-bottom edge, facing outwards.
- **Input:** top layer (`y = 2`) accepts item and fluid input.
- **Output:** bottom layer (`y = 0`) emits item and fluid output (auto-outputs below controller).
- **Energy input:** left-center and right-center side walls on the middle layer (`y = 1`, `back = 2`) accept **RU**.
