---
navigation:
  title: "主基岩钻"
  icon: "gt6ce:bedrock_mining_drill_controller"
  parent: "multiblocks/index.md"
  position: 440
item_ids:
  - gt6ce:bedrock_mining_drill_controller
---

# 主基岩钻

竖直 **3×6×3** 采掘钻机（共 6 层高），用于开采基岩矿床。每个开采周期消耗 **32,768 RU** 与 **100 L**（`100 mB`）润滑油。

<gt6ce:MultiblockScene id="gt6ce:bedrock_mining_drill_controller" />

## 搭建

- **底层基床：** 钻头正下方须为 3×3 的**基岩或基岩矿石**。
- **钻头层：** 紧贴基床上方，放置 3×3 共 **9** 块基岩钻头。
- **塔体：** 上方 4 层实心 3×4×3，共 **35** 块致密钛壁板（除去主方块）。
- **主方块：** 位于塔体**顶层正中央**。

## 输入输出端口

- **润滑油输入：** 4 层塔体中除四个 RU 输入壁板外的其余致密钛壁板。
- **能量输入：** 顶层正下方一层四个正方向的侧面中央壁板接收 **RU**（1,024–4,096 RU/包，最高 32,768 RU/t）。
- **物品输出：** 从主方块向上排出。
