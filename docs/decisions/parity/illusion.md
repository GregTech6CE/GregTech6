# 幻觉物品

GT6CE 重构期间凭空产生、原版 GT6 并不存在的注册项及其清理；移除重复 ID 不等于删除对应功能。

| 内容 | 差异 | 原因 |
| --- | --- | --- |
| 占位材料 | 撤销 `Wool`、`PlantMatter`、`Soil`、`Feather`、`AnimalShell`、`DyeMatter`、`MagicMatter`、`Dripstone` 占位注册。 | 缺少原版依据，不再凭物品名称编造材质。 |
| 同名材料 | 旧占位声明删除后，`Sculk/Tuff` 已单独注册，`Calcite/Prismarine/Deepslate` 仍有原材料。 | 不把占位清理误记成材料删除。 |
| 占位电池 | 移除 `battery_lv/mv/hv/ev/iv`、`battery_eu_*` 旧入口，使用按化学体系和电压分型的电池。 | 恢复原版电池分类，去掉占位型号。 |
| 虚构扩展器等级 | 去掉 `extender_basic/advanced/elite/wireless`，使用 `inventory_tank_extender` 等实际类型。 | 原版按功能分类，不按这四档分级。 |
| 多余 ZPM 档位 | 去掉 `zpm_discharger_elite`，保留原版 QU/EU 两种放电机。 | 原版没有第三档。 |
| [非矿材料的矿石形态](https://github.com/GregTech6CE/GregTech6/issues/470) | 39 种非矿材料中，黑曜石和三种磁化金属已清理。其余 35 种停注原矿、六种碎矿及原矿储存块。燧石、混凝土、末地石、石灰岩、大理石和下界岩保留小石块，另 29 种去掉小石块。 | 原版 `OP.crushed` 要求 `ORES`，`OP.rockGt` 也接受 `STONE`。黄铜、青铜等保留合金加工和分解，钢保留矿石链。 |
| [液态酸、矾及容器材料](https://github.com/GregTech6CE/GregTech6/issues/469) | 18 种液态酸和矾不生成粉末或宝石。黑矾和六氟硅酸保留液体电解，去掉误标的魔法属性。重力金属和氮化碳保留材料身份及容器声明，不补固态物品。 | 原版 `MT.Gt` 和 `MT.NitroCarbon` 仅声明容器组。本端仍有元素别名、成分和电解规则等引用，未提供对应的可投料试管。 |
| [非工具/非机械材料零件形态与脆性弹簧](https://github.com/GregTech6CE/GregTech6/issues/600) | 116 种无工具非机械材料（红石、萤石、青金石、氟石家族、磷系列、盐、石膏、现代石砖及锌/锂/硅/焊料等非机械金属与合金）停注 `PARTS` 衍生零件（大小齿轮、转子、环、链、大小弹簧、物品外壳、矿车轮）；连带误标的 83 种非导线材料停注细导线（红石合金、蓝合金、电石合金与焊料保留细导线）。`spring`/`springSmall` 补回原版 `STRETCHY \|\| BOUNCY \|\| !BRITTLE` 过滤，并补齐 41 种原版漏同步的 `BRITTLE` 标志，60 种合法带 `PARTS` 的脆性材料（玻璃、黑曜石、石材、石英家族、冰焰/蜡/火石/碳化硅等）停注大小弹簧。 | 原版 `OreDictMaterial.qual` 仅在 `aType > 0` 时授予 `PARTS`，`OP.wireFine` 要求 `WIRES \|\| (PARTS && SMITHABLE)`，`OP.spring` 要求 `PARTS && (STRETCHY \|\| BOUNCY \|\| !BRITTLE)`。 |

升级前请备份存档，先在旧版处理掉误生成的矿物物品、原矿储存块、多余零件/细导线及脆性弹簧，并更新引用其 ID 的脚本或数据包。停注形态没有自动转换，保留的材料和其他形态沿用原 ID。
