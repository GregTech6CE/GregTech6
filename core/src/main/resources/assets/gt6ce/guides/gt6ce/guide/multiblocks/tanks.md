---
navigation:
  title: "Multiblock Tanks"
  icon: "gt6ce:small_stainless_steel_tank_main_valve"
  parent: "multiblocks/index.md"
  position: 10
item_ids:
  - gt6ce:wood_tank_main_valve
  - gt6ce:small_stainless_steel_tank_main_valve
  - gt6ce:small_invar_tank_main_valve
  - gt6ce:small_titanium_tank_main_valve
  - gt6ce:small_tungstensteel_tank_main_valve
  - gt6ce:small_tungsten_tank_main_valve
  - gt6ce:small_adamantium_tank_main_valve
  - gt6ce:small_dense_stainless_steel_tank_main_valve
  - gt6ce:small_dense_invar_tank_main_valve
  - gt6ce:small_dense_titanium_tank_main_valve
  - gt6ce:small_dense_tungstensteel_tank_main_valve
  - gt6ce:small_dense_tungsten_tank_main_valve
  - gt6ce:small_dense_adamantium_tank_main_valve
  - gt6ce:large_stainless_steel_tank_main_valve
  - gt6ce:large_invar_tank_main_valve
  - gt6ce:large_titanium_tank_main_valve
  - gt6ce:large_tungstensteel_tank_main_valve
  - gt6ce:large_tungsten_tank_main_valve
  - gt6ce:large_adamantium_tank_main_valve
  - gt6ce:large_dense_stainless_steel_tank_main_valve
  - gt6ce:large_dense_invar_tank_main_valve
  - gt6ce:large_dense_titanium_tank_main_valve
  - gt6ce:large_dense_tungstensteel_tank_main_valve
  - gt6ce:large_dense_tungsten_tank_main_valve
  - gt6ce:large_dense_adamantium_tank_main_valve
---

# Multiblock Tanks

Hollow fluid storage structures available in **3×3×3** (small, 25 matching walls) and **5×5×5** (large, 97 matching walls) sizes. Each valve block is fixed to its own size, wall material, capacity, and fluid hazard rating (`1 L = 1 mB`). All metal tanks can store gases by default; the tables below list only additional special protections.

## Small Tanks (3×3×3)

<gt6ce:MultiblockScene id="gt6ce:small_stainless_steel_tank_main_valve" />

## Large Tanks (5×5×5)

<gt6ce:MultiblockScene id="gt6ce:large_stainless_steel_tank_main_valve" />

## Build

- **Shell:** hollow **3×3×3** of **25** matching walls for small tanks, or **5×5×5** of **97** matching walls for large tanks, minus the main valve.
- **Interior:** keep the interior completely empty (1 air block for small tanks, 3×3×3 air for large tanks).
- **Main valve:** centered on any of the six faces (side, top, or bottom), facing outwards.

## Input & Output Ports

- **Fluid ports:** all wall blocks allow both fluid input and fluid output.
- **Auto-output:** the main valve auto-emits fluid when the facing direction does not oppose gravity.

## Small Tank Variants (13)

| Valve | Wall | Capacity | Protections |
| --- | --- | ---: | --- |
| <gt6ce:ItemLabel id="gt6ce:wood_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:wood_wall" /> | 432,000 L | Simple fluids only |
| <gt6ce:ItemLabel id="gt6ce:small_stainless_steel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall" /> | 1,728,000 L | Acid |
| <gt6ce:ItemLabel id="gt6ce:small_invar_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:invar_wall" /> | 1,728,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:small_titanium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:titanium_wall" /> | 3,456,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:small_tungstensteel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tungstensteel_wall" /> | 6,912,000 L | Magic |
| <gt6ce:ItemLabel id="gt6ce:small_tungsten_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tungsten_wall" /> | 6,912,000 L | Acid, Magic |
| <gt6ce:ItemLabel id="gt6ce:small_adamantium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:adamantium_wall" /> | 110,592,000 L | Acid, Plasma, Magic |
| <gt6ce:ItemLabel id="gt6ce:small_dense_stainless_steel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall_dense" /> | 6,912,000 L | Acid |
| <gt6ce:ItemLabel id="gt6ce:small_dense_invar_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_invar_wall" /> | 6,912,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:small_dense_titanium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_titanium_wall" /> | 13,824,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:small_dense_tungstensteel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:implosion_compressor_wall" /> | 27,648,000 L | Magic |
| <gt6ce:ItemLabel id="gt6ce:small_dense_tungsten_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_tungsten_wall" /> | 27,648,000 L | Acid, Magic |
| <gt6ce:ItemLabel id="gt6ce:small_dense_adamantium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_adamantium_wall" /> | 442,368,000 L | Acid, Plasma, Magic |

## Large Tank Variants (12)

| Valve | Wall | Capacity | Protections |
| --- | --- | ---: | --- |
| <gt6ce:ItemLabel id="gt6ce:large_stainless_steel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall" /> | 8,000,000 L | Acid |
| <gt6ce:ItemLabel id="gt6ce:large_invar_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:invar_wall" /> | 8,000,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:large_titanium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:titanium_wall" /> | 16,000,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:large_tungstensteel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tungstensteel_wall" /> | 32,000,000 L | Magic |
| <gt6ce:ItemLabel id="gt6ce:large_tungsten_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tungsten_wall" /> | 32,000,000 L | Acid, Magic |
| <gt6ce:ItemLabel id="gt6ce:large_adamantium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:adamantium_wall" /> | 512,000,000 L | Acid, Plasma, Magic |
| <gt6ce:ItemLabel id="gt6ce:large_dense_stainless_steel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall_dense" /> | 32,000,000 L | Acid |
| <gt6ce:ItemLabel id="gt6ce:large_dense_invar_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_invar_wall" /> | 32,000,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:large_dense_titanium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_titanium_wall" /> | 64,000,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:large_dense_tungstensteel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:implosion_compressor_wall" /> | 128,000,000 L | Magic |
| <gt6ce:ItemLabel id="gt6ce:large_dense_tungsten_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_tungsten_wall" /> | 128,000,000 L | Acid, Magic |
| <gt6ce:ItemLabel id="gt6ce:large_dense_adamantium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_adamantium_wall" /> | 2,048,000,000 L | Acid, Plasma, Magic |
