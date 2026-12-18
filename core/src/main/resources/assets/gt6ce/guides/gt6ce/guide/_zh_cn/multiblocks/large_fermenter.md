---
navigation:
  title: "大型发酵室"
  icon: "gt6ce:largefermenter_stainless_steel"
  parent: "multiblocks/index.md"
  position: 300
item_ids:
  - gt6ce:largefermenter_stainless_steel
---

# 大型发酵室

大批量 **5×3×5** 发酵室（`y = -1` 至 `1`），使用热能 **HU** 驱动（1–4,096 HU/t，额定 512 HU/t，并行度 **256**）。

<gt6ce:MultiblockScene id="gt6ce:largefermenter_stainless_steel" />

## 搭建与端口

- **底座层（`y = -1`）：** 5×5 共 **25** 块热吸收装置（热能输入）。
- **室体（`y = 0..1`）：** 实心 5×2×5 共 **49** 块不锈钢壁板与 1 个主方块。
- **主方块：** 位于室体前方底层中央（`y = 0`），正面朝外。
- **物品与流体 I/O：** 全部 49 块壁板均支持物品与流体输入输出；背面中央的输出口会在上层（`y = 1`）自动输出**物品**、在下层（`y = 0`）自动输出**流体**。
