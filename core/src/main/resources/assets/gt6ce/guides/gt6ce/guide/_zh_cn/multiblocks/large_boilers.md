---
navigation:
  title: "大型锅炉"
  icon: "gt6ce:stainless_steel_boiler_main_barometer"
  parent: "multiblocks/index.md"
  position: 110
item_ids:
  - gt6ce:stainless_steel_boiler_main_barometer
  - gt6ce:invar_boiler_main_barometer
  - gt6ce:titanium_boiler_main_barometer
  - gt6ce:tungstensteel_boiler_main_barometer
  - gt6ce:adamantium_boiler_main_barometer
---

# 大型锅炉

高产量 **3×4×3** 蒸汽发生结构。按 **80 HU + 1 L 水** 转化为 **160 L 蒸汽**（`1 L = 1 mB`）。使用普通水会随运行产生水垢降低效率，建议使用蒸馏水。

<gt6ce:MultiblockScene id="gt6ce:stainless_steel_boiler_main_barometer" />

## 搭建

- **底座层：** 炉体正下方 3×3 共 **9** 块热吸收装置。
- **炉体：** 底座正上方 3×3×3 中空外壳，共 **25** 块对应致密壁板（除去主方块），正中心 1 格必须留空（空气）。
- **主方块：** 位于炉体底层前方中央，紧贴热吸收装置底座上方，正面朝外。

## 输入输出端口

- **热能输入：** 底座层 9 块热吸收装置接收 **HU**。
- **进水：** 炉体底层壁板（主方块所在层）。
- **出蒸汽：** 炉体中层与顶层壁板。

## 规格（5 种）

| 主控 | 致密壁板 | 额定输入热能 | 蒸汽输出 |
| --- | --- | ---: | ---: |
| <gt6ce:ItemLabel id="gt6ce:stainless_steel_boiler_main_barometer" /> | <gt6ce:ItemLabel id="gt6ce:tank_wall_dense" /> | 4,096 HU/t | 8,192 L/t |
| <gt6ce:ItemLabel id="gt6ce:invar_boiler_main_barometer" /> | <gt6ce:ItemLabel id="gt6ce:dense_invar_wall" /> | 4,096 HU/t | 8,192 L/t |
| <gt6ce:ItemLabel id="gt6ce:titanium_boiler_main_barometer" /> | <gt6ce:ItemLabel id="gt6ce:dense_titanium_wall" /> | 8,192 HU/t | 16,384 L/t |
| <gt6ce:ItemLabel id="gt6ce:tungstensteel_boiler_main_barometer" /> | <gt6ce:ItemLabel id="gt6ce:implosion_compressor_wall" /> | 16,384 HU/t | 32,768 L/t |
| <gt6ce:ItemLabel id="gt6ce:adamantium_boiler_main_barometer" /> | <gt6ce:ItemLabel id="gt6ce:dense_adamantium_wall" /> | 131,072 HU/t | 262,144 L/t |
