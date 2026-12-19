---
navigation:
  title: "Bedrock Mining Drill Controller"
  icon: "gt6ce:bedrock_mining_drill_controller"
  parent: "multiblocks/index.md"
  position: 440
item_ids:
  - gt6ce:bedrock_mining_drill_controller
---

# Bedrock Mining Drill Controller

Upright **3×6×3** drill (6 layers tall) that extracts resources from bedrock ore deposits. Each mining cycle consumes **32,768 RU** and **100 L** (`100 mB`) lubricant.

<gt6ce:MultiblockScene id="gt6ce:bedrock_mining_drill_controller" />

## Build

- **Bottom floor:** 3×3 of **bedrock or bedrock ore** beneath the drill heads.
- **Drill head layer:** 3×3 of **9** Bedrock Mining Drill Head directly above the floor.
- **Tower:** solid 3×4×3 of **35** Dense Titanium Wall forming the top 4 layers around the controller.
- **Controller:** placed at the **top center** of the tower.

## Input & Output Ports

- **Lubricant input:** all Dense Titanium Wall blocks in the 4-layer tower except the four RU input walls.
- **Energy input:** the 4 center side walls on the layer directly below the top accept **RU** (1,024–4,096 RU/packet, up to 32,768 RU/t).
- **Item output:** exits upwards from the controller.
