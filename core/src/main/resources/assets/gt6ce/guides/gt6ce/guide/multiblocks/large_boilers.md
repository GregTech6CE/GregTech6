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

High-output **3×4×3** steam generators. Converts **80 HU + 1 L water** into **160 L steam** (`1 L = 1 mB`). Using ordinary water causes calcification over time; distilled water avoids efficiency loss.

<gt6ce:MultiblockScene id="gt6ce:stainless_steel_boiler_main_barometer" />

## Build

- **Base layer:** 3×3 of **9** Heat Transmitter beneath the boiler body.
- **Boiler body:** 3×3×3 hollow shell of **25** matching dense walls resting directly on the base (minus the controller), keeping the single center block empty (air).
- **Controller:** centered on the front-bottom edge of the boiler body, directly above the Heat Transmitter base, facing outwards.

## Input & Output Ports

- **Heat input:** the 9 Heat Transmitter blocks on the base layer accept **HU**.
- **Water input:** bottom layer of the boiler walls (the controller's layer).
- **Steam output:** middle and top layers of the boiler walls.

## Variants (5)

| Controller | Dense Wall | Rated Heat In | Steam Out |
| --- | --- | ---: | ---: |
| <gt6ce:ItemLabel id="gt6ce:stainless_steel_boiler_main_barometer" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall_dense" /> | 4,096 HU/t | 8,192 L/t |
| <gt6ce:ItemLabel id="gt6ce:invar_boiler_main_barometer" /> | <gt6ce:ItemLabel id="gt6ce:dense_invar_wall" /> | 4,096 HU/t | 8,192 L/t |
| <gt6ce:ItemLabel id="gt6ce:titanium_boiler_main_barometer" /> | <gt6ce:ItemLabel id="gt6ce:dense_titanium_wall" /> | 8,192 HU/t | 16,384 L/t |
| <gt6ce:ItemLabel id="gt6ce:tungstensteel_boiler_main_barometer" /> | <gt6ce:ItemLabel id="gt6ce:implosion_compressor_wall" /> | 16,384 HU/t | 32,768 L/t |
| <gt6ce:ItemLabel id="gt6ce:adamantium_boiler_main_barometer" /> | <gt6ce:ItemLabel id="gt6ce:dense_adamantium_wall" /> | 131,072 HU/t | 262,144 L/t |
