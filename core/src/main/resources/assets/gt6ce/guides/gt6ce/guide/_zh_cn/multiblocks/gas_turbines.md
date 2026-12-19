---
navigation:
  title: "大型燃气涡轮机"
  icon: "gt6ce:magnalium_gas_turbine_main_housing"
  parent: "multiblocks/index.md"
  position: 130
item_ids:
  - gt6ce:magnalium_gas_turbine_main_housing
  - gt6ce:trinitanium_gas_turbine_main_housing
  - gt6ce:graphene_gas_turbine_main_housing
  - gt6ce:vibramantium_gas_turbine_main_housing
---

# 大型燃气涡轮机

实心 **3×3×4** 轴向涡轮结构，燃烧气体燃料产生旋转能（**RU**）。

<gt6ce:MultiblockScene id="gt6ce:magnalium_gas_turbine_main_housing" />

## 搭建

- **结构：** 实心 3×3×4 轴向结构，共 **35** 块对应致密壁板（除去主方块）。
- **主方块：** 位于任一 3×3 端面正中央，正面朝外（支持全部 6 个方向安装）。

## 输入输出端口

- **燃料输入：** 正面 3×3 一层输入气体燃料。
- **废气排出：** 从底层排出，**所有废气储槽均须保持畅通**。
- **能量输出：** 后方正中央方块输出 **RU**。

## 说明

- **手动停机：** 潜行空手右键主方块可切换停机状态。

## 规格（4 种）

| 主控 | 致密壁板 | 燃料输入（等效） | 额定 RU 输出 |
| --- | --- | ---: | ---: |
| <gt6ce:ItemLabel id="gt6ce:magnalium_gas_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall_dense" /> | 6,144 HU/t | 4,096 RU/t |
| <gt6ce:ItemLabel id="gt6ce:trinitanium_gas_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:dense_titanium_wall" /> | 12,288 HU/t | 8,192 RU/t |
| <gt6ce:ItemLabel id="gt6ce:graphene_gas_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:implosion_compressor_wall" /> | 24,576 HU/t | 16,384 RU/t |
| <gt6ce:ItemLabel id="gt6ce:vibramantium_gas_turbine_main_housing" /> | <gt6ce:ItemLabel id="gt6ce:dense_adamantium_wall" /> | 196,608 HU/t | 131,072 RU/t |
