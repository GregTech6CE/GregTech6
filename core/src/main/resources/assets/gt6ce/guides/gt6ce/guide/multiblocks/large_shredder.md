---
navigation:
  title: "Large Shredder"
  icon: "gt6ce:largeshredder_tungsten_steel"
  parent: "multiblocks/index.md"
  position: 340
item_ids:
  - gt6ce:largeshredder_tungsten_steel
---

# Large Shredder

Bulk **5×3×5** shredder powered by rotational energy (**RU**, 512–4,096 RU/t, parallel limit **64**).

<gt6ce:MultiblockScene id="gt6ce:largeshredder_tungsten_steel" />

## Build

- **Bottom layer:** solid 5×5 of **24** Tungstensteel Wall around the controller.
- **Middle layer:** 5×5 outer ring of **16** Tungstensteel Wall surrounding a 3×3 of **9** Shredder Blades.
- **Top layer:** 5×5 outer ring of **16** Tungstensteel Wall surrounding a 3×3 of **9** Shredder Blades (**56** walls and **18** blades total).
- **Controller:** centered on the front-bottom edge, facing outwards.

## Input & Output Ports

- **Output:** bottom layer of Tungstensteel Wall, plus auto-output below the controller.
- **Energy input:** the center block of each of the left and right outer side walls on the middle layer accepts **RU**.
- **Input:** top 3×3 of Shredder Blades accepts item and fluid input.
