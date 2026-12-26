# 现行运行期兼容与联动台账

本页登记 GT6CE 当前源码中所有已落地的外部模组运行期集成、冲突避让、标签互通及已知历史死引用。核心生态 6 项（EMI、JEI、Jade、REMI、GuideME、KubeJS）的版本下界与清单声明见[跨模组兼容与联动](README.md)。

## 软兼容与冲突避让（无清单依赖）

以下模组仅通过 `@Pseudo`（`require = 0`）Mixin、Mixin 插件条件加载或类名检查实现低成本兼容，不构成运行期硬依赖。

### Polymorph

- 实现：双端 `PolymorphToolResultMixin` 与 `1.21.1-neoforge` 的 `PolymorphFormConversionCacheMixin`（均为 `@Pseudo`、`require = 0`）。
- 作用：避免工具配方输出与动态形态转换缓存在配方冲突切换时异常。

### FerriteCore

- 实现：双端 `GTOptimizationMixinPlugin`（检测到 `ferritecore` 时放弃加载 `GTStateTransitionsMixin`）。
- 作用：避免与 FerriteCore 的方块状态邻接表优化发生重复改造或冲突。

### Packet Fixer / XL Packets

- 实现：`1.20.1-forge` 的 `GTOptimizationMixinPlugin`（检测到 `packetfixer` 或 `xlpackets` 时放弃加载 3 个联机帧长/登录载荷上限 Mixin）。
- 作用：将联机包长放宽交由专用网络上限模组接管；1.21.1 NeoForge 无需此避让。

### Dynamic Trees

- 实现：`AxeColumnHarvest` 按方块类名前缀 `com.ferreusveritas.dynamictrees` 跳过整列砍树。
- 作用：防止 GT 斧整列砍伐破坏 Dynamic Trees 的动态树体结构。

## 现行内容配方与标签联动（存量暂保留现状）

以下内容模组联动均为存量实现，当前暂保留现状、后续归属另行讨论；**不再向主模组新增其他外部内容模组联动**。

5 个 `CompatSpecs` 模块由 `CompatRecipes` 按 `module.modernId()` 检测目标模组加载后生效；新增机器/合成配方随模块启用，删除他模组原配方统一受配置键 `recipes.recipereplacements.other_mods`（`GregTechConfig`，默认 `true`，生效点 `CompatCraftingPack`）控制。开发期可通过 `-PcompatRuntime=ie|mek|ae|pr|hc` 拉起对应运行期依赖，不打入发行包、无清单声明。

### Applied Energistics 2（`ae2`）

- 实现：`AppliedEnergisticsCompat`、`CatalogVisibility`。
- 内容：压印机（压印板作为不消耗催化剂）、线缆锚切割、赛特斯/福鲁伊克斯块压缩与锤/碎机拆解、2 条石英玻璃合成及对应 2 条原配方移除；目录隐藏 `ae2:facade`。

### Immersive Engineering（`immersiveengineering`）

- 实现：`ImmersiveEngineeringCompat`。
- 内容：木桶切割、防腐木双向互通与合成、焦煤压缩/粉碎、麻布织造、11×7×2 = 154 条木楼梯/台阶油浴防腐，以及移除 11 条 `immersiveengineering:crafting/plate_*_hammering` 配方。

### Mekanism（`mekanism`）

- 实现：`MekanismCompat`。
- 内容：当前仅包含 1 条配方移除（`mekanism:storage_blocks/salt`），无新增配方；原版 GT6 其余 8 项染色目标在 Mekanism 10 中已不再注册。

### Project Red（`projectred_core`）

- 实现：`ProjectRedCompat`。
- 内容：硅晶棒切割、3 条红石合金/硅片工作台合成，以及移除 `projectred_core:red_iron_comp`。

### Pam's HarvestCraft 2 Food Core（`pamhc2foodcore`）

- 实现：`HarvestCraftCompat`。
- 内容：11 条机器配方（向日葵籽、牛肉干、糖霜/巧克力甜甜圈、3 种水混面团）与 4 条原配方移除；仅面向 `pamhc2foodcore`，不含农作物与扩展食物包。

### Botania（`botania`）

- 实现：`ModMaterialUnification`（11 条 `ITEM_FORMS` + 10 条 `BINDINGS`）与 `MaterialTagPack`。
- 已知缺陷：`ModReferences.BOTA` 仍使用 1.7.10 大写 modid `"Botania"`，导致 `ModMaterialUnification.isModLoaded("botania")` 在现代全小写 modid 环境下判定失败、10 条 Botania 命名空间标签不会发布（待独立 bugfix 修复）。

### Twilight Forest（`twilightforest`）

- 实现：双端可选实体标签 `were_creatures.json`（4 个条目，均 `required: false`）。
- 内容：零 Java 联动代码，仅用于狼人/银器判定扩展。

### 自有伴生探测与防御性测试（非外部模组运行期联动）

- `gt6food`：`DungeonDrinks` 对自有食物附属物品做存在性探测，缺失时回退本体或原版物品。
- `TerraFirmaCraft`：本体无任何运行期联动，仅 `1.21.1-neoforge` 的 `CraftingOutputComponentTests` 借用 `tfc:heat` 验证合成输出保留外部数据组件。

## 已知待清理的遗留死引用

以下条目属 1.7.10 / 1.12 遗留死引用或过期校验，不代表现行支持，待独立 bugfix 清理：

- `CatalogVisibility`：`forgemultipart:microblock`、`extrautils:microblocks`、`extrautils2:microblocks`、`appliedenergistics2:facade`。
- `AxeColumnHarvest`：`treecapitator`、`treecap`（原版已止步 1.7.10）。
- `core/src/main/resources/data/gt6ce/tags/items/circuits_tier_{0..9}_plus.json`：10 个文件引用无现代对应模组的 `#gt:circuit0..9`。
- `CompatSpecs.check()`：全仓无调用，且对 `HarvestCraftCompat` 的机器配方总数断言（`12` vs 实际 `11`）与 `Mixer`+`BATH` 配方数断言（`4` vs 实际 `3`）均已过期。
