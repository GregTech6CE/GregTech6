---
navigation:
  title: "大型洗矿厂"
  icon: "gt6ce:largesluice_titanium"
  parent: "multiblocks/index.md"
  position: 320
item_ids:
  - gt6ce:largesluice_titanium
---

# 大型洗矿厂

大批量 **3×3×7** 选矿洗矿厂，使用旋转能 **RU** 驱动（512–4,096 RU/t，并行度 **64**）。

<gt6ce:MultiblockScene id="gt6ce:largesluice_titanium" />

## 搭建与端口

- **底层与中层（`y = 0..1`）：** 两层 3×7 共 **41** 块钛壁板与 1 个主方块。
- **顶层（`y = 2`）：** 3×7 共 **21** 块洗矿厂部件。
- **主方块：** 位于较窄一侧的前方底层中央（`y = 0`），正面朝外。
- **输入：** 仅顶层最远端的 3 块洗矿厂部件（`y = 2`、`back = 6`）接收物品与流体输入。
- **输出：** 底层最前端主方块两侧的 2 块钛壁板（`y = 0`、`back = 0`），主方块下方也会自动输出。
- **能量输入：** 中层靠近远端的左右两侧各 1 块壁板（`y = 1`、`back = 5`）接收 **RU**。
