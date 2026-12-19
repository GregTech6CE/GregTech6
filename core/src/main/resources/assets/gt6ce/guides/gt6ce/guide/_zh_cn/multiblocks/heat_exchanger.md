---
navigation:
  title: "大型热交换器"
  icon: "gt6ce:heat_exchanger_main"
  parent: "multiblocks/index.md"
  position: 150
item_ids:
  - gt6ce:heat_exchanger_main
---

# 大型热交换器

紧凑的 **3×2×3** 热交换结构，将高温载热流体转化为热能 **HU**（额定 **16,384 HU/t**，效率 100%）。

<gt6ce:MultiblockScene id="gt6ce:heat_exchanger_main" />

## 搭建

- **底层：** **8** 块致密钨壁板围成 3×3 环，包围中央主方块。
- **顶层：** **8** 块热吸收装置围成 3×3 环，正中央为 **1** 块致密钨壁板。
- **主方块：** 位于底层正中央。

## 输入输出端口

- **高温流体输入：** 底层壁板。
- **冷却流体输出：** 从主方块排出。
- **热能输出：** 由顶层 8 块热吸收装置向上均分输出。
