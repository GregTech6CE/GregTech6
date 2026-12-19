# 内置材料目录迁移到启动期 JSON（#562）

- 状态：**接受，已切换**。下文保留迁移交接和验收条件，实施证据与未验证边界见文末。现行行为见[目录声明与生命周期安装](catalog-and-registration.md)。
- 日期：2026-12-19。作者：Codex。关联：[GregTech6CE/GregTech6#562](https://github.com/GregTech6CE/GregTech6/issues/562)。评估基线：`bc5b79ca0`。
- 替代关系：无。替换内置声明的存储方式，不替换材料注册机制。

## 这次改什么

**把材料的参数从 Java 代码里搬到 JSON，负责使用这些参数的规则仍留在 Java。**

以铁为例。以前想查铁的熔点，要在[旧版元素表](https://github.com/GregTech6CE/GregTech6/blob/bc5b79ca0a946397393db99b38685eb0a52bb1ac/core/src/main/java/gregtech/content/material/catalog/ElementMaterials.java#L2433-L2485)里找到 `builder(260, "Iron")`，再找 `.meltingPointKelvin(1811)`。现在直接打开 [`elements/iron.json`](../../../core/src/main/resources/gt6ce/materials/elements/iron.json)，就能看到 `"meltingPointKelvin": 1811`。如果以后只调整熔点，就只改这一个文件。这次搬迁本身不调整数值。

| 维护对象 | 迁移前 | 迁移后 |
| --- | --- | --- |
| 750 种真实材料 | 六张 Java 表，查找和修改要定位到具体方法 | 六个目录，每种材料一份完整的 JSON |
| 53 个替代组 | 一张 Java 表，部分成员用代码拼接 | 一个 `groups.json`，集中查看哪些材料可以互相替代 |
| 启动时要读哪些文件 | Java 逐个调用七张表，合计 57 个 `partN` 方法 | 工具生成 `index.json` 列出材料文件，加载器另外读取固定的 `groups.json` |

这样不再受 JVM 单方法字节码大小限制，也不必按字母范围人为切表。游戏启动时仍先读齐材料，再决定要注册哪些锭、粉、板、方块和流体。本次不修改注册键、存档、网络格式或附属接口，不安排存档转换。JSON 随模组发布，改动后重新打包、重启生效，不开放给数据包或 `/reload` 改写。

## 交接指令（迁移记录）

以下为实施时的约束，日常维护直接参阅[清单如何维护](#清单如何维护)。

```text
请实施 #562，先执行 git status --short，保留已有改动，阅读 AGENTS.md 和
docs/decisions/material-system/builtin-catalog-json.md。按文末四阶段推进：
先在开工版本建立 Java 七表基线，再用同一套 Java 解码器读取一材料一文件的 JSON。
防拼写错误只在构建期做：接入 :core:verifyMaterialCatalog、双平台编译和现有 CI；
不引入 JSON Schema，不在启动时重复审计。补反例测试、清单生成和双平台发行包检查。
切换前必须证明声明、注册身份与顺序、别名和流体记录零差异。
有差异或基线不可复现就停在旧入口，报告首个反例，不自动修数据或放宽校验。
不改公开 API、附属契约、存档、网络或重载边界。按仓库验证路由执行，
交付比对证据及通过、阻塞、未执行项。未经授权不提交、推送或发布。
```

## 为什么在这里加载

两个平台都在模组构造期进入 [GregTechBootstrap.start](../../../minecraft/src/main/java/gregtech/bootstrap/GregTechBootstrap.java)。[GTItems.registerAll](../../../minecraft/src/main/java/gregtech/content/registry/GTItems.java) 可以延迟构造 Item 实例，但排队时就要知道完整的命名空间和物品 ID。等到 Common Setup 才读材料已经太晚。

```text
GregTechBootstrap.start
  initializeData                         发布前缀等基础数据
  GTMaterialRegistry.init
    收集早期附属声明
    MaterialDefinitions.collect          仅在这里替换七张表的输入
      读取清单、各材料文件和替代组 → Builder.build()
      特殊工艺 → 分解规则 → 规范名排序
    建索引、安装内置与附属、链接、冻结 → READY
  ContentRegistration.bootstrap         枚举材料物品和方块 ID
  submit                                向事件总线提交注册
```

[Forge 1.20.1](https://docs.minecraftforge.net/en/1.20.1/concepts/registries/#registerevent) 和 [NeoForge 1.21.1](https://docs.neoforged.net/docs/1.21.1/concepts/registries/#datapack-registries) 的静态注册与世界数据加载是两个阶段。提前声明动态注册表不能提前获得其条目。[Data Maps](https://docs.neoforged.net/docs/1.21.1/resources/server/datamaps/) 依附于已有对象；[STARTUP 配置](https://docs.neoforged.net/docs/1.21.1/misc/config/#configuration-types) 虽早，但不跨端同步。两者都不用于决定物品集合。

26.x 只要求这次设计不新增移植障碍。NeoForge 26.4.1 目标分支的[构造和注册顺序](https://github.com/neoforged/NeoForge/blob/0ae6a43e141c238f505e1f0189c806605e4476f9/src/main/java/net/neoforged/neoforge/internal/CommonModLoader.java#L49-L65)与[动态条目加载时点](https://github.com/neoforged/NeoForge/blob/0ae6a43e141c238f505e1f0189c806605e4476f9/src/main/java/net/neoforged/neoforge/registries/NewDatapackRegistryEvent.java#L36-L97)仍支持这一边界。考虑到 [26.1 的堆栈构造限制](https://neoforged.net/news/26.1release/)，目录只保存纯值和稳定键，不持有 ItemStack、FluidStack、Holder 或加载器类型。这里不是 26.x 实机兼容声明。

## 资源布局与加载入口

资源根为 [`core/src/main/resources/gt6ce/materials/`](../../../core/src/main/resources/gt6ce/materials)，与 `data/`、`assets/` 分开。迁移时共 752 份 JSON：750 份材料、1 份替代组、1 份自动生成的清单。目录示例：

```text
gt6ce/materials/
├── index.json
├── groups.json
├── elements/     iron.json, copper.json, uranium_235.json, …
├── compounds/    bark.json, stainless_steel.json, water.json, …
├── ores/         bauxite.json, …
├── stones/       basalt.json, …
├── woods/        oak.json, …
└── special/      magic.json, …
```

沿用旧表的六类归属，不按物性重新分类。首次导出时，在“小写字母或数字 → 大写字母”和“字母 → 数字”之间插入下划线，再转小写，如 `Uranium235 → uranium_235.json`。**路径只负责找到文件**：`compounds/stainless_steel.json` 中的规范名仍为 `StainlessSteel`。材料身份由文件内的 `name` 和 `id` 决定，物品 ID 仍按原规则生成，不能从文件名推导。

### 清单如何维护

清单随源码提交，不复制材料名、ID 或属性，不依赖 Gradle 在启动前生成。构建工具只收六个材料目录的直接子文件，路径以 `/` 分隔、按 ASCII 升序。清单用 UTF-8 无 BOM、两空格缩进、LF 换行并保留末尾换行；只对清单路径指定 `text eol=lf`，避免 Windows 检出后误报。以下为清单节选：

```json
{
  "version": 1,
  "materials": [
    "compounds/bark.json",
    "compounds/stainless_steel.json",
    "elements/iron.json",
    "ores/bauxite.json",
    "special/magic.json",
    "stones/basalt.json",
    "woods/oak.json"
  ]
}
```

- **修改已有材料的参数**：只改该材料文件，不更新清单。
- **修改替代关系**：只改 `groups.json`，不更新清单。
- **新增、删除、移动或重命名材料文件**：用 `./gradlew :core:updateMaterialIndex` 只重建清单，清单与材料一起评审。删除材料或更改已有身份另需兼容性评审。
- **检查**：`./gradlew :core:verifyMaterialCatalog` 只读。与更新任务共用目录扫描和清单生成逻辑，在内存生成期望字节并与提交的清单比较。漏列、多列、错序、重复、非法文件、子目录或符号链接都要指出路径并失败。根目录除六个分类目录外只允许 `index.json` 和 `groups.json`。启动时不扫描 JAR，不能发现未列出的新文件。

### 启动时如何读取

1. [`BuiltinMaterialCatalog.load()`](../../../core/src/main/java/gregtech/content/material/catalog/BuiltinMaterialCatalog.java) 通过本类的 `getResourceAsStream` 读取 `/gt6ce/materials/index.json`。只支持版本 1，取资源前限定路径完整匹配 `^(elements|compounds|ores|stones|woods|special)/[a-z][a-z0-9_]*[.]json$`，不得越界。
2. 按清单逐份读取 UTF-8，用 try-with-resources 关闭流。[JsonMaps.object](../../../core/src/main/java/gregtech/engine/recipe/data/JsonMaps.java) 解析对象，同包的 [`MaterialDeclarationDecoder`](../../../core/src/main/java/gregtech/content/material/catalog/MaterialDeclarationDecoder.java) 取值并调用 [Builder](../../../core/src/main/java/gregtech/engine/material/MaterialDefinition.java)。每个文件恰好产生一条声明。解码后不保留 JSON 树。
3. 读取根下的 `groups.json`，展开组成员，合并返回 `List<MaterialDefinition.Declaration>`。继续由 [MaterialDefinitions](../../../core/src/main/java/gregtech/content/material/MaterialDefinitions.java) 一次性收集、附加工艺、按规范名排序并建索引。清单路径顺序不决定注册顺序。

加载器不注册对象、不枚举 JAR、不使用附属的类加载器，不新增 Gson 或平台依赖。客户端、专用服务端、core 测试和离线世界生成工具使用同一入口。单独读取目录不得隐式启动注册。

## JSON v1：真实材料

每个文件的根就是一个材料对象。以 `compounds/bark.json` 为例，树皮的来源、燃料残留、熔炼目标和组成放在一起：

```json
{
  "id": 8275,
  "name": "Bark",
  "localName": "Bark",
  "color": "#502800",
  "texture": "ROUGH",
  "chemicalFormula": "C₆(H₂O)₅",
  "source": { "id": "BinnieCore", "name": "Binnie's Mods" },
  "physical": { "meltingPointKelvin": 400, "boilingPointKelvin": 500, "density": 1.362 },
  "properties": ["FLAMMABLE", "MELTING", "UUM"],
  "processingFlags": ["DATA_PRIORITY_DUST", "MORTAR"],
  "forms": ["DUSTS", "PLANTS"],
  "composition": {
    "divider": 21,
    "parts": [
      { "material": "Carbon", "amount": 3891888000 },
      { "material": "Water", "amount": 9729720000 }
    ]
  },
  "processes": {
    "fuel": { "burnTime": 100, "residue": { "material": "Ashes", "amount": 72072000 } },
    "smelting": { "material": "Ashes", "amount": 162162000 }
  }
}
```

| 字段 | v1 约定 |
| --- | --- |
| `id`、`name`、`localName` | 必填。内置 ID 为 1–9999 的整数；规范名匹配 `^[A-Za-z][A-Za-z0-9_]*$`，保留大小写。不要用展示名反推本地名，例如 Iron 的本地名是 Fe。 |
| `displayName`、`aliases`、`source` | 缺省分别为规范名、空列表、空来源。展示名不可为空白；别名是无重复的有序字符串列表，沿用规范名拼写规则。来源出现时必须同时有 `id` 和 `name`；保留 `BuildCraft\|Core` 等历史拼写，不按 Minecraft 资源 ID 校验。 |
| `color`、`texture`、`alpha`、`chemicalFormula` | 前两项必填，颜色为 `#RRGGBB`，纹理取枚举名或显式 `null`。不能将空纹理转成 DULL 或 NONE。透明度为 0–255，默认 255；化学式默认空串，保留 Unicode。 |
| `physical` | 必填。必须有 `meltingPointKelvin`、`boilingPointKelvin`（非负整数 K）和 `density`（非负有限 float），均可为零。可选子对象 `atomicProperties` 一旦出现须给全 `protons/electrons/neutrons/additionalMass` 四个 long；缺省沿用 `GT6_DEFAULT`。前三项非负，最后一项允许负数，如 Magic 为 -1。 |
| `properties`、`forms`、`processingFlags`、`classifications` | 前两项必填，允许空数组；后两项默认空数组。均为无重复字符串集合。沿用属性闭包和形态校验，区分 `LENSES` 与 `lens`，不由分类推导形态。 |
| `tools` | 可选，出现时给全 `types`、`speed`、`durability`、`quality`（int、float、long、int），均须非负且有限。缺省使用 Builder 的无工具配置。 |
| `composition` | 可选。正整数 long `divider` 和有序非空 `parts`，每项为材料键与正 long 数量。数量为 GT 原始单位，1 U = 648648000。不要约分或要求总量等于 `divider × U`；Bentonite 就不满足该等式。 |
| `processes` | 可选。只收下列显式输入，不回写特殊工艺、分解、附属扩展或运行时绑定。 |

**工艺的缺省和零值不同。** 目标包含 `material`（规范名）和 `amount`（非负 long，GT 原始单位），如 `{ "material": "Almandine", "amount": 0 }`。

- `smelting`、`crushing`、`pulverizing` 分别调用同名 Builder 方法。未写时由 Builder 补自身 1 U；显式 0 必须保留，如 Almandine 的熔炼目标。
- `solidifying`、`bending`、`compressing`、`cutting`、`forging`、`smashing`、`working` 显式映射到[七种既有处理目标](../../../api/common/src/main/java/gregtech/api/material/process/MaterialProcessKeys.java)，经 `legacyTargetName` 取得 `processing(kind, name, amount)` 的内部名称，例如 `forging → Forging`。JSON 只接受左侧拼写。缺省不添加规则；Porcelain 的 0 数量规则不能删除。
- `fuel` 出现时必填 `burnTime`（每 U 的 tick 数，非负 long），可选 `residue` 目标；无残留时传空灰烬名和 0。拒绝既无热值又无残留的空规则。无灰烬燃料不等于无燃料。
- `oreProcessing` 含有序 `byproducts` 字符串数组和整数 `oreMultiplier`、`processingMultiplier`（1–127），默认分别为 `[]`、1、1。仅指定倍率也有效，如 Iron 的矿石倍率为 3。

## JSON v1：替代组

替代组描述“这里可以用哪些材料”，不是要注册的新材料。把 53 个组集中放在 `groups.json`，以组名为键。普通组直接列出成员；需要指定展示名或复用其他组的成员时才用对象。以下节选的 `membersFrom` 引用同一文件中另有定义的基础组：

```json
{
  "AnyAmber": [],
  "AnyAshes": ["Ashes", "DarkAshes"],
  "AnyIronSteel": { "displayName": "AnyIron-Steel", "members": ["Knightmetal", "Steel"] },
  "AnyWood": { "membersFrom": ["AnyUntreatedWood", "AnyTreatedWood"], "members": [] },
  "AnyWoodOrPlastic": {
    "membersFrom": ["AnyUntreatedWood", "AnyTreatedWood", "AnyPlastic"],
    "members": ["PetrifiedWood"]
  }
}
```

- 数组是 `{ "members": [...] }` 的简写。对象形式必须提供有序 `members`，不再重复填写组名。允许空组和 `AnyCoal/Carbon` 这样的旧组名。可选 `displayName` 缺省为组名，同时写入展示名和本地名。组固定使用 ID -1、`group()`、`texture(null)`、`HIDDEN`，其余沿用 Builder 默认值，禁止自填 ID 和真实材料字段。
- 可选 `membersFrom` 只为复用[原木材组的列表拼接](properties-forms-and-tags.md)而设。先按名字收齐组，再依次复制所列基础组的直接成员，最后追加自身 `members`。只允许引用不带 `membersFrom` 的组，拒绝未知源、重复成员和递归展开。它不创建嵌套组关系，也不展开 `members` 中的普通组引用。验收时 AnyWood 和 AnyWoodOrPlastic 应分别保持 32、36 个直接成员及其原顺序。

## 只在构建期检查材料

把树皮的 `processes.smelting` 错写成 `processes.smelitng`，解码器可能按缺省规则将“熔炼为灰烬”变成“熔炼为自身”。**应当在开发者编译时发现，而不是等玩家启动游戏才发现。** 材料随包发布，只维护一套 Java 读法，不要求编辑器插件，不维护第二份字段定义。这里的“编译期”指 Gradle 在模组编译前执行检查，不是让 javac 理解 JSON。

| 场景 | 实施后怎么做 |
| --- | --- |
| 改了某个参数，想马上知道有没有写错 | `./gradlew :core:verifyMaterialCatalog`，不启动 Minecraft。 |
| 增删或移动文件 | 先 `./gradlew :core:updateMaterialIndex`，再单独运行上面的检查。只有更新命令可以改清单。 |
| 正常编译或打包模组 | 两个版本节点的 `compileJava` 都依赖同一项检查。只改 JSON、Java 无变化时也必须能拦住错误。 |
| CI | 现有 `:core:check` 运行同一项检查和回归测试；两平台组装后再核对是否原样打包。 |
| 游戏启动 | 只按清单解码、构造和注册。不扫描源码目录，不统计未知键，不计算拼写建议，不重复执行构建检查。 |

### 拼写错误如何发现

字段名只写在解码器里。对清单、材料、组对象和所有子对象，用同一套必填、可选取值方法，底层按原名 `get`，必要时用 `containsKey` 区分缺失和显式 null。可选项即使缺省也要查询，不能先遍历实际键再选择性读取。

构建工具在调用同一解码器前，给每层对象套一个**仅构建时使用的 Map 视图**，记录该对象实际查询过的键。解码成功后逐层取“实际输入的键 − 查询过的键”，只要还有剩余就失败：

```text
输入的键：fuel, smelitng
解码器查询的键：fuel, smelting, crushing, ……
未被读取的键：smelitng → 构建失败
compounds/bark.json (Bark): processes.smelitng: unknown field; did you mean smelting?
```

- 按对象实例分别记录，覆盖数组中的每个对象。仅查询具体字段算读取；不要先复制整张表丢失记录。`groups.json` 的根键是动态组名，不做上述减法，改按 `^[A-Za-z][A-Za-z0-9_/]*$` 检查；其对象形式的值仍须检查未读字段。
- 诊断给出文件、可用的规范名、完整字段路径及原因，数组从 0 开始。只在本层有唯一近似项时提示，不自动纠正。若解码已因缺少必填项等原因中止，优先报原错误，不能把尚未读取的合法键都报错。
- 游戏传入普通 Map，不带记录器或校验模式开关。生产代码仍须正确区分缺省、零和 null，精确转换数值，遵守已有 Builder 和注册约束。资源读取和解码错误带文件路径，注册错误保留材料键和原异常。由 [GTMaterialRegistry.init](../../../core/src/main/java/gregtech/engine/material/GTMaterialRegistry.java) 初始化时失败进入 `FAILED`，不回退旧表。
- **取舍**：绕过 Gradle 直接从 IDE 跑游戏或手改成品 JAR，不能保证发现未知键。拼错后恰好是另一个有效材料，或新建了名称合法却无人引用的组，也要靠差异评审发现。

### 构建检查与反例

| 检查范围 | 必须覆盖 |
| --- | --- |
| 清单与原文 | 根目录、六类路径、完整性和顺序；清单非空、无重复、版本为整数 1。原始 UTF-8、语法、重复键（含首值为 null）和尾随内容错误必须失败。不要先用会覆盖重名键的工具重写 JSON。 |
| 字段 | 清单、材料根、组对象、`physical.atomicProperties`、`tools`、`composition.parts[]`、工艺目标、`fuel.residue` 等逐层测错键。既测可选项写错，也测正确项仍存在却多写了 `physical.meltingPiontKelvin`。断言具体错误路径。 |
| 类型和范围 | 缺必填项、非法 null、集合重复、字符串代数字、`1.0` 或 `1e0` 代整数、溢出和非有限 float 均失败。整数只从 `Long` 精确转换，不截断；颜色匹配 `^#[0-9A-Fa-f]{6}$`。除 `texture` 外不接受 null。 |
| 词表 | 严格区分大小写。形态沿用 [MaterialForms.validate](../../../core/src/main/java/gregtech/content/data/generated/MaterialForms.java)（`LENSES` 和 `lens` 都合法）；纹理限 [modeled()](../../../api/common/src/main/java/gregtech/api/material/MaterialTextureSet.java) 或 null。`processingFlags` 用 `MaterialProcessingFlag`，内置 `classifications` 目前只允许 `wood_family`。`properties` 禁止直接写分解派生项 `CENTRIFUGE`、`ELECTROLYSER`、`DECOMPOSABLE`。不收紧附属 API。 |
| 完整目录 | 收齐后按内置规范名检查引用，允许前向引用，不接受别名或附属兜底。组分、工艺目标、残留和副产物必须指向真实材料，`members` 可指向材料或组。覆盖身份与别名冲突、未知引用、组环、`membersFrom` 多层引用或展开后重复。通过现有正式初始化路径验证 [MaterialLinker](../../../core/src/main/java/gregtech/engine/material/MaterialLinker.java) 与冻结结果，不另写注册器。 |
| 正例与默认值 | 空纹理、空形态、空组、`AnyCoal/Carbon`、Magic 负附加质量、Bentonite 组分、零工艺目标、无残留燃料和仅倍率的矿石规则都要通过。断言实际声明值及有序列表，防止读了字段却没有应用。 |

构建工具使用 `JsonMaps.strictObject`，在原有重复键检查之外拒绝 `01`、`\u+001` 等非法写法。它与 `JsonMaps.object` 复用同一解析实现，不改变配方等现有调用方，也不在游戏中二次解析。

### Gradle 与 CI 接线

1. **一个工具，两个任务**。[MaterialCatalogTool](../../../core/src/test/java/gregtech/content/material/catalog/MaterialCatalogTool.java) 放在 core 测试源码集，参照 [apiContracts](../../../api/common/build.gradle) 在 [core/build.gradle](../../../core/build.gradle) 注册 Java 17 `JavaExec`，依赖 `testClasses`、用 `sourceSets.test.runtimeClasspath`。`verifyMaterialCatalog` 只读，传入真实材料源码根并声明为输入；`updateMaterialIndex` 只写清单，不能依赖验证通过，也不能被编译、检查或 CI 自动调用。工具和反例不进发行包。
2. **接在模组编译前，不挂回 core 自身编译**。`:core:check` 和 [minecraft/build.gradle](../../../minecraft/build.gradle) 中两节点的 `compileJava` 均 `dependsOn ':core:verifyMaterialCatalog'`。校验器先要编译 core 才能调用真实解码器，反挂 `:core:compileJava`、`:core:classes` 或 `:core:processResources` 会成环。单跑 `:core:compileJava` 不查材料；仓库根 `compileJava` [委托给 Forge 节点](../../../gradle/stonecutter-native.gradle)。不要把整个 `:core:test` 挂到日常编译上。
3. **日常检查与测试分开**。只读任务检查六个目录、清单、替代组和全部材料，再用 `MaterialTestFixture` 验证打包前的 classpath 能走正式入口到 `READY`。反例、清单生成幂等性、属性变更不影响清单、检查失败不改源码等放普通 JUnit，使用临时目录。沿用 [MaterialRegistrationTest](../../../core/src/test/java/gregtech/engine/material/MaterialRegistrationTest.java) 的独立 JVM 回归附属与注册失败行为。
4. **沿用现有 CI**。[build.yml](../../../.github/workflows/build.yml) 已覆盖 `core/**`、`minecraft/**`、`tools/resources/**`。`verify` 已运行 `:core:check`，失败会阻止 `build`；不新开流程，不改触发或发布条件。扩展两节点 `Verify packaged resources` 和[资源检查脚本](../../../tools/resources/check_packaged_resources.py)，增加 `--material-source core/src/main/resources/gt6ce/materials`，逐路径、逐字节比较 **源码 → 处理后资源 → 最终 JAR**，包括根下两份 JSON。材料文件不计入 450 个模型和方块状态 JSON 预算。即使处理目录和 JAR 同时缺少同一份文件，也应失败。
5. **验证是否真的拦住错误**。先用 `--dry-run` 核对 `:core:check`、`compileBothPlatforms`、Forge `distributionJar`、NeoForge `jar` 的任务图，再在干净的临时副本只改一个可选字段名，实跑确认两节点都失败，恢复后通过。另测漏列文件、删除打包条目和字节变化。同步[验证路由](../../development/validation/routes.yaml)的 `tools/resources/**`、[构建验证文档](../../development/validation/README.md)和[资源工具用法](../../../tools/resources/README.md)。

## 实施顺序与验收

| 阶段 | 动作 | 进入下一阶段的条件 |
| --- | --- | --- |
| 1. 固定基线 | 记录开工提交和相关本地差异。执行七类 `definitions()`，记录原始声明、附加工艺后的目录和无附属注册结果。一次性导出工具放 `work/local-tools/`，快照放 `work/562/`。 | 区分集合与有序列表，能重复生成相同结果。不能用已遗失的历史导入工具、旧 GameTest 快照或本文中的计数代替。 |
| 2. 验证解码 | 用小型样本开发解码器、清单工具和构建检查，先跑正反例，生产仍走旧表。 | 同一声明经 Builder 重建后结构相等；未知键包括可选项拼错均可定位。独立 JVM 的附属生命周期测试仍通过。 |
| 3. 全量转换 | 写入前检查文件名冲突，禁止覆盖。导出每种材料及合并的组文件；复核 Builder 默认值与属性闭包，保留旧表来源说明。生成清单，接入全量测试和 CI。新旧输入执行同一套特殊工艺、分解、排序逻辑。 | 逐类将新旧声明按规范名排序后比较 `List<Declaration>`，不重排成员、组分或副产物。再比较最终目录、别名、物品和方块定义顺序与 ID、完整流体记录。浮点按 float 值精确比较。差异必须为零。 |
| 4. 切换入口 | 将 `collect()` 的七次收集替换为新加载器，移除 `catalog` 下七个旧表及临时双读。保留 `DecompositionMaterials`、`SpecialProcessData`、`SpecialProcessMaterialFacts` 和同名的 [generated 符号门面](../../../core/src/main/java/gregtech/content/material/generated)。补齐正式入口失败测试。 | 不改公开 API、附属 ID 分配、注册键、存档或网络格式。通过下述正式验收，更新[目录文档](catalog-and-registration.md)、[包职责](../../architecture/packages/content.md)、[资源指南](../../architecture/resources.md)和本专题状态。 |

全量对照分两步：解码结果在同一 JVM 内对比 record；涉及安装的检查分别用旧版和候选版启动独立 JVM（候选入口可在 `work/` 中单独编译，不能在生产加切换开关）。固定相同的附属集合，输出到 `work/562/` 后逐行比对。物品行包括命名空间、基础 ID、最终 ID、前缀、材料名与数值 ID，方块行同样保留冲突后缀和顺序。只对无序映射按键排序，不能重置生产注册表或只比较总数。

**正式验收**（实施时在仓库根目录运行，按[验证路由](../../development/validation/README.md)补全实际路径命中的检查）：

- **常驻测试**：运行 `./gradlew :core:check :worldgen-tools:check` 和路由要求的 [JUnit](../../development/validation/checks/junit.md)。核对 `:core:verifyMaterialCatalog`、新增反例与 `MaterialCatalogTest`、`MaterialGroupsTest`、`MaterialRegistrationTest`、`MaterialFormCatalogTest`、`MaterialDecompositionPlannerTest` 确实执行。迁移计数不作为日后新增材料的硬编码上限。
- **构建与打包**：按[编译](../../development/validation/checks/compile.md)、[格式](../../development/validation/checks/format.md)、[组装](../../development/validation/checks/assemble.md)执行。对最终 Forge `distributionJar`、NeoForge `jar` 分别运行上述发行资源检查。不能用 `directCoreResources` 或 `runData` 代替。
- **实际加载**：CI 不运行 [GameTest](../../development/validation/checks/gametest.md)，本地须对两节点分别运行，重点看 `MaterialReloadTests`、`MaterialTagConvergenceTests`。用发行包启动客户端和专用服务端，测试附属、进服和旧存档副本；重载前后材料身份和物品键不变，标签与配方仍能更新。

**回退**：比对失败不切换。切换后若发现发行缺件或行为差异，恢复同一基线的 Java 七表和旧入口，同时撤回加载器、JSON、依赖这些文件的检查任务、测试和 CI 参数，再按旧流程验证。不得引入运行期兜底。本次以注册键完全一致为发布条件，不安排存档迁移。

## 设计阶段的实验（非正式验收）

在 `bc5b79ca0` 上，用临时探针将七类声明导出并读回，JDK 17 和 21 均通过 803 条声明的逐条比较（750 个正 ID、53 个组、318 个别名）。无附属的 core 初始化均到达 READY；29,302 条材料物品定义、3,429 条材料方块定义和 537 条流体目录记录与原输入一致。它们不是平台实际注册总数。

独立 JVM 仅测收集阶段，每种方案启动 10 次，去掉首轮后取中位数。将声明按字母分成 17 份的实验耗时约 127–137 ms，每条声明单独一份（含组，共 803 份）的实验约 201–216 ms。两者相差约 64–89 ms。考虑到启动时只读一次，本方案优先让开发者按材料名查找和独立修改，不为缩短这段时间引入字母分段、构建期合并或二进制中间格式。

探针使用了展开后的组成员和实验字段名，计时不是本方案 750 个材料文件加集中组文件的实测值，也不是完整游戏启动耗时。实验不证明正式解码器、平台或存档兼容性，也不代表 26.x 运行或元空间收益。

## 实施验证与边界

- **输入与来源**：开工版本 `bc5b79ca0`，当时本地仅有本专题索引与交接文档修改。执行七张表的 `definitions()`，在无附属的独立 JDK 17 进程重复生成快照，14 份文件逐字节一致。原表来自 GT6 MT/TD 导入及移植端修正，历史提取器不可用；此次按实际声明导出，未从游戏快照反推。
- **切换前**：在 JDK 17 和 21 分别按类和规范名逐条比较 record：元素 158、化合物 390、矿石 120、石材 28、木材 32、特殊材料 22、组 53。保留 float 值及别名、组分、成员、副产物顺序，附加同一套工艺和分解规则后 803 条仍完全相等；单独读取未启动注册。
- **安装与发行**：每个版本在独立 JVM 走正式初始化到 `READY`。安装顺序（含两个哨兵）、1,123 个名称映射（含 318 个别名）、29,302 条材料物品定义、3,429 条材料方块定义和 537 条完整流体记录均零差异。这些是无附属 core 定义数，不是平台注册总数。切换后从两个最终 JAR 再读并初始化也逐行相同；各包中 752 份材料文件和源码、处理目录逐字节一致。
- **构建期拦截**：在已成功编译的隔离副本中，仅把树皮的 `processes.smelting` 改为 `processes.smelitng`。双节点分别编译均被 `:core:verifyMaterialCatalog` 拦截，定位文件、材料、字段并建议 `smelting`；恢复后检查通过，两个节点均无需重编 Java。
- **运行回归**：Forge 1.20.1 的 348 项和 NeoForge 1.21.1 的 363 项 GameTest 最终均通过。两次真实重载前后，材料与别名保持对象身份，物品注册键集合不变；标签与配方回归通过。Forge 有一轮 ZPM 放电机挖掘掉落断言失败，未修改代码，在另一全新目录复跑未重现，原因未定。另以各发行 JAR 和测试探针在独立 JVM 验证附属发现、声明合并与失败隔离，各 12 个场景通过。
- **实机边界**：NeoForge 21.1.252 客户端在断网隔离环境中，以 1.0.10 发行包和 GuideME 21.1.22 进入原 1.0.9 的单人旧档副本，正常保存退出。未验证 Forge 发行客户端及其旧档、两平台发行版专用服务端、第三方材料附属与联机进服。GameTest 和 SPI 探针不能替代这些场景。
