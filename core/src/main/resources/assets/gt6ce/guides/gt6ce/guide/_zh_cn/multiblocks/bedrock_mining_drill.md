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

竖直 **3×6×3** 采掘钻机（`y = -5` 至 `0`，按世界坐标轴对齐），用于开采基岩矿床。每个开采周期消耗 **32,768 RU** 与 **100 L**（`100 mB`）润滑油。

<gt6ce:MultiblockScene id="gt6ce:bedrock_mining_drill_controller" />

## 搭建与端口

- **底层基床（`y = -5`）：** 钻头正下方须为 3×3 的**基岩或基岩矿石**。
- **钻头层（`y = -4`）：** 3×3 共 **9** 块基岩钻头。
- **塔体（`y = -3..0`）：** 实心 3×4×3 共 **35** 块致密钛壁板，主方块位于**顶层正中央**（`y = 0`），向上输出产物。
- **能量输入（`y = -1`）：** `y = -1` 层四个正方向的侧面壁板接收 **RU**（1,024–4,096 RU/包，最高 32,768 RU/t）。
- **润滑油输入：** `y = -3..0` 层其余致密钛壁板接收润滑油。
