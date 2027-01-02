# 幻觉物品

GT6CE 重构期间凭空产生、原版 GT6 并不存在的注册项及其清理；移除重复 ID 不等于删除对应功能。

| 内容 | 差异 | 原因 |
| --- | --- | --- |
| 占位材料 | 撤销 `Wool`、`PlantMatter`、`Soil`、`Feather`、`AnimalShell`、`DyeMatter`、`MagicMatter`、`Dripstone` 占位注册。 | 缺少原版依据，不再凭物品名称编造材质。 |
| 同名材料 | 旧占位声明删除后，`Sculk/Tuff` 已单独注册，`Calcite/Deepslate` 仍有原材料。`Prismarine` 保留材料身份，粉和宝石直接绑定[原版物品](../material-system/item-composition.md#原版海晶石系列)，不再生成 GT 派生物。 | 不把占位清理误记成材料删除。 |
| 占位电池 | 移除 `battery_lv/mv/hv/ev/iv`、`battery_eu_*` 旧入口，使用按化学体系和电压分型的电池。 | 恢复原版电池分类，去掉占位型号。 |
| 虚构扩展器等级 | 去掉 `extender_basic/advanced/elite/wireless`，使用 `inventory_tank_extender` 等实际类型。 | 原版按功能分类，不按这四档分级。 |
| 多余 ZPM 档位 | 去掉 `zpm_discharger_elite`，保留原版 QU/EU 两种放电机。 | 原版没有第三档。 |
| [非矿材料的矿石形态](https://github.com/GregTech6CE/GregTech6/issues/470) | 39 种非矿材料中，黑曜石和三种磁化金属已清理。其余 35 种停注原矿、六种碎矿及原矿储存块。燧石、混凝土、末地石、石灰岩、大理石和下界岩保留小石块，另 29 种去掉小石块。 | 原版 `OP.crushed` 要求 `ORES`，`OP.rockGt` 也接受 `STONE`。黄铜、青铜等保留合金加工和分解，钢保留矿石链。 |
| [液态酸、矾及容器材料](https://github.com/GregTech6CE/GregTech6/issues/469) | 18 种液态酸和矾不生成粉末或宝石。黑矾和六氟硅酸保留液体电解，去掉误标的魔法属性。重力金属和氮化碳保留材料身份及容器声明，不补固态物品。 | 原版 `MT.Gt` 和 `MT.NitroCarbon` 仅声明容器组。本端仍有元素别名、成分和电解规则等引用，未提供对应的可投料试管。 |
| [非工具/非机械材料零件形态与脆性弹簧](https://github.com/GregTech6CE/GregTech6/issues/600) | 116 种无工具非机械材料（红石、萤石、青金石、氟石家族、磷系列、盐、石膏、现代石砖及锌/锂/硅/焊料等非机械金属与合金）停注 `PARTS` 衍生零件（大小齿轮、转子、环、链、大小弹簧、物品外壳、矿车轮）；连带误标的 83 种非导线材料停注细导线（红石合金、蓝合金、电石合金与焊料保留细导线）。`spring`/`springSmall` 补回原版 `STRETCHY \|\| BOUNCY \|\| !BRITTLE` 过滤，并补齐 41 种原版漏同步的 `BRITTLE` 标志，60 种合法带 `PARTS` 的脆性材料（玻璃、黑曜石、石材、石英家族、冰焰/蜡/火石/碳化硅等）停注大小弹簧。 | 原版 `OreDictMaterial.qual` 仅在 `aType > 0` 时授予 `PARTS`，`OP.wireFine` 要求 `WIRES \|\| (PARTS && SMITHABLE)`，`OP.spring` 要求 `PARTS && (STRETCHY \|\| BOUNCY \|\| !BRITTLE)`。 |
| [前缀生成谓词收紧（箭矢、高级工具头与品质宝石）](https://github.com/GregTech6CE/GregTech6/issues/605) | 161 种无工具 `PROJECTILES` 材料停注木箭与塑料箭（`arrowGtWood`/`arrowGtPlastic`）；79 种不满足条件的材料（69 种非透明晶体宝石、7 种无工具透明晶体、3 种无工具盐类）停注宝石镐头（`toolHeadPickaxeGem`）；90 种 1 级工具材料（木材、石材、燧石、玻璃、冰、橡胶、塑料、骨、烈焰与石英家族、幽匿等）停注建筑镐头与双刃斧头（`toolHeadConstructionPickaxe`/`toolHeadAxeDouble`/`toolHeadRawAxeDouble`）；69 种非透明/非晶体/珍珠类宝石（煤、木炭、燧石、青金石、末影珍珠/之眼、石英与氟石家族、磷/硫系及硫化物矿等）停注全部 5 档品质宝石（`gemChipped`–`gemLegendary`），冰与火石保留强注的碎裂/瑕疵宝石并停注高 3 档品质宝石。 | 原版 `OP.java` 对箭矢要求 `toolHeadArrow \|\| Empty`，宝石镐头要求 `gemFlawed && typemin(1)`，建筑镐头与双刃斧头要求 `typemin(2)`，5 档品质宝石要求 `GEMS && TRANSPARENT && CRYSTAL && !PEARL`（加显式强注白名单）。 |
| [内置材料目录多余形态清理与补齐](https://github.com/GregTech6CE/GregTech6/issues/606) | 32 种工业粉盐、肉类与食品停注 `PLATES` 衍生板件，37 种材料（含 4 种蜡类与石棉）停注 `STICKS` 衍生杆/螺栓/螺丝（石棉保留板件供防寒服配方使用）；`Ashes`/`DyeLime`/`Cinnamon` 清理因木材同名串台带来的箔与投射物；23 种不透明宝石/矿物（燧石、青金石系、磷灰石/磷/氟石系等）停注精确 `lens`；`Graphene` 停注原版不存在的粉/锭/多锭/多板/致密板（保留 `G_MACHINE` 形态供纳米制造与涡轮/导线使用）；`ClayBrick` 与 `Leather` 停注粉尘并分别对齐陶瓷粉碎目标与禁用粉碎；`TitaniumIridium` 停注 `RAILS` 并补齐 `ARMORS`/`INGOTS_HOT`/`PLANTS`/`toolHeadArrow`；`ConstructionFoam` 随 `STONE` 同步补齐 `rockGt`。 | 对齐原版 `MT.java` 与 `TD.ItemGenerator` 形态声明，消除粉末/肉类/食品生成板杆螺丝、不透明材料生成透镜以及石墨烯/砖块/皮革生成多余形态的幻觉注册项。 |
| 非原版燃烧室清理 | 移除 8 种哈氏合金燃烧室（`burning_box_{solid,solid_dense,liquid,liquid_dense,gas,gas_dense,fluidbed,fluidbed_dense}_ultimet`）及 8 种液体/气体铅与铋燃烧室（`burning_box_{liquid,liquid_dense,gas,gas_dense}_{lead,bismuth}`），连同对应多语言键与 EMI 堆叠分组项，燃烧室总数收敛为原版 97 种。 | 原版 `Loader_MultiTileEntities`（`1199`、`1100..1162`、`1402..1462`、`1602..1662`、`9000..9062`）燃烧室材质最高到 `Ta4HfC5` 且液体/气体显式注释掉铅与铋；这 16 个方块为早期移植笛卡尔积遗留且本端原本就无合成配方与 `SourceBlockProperties` 条目。 |

升级前请备份存档，先在旧版处理掉误生成的矿物物品、原矿储存块、多余零件/细导线、脆性弹簧、无工具箭矢/低级工具头/非晶体品质宝石以及上述多余板杆、透镜与粉锭，并更新引用其 ID 的脚本或数据包。停注形态没有自动转换，保留的材料和其他形态沿用原 ID。
