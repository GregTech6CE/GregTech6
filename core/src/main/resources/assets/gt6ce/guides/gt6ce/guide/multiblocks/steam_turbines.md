---
navigation:
  title: "Large Steam Turbines"
  icon: "gt6ce:magnalium_steam_turbine_main_housing"
  parent: "multiblocks/index.md"
  position: 120
item_ids:
  - gt6ce:magnalium_steam_turbine_main_housing
  - gt6ce:trinitanium_steam_turbine_main_housing
  - gt6ce:graphene_steam_turbine_main_housing
  - gt6ce:vibramantium_steam_turbine_main_housing
---

# Large Steam Turbines

Solid **3×3×4** axial generators that convert steam into rotational energy (**RU**) and condense **1 L Distilled Water** per **170 L Steam**.

<gt6ce:MultiblockScene id="gt6ce:magnalium_steam_turbine_main_housing" />

## Build

- **Structure:** solid 3×3×4 axial block of **35** matching dense walls around the controller.
- **Controller:** centered on either 3×3 end face, facing outwards (supports all 6 axis orientations).

## Input & Output Ports

- **Steam input:** front 3×3 layer accepts steam.
- **Distilled water output:** drain from the bottom layer.
- **Energy output:** emits **RU** from the rear center block.

## Variants (4)

| Controller | Dense Wall | Rated Steam In | Rated RU Out |
| --- | --- | ---: | ---: |
| <gt6ce:ItemLabel id="gt6ce:magnalium_steam_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall_dense" /> | 12,288 L/t | 4,096 RU/t |
| <gt6ce:ItemLabel id="gt6ce:trinitanium_steam_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:dense_titanium_wall" /> | 24,576 L/t | 8,192 RU/t |
| <gt6ce:ItemLabel id="gt6ce:graphene_steam_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:implosion_compressor_wall" /> | 49,152 L/t | 16,384 RU/t |
| <gt6ce:ItemLabel id="gt6ce:vibramantium_steam_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:dense_adamantium_wall" /> | 393,216 L/t | 131,072 RU/t |
