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

## 搭建

- **底层：** 实心 5×5，共 **24** 块钨钢壁板（除去主方块）。
- **中层：** 5×5 外圈共 **16** 块钨钢壁板，内部 3×3 填入 **9** 块研磨机刀片。
- **顶层：** 5×5 外圈共 **16** 块钨钢壁板，内部 3×3 填入 **9** 块研磨机刀片（总计 **56** 块壁板与 **18** 块刀片）。
- **主方块：** 位于前方底层中央，正面朝外。

## 输入输出端口

- **输出：** 底层钨钢壁板，主方块下方也会自动输出。
- **能量输入：** 中层左右两侧外墙正中央的壁板接收 **RU**。
- **输入：** 仅顶层 3×3 的研磨机刀片接收物品与流体输入。
