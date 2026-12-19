# 喷漆系统移除

本端按方案 A 整体移除 GT6 的喷漆与去色喷漆系统——包括 34 个喷漆及去色喷漆物品、16 条装罐机染色喷漆配方、4 个喷漆 Mixin、喷漆接口与行为工具、5 类方块的放置首帧涂装预览，以及地牢工坊压缩气瓶的自动涂装调用。物品侧清单已并入[物品移除](item-removal.md)。提案与讨论见 [#535](https://github.com/GregTech6CE/GregTech6/issues/535)。

喷漆是原版 GT6 自有内容（`MultiItemRandomTools` 中的喷漆与去色喷漆、`TileEntityBase07Paintable` 与 `IPaintableTE`），非跨模组联动内容。本端自始未用喷漆颜色隔离管道或线缆连接，喷漆仅承担方块/实体纯外观着色功能，同时依赖全局 `BlockEntity`、`BlockColors`、`ItemColors` 注入及方块放置首帧涂装预览维护成本。本次移除仅清理喷漆体系，所有非喷漆喷罐、染料材料与流体加工链、着色建筑方块、6 种 GT 草方块、画布及管线断开规则均保留（当时同步保留的染色书籍随后已在 [#446](https://github.com/GregTech6CE/GregTech6/issues/446) 中移除，见[旧版书籍系统移除与 GuideME 引导手册迁移](book-and-guide-migration.md)）。

| 内容 | 差异 | 原因 |
| --- | --- | --- |
| 喷漆与去色喷漆物品 | 删除 16 色满罐与已使用喷漆（`spray_paint_<color>`、`spray_paint_<color>_2`，共 32 个）以及去色喷漆满罐与已使用（`paint_removal_spray`、`paint_removal_spray_2`，共 2 个），合计 34 个物品，不保留旧 ID；同步从 `GTMultiItems`、`GTMultiItemsGen`、`SourceCreativeCatalog`、`ItemBehaviorCatalog`、`CatalogVisibility` 与 `RecipeCompositionItems` 中移除。逐项清单见[附录A](#附录a-移除物品逐项台账)。 | 按 [#535](https://github.com/GregTech6CE/GregTech6/issues/535) 方案 A 整体移除喷漆玩法，不再保留无法使用或无产出的占位喷漆物品。 |
| 装罐机染色喷漆配方 | 从 `DyeProcessingRecipes` 删除 16 条装罐机配方（`1× empty_spray_can` + `2304 mB Dye_Chemical_<Color>` → `1× spray_paint_<color>`，256 tick，16 EU/t）；`paint_removal_spray` 在本端原本无合成或装罐配方。空喷罐工作台配方（`UtilityCraftingRows`）与二氧化碳灭火器、建筑泡沫移除喷罐、建筑泡沫硬化喷罐的装罐机配方均保留。 | 喷漆物品删除后对应灌装配方随之取消；其余三类功能喷罐仍以空喷罐为外壳正常制作。 |
| 喷漆行为与方块/实体涂色 | 删除 `Paintable` 接口、`PaintState` 状态类、`PaintSprayItem`、`BehaviorSprayColorRemover` 与 `PaintTargets`；移除对 `BlockEntity` 方块实体、原版可染色方块（陶瓦、染色玻璃、染色玻璃板、羊毛、地毯）、GT 16 色建筑方块、草方块（原版草方块与 6 种 GT 草方块互转）以及实体（未剪毛羊、已驯服狼项圈）的喷漆上色、混色与去色交互。 | 喷漆工具移除后相关交互与涂装状态不再有入口；原版羊毛/陶瓦/玻璃/羊/狼项圈继续走原版染料机制，GT 建筑方块继续走配方与浸洗槽染色。 |
| 喷漆 Mixin | 从共享 `mixin` 包以及 1.20.1 Forge（`gregtech.mixins.json`）与 1.21.1 NeoForge（`gregtech-neoforge.mixins.json`）配置中删除全部 4 个喷漆相关 Mixin：`BlockEntityPaintMixin`、`BlockPaintColorMixin`、`ItemPaintColorMixin` 与 `WolfCollarAccessor`；明细见[附录C](#附录c-移除的-mixin-与代码模块)。 | 移除所有方块实体附加字段、全方块/全物品着色热路径注入以及仅用于喷漆染狼项圈的私有方法访问器，降低 1.20.1 Forge 与 1.21.1 NeoForge 跨版本维护负担。 |
| 首帧涂装预览与储罐掉落清理 | 删除 `TankBlock`、`MaterialAnvilBlock`、`MoldBlock`、`MassStorageBlock`（量子存储器）与 `BottleCrateBlock` 5 类方块放置时调用的 `PaintTargets.previewClientPaint`；删除 `TankBlockEntity#saveItemData` 中清理 `gt.painted=false` 的分支。上述方块自身的非喷漆首帧同步（如模具雕刻图形等）不受影响。 | 方块实体不再持有或渲染喷漆颜色，无需在客户端放置首帧预览 `gt.painted`/`gt.color`，也不再向掉落物写入 `gt.painted`。 |
| 地牢工坊压缩气瓶 | 删除 `GTDungeonChunkRoomWorkshop#gasCylinder` 中调用 `Paintable#paint` 为压缩气瓶上色的代码（原按气体把丙烷染红、氧气染淡蓝、氦气染黄）。地牢工坊内生成的 `fluid_barometer_gas_cylinder`（钢制）与 `fluid_barometer_gas_cylinder_stainless_steel`（不锈钢制）方块本身、数量、坐标位置、随机数流及 8000 mB 丙烷/氧气/氦气存量完全不变。 | 去除世界生成中唯一的喷漆调用；气瓶实体与气体奖励完整保留，仅回归金属原色。 |
| 共享染料表解耦 | 原 `PaintingRules` 中的 16 色标准染料顺序表（`DYES`）以及材料与染料颜色映射（`dyeMaterial`、`dyeColor` 与 9 种额外染料材料表）迁至 `gregtech.content.data.DyeCatalog`，继续服务 `CanvasRules`、`PanelCatalog`、`MaterialTagPack` 与 `DyeProcessingRecipes`；原 `PaintingRules` 中仅服务喷漆的容量/消耗常量、RGB 混色、`EntityFacts`/`entityDyeId` 与草方块映射随喷漆系统一并删除。 | 染料顺序与材料映射属于通用染料基础设施，被画布、着色面板、染料标签和浸洗槽共同依赖，与喷漆功能无关。 |
| 资源与本地化清理 | 删除 18 张喷漆专用贴图、`model_definitions.tsv` 中的 34 条物品模型定义、`stack_groups_items.tsv` 中的 `functional_spray_paint` 堆组，以及对应的中英文语言键；将 `zh_cn.json` 中 `item.gt6ce.empty_spray_can.tooltip` 由“用来制造喷漆之类的东西”改为“用于制造各类喷罐”（`en_us.json` 保持 `Used for making Sprays`）。明细见[附录B](#附录b-资源与语言键清理)。 | 避免留下无主贴图、无主模型条目、空堆组与过时提示语。 |
| 存档兼容 | 旧存档背包、箱子或掉落物中的 34 种喷漆/去色喷漆物品在 1.20.1 Forge 与 1.21.1 NeoForge 下按既有缺失物品注册规则处理，不保留旧物品 ID，也不提供自动转换或补偿。旧存档已放置方块实体或方块物品中曾保存的 `gt.painted` 与 `gt.color` NBT 保留为无害孤儿字段：加载时不再读取，不触发异常，随后在正常保存时自然清除。 | 本端不对已移除的独立系统维护迁移桥接；孤儿 NBT 字段在 1.20.1 Forge 与 1.21.1 NeoForge 下均无副作用。 |
| 公共 API 与附属影响 | `api/` 模块（含平台适配层）对喷漆系统零引用，公共 API 签名与版本号不变。删除的 `Paintable`、`PaintState`、`PaintingRules`、`PaintSprayItem`、`BehaviorSprayColorRemover`、`PaintTargets` 与 4 个 Mixin 均属内部实现，不在公开 API 契约内；直接引用过这些内部类的附属或代码需要按移除项与 `gregtech.content.data.DyeCatalog` 调整并重新编译。 | 保持公共 API 稳定，同时说明内部实现变更范围。 |

## 保留内容与替代交互

本次移除仅针对喷漆与去色喷漆系统，以下非喷漆内容全部保留：

| 类别 | 保留范围 | 说明 |
| --- | --- | --- |
| 非喷漆喷罐族（7 个物品） | `empty_spray_can`、`fire_extinguisher_co2` / `fire_extinguisher_co2_2`、`c_foam_removal_spray` / `c_foam_removal_spray_2`、`hardening_spray` / `hardening_spray_2` | 完整保留工作台空喷罐配方（`Tin` 弯板 + 红石类 + 锉刀 + 锯）、二氧化碳灭火器（16000 mB 二氧化碳）、建筑泡沫移除喷罐（16000 mB 硫酸或硝酸）、建筑泡沫硬化喷罐（7 沙子 + 空喷罐）的装罐机配方、行为实现（`BehaviorSprayExtinguisher`、`BehaviorSprayFoamRemover`、`BehaviorSprayFoamHardener`）、贴图、模型、语言键及外壳成分反推。 |
| 染料材料、流体与标签 | `DyeBlack`–`DyeWhite`（16 种，数值 ID 8250–8265）与 9 种额外可作染料的材料（`Carbon`、`Graphite`、`Ashes`、`DarkAshes`、`Cocoa`、`Coffee`、`Chocolate`、`BrownLimonite`、`YellowLimonite`）；48 种染料流体（`Dye_Water_*`、`Dye_Flower_*`、`Dye_Chemical_*` 各 16 种）；`#forge:dyes/<color>` 染料粉尘标签 | 花朵榨汁、水溶与化学染料搅拌、建筑泡沫染色（`CFoam_Dyed_*`、`CFoam_DyedOwned_*`）、着色玻璃/发光玻璃、浸洗槽染色及纺织品染色加工链全部不变；`MaterialTagPack` 继续基于共享染料映射导出染料粉尘标签。 |
| 16 色 GT 建筑方块与面板 | `GTConstructionVariants` 中的 16 色建筑方块族（`asphalt`、`concrete`、`concrete_reinforced`、`cfoam`、`cfoam_fresh`、`cfoam_slab`、`glass_clear`、`glass_glow`、`glass_clear_slab`、`glass_glow_slab`）及 `PanelCatalog` 中的 48 种着色建筑面板（`panel_<concrete\|cfoam\|asphalt>_<color>`） | 方块、物品、模型、着色与浸洗槽/搅拌机染色配方完整保留，仅不再提供放置后用喷漆或去色喷漆就地改色。 |
| 6 种 GT 草方块 | `grassblock_brown`、`grassblock_dark`、`grassblock_light`、`grassblock_medium`、`grassblock_normal`、`grassblock_yellow`（`GrassSoilCatalog`） | 注册、模型、挖掘标签及 `GTFluidSpringsFeature` 对 `grassblock_yellow` / `grassblock_brown` / `grassblock_normal` 的流体泉地表指示生成完整保留；不再提供喷漆在原版草方块与 GT 草方块之间互转。 |
| 画布覆盖板（染色书籍已另行移除） | `CanvasRules` 定义的 16 色画布（`canvas_<color>`）及扫描仪/打印机配方继续保留；喷漆移除时曾保留的 28 个染色书籍与 `BookRecipePack` 配方随后已在 [#446](https://github.com/GregTech6CE/GregTech6/issues/446) 中移除并迁往 `gt6ce:guide_book`（见[旧版书籍系统移除与 GuideME 引导手册迁移](book-and-guide-migration.md)） | 扫描仪与打印机继续消耗 CMYK 化学染料（`Black`、`Cyan`、`Magenta`、`Yellow`）用于画布与地图打印。 |
| 管道、线缆、传动轴与光纤断开规则 | `FluidPipeBlock`、`ItemPipeBlock`、`AxleBlock`、`ElectricWireBlock`、`SignalWireBlock`、`LogisticsWireBlock`、`LaserFiberBlock` 及 `CoverConnections` | 本端从未使用喷漆颜色隔离相邻管线。流体管道、物品管道与旋转传动轴继续用**机器扳手**（`GTToolHelper.isMachineWrench`）右键切换单面通断（管道以 `gt.manual_disconnects` 持久保存手动断开）；导线、红石信号线、物流线与激光光纤继续用**剪线钳**（`GTToolHelper.isWireCutter`）右键切换单面通断；封闭型覆盖板与挡板同样继续生效。 |

## 附录A 移除物品逐项台账

共计移除 **34** 个注册物品（均在 `gt6ce` 命名空间下）与 **16** 条装罐机配方（`DyeProcessingRecipes` 中 `256 tick`、`16 EU/t`）。

| 序号 | 颜色 / 类型 | 满罐物品 ID | 已使用物品 ID | 中文名称 | 移除的装罐机配方 |
| ---: | --- | --- | --- | --- | --- |
| 1–2 | 黑色（`black`） | `spray_paint_black` | `spray_paint_black_2` | 颜料喷漆 (黑色) | `empty_spray_can` + `2304 mB Dye_Chemical_Black` → `spray_paint_black` |
| 3–4 | 红色（`red`） | `spray_paint_red` | `spray_paint_red_2` | 颜料喷漆 (红色) | `empty_spray_can` + `2304 mB Dye_Chemical_Red` → `spray_paint_red` |
| 5–6 | 绿色（`green`） | `spray_paint_green` | `spray_paint_green_2` | 颜料喷漆 (绿色) | `empty_spray_can` + `2304 mB Dye_Chemical_Green` → `spray_paint_green` |
| 7–8 | 褐色（`brown`） | `spray_paint_brown` | `spray_paint_brown_2` | 颜料喷漆 (褐色) | `empty_spray_can` + `2304 mB Dye_Chemical_Brown` → `spray_paint_brown` |
| 9–10 | 蓝色（`blue`） | `spray_paint_blue` | `spray_paint_blue_2` | 颜料喷漆 (蓝色) | `empty_spray_can` + `2304 mB Dye_Chemical_Blue` → `spray_paint_blue` |
| 11–12 | 紫色（`purple`） | `spray_paint_purple` | `spray_paint_purple_2` | 颜料喷漆 (紫色) | `empty_spray_can` + `2304 mB Dye_Chemical_Purple` → `spray_paint_purple` |
| 13–14 | 青色（`cyan`） | `spray_paint_cyan` | `spray_paint_cyan_2` | 颜料喷漆 (青色) | `empty_spray_can` + `2304 mB Dye_Chemical_Cyan` → `spray_paint_cyan` |
| 15–16 | 淡灰色（`light_gray`） | `spray_paint_light_gray` | `spray_paint_light_gray_2` | 颜料喷漆 (淡灰色) | `empty_spray_can` + `2304 mB Dye_Chemical_LightGray` → `spray_paint_light_gray` |
| 17–18 | 灰色（`gray`） | `spray_paint_gray` | `spray_paint_gray_2` | 颜料喷漆 (灰色) | `empty_spray_can` + `2304 mB Dye_Chemical_Gray` → `spray_paint_gray` |
| 19–20 | 粉色（`pink`） | `spray_paint_pink` | `spray_paint_pink_2` | 颜料喷漆 (粉色) | `empty_spray_can` + `2304 mB Dye_Chemical_Pink` → `spray_paint_pink` |
| 21–22 | 黄绿色（`lime`） | `spray_paint_lime` | `spray_paint_lime_2` | 颜料喷漆 (黄绿色) | `empty_spray_can` + `2304 mB Dye_Chemical_Lime` → `spray_paint_lime` |
| 23–24 | 黄色（`yellow`） | `spray_paint_yellow` | `spray_paint_yellow_2` | 颜料喷漆 (黄色) | `empty_spray_can` + `2304 mB Dye_Chemical_Yellow` → `spray_paint_yellow` |
| 25–26 | 淡蓝色（`light_blue`） | `spray_paint_light_blue` | `spray_paint_light_blue_2` | 颜料喷漆 (淡蓝色) | `empty_spray_can` + `2304 mB Dye_Chemical_LightBlue` → `spray_paint_light_blue` |
| 27–28 | 品红（`magenta`） | `spray_paint_magenta` | `spray_paint_magenta_2` | 颜料喷漆 (品红) | `empty_spray_can` + `2304 mB Dye_Chemical_Magenta` → `spray_paint_magenta` |
| 29–30 | 橙色（`orange`） | `spray_paint_orange` | `spray_paint_orange_2` | 颜料喷漆 (橙色) | `empty_spray_can` + `2304 mB Dye_Chemical_Orange` → `spray_paint_orange` |
| 31–32 | 白色（`white`） | `spray_paint_white` | `spray_paint_white_2` | 颜料喷漆 (白色) | `empty_spray_can` + `2304 mB Dye_Chemical_White` → `spray_paint_white` |
| 33–34 | 去色喷漆 | `paint_removal_spray` | `paint_removal_spray_2` | 去色喷漆 | 无（本端原无配方） |

注：上述 34 个物品均不存在于 `IconPlantCatalog` 中，删除后不会触发 `GTIconSetBlocks` / `GTRemainingIconBlocks` 退化注册。

## 附录B 资源与语言键清理

| 类型 | 数量 | 详细信息 |
| --- | ---: | --- |
| 物品贴图 | 18 | `core/src/main/resources/assets/gt6ce/textures/item/spray/paint_<16色>.png`（16 张，整个 `spray/` 目录清空）与 `textures/item/randomtools/paint_removal_spray.png`、`paint_removal_spray_2.png`（2 张）；保留 `empty_spray_can.png`、`fire_extinguisher_co2*.png`、`c_foam_removal_spray*.png` 与 `hardening_spray*.png` |
| 物品模型表条目 | 34 | `core/src/main/resources/assets/gt6ce/model_definitions.tsv` 中 `item/spray_paint_<16色>`、`item/spray_paint_<16色>_2`（32 条）与 `item/paint_removal_spray`、`item/paint_removal_spray_2`（2 条）；数据行由 4,279 降至 4,245（运行期虚拟模型由 5,875 降至 5,841） |
| EMI 堆组 | 1 | `core/src/main/resources/assets/gt6ce/stack_groups_items.tsv` 中的 `functional_spray_paint` 行（原包含全部 32 个 `spray_paint_*` 条目）；表数据行由 307 降至 306（总堆组由 463 降至 462） |
| 英文语言键（`en_us.json`） | 73 | 34 个物品的名称与 `.tooltip` 共 68 条、`emi.group.gt6ce.functional_spray_paint`（1 条）、`gt6ce.spray.paint` 与 `gt6ce.spray.remaining`（2 条）、`gt.behaviour.paintremoverspray.tooltip` 与 `gt.behaviour.paintremoverspray.uses`（2 条）；键总数由 13,565 降至 13,492 |
| 中文语言键（`zh_cn.json`） | 91 | 与英文对应的 73 条，加 18 条仅中文遗留无主键：`gt.grass.tooltip.spray`（1 条）、`gt.behaviour.paintspray.0.tooltip`–`15.tooltip`（16 条）、`gt.behaviour.paintspray.uses`（1 条）；键总数由 96,095 降至 96,004（原 1.7.10 数字遗留键 `gt.multiitem.randomtools.1000..1031`、`1096..1097` 与 `999.tooltip` 沿用既有清理范围未动） |
| 语言文案更新 | 1 | `zh_cn.json` 中 `item.gt6ce.empty_spray_can.tooltip` 由“用来制造喷漆之类的东西”改为“用于制造各类喷罐”；`en_us.json` 保持 `Used for making Sprays` |

## 附录C 移除的 Mixin 与代码模块

| 类型 | 路径 / 名称 | 影响范围 |
| --- | --- | --- |
| Mixin（4 个） | `gregtech.mixin.BlockEntityPaintMixin`（目标 `BlockEntity`）、`gregtech.mixin.BlockPaintColorMixin`（目标 `BlockColors`）、`gregtech.mixin.ItemPaintColorMixin`（目标 `ItemColors`）、`gregtech.mixin.WolfCollarAccessor`（目标 `Wolf`） | 同步从 `minecraft/src/main/java/gregtech/mixin/`、1.20.1 Forge 的 `gregtech.mixins.json` 与 1.21.1 NeoForge 的 `gregtech-neoforge.mixins.json` 中移除 |
| 核心层（`:core`） | 删除 `Paintable`、`PaintState` 与 `PaintingRules`；新增 `gregtech.content.data.DyeCatalog` | 保留 16 色标准染料顺序表及材料到染料颜色映射供非喷漆模块复用 |
| 运行时与内容（`:minecraft`） | 删除 `PaintSprayItem`、`BehaviorSprayColorRemover`、`PaintTargets`、世界内改色辅助 `FixedConstructionColor#recolor(Level, BlockPos, DyeColor)` 与 `CFoamBlockEntity#timer()`/`restoreTimer(long)`；清理 `GTMultiItems`、`CatalogVisibility`、`ItemBehaviors`、`RecipeCompositionItems`、`DyeProcessingRecipes` 中的喷漆分支 | 移除喷漆物品注册、可见性隐藏、行为分发、配方反推特判与 16 条装罐机配方；保留用于世界生成的 `FixedConstructionColor#recolor(BlockState, DyeColor)` |
| 放置预览与储罐掉落 | `TankBlock`、`MaterialAnvilBlock`、`MoldBlock`、`MassStorageBlock`、`BottleCrateBlock` 中的 `previewClientPaint` 调用；`TankBlockEntity#saveItemData` 中的 `gt.painted` 清理分支 | 仅移除涂装首帧预览与 `gt.painted=false` 清理，其余物品数据首帧同步与储罐掉落保存逻辑不变 |
| 世界生成 | `GTDungeonChunkRoomWorkshop#gasCylinder` 中的 `Paintable#paint` 调用 | 保留地牢工坊的 3 类压缩气瓶方块与 8000 mB 丙烷/氧气/氦气填充，仅取消喷漆着色 |
