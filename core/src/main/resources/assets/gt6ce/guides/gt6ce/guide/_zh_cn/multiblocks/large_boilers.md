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

高产量 **3×4×3** 蒸汽发生结构（`y = -1` 至 `2`）。按 **80 HU + 1 L 水** 转化为 **160 L 蒸汽**（`1 L = 1 mB`）。使用普通水会随运行产生水垢降低效率，建议使用蒸馏水。

<gt6ce:MultiblockScene id="gt6ce:stainless_steel_boiler_main_barometer" />

## 搭建与端口

- **底座层（`y = -1`）：** 3×3 共 **9** 块热吸收装置（热能输入）。
- **炉体（`y = 0..2`）：** 3×3×3 中空共 **25** 块对应致密壁板，`y = 1` 正中心 1 格必须留空（空气）。
- **主方块：** 位于炉体前方底层中央（`y = 0`），正面朝外。
- **进水：** 炉体底层壁板（`y = 0`）。
- **出蒸汽：** 炉体中层与顶层壁板（`y = 1..2`）。

## 规格（5 种）

| | 主控 | 致密壁板 | 额定输入热能 | 蒸汽输出 |
| --- | --- | --- | ---: | ---: |
| <ItemImage id="gt6ce:stainless_steel_boiler_main_barometer" scale="0.75" /> | 不锈钢锅炉气压计核心 | 致密不锈钢壁板 | 4,096 HU/t | 8,192 L/t |
| <ItemImage id="gt6ce:invar_boiler_main_barometer" scale="0.75" /> | 殷钢锅炉气压计核心 | 致密殷钢壁板 | 4,096 HU/t | 8,192 L/t |
| <ItemImage id="gt6ce:titanium_boiler_main_barometer" scale="0.75" /> | 钛锅炉气压计核心 | 致密钛壁板 | 8,192 HU/t | 16,384 L/t |
| <ItemImage id="gt6ce:tungstensteel_boiler_main_barometer" scale="0.75" /> | 钨钢锅炉气压计核心 | 致密钨钢壁板 | 16,384 HU/t | 32,768 L/t |
| <ItemImage id="gt6ce:adamantium_boiler_main_barometer" scale="0.75" /> | 艾德曼合金锅炉气压计核心 | 致密艾德曼合金壁板 | 131,072 HU/t | 262,144 L/t |
