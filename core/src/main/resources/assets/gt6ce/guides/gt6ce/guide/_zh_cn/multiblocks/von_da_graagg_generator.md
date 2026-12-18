---
navigation:
  title: "范德格雷起电机"
  icon: "gt6ce:von_da_graagg_generator"
  parent: "multiblocks/index.md"
  position: 460
item_ids:
  - gt6ce:von_da_graagg_generator
---

# 范德格雷起电机

静电 **5×8×5** 塔式结构（`y = 0` 至 `7`，按世界坐标轴对齐），可抑制范围内（苔石除外）的敌对生物生成。输入的 **EU** 越高，防护半径越大（最高 **255** 格；最低 256 EU，推荐 2,048 EU，缓存上限 4,096 EU）。

<gt6ce:MultiblockScene id="gt6ce:von_da_graagg_generator" />

## 搭建与端口

- **基座（`y = 0..1`）：** 缺角 5×5×2 共 **41** 块致密镀锌钢壁板，主方块位于底层正中央（`y = 0`）。
- **中心柱（`y = 2..6`）：** 5 格高的 **5** 个大型铜线圈。
- **顶球（`y = 5..7`）：** 缺角 3×3×3 外壳共 **17** 块致密钢壁板包裹线圈柱顶部（含 `y = 7` 顶盖方块）。
- **能量输入：** 基座全部 41 块致密镀锌钢壁板及主方块底面均可接受 **EU** 输入。
