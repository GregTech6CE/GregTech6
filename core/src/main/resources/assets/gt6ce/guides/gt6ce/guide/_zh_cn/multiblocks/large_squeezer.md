---
navigation:
  title: "大型榨汁机"
  icon: "gt6ce:largesqueezer_steel"
  parent: "multiblocks/index.md"
  position: 350
item_ids:
  - gt6ce:largesqueezer_steel
---

# 大型榨汁机

大批量 **5×3×5** 中空榨汁机，使用旋转能 **RU** 驱动（512–4,096 RU/t，并行度 **64**）。

<gt6ce:MultiblockScene id="gt6ce:largesqueezer_steel" />

## 搭建与端口

- **尺寸：** 5×3×5 中空 —— **65** 块钢壁板与 1 个主方块，中层（`y = 1`）内部 3×3 必须留空（空气）。
- **主方块：** 位于前方底层中央，正面朝外。
- **输入：** 顶层（`y = 2`）接收物品与流体输入。
- **输出：** 底层（`y = 0`）输出物品与流体（主方块下方也会自动输出）。
- **能量输入：** 中层左右两侧正中央的壁板（`y = 1`、`back = 2`）接收 **RU**。
