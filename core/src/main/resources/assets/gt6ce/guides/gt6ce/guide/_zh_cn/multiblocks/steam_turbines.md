---
navigation:
  title: "大型蒸汽涡轮机"
  icon: "gt6ce:magnalium_steam_turbine_main_housing"
  parent: "multiblocks/index.md"
  position: 120
item_ids:
  - gt6ce:magnalium_steam_turbine_main_housing
  - gt6ce:trinitanium_steam_turbine_main_housing
  - gt6ce:graphene_steam_turbine_main_housing
  - gt6ce:vibramantium_steam_turbine_main_housing
---

# 大型蒸汽涡轮机

实心 **3×3×4** 轴向发电/动力结构，将蒸汽转化为旋转能（**RU**），每消耗 **170 L 蒸汽** 冷凝产出 **1 L 蒸馏水**。

<gt6ce:MultiblockScene id="gt6ce:magnalium_steam_turbine_main_housing" />

## 搭建

- **结构：** 实心 3×3×4 轴向结构，共 **35** 块对应致密壁板（除去主方块）。
- **主方块：** 位于任一 3×3 端面正中央，正面朝外（支持全部 6 个方向安装）。

## 输入输出端口

- **蒸汽输入：** 正面 3×3 一层接收蒸汽。
- **蒸馏水排出：** 从底层壁板泵出。
- **能量输出：** 后方正中央方块输出 **RU**。

## 规格（4 种）

| 主控 | 致密壁板 | 额定蒸汽输入 | 额定 RU 输出 |
| --- | --- | ---: | ---: |
| <gt6ce:ItemLabel id="gt6ce:magnalium_steam_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall_dense" /> | 12,288 L/t | 4,096 RU/t |
| <gt6ce:ItemLabel id="gt6ce:trinitanium_steam_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:dense_titanium_wall" /> | 24,576 L/t | 8,192 RU/t |
| <gt6ce:ItemLabel id="gt6ce:graphene_steam_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:implosion_compressor_wall" /> | 49,152 L/t | 16,384 RU/t |
| <gt6ce:ItemLabel id="gt6ce:vibramantium_steam_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:dense_adamantium_wall" /> | 393,216 L/t | 131,072 RU/t |
