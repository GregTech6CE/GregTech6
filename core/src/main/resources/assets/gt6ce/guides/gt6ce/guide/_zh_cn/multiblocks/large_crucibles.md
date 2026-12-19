---
navigation:
  title: "大型坩埚"
  icon: "gt6ce:large_steel_crucible"
  parent: "multiblocks/index.md"
  position: 30
item_ids:
  - gt6ce:large_steel_crucible
  - gt6ce:large_invar_crucible
  - gt6ce:large_stainless_steel_crucible
  - gt6ce:large_titanium_crucible
  - gt6ce:large_tungstensteel_crucible
  - gt6ce:large_tungsten_crucible
  - gt6ce:large_tantalum_hafnium_carbide_crucible
  - gt6ce:large_adamantium_crucible
---

# 大型坩埚

用于大批量熔炼与合金冶炼的顶部开口 **3×3×3** 中空容器。全部等级的炉体热质量均为 **100 U**，内部容量均为 **432 U**。

<gt6ce:MultiblockScene id="gt6ce:large_steel_crucible" />

## 搭建

- **底层：** **8** 块对应材料壁板围成 3×3 环，包围中央主方块。
- **中层：** **8** 块对应材料壁板围成 3×3 中空环，正中心留空（空气）。
- **顶层：** **8** 块对应材料壁板围成 3×3 中空环，正中心留空（共 **24** 块壁板，顶部开口）。
- **主方块：** 位于底层正中央。

## 输入输出端口

- **能量输入：** 底层壁板接收 **HU**、**KU** 与 **CU**；输入 **KU** 可提供炼钢所需的空气鼓风。
- **浇铸接口：** 中层壁板作为坩埚侧壁，可用于连接模具与龙头浇铸。
- **物品与流体端口：** 顶层壁板仅支持物品输入（无法导出物品），流体支持输入与输出。

## 规格（8 种）

| 主控 | 所需壁板 | 耐酸 |
| --- | --- | :---: |
| <gt6ce:ItemLabel id="gt6ce:large_steel_crucible" /> | <gt6ce:ItemLabel id="gt6ce:steel_wall" /> | 否 |
| <gt6ce:ItemLabel id="gt6ce:large_invar_crucible" /> | <gt6ce:ItemLabel id="gt6ce:invar_wall" /> | 否 |
| <gt6ce:ItemLabel id="gt6ce:large_stainless_steel_crucible" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall" /> | 是 |
| <gt6ce:ItemLabel id="gt6ce:large_titanium_crucible" /> | <gt6ce:ItemLabel id="gt6ce:titanium_wall" /> | 否 |
| <gt6ce:ItemLabel id="gt6ce:large_tungstensteel_crucible" /> | <gt6ce:ItemLabel id="gt6ce:tungstensteel_wall" /> | 否 |
| <gt6ce:ItemLabel id="gt6ce:large_tungsten_crucible" /> | <gt6ce:ItemLabel id="gt6ce:tungsten_wall" /> | 是 |
| <gt6ce:ItemLabel id="gt6ce:large_tantalum_hafnium_carbide_crucible" /> | <gt6ce:ItemLabel id="gt6ce:tantalum_hafnium_carbide_wall" /> | 否 |
| <gt6ce:ItemLabel id="gt6ce:large_adamantium_crucible" /> | <gt6ce:ItemLabel id="gt6ce:adamantium_wall" /> | 是 |
