---
navigation:
  title: "大型研磨机"
  icon: "gt6ce:largeshredder_tungsten_steel"
  parent: "multiblocks/index.md"
  position: 340
item_ids:
  - gt6ce:largeshredder_tungsten_steel
---

# 大型研磨机

大批量 **5×3×5** 研磨机，使用旋转能 **RU** 驱动（512–4,096 RU/t，并行度 **64**）。

<gt6ce:MultiblockScene id="gt6ce:largeshredder_tungsten_steel" />

## 搭建与端口

- **槽体：** **56** 块钨钢壁板构成底层 5×5（减去主方块）及 `y = 1..2` 两层外圈。
- **核心（`y = 1..2`）：** 内部 3×3×2 填满 **18** 块研磨机刀片。
- **主方块：** 位于前方底层中央，正面朝外。
- **输入：** 仅顶层 3×3 的研磨机刀片（`y = 2`）接收物品与流体输入。
- **输出：** 底层（`y = 0`）钨钢壁板，主方块下方也会自动输出。
- **能量输入：** 中层左右两侧正中央的壁板（`y = 1`、`back = 2`）接收 **RU**。
