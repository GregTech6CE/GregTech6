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

## Build

- **Bottom layer:** solid 5×5 of **24** Steel Wall around the controller.
- **Middle layer:** 5×5 hollow ring of **16** Steel Wall, keeping the 3×3 interior empty (air).
- **Top layer:** solid 5×5 of **25** Steel Wall (**65** Steel Wall total).
- **Controller:** centered on the front-bottom edge, facing outwards.

## Input & Output Ports

- **Output:** bottom layer emits item and fluid output; also auto-outputs below the controller.
- **Energy input:** the center block of each of the left and right outer side walls on the middle layer accepts **RU**.
- **Input:** top layer accepts item and fluid input.
