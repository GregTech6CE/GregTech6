---
navigation:
  title: "多方块储罐"
  icon: "gt6ce:small_stainless_steel_tank_main_valve"
  parent: "multiblocks/index.md"
  position: 10
item_ids:
  - gt6ce:wood_tank_main_valve
  - gt6ce:small_stainless_steel_tank_main_valve
  - gt6ce:small_invar_tank_main_valve
  - gt6ce:small_titanium_tank_main_valve
  - gt6ce:small_tungstensteel_tank_main_valve
  - gt6ce:small_tungsten_tank_main_valve
  - gt6ce:small_adamantium_tank_main_valve
  - gt6ce:small_dense_stainless_steel_tank_main_valve
  - gt6ce:small_dense_invar_tank_main_valve
  - gt6ce:small_dense_titanium_tank_main_valve
  - gt6ce:small_dense_tungstensteel_tank_main_valve
  - gt6ce:small_dense_tungsten_tank_main_valve
  - gt6ce:small_dense_adamantium_tank_main_valve
  - gt6ce:large_stainless_steel_tank_main_valve
  - gt6ce:large_invar_tank_main_valve
  - gt6ce:large_titanium_tank_main_valve
  - gt6ce:large_tungstensteel_tank_main_valve
  - gt6ce:large_tungsten_tank_main_valve
  - gt6ce:large_adamantium_tank_main_valve
  - gt6ce:large_dense_stainless_steel_tank_main_valve
  - gt6ce:large_dense_invar_tank_main_valve
  - gt6ce:large_dense_titanium_tank_main_valve
  - gt6ce:large_dense_tungstensteel_tank_main_valve
  - gt6ce:large_dense_tungsten_tank_main_valve
  - gt6ce:large_dense_adamantium_tank_main_valve
---

# 多方块储罐

中空流体储存结构，分为 **3×3×3**（小型，需 25 块对应壁板）和 **5×5×5**（大型，需 97 块对应壁板）两种尺寸。每个主阀门方块固定对应自己的尺寸、壁板材料、容量与流体防护等级（`1 L = 1 mB`）。所有金属储罐默认均可储存气体，下表仅列出额外的特殊流体防护。

## 小型储罐（3×3×3）

<gt6ce:MultiblockScene id="gt6ce:small_stainless_steel_tank_main_valve" />

## 大型储罐（5×5×5）

<gt6ce:MultiblockScene id="gt6ce:large_stainless_steel_tank_main_valve" />

## 搭建

- **外壳：** 小型为 **3×3×3** 中空共 **25** 块对应壁板，大型为 **5×5×5** 中空共 **97** 块对应壁板（除去主阀门）。
- **内部：** 必须保持完全中空（小型为 1 格空气，大型为 3×3×3 空气）。
- **主阀门：** 放置在任意六个面（侧面、顶面或底面）的中央，正面朝外。

## 输入输出端口

- **流体端口：** 所有壁板均允许流体输入与输出。
- **自动输出：** 当朝向不逆重力时，主阀门会自动排出流体。

## 小型储罐规格（13 种）

| 主阀门 | 所需壁板 | 容量 | 流体防护 |
| --- | --- | ---: | --- |
| <gt6ce:ItemLabel id="gt6ce:wood_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:wood_wall" /> | 432,000 L | 仅简单流体 |
| <gt6ce:ItemLabel id="gt6ce:small_stainless_steel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall" /> | 1,728,000 L | 酸 |
| <gt6ce:ItemLabel id="gt6ce:small_invar_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:invar_wall" /> | 1,728,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:small_titanium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:titanium_wall" /> | 3,456,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:small_tungstensteel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tungstensteel_wall" /> | 6,912,000 L | 魔法 |
| <gt6ce:ItemLabel id="gt6ce:small_tungsten_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tungsten_wall" /> | 6,912,000 L | 酸、魔法 |
| <gt6ce:ItemLabel id="gt6ce:small_adamantium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:adamantium_wall" /> | 110,592,000 L | 酸、等离子、魔法 |
| <gt6ce:ItemLabel id="gt6ce:small_dense_stainless_steel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall_dense" /> | 6,912,000 L | 酸 |
| <gt6ce:ItemLabel id="gt6ce:small_dense_invar_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_invar_wall" /> | 6,912,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:small_dense_titanium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_titanium_wall" /> | 13,824,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:small_dense_tungstensteel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:implosion_compressor_wall" /> | 27,648,000 L | 魔法 |
| <gt6ce:ItemLabel id="gt6ce:small_dense_tungsten_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_tungsten_wall" /> | 27,648,000 L | 酸、魔法 |
| <gt6ce:ItemLabel id="gt6ce:small_dense_adamantium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_adamantium_wall" /> | 442,368,000 L | 酸、等离子、魔法 |

## 大型储罐规格（12 种）

| 主阀门 | 所需壁板 | 容量 | 流体防护 |
| --- | --- | ---: | --- |
| <gt6ce:ItemLabel id="gt6ce:large_stainless_steel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall" /> | 8,000,000 L | 酸 |
| <gt6ce:ItemLabel id="gt6ce:large_invar_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:invar_wall" /> | 8,000,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:large_titanium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:titanium_wall" /> | 16,000,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:large_tungstensteel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tungstensteel_wall" /> | 32,000,000 L | 魔法 |
| <gt6ce:ItemLabel id="gt6ce:large_tungsten_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tungsten_wall" /> | 32,000,000 L | 酸、魔法 |
| <gt6ce:ItemLabel id="gt6ce:large_adamantium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:adamantium_wall" /> | 512,000,000 L | 酸、等离子、魔法 |
| <gt6ce:ItemLabel id="gt6ce:large_dense_stainless_steel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall_dense" /> | 32,000,000 L | 酸 |
| <gt6ce:ItemLabel id="gt6ce:large_dense_invar_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_invar_wall" /> | 32,000,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:large_dense_titanium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_titanium_wall" /> | 64,000,000 L | — |
| <gt6ce:ItemLabel id="gt6ce:large_dense_tungstensteel_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:implosion_compressor_wall" /> | 128,000,000 L | 魔法 |
| <gt6ce:ItemLabel id="gt6ce:large_dense_tungsten_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_tungsten_wall" /> | 128,000,000 L | 酸、魔法 |
| <gt6ce:ItemLabel id="gt6ce:large_dense_adamantium_tank_main_valve" /> | <gt6ce:ItemLabel id="gt6ce:dense_adamantium_wall" /> | 2,048,000,000 L | 酸、等离子、魔法 |
