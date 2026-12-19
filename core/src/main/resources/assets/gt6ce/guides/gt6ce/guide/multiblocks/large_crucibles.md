---
navigation:
  title: "Large Crucibles"
  icon: "gt6ce:large_steel_crucible"
  parent: "multiblocks/index.md"
  position: 30
item_ids:
  - gt6ce:large_steel_crucible
  - gt6ce:large_invar_crucible
  - gt6ce:large_stainless_steel_crucible
  - gt6ce:large_titanium_crucible
  - gt6ce:large_tungstensteel_crucible
  - gt6ce:large_tungsten_crucible
  - gt6ce:large_tantalum_hafnium_carbide_crucible
  - gt6ce:large_adamantium_crucible
---

# Large Crucibles

Open-top **3×3×3** hollow smelting vessels for high-volume melting and alloying. All variants share a **100 U** hull thermal mass and **432 U** internal capacity.

<gt6ce:MultiblockScene id="gt6ce:large_steel_crucible" />

## Build

- **Bottom layer:** 3×3 ring of **8** matching walls surrounding the controller.
- **Middle layer:** 3×3 hollow ring of **8** matching walls, keeping the center block empty (air).
- **Top layer:** 3×3 hollow ring of **8** matching walls, keeping the center block empty (**24** walls total, open-top).
- **Controller:** placed in the center of the bottom layer.

## Input & Output Ports

- **Energy input:** bottom-layer walls accept **HU**, **KU**, and **CU**; supplying **KU** acts as an air blast for steelmaking.
- **Casting access:** middle-layer walls act as crucible walls for molds and faucets.
- **Item & fluid ports:** top-layer walls accept item input only (items cannot be extracted) and fluid input/output.

## Variants (8)

| Controller | Wall | Acid-Proof |
| --- | --- | :---: |
| <gt6ce:ItemLabel id="gt6ce:large_steel_crucible" /> | <gt6ce:ItemLabel id="gt6ce:steel_wall" /> | No |
| <gt6ce:ItemLabel id="gt6ce:large_invar_crucible" /> | <gt6ce:ItemLabel id="gt6ce:invar_wall" /> | No |
| <gt6ce:ItemLabel id="gt6ce:large_stainless_steel_crucible" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall" /> | Yes |
| <gt6ce:ItemLabel id="gt6ce:large_titanium_crucible" /> | <gt6ce:ItemLabel id="gt6ce:titanium_wall" /> | No |
| <gt6ce:ItemLabel id="gt6ce:large_tungstensteel_crucible" /> | <gt6ce:ItemLabel id="gt6ce:tungstensteel_wall" /> | No |
| <gt6ce:ItemLabel id="gt6ce:large_tungsten_crucible" /> | <gt6ce:ItemLabel id="gt6ce:tungsten_wall" /> | Yes |
| <gt6ce:ItemLabel id="gt6ce:large_tantalum_hafnium_carbide_crucible" /> | <gt6ce:ItemLabel id="gt6ce:tantalum_hafnium_carbide_wall" /> | No |
| <gt6ce:ItemLabel id="gt6ce:large_adamantium_crucible" /> | <gt6ce:ItemLabel id="gt6ce:adamantium_wall" /> | Yes |
