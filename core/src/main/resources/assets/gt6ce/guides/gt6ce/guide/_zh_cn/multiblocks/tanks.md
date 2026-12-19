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

中空流体储存结构，分为 **3×3×3**（小型，需 25 块对应壁板）和 **5×5×5**（大型，需 97 块对应壁板）两种尺寸。每个主阀门方块固定对应自己的尺寸、壁板材料、容量与流体防护等级（`1 L = 1 mB`）。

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
| <gt6ce:ItemLabel id="gt6ce:wood_tank_main_valve" /> | 木壁板 | 432,000 L | 仅普通流体 |
| <gt6ce:ItemLabel id="gt6ce:small_stainless_steel_tank_main_valve" /> | 不锈钢壁板 | 1,728,000 L | 气体、酸 |
| <gt6ce:ItemLabel id="gt6ce:small_invar_tank_main_valve" /> | 殷钢壁板 | 1,728,000 L | 气体 |
| <gt6ce:ItemLabel id="gt6ce:small_titanium_tank_main_valve" /> | 钛壁板 | 3,456,000 L | 气体 |
| <gt6ce:ItemLabel id="gt6ce:small_tungstensteel_tank_main_valve" /> | 钨钢壁板 | 6,912,000 L | 气体、魔法 |
| <gt6ce:ItemLabel id="gt6ce:small_tungsten_tank_main_valve" /> | 钨壁板 | 6,912,000 L | 气体、酸、魔法 |
| <gt6ce:ItemLabel id="gt6ce:small_adamantium_tank_main_valve" /> | 艾德曼合金壁板 | 110,592,000 L | 气体、酸、等离子、魔法 |
| <gt6ce:ItemLabel id="gt6ce:small_dense_stainless_steel_tank_main_valve" /> | 致密不锈钢壁板 | 6,912,000 L | 气体、酸 |
| <gt6ce:ItemLabel id="gt6ce:small_dense_invar_tank_main_valve" /> | 致密殷钢壁板 | 6,912,000 L | 气体 |
| <gt6ce:ItemLabel id="gt6ce:small_dense_titanium_tank_main_valve" /> | 致密钛壁板 | 13,824,000 L | 气体 |
| <gt6ce:ItemLabel id="gt6ce:small_dense_tungstensteel_tank_main_valve" /> | 致密钨钢壁板 | 27,648,000 L | 气体、魔法 |
| <gt6ce:ItemLabel id="gt6ce:small_dense_tungsten_tank_main_valve" /> | 致密钨壁板 | 27,648,000 L | 气体、酸、魔法 |
| <gt6ce:ItemLabel id="gt6ce:small_dense_adamantium_tank_main_valve" /> | 致密艾德曼合金壁板 | 442,368,000 L | 气体、酸、等离子、魔法 |

## 大型储罐规格（12 种）

| 主阀门 | 所需壁板 | 容量 | 流体防护 |
| --- | --- | ---: | --- |
| <gt6ce:ItemLabel id="gt6ce:large_stainless_steel_tank_main_valve" /> | 不锈钢壁板 | 8,000,000 L | 气体、酸 |
| <gt6ce:ItemLabel id="gt6ce:large_invar_tank_main_valve" /> | 殷钢壁板 | 8,000,000 L | 气体 |
| <gt6ce:ItemLabel id="gt6ce:large_titanium_tank_main_valve" /> | 钛壁板 | 16,000,000 L | 气体 |
| <gt6ce:ItemLabel id="gt6ce:large_tungstensteel_tank_main_valve" /> | 钨钢壁板 | 32,000,000 L | 气体、魔法 |
| <gt6ce:ItemLabel id="gt6ce:large_tungsten_tank_main_valve" /> | 钨壁板 | 32,000,000 L | 气体、酸、魔法 |
| <gt6ce:ItemLabel id="gt6ce:large_adamantium_tank_main_valve" /> | 艾德曼合金壁板 | 512,000,000 L | 气体、酸、等离子、魔法 |
| <gt6ce:ItemLabel id="gt6ce:large_dense_stainless_steel_tank_main_valve" /> | 致密不锈钢壁板 | 32,000,000 L | 气体、酸 |
| <gt6ce:ItemLabel id="gt6ce:large_dense_invar_tank_main_valve" /> | 致密殷钢壁板 | 32,000,000 L | 气体 |
| <gt6ce:ItemLabel id="gt6ce:large_dense_titanium_tank_main_valve" /> | 致密钛壁板 | 64,000,000 L | 气体 |
| <gt6ce:ItemLabel id="gt6ce:large_dense_tungstensteel_tank_main_valve" /> | 致密钨钢壁板 | 128,000,000 L | 气体、魔法 |
| <gt6ce:ItemLabel id="gt6ce:large_dense_tungsten_tank_main_valve" /> | 致密钨壁板 | 128,000,000 L | 气体、酸、魔法 |
| <gt6ce:ItemLabel id="gt6ce:large_dense_adamantium_tank_main_valve" /> | 致密艾德曼合金壁板 | 2,048,000,000 L | 气体、酸、等离子、魔法 |
