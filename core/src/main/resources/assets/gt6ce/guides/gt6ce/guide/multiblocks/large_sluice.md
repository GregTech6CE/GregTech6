---
navigation:
  title: "Large Sluice"
  icon: "gt6ce:largesluice_titanium"
  parent: "multiblocks/index.md"
  position: 320
item_ids:
  - gt6ce:largesluice_titanium
---

# Large Sluice

Bulk **3×3×7** ore-washing sluice powered by rotational energy (**RU**, 512–4,096 RU/t, parallel limit **64**).

<gt6ce:MultiblockScene id="gt6ce:largesluice_titanium" />

## Assembly & Ports

- **Bottom & middle layers (`y = 0..1`):** two 3×7 layers of **41** Titanium Wall plus the controller.
- **Top layer (`y = 2`):** 3×7 layer of **21** Sluice Part.
- **Controller:** centered on the narrow front-bottom edge (`y = 0`), facing outwards.
- **Input:** the 3 Sluice Part at the top of the far end (`y = 2`, `back = 6`).
- **Output:** the 2 Titanium Wall flanking the controller at the bottom front (`y = 0`, `back = 0`), plus auto-output below controller.
- **Energy input:** the two side walls on the middle layer near the far end (`y = 1`, `back = 5`, left and right) accept **RU**.
