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

Upright **3×6×3** drill (`y = -5` to `0`, world-axis aligned) that extracts resources from bedrock ore deposits. Each mining cycle consumes **32,768 RU** and **100 L** (`100 mB`) lubricant.

<gt6ce:MultiblockScene id="gt6ce:bedrock_mining_drill_controller" />

## Assembly & Ports

- **Floor (`y = -5`):** 3×3 of **bedrock or bedrock ore** beneath the drill heads.
- **Drill head (`y = -4`):** 3×3 of **9** Bedrock Mining Drill Head.
- **Tower (`y = -3..0`):** solid 3×4×3 of **35** Dense Titanium Wall with the controller at the **top center** (`y = 0`), outputting items upwards.
- **Energy input (`y = -1`):** the 4 cardinal side walls on `y = -1` accept **RU** (1,024–4,096 RU/packet, up to 32,768 RU/t).
- **Lubricant input:** remaining Dense Titanium Wall blocks on `y = -3..0` accept lubricant.
