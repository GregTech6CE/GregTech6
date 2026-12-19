---
navigation:
  title: "焦炉"
  icon: "gt6ce:coke_oven_main"
  parent: "multiblocks/index.md"
  position: 20
item_ids:
  - gt6ce:coke_oven_main
---

# 焦炉

前期用于炼制焦煤、木炭与杂酚油的 **3×3×3** 中空结构。

<gt6ce:MultiblockScene id="gt6ce:coke_oven_main" />

## 搭建

- **结构：** 3×3×3 中空外壳，共 **25** 块耐火砖（除去主方块），正中心 1 格必须留空（空气）。
- **主方块：** 放置在任意侧面中央，正面朝外。

## 输入输出端口

- **物品与流体端口：** 全部 25 块耐火砖均支持物品与流体输入输出（不接收也不输出外部能量）。

## 运行说明

- **运行机制：** 使用时间能（**TU**），并行度 **16**，点火窗口为 40 tick。
