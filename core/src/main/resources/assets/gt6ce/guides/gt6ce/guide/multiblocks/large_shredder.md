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

## Assembly & Ports

- **Basin:** **56** Tungstensteel Wall forming the 5×5 base (minus controller) and outer rings of layers `y = 1..2`.
- **Core (`y = 1..2`):** **18** Shredder Blades filling the 3×3×2 interior.
- **Controller:** centered on the front-bottom edge, facing outwards.
- **Input:** top 3×3 of Shredder Blades (`y = 2`) accepts item and fluid input.
- **Output:** bottom layer (`y = 0`) of Tungstensteel Wall, plus auto-output below controller.
- **Energy input:** left-center and right-center side walls on the middle layer (`y = 1`, `back = 2`) accept **RU**.
