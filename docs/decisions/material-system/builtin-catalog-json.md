# 内置材料目录迁移到启动期 JSON（#562）

- 状态：**接受，已切换**。2026-12-19，Codex。关联：[议题 #562](https://github.com/GregTech6CE/GregTech6/issues/562)、[迁移与验证记录 #574](https://github.com/GregTech6CE/GregTech6/pull/574)。
- 替代关系：无。只替换内置声明的存储方式，沿用[目录声明与生命周期安装](catalog-and-registration.md)。

## 选择与取舍

**每种材料一份 JSON，替代组集中维护，材料规则留在 Java。** 原来的七张 Java 表为避开 JVM 单方法字节码上限，拆成了 57 个分段方法。现在查改铁的熔点只需打开 [`elements/iron.json`](../../../core/src/main/resources/gt6ce/materials/elements/iron.json)，不再手动切表。

逐文件读取增加一次性启动开销。[独立 core 对照](https://github.com/GregTech6CE/GregTech6/pull/574#issuecomment-7871883265)中，首次收集目录多用约 300 ms，未观察到常驻内存收益。这不是完整游戏的启动耗时。目录只收集一次，当前优先考虑查找和修改的便利，不引入构建期合并或二进制缓存。

## 为什么在静态注册前加载

Forge 1.20.1 和 NeoForge 1.21.1 都在模组构造期进入 [GregTechBootstrap.start](../../../minecraft/src/main/java/gregtech/bootstrap/GregTechBootstrap.java)。[GTItems.registerAll](../../../minecraft/src/main/java/gregtech/content/registry/GTItems.java) 可以延迟构造物品实例，但提交注册时就要知道所有物品 ID。材料决定物品、方块和流体集合，不能等到世界数据包加载时才确定。

1. [GTMaterialRegistry.init](../../../core/src/main/java/gregtech/engine/material/GTMaterialRegistry.java) 先收集早期附属声明，再取内置目录。
2. [BuiltinMaterialCatalog](../../../core/src/main/java/gregtech/content/material/catalog/BuiltinMaterialCatalog.java) 从自身类路径按清单逐份解码材料，再读取替代组，不扫描 JAR、不保留 JSON 树，也不自行注册对象。[MaterialDefinitions.collect](../../../core/src/main/java/gregtech/content/material/MaterialDefinitions.java) 依次附加特殊工艺和分解规则，按规范名排序后建立索引。清单顺序不决定注册顺序。
3. 注册表依次安装内置和附属材料，完成链接和冻结，进入 `READY`，平台才枚举内容并提交注册。初始化失败进入 `FAILED`，不回退旧表。

JSON 随模组发布，不接受数据包覆盖。修改后需重新打包、重启；`/reload` 可更新标签和配方，不重新读取材料或改变对象身份。迁移不改变注册键、附属契约、存档或网络格式，无需转换旧档。

## 资源布局与清单维护

资源根为 [`core/src/main/resources/gt6ce/materials/`](../../../core/src/main/resources/gt6ce/materials)，与 `data/`、`assets/` 分开。

- 六个分类目录 `elements/`、`compounds/`、`ores/`、`stones/`、`woods/`、`special/` 只放直接子文件，文件名匹配 `[a-z][a-z0-9_]*[.]json`。目录中不允许符号链接。**路径只用于查找文件**，身份由文件内的 `name` 和 `id` 决定，删除或更改既有身份须另行评估兼容性。
- [`groups.json`](../../../core/src/main/resources/gt6ce/materials/groups.json) 固定单独读取，不列入清单。修改替代关系只改此文件。
- [`index.json`](../../../core/src/main/resources/gt6ce/materials/index.json) 随源码提交，含整数 `version: 1` 和非空 `materials` 路径数组。路径以 `/` 分隔，按 ASCII 升序排列，不重复。工具按 UTF-8 无 BOM、两空格缩进和 LF（含末尾换行）生成，构建时逐字节核对。

改参数或替代关系无需更新清单。增删、移动或重命名材料文件后，先运行 `./gradlew :core:updateMaterialIndex`，清单与材料一同评审。再单独运行只读的 `./gradlew :core:verifyMaterialCatalog`，详见[内置材料维护](../../architecture/resources.md#内置材料维护)。

## JSON v1：真实材料

每个文件的根是一个材料对象。完整示例见 [树皮的组成与燃料残留](../../../core/src/main/resources/gt6ce/materials/compounds/bark.json)和[铁的原子、工具与矿石参数](../../../core/src/main/resources/gt6ce/materials/elements/iron.json)。字段名与枚举值区分大小写，不允许重复键。仅 `texture` 接受显式 `null`。整数不接受字符串、小数或指数写法。

| 字段 | v1 约定 |
| --- | --- |
| `id`、`name`、`localName` | 必填。内置 ID 为 1–9999 的整数；规范名匹配 `^[A-Za-z][A-Za-z0-9_]*$`。本地名不由展示名推导，例如 Iron 的本地名是 Fe。 |
| `displayName`、`aliases`、`source` | 缺省分别为规范名、空列表、空来源。展示名不可为空白；别名是无重复的有序字符串列表，沿用规范名拼写规则。来源出现时必须同时有 `id` 和 `name`，不按 Minecraft 资源 ID 校验。 |
| `color`、`texture`、`alpha`、`chemicalFormula` | 前两项必填。颜色为 `#RRGGBB`；纹理取 [modeled()](../../../api/common/src/main/java/gregtech/api/material/MaterialTextureSet.java) 中的枚举名或显式 `null`，空纹理不等于 DULL 或 NONE。透明度为 0–255，默认 255；化学式默认空串，保留 Unicode。 |
| `physical` | 必填。含 `meltingPointKelvin`、`boilingPointKelvin`（非负整数 K）和 `density`（非负有限 float）。可选子对象 `atomicProperties` 缺省为 `GT6_DEFAULT`，出现时给全 `protons/electrons/neutrons/additionalMass` 四个 long；前三项非负，最后一项允许负数，如 Magic 为 -1。 |
| `properties`、`forms` | 必填，无重复字符串数组，可为空。不直接填写分解派生项 `CENTRIFUGE`、`ELECTROLYSER`、`DECOMPOSABLE`。[形态](../../../core/src/main/java/gregtech/content/data/generated/MaterialForms.java)区分形态组和精确前缀，如 `LENSES` 与 `lens`。 |
| `processingFlags`、`classifications` | 可选，无重复字符串数组，默认空。前者使用 `MaterialProcessingFlag` 枚举名，后者目前只允许 `wood_family`，不由分类推导形态。 |
| `tools` | 可选，出现时给全 `types`、`speed`、`durability`、`quality`（int、float、long、int），均须非负且有限。缺省使用 Builder 的无工具配置。 |
| `composition` | 可选。正 long `divider` 和有序非空数组 `parts`，每项包含 `material`（规范名）与 `amount`（正 long）。数量为 GT 原始单位，1 U = 648648000。不要约分或要求总量等于 `divider × U`；Bentonite 就不满足该等式。 |
| `processes` | 可选。只收下列显式输入，不回写特殊工艺、分解、附属扩展或运行时绑定。 |

**工艺的缺省和零值不同。** 目标包含 `material`（规范名）和 `amount`（非负 long，GT 原始单位），如 `{ "material": "Almandine", "amount": 0 }`。

- `smelting`、`crushing`、`pulverizing` 未写时由 Builder 补自身 1 U；显式 0 必须保留。
- `solidifying`、`bending`、`compressing`、`cutting`、`forging`、`smashing`、`working` 对应[七种处理目标](../../../api/common/src/main/java/gregtech/api/material/process/MaterialProcessKeys.java)，缺省不添加规则。
- `fuel` 出现时必填 `burnTime`（每 U 的 tick 数，非负 long），可选 `residue` 目标。拒绝既无热值又无残留的空规则。无灰烬燃料不等于无燃料。
- `oreProcessing` 含有序 `byproducts` 字符串数组和整数 `oreMultiplier`、`processingMultiplier`（1–127），默认分别为 `[]`、1、1。仅指定倍率也有效，如 Iron 的矿石倍率为 3。

## JSON v1：替代组

`groups.json` 以组名为键，匹配 `^[A-Za-z][A-Za-z0-9_/]*$`，允许 `AnyCoal/Carbon` 这样的旧组名。普通组直接列出成员；需要指定展示名或复用其他组的成员时才用对象。以下为节选：

```json
{
  "AnyAmber": [],
  "AnyAshes": ["Ashes", "DarkAshes"],
  "AnyIronSteel": { "displayName": "AnyIron-Steel", "members": ["Knightmetal", "Steel"] },
  "AnyWood": { "membersFrom": ["AnyUntreatedWood", "AnyTreatedWood"], "members": [] }
}
```

- 数组是 `{ "members": [...] }` 的简写。对象必须提供有序 `members`，可为空，成员可以是材料或组，禁止成环。`displayName` 缺省为组名，同时用作本地名。组固定使用 ID -1、空纹理和 `HIDDEN`，不自填真实材料字段。
- `membersFrom` 按顺序复制同文件中基础组的直接成员，最后追加自身 `members`。只能引用未声明 `membersFrom` 的组，拒绝未知源、重复源及重复成员。它不创建嵌套关系，也不展开 `members` 中的普通组引用。

## 校验与错误定位

- [解码器](../../../core/src/main/java/gregtech/content/material/catalog/MaterialDeclarationDecoder.java)负责字段结构、类型、格式和取值范围。属性冲突、形态合法性等由 [Builder 与材料规则](../../../core/src/main/java/gregtech/engine/material/MaterialDefinition.java)判断。加载器补充文件路径和可用的材料名，保留原始异常，不重新校验或猜测出错字段。
- [构建工具](../../../core/src/test/java/gregtech/content/material/catalog/MaterialCatalogTool.java)检查源码目录、清单、严格 JSON 语法和内置引用。允许前向引用，但组分、工艺目标、残留和副产物必须使用真实内置材料的规范名，不接受别名或附属兜底。正式初始化仍由注册表和链接器检查身份与引用，构建任务通过同一入口验证能到达 `READY`。
- [字段审计](../../../core/src/test/java/gregtech/content/material/catalog/CatalogFieldAudit.java)只在构建时使用。它逐对象记录解码器对原始 Map 的 `get` 和 `containsKey` 查询，解码成功后报告未读键，如 `compounds/bark.json (Bark): processes.smelitng`。固定字段须按键读取，不能只遍历 `entrySet()` 或先复制 Map。替代组根键是动态组名，只审计对象形式的组值。绕过构建直接启动游戏不能保证发现未知键。

两平台的 `compileJava` 和 `:core:check` 都依赖只读校验。CI 还会逐路径、逐字节核对源码、处理后资源和最终发行 JAR，详见[发行资源检查](../../development/validation/checks/assemble.md)。

## 迁移验证与边界

以下为 [#574](https://github.com/GregTech6CE/GregTech6/pull/574) 切换时的结果，不是后续版本的数量限制或构建保证。

- 以 `bc5b79ca0` 的七张 Java 表为基线，在 JDK 17 和 21 无附属环境中，750 种材料和 53 个组的声明在附加工艺和分解规则前后均与基线相同。安装顺序、1,123 个名称映射、29,302 条材料物品定义、3,429 条材料方块定义及 537 条完整流体记录均无差异。这些是 core 结果，不是平台注册总数。两个发行包的 752 份目录资源与源码逐字节一致。
- 两平台 GameTest 验证了两次重载后材料与别名仍指向原对象，物品注册键不变，标签和配方可更新。NeoForge 21.1.252 客户端用 1.0.10 发行包打开 1.0.9 单人旧档副本并正常保存退出。
- 未验证 Forge 发行客户端及旧档、两平台发行版专用服务端、第三方材料附属和联机进服。
