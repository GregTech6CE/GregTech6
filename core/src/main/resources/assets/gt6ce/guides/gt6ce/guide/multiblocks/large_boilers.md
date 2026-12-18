---
navigation:
  title: "Large Boilers"
  icon: "gt6ce:stainless_steel_boiler_main_barometer"
  parent: "multiblocks/index.md"
  position: 110
item_ids:
  - gt6ce:stainless_steel_boiler_main_barometer
  - gt6ce:invar_boiler_main_barometer
  - gt6ce:titanium_boiler_main_barometer
  - gt6ce:tungstensteel_boiler_main_barometer
  - gt6ce:adamantium_boiler_main_barometer
---

# Large Boilers

High-output **3×4×3** steam generators (`y = -1` to `2`). Converts **80 HU + 1 L water** into **160 L steam** (`1 L = 1 mB`). Using ordinary water causes calcification over time; distilled water avoids efficiency loss.

<gt6ce:MultiblockScene id="gt6ce:stainless_steel_boiler_main_barometer" />

## Assembly & Ports

- **Base layer (`y = -1`):** 3×3 of **9** Heat Transmitter (heat input).
- **Body (`y = 0..2`):** 3×3×3 hollow of **25** matching dense walls, with the single center cell at `y = 1` kept empty (air).
- **Controller:** centered on the front-bottom of the boiler body (`y = 0`), facing outwards.
- **Water input:** bottom layer of the boiler walls (`y = 0`).
- **Steam output:** middle and top layers of the boiler walls (`y = 1..2`).

## Variants (5)

| | Controller | Dense Wall | Rated Heat In | Steam Out |
| --- | --- | --- | ---: | ---: |
| <ItemImage id="gt6ce:stainless_steel_boiler_main_barometer" scale="0.75" /> | Stainless Steel Boiler Main Barometer | Dense Stainless Steel Wall | 4,096 HU/t | 8,192 L/t |
| <ItemImage id="gt6ce:invar_boiler_main_barometer" scale="0.75" /> | Invar Boiler Main Barometer | Dense Invar Wall | 4,096 HU/t | 8,192 L/t |
| <ItemImage id="gt6ce:titanium_boiler_main_barometer" scale="0.75" /> | Titanium Boiler Main Barometer | Dense Titanium Wall | 8,192 HU/t | 16,384 L/t |
| <ItemImage id="gt6ce:tungstensteel_boiler_main_barometer" scale="0.75" /> | Tungstensteel Boiler Main Barometer | Dense Tungstensteel Wall | 16,384 HU/t | 32,768 L/t |
| <ItemImage id="gt6ce:adamantium_boiler_main_barometer" scale="0.75" /> | Adamantium Boiler Main Barometer | Dense Adamantium Wall | 131,072 HU/t | 262,144 L/t |
