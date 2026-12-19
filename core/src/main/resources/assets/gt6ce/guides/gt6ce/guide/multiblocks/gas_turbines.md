---
navigation:
  title: "Large Gas Turbines"
  icon: "gt6ce:magnalium_gas_turbine_main_housing"
  parent: "multiblocks/index.md"
  position: 130
item_ids:
  - gt6ce:magnalium_gas_turbine_main_housing
  - gt6ce:trinitanium_gas_turbine_main_housing
  - gt6ce:graphene_gas_turbine_main_housing
  - gt6ce:vibramantium_gas_turbine_main_housing
---

# Large Gas Turbines

Solid **3×3×4** axial turbines burning gaseous fuels to produce rotational energy (**RU**).

<gt6ce:MultiblockScene id="gt6ce:magnalium_gas_turbine_main_housing" />

## Build

- **Structure:** solid 3×3×4 axial block of **35** matching dense walls around the controller.
- **Controller:** centered on either 3×3 end face, facing outwards (supports all 6 axis orientations).

## Input & Output Ports

- **Fuel input:** front 3×3 layer accepts gaseous fuel.
- **Exhaust output:** drain from the bottom layer; **keep every exhaust tank drained** or the turbine stops.
- **Energy output:** emits **RU** from the rear center block.

## Notes

- **Manual stop:** sneak-right-click the controller with an empty hand to toggle stop.

## Variants (4)

| Controller | Dense Wall | Fuel Input (equiv.) | Rated RU Out |
| --- | --- | ---: | ---: |
| <gt6ce:ItemLabel id="gt6ce:magnalium_gas_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall_dense" /> | 6,144 HU/t | 4,096 RU/t |
| <gt6ce:ItemLabel id="gt6ce:trinitanium_gas_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:dense_titanium_wall" /> | 12,288 HU/t | 8,192 RU/t |
| <gt6ce:ItemLabel id="gt6ce:graphene_gas_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:implosion_compressor_wall" /> | 24,576 HU/t | 16,384 RU/t |
| <gt6ce:ItemLabel id="gt6ce:vibramantium_gas_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:dense_adamantium_wall" /> | 196,608 HU/t | 131,072 RU/t |
