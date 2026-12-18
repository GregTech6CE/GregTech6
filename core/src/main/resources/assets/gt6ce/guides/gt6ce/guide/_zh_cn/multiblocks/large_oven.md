---
navigation:
  title: "大型电炉"
  icon: "gt6ce:largeoven_invar"
  parent: "multiblocks/index.md"
  position: 310
item_ids:
  - gt6ce:largeoven_invar
---

# 大型电炉

高速 **3×3×3** 中空电炉，使用电能 **EU** 驱动（512–4,096 EU/t，并行度 **64**）。

<gt6ce:MultiblockScene id="gt6ce:largeoven_invar" />

## 搭建与端口

- **底层与顶层（`y = 0, 2`）：** 共 **17** 块殷钢壁板，主方块位于前方底层中央，正面朝外。
- **中层（`y = 1`）：** **8** 个线圈围成 3×3 中空环，正中心 1 格必须留空（空气）。
- **线圈约束：** 每个线圈位置可使用大型镍铬合金线圈或大型碳化硅线圈，**但全部 8 个线圈必须为同一种方块，禁止混用**。
- **端口：** 殷钢壁板支持物品、流体与 **EU** 输入输出（主方块下方自动输出）；线圈不接受任何输入输出。
