# 内置材料目录与启动期 JSON

**状态：接受。** 内置材料按文件声明，替代组集中维护，材料规则仍由 Java 实现。安装与冻结遵循[目录声明与生命周期安装](catalog-and-registration.md)。

## 选择与取舍

每种材料一份 JSON，例如修改铁的熔点只需编辑 [elements/iron.json](../../../core/src/main/resources/gt6ce/materials/elements/iron.json)。这样既能按材料查找和评审，也不必为 JVM 单方法字节码上限拆分声明表。逐文件解码会增加一次性启动开销；构建时只生成查找清单，不合并声明或维护第二套二进制格式。

## 为什么在静态注册前加载

Forge 1.20.1 和 NeoForge 1.21.1 都在模组构造期进入 [GregTechBootstrap.start](../../../minecraft/src/main/java/gregtech/bootstrap/GregTechBootstrap.java)。[GTItems.registerAll](../../../minecraft/src/main/java/gregtech/content/registry/GTItems.java) 可以延迟构造物品实例，但提交注册时就要知道所有物品 ID。材料决定物品、方块和流体集合，不能等到世界数据包加载时才确定。

1. [GTMaterialRegistry.init](../../../core/src/main/java/gregtech/engine/material/GTMaterialRegistry.java) 先收集早期附属声明，再取内置目录。
2. [BuiltinMaterialCatalog](../../../core/src/main/java/gregtech/content/material/catalog/BuiltinMaterialCatalog.java) 从自身类路径按清单逐份解码材料，再读取替代组，不扫描 JAR、不保留 JSON 树，也不自行注册对象。[MaterialDefinitions.collect](../../../core/src/main/java/gregtech/content/material/MaterialDefinitions.java) 依次附加特殊工艺和分解规则，按规范名排序后建立索引。清单顺序不决定注册顺序。
3. 注册表依次安装内置和附属材料，完成链接和冻结，进入 `READY`，平台才枚举内容并提交注册。初始化失败进入 `FAILED`，不发布不完整的目录。

JSON 随模组发布，不接受数据包覆盖。修改后需重新打包、重启；`/reload` 可更新标签和配方，不重新读取材料或改变对象身份。清单路径不参与注册键、附属契约、存档或网络格式。

## 资源布局与生成清单

资源根为 [`core/src/main/resources/gt6ce/materials/`](../../../core/src/main/resources/gt6ce/materials)，与 `data/`、`assets/` 分开。

- 六个分类目录 `elements/`、`compounds/`、`ores/`、`stones/`、`woods/`、`special/` 只放直接子文件，文件名匹配 `[a-z][a-z0-9_]*[.]json`。**路径只用于查找文件**，身份由文件内的 `name` 和 `id` 决定，删除或更改既有身份须另行评估兼容性。
- [`groups.json`](../../../core/src/main/resources/gt6ce/materials/groups.json) 固定单独读取，不列入清单。修改替代关系只改此文件。
- [`:core:generateMaterialIndex`](../../../gradle/material-index.gradle) 从分类目录生成 `gt6ce/materials/index.json`，与源文件一起进入类路径和发行包。清单包含整数 `version: 1` 和非空 `materials` 数组，路径相对材料根目录，以 `/` 分隔，按 ASCII 升序排列且不重复。清单只写入构建目录，不纳入版本控制。

## JSON v1：真实材料

每个文件的根是一个材料对象。完整示例见 [树皮的组成与燃料残留](../../../core/src/main/resources/gt6ce/materials/compounds/bark.json)和[铁的原子、工具与矿石参数](../../../core/src/main/resources/gt6ce/materials/elements/iron.json)。字段名与枚举值区分大小写，不允许重复键。仅 `texture` 接受显式 `null`。整数不接受字符串、小数或指数写法。密度和工具速度不接受负零（`-0.0`）。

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
- [材料完整性测试](../../../core/src/test/java/gregtech/content/material/catalog/MaterialCatalogIntegrityTest.java)独立遍历源码目录，核对类路径清单的路径与顺序，用严格 JSON 语法读取源码，并通过正式入口验证注册达到 `READY`。[引用检查](../../../core/src/test/java/gregtech/content/material/catalog/CatalogReferences.java)允许前向引用，但组分、工艺目标、残留和副产物必须使用真实内置材料的规范名，不接受别名或附属兜底。
- [字段审计](../../../core/src/test/java/gregtech/content/material/catalog/CatalogFieldAudit.java)只在测试时运行。它逐对象记录解码器对原始 Map 的 `get` 和 `containsKey` 查询，解码成功后报告未读键，如 `compounds/bark.json (Bark): processes.smelitng`。固定字段须按键读取，不能只遍历 `entrySet()` 或先复制 Map。替代组根键是动态组名，只审计对象形式的组值。
- 编译和游戏启动都不代替完整性测试。维护命令见[内置材料维护](../../architecture/resources.md#内置材料维护)，CI 对处理后资源和最终 JAR 的核对见[发行资源检查](../../development/validation/checks/assemble.md)。
