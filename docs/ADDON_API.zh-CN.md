# 附属与脚本扩展入口

本页面向附属与脚本作者；宿主实现的分层见[API 包职责](architecture/packages/api.md)。开发版附属需固定匹配的 GT6CE 运行时、平台和 SDK 构建。

按需阅读：[契约入口](#按需求找契约) · [库与 SDK](#独立库与-sdk-构建) · [多方块声明](#多方块声明api-13) · [机器配方数据包](#机器配方数据包api-17) · [输出与诊断](#主动输出与诊断api-13) · [布局 JSON](#布局-json-与-kubejs) · [预览与交互](#预览与部件交互)。

## 按需求找契约

| 需求 | 入口 | 时机/限制 |
| --- | --- | --- |
| 注册附属及配方就绪回调 | [GregTechAddon](../api/common/src/main/java/gregtech/api/addon/GregTechAddon.java)、[GregTechAddons](../api/common/src/main/java/gregtech/api/addon/GregTechAddons.java) | 在附属模组构造阶段注册；配方就绪后不接受迟注册 |
| 材料、形态、前缀、成分与矿物生成 | [AddonMaterialContributor](../api/common/src/main/java/gregtech/api/addon/material/AddonMaterialContributor.java) | ServiceLoader 早期收集纯声明，`link()` 在后续链接阶段执行 |
| 配方表、机器、布局、部件与管道 | [AddonMachineContributor](../api/common/src/main/java/gregtech/api/addon/machine/AddonMachineContributor.java) | 材料初始化后、机器注册前收集，不在回调中手工注册方块 |
| 机器与结构显式绑定 | `AddonMachine.withStructure(StructureLayout)`、`MultiblockMachine` | 在机器贡献阶段提交；缺少结构、冲突绑定和无效布局直接报错 |
| 字符层图与重复层 | `StructureLayout.pattern`、`StructurePattern`、`LayoutRepeat` | 统一编译为布局单元；`count` 检查图案数量，`require` 检查世界匹配结果 |
| 部件接入规则 | `StructurePorts`、`PortRule` | 在角色权限内收紧面、槽位、物品/流体过滤；主动输出沿用同一限制 |
| 结构状态与失败诊断 | `StructureAccess`、`AddonStructures`、`StructureProblem` | 在逻辑服务端读取宿主快照或按需诊断，不加载区块、不改变部件归属 |
| 能源/物品/流体/加载器等游戏能力 | [api.addon.platform](../api/minecraft/src/main/java/gregtech/api/addon/platform) | Minecraft 类型桥接，使用匹配版本和加载器的 SDK |
| KubeJS 脚本扩展 | 两节点的 `gregtech.compat.kubejs`、core 的 `engine.kubejs` | 原生插件接入与纯声明规则分层；使用对应平台版本 |
| 数据驱动机器配方、移除与优先级 | [MachineRecipeDocuments](../api/common/src/main/java/gregtech/api/addon/recipe/MachineRecipeDocuments.java)、[MachineRecipeDocumentType](../api/common/src/main/java/gregtech/api/addon/recipe/MachineRecipeDocumentType.java) | 文档 API 1.7；自定义类型在模组构造阶段注册，`dispatchRecipesReady` 后关闭 |

材料与机器 SPI 分别使用资源文件 `META-INF/services/gregtech.api.addon.material.AddonMaterialContributor`、`META-INF/services/gregtech.api.addon.machine.AddonMachineContributor` 列出实现类。按接口声明提供附属自身 ID 和纯数据；命名、范围与冲突规则以接口和 `AddonNames` 等校验为准。不要新用已标记弃用的 `GregTechMaterialContributor`。

`GregTechAddons` 的生命周期是单次的，重复 ID、迟注册或回调失败会明确报错；附属不调用平台负责的 `dispatchRecipesReady`。需要全新生命周期的测试应使用独立 JVM，不添加生产 reset 入口绕过约束；测试边界见[验证与验收](development/validation/README.md)。附属版本约束应通过加载器依赖范围和配套 SDK 固定。

## 独立库与 SDK 构建

所有 API 源码内联自独立仓库 [GregTech6API](https://github.com/GregTech6CE/GregTech6API)（锁定 a9c879176，基线 API 1.2.0）；主库的 `api/` 是直接跟踪的源码，不是 Git 子模块，普通 `git clone` 即可。修改公共签名时直接在本仓库 `api/` 内更新，并在提交信息中记录 API 版本变化；主库构建不自动跟随远程分支。

命令在仓库根执行：

```bash
./gradlew :api:check :api:assemble
./gradlew :minecraft:1.20.1-forge:addonSdk
./gradlew :minecraft:1.21.1-neoforge:addonSdk
```

构建 SDK 时按目标平台选择一条命令；修改共享 API 源码后的验收按[验证与验收](development/validation/README.md)执行。Windows 使用 `.\gradlew.bat`。`:api` 使用 Java 17，仅依赖 JDK，不配置 Minecraft、Stonecutter 或模组资源；可通过 `JAVA17_HOME` 提供工具链。

| 产物坐标 | 内容与输出 |
| --- | --- |
| `gregtech:gt6ce-api:1.14.0` | Java 17 公共协议、模型、声明和宿主服务接口；`api/common/build/libs/` |
| `gregtech:gt6ce-addon-sdk-1.20.1-forge:1.14.0` | Java 17、Mojang 名称的 Forge 游戏侧 API；对应节点 `build/addon-sdk/` |
| `gregtech:gt6ce-addon-sdk-1.21.1-neoforge:1.14.0` | Java 21 的 NeoForge 游戏侧 API；对应节点 `build/addon-sdk/` |

这些是构建配置中的坐标，不表示已发布到公共 Maven 仓库。版本规则见下节[API 版本](#api-版本)。

`addonSdk` 同时构建公共库与目标平台 SDK 的 binary、sources 和 javadoc JAR。平台源码位于 `api/minecraft/src/main/java/`，由独立 `:api-platform:<node>` 项目经 Stonecutter 编译，不复制公共库类，也不包含 core/main 实现。原始产物在 `api/minecraft/versions/<node>/build/libs/`；主库的兼容命令将 SDK 复制到对应模组节点 `build/addon-sdk/`。`addonSdkJar` 仅导出平台编译 JAR。两平台 SDK 不能互换，消费者须配置对应 Minecraft/加载器开发环境。

公共库配置了 `api` Maven publication；独立平台项目配置了 `addonApi` publication，其 POM 仅声明公共 API 库的编译依赖。可用 `:api:generatePomFileForApiPublication` 或 `:api-platform:1.20.1-forge:generatePomFileForAddonApiPublication` 检查元数据，不必实际发布。主库保留同名 POM 生成委托入口。发布仓库需另行配置，发布操作不属于普通构建。

附属通过 Maven 使用平台 SDK 时应选择 `compileOnly`；直接使用本地文件时须同时提供公共 API JAR 和目标平台 SDK JAR。运行时由 GT6CE 模组携带唯一的一份公共及游戏 API，附属不可重新打包这些类。SDK 不能作为独立模组放进 `mods/`。

`AddonRuntime`、`AddonPlatform`、`AddonLoader` 的实现仍由宿主在原有初始化阶段绑定。独立库允许声明和纯模型操作；材料目录、物品与配方查询仍要求宿主就绪。SPI provider 资源留在宿主或附属，不能跟随接口复制进公共库。客户端接口只能由客户端入口加载。

## API 版本

当前分支使用 API `1.14.0`，版本独立于模组版本，以 [api/common/build.gradle](../api/common/build.gradle) 为准。API `1.14.0` 移除了自 `1.12.0` 起弃用的运行时版本入口 `GregTechAddons.apiVersion()` / `API_VERSION` / `apiMajor()` / `apiMinor()` 与 `GregTechAddon.Context.apiVersion()`，不再在 `:api` 中暴露运行时版本号查询。API `1.13.0` 在 `gregtech.api.addon.worldgen` 新增 `BedrockOreDeclaration`，并在 `AddonMaterialContributor` 新增默认方法 `bedrockOres()`，允许附属为主世界、下界或自定义维度声明自然基岩矿及可选指示花。API `1.12.0` 在 `AddonFluids` 新增只读查询 `simple(FluidStack)` / `simple(Fluid)`（与 `gas`、`acid`、`plasma`、`magic` 对齐，用于判断流体是否属于 GT6 `SIMPLE` 流体）。旧材料句柄、材料注册和模具浇铸接口的升级方式见[旧入口迁移](addon/compatibility.md#旧入口迁移)。

API 1.9 新增 `SpecialProcessMethod`、`SpecialProcessValue` 与 `SpecialProcessesView`。附属通过 `MaterialInfoTool.Registrar.registerSpecialProcess(...)` 声明 typed target／reagent 规则，再通过 `MaterialCatalogView.specialProcesses()` 当前发布快照读取；target 和 reagent 必须绑定同一个 `MaterialProcessKey`。

特殊工艺试剂与产物按 `MaterialCatalogView.formBindings()` 已发布的实际形态解析。流体试剂的 `reagentAmount` 和流体产物的 `millibuckets` 直接使用 mB；水和岩浆的原版流体身份也发布为材料形态，不要求内部 `MATERIAL_FLUID_UNIT` 换算条目；`anyForm(new SpecialProcessValue.Reagent())` 从该材料已发布的形态中选择可解析的试剂；若同时存在物品与流体形态，数量单位存在歧义，必须显式限定试剂形态。物品试剂数量不得超过单栈上限。`recipeMap` 在平台配方表完成注册后解析，未知表会记录警告并跳过该方法。目标声明中的产物材料必须在定义冻结时存在，可引用其他材料而不会修改该材料的声明；未知名称会使注册失败，原有附属需要修正拼写或先注册对应材料。任一必需产物无法解析时整行拒绝，日志按输入、试剂、物品产物、流体产物、空产物和配方表拒绝分类汇总，避免发布缺少产物的配方。

API 1.9 同期将宿主内部的 `SpecialProcessMethods` 移至 `gregtech.content.material`，将 `SpecialProcessData` 与 `SpecialProcessMaterialFacts` 移至 `gregtech.content.material.catalog`，并移除了 `MaterialPublication.platformGenerationPublished`。附属通过 `GregTechMaterials` 公共视图读取特殊工艺。

宿主专用的 `StructureGrid` 与 `RecipeMapSpec` 不属于附属契约：它们分别位于 `gregtech.content.multiblock` 与 `gregtech.content.recipe`，编码内置多方块几何和配方表，附属不应依赖。

公共 API 的契约检查、SDK 与平台检查见[验证与验收](development/validation/README.md)。移动到 API 包的可变模型或内部辅助类不自动获得长期兼容保证。

## 附属矿物生成（API 1.11）

API 1.11 为矿脉和小矿增加绝对高度声明。使用新构造器的附属应通过加载器依赖范围和配套 SDK 固定所需的宿主版本。

在 `AddonMaterialContributor.oreVeins()` 和 `smallOres()` 中返回声明。已有构造器继续使用原版 GT6 的 `0..255` 坐标，主世界按旧规则换算。API 1.11 新增 `HeightCoordinates` 枚举，在 `OreVeinDeclaration` 与 `SmallOreDeclaration` 的 record 末尾增加 `coordinates`。原 11 参数和 6 参数构造器仍可供已编译的附属调用，并委托给同一套注册流程。通过反射枚举 record 组件会多出一个字段，按组件构造实例时应读取新签名。选 `ABSOLUTE` 时，两端点均可取 −2032～2031 且包含端点，落矿前按地形裁剪。旧坐标散矿沿用转换后左闭右开的高度区间。

```java
new SmallOreDeclaration("deep_iron", SmallOreDeclaration.OVERWORLD,
        -56, -12, 4, "Iron", HeightCoordinates.ABSOLUTE)
```

### 宿主岩石偏好（API 1.12）

API 1.12 在 `OreVeinDeclaration` 末尾新增 `List<String> hostRocks` 组件，并提供 `.withHostRocks(...)` 便捷方法；原有 11 参、12 参构造器继续默认 `List.of()`（不限制宿主岩石），保持对既有附属的源码与二进制兼容。

- `hostRocks` 接受非空岩石材料名列表（如 `"Basalt"`、`"GraniteBlack"`、`"Limestone"`、`"Deepslate"`），按首次出现顺序去重。
- 在启用地质岩层与 `worldgen.veins.HostMatchingEnabled` 的维度中，规划器优先匹配精确宿主岩层（`EXACT`），其次匹配同地质省岩层（`PROVINCE`）；保底矿脉在全区均无匹配时以首项 `hostRocks.get(0)` 生成不规则侵入围岩包壳（仅替换普通自然岩石），非保底额外矿脉在无自然匹配时跳过。
- 宿主岩石列表也会同步展示在 JEI / EMI 大矿脉图鉴页的宿主槽位与文字提示中。

### 附属基岩矿声明（API 1.13）

API 1.13 新增 `gregtech.api.addon.worldgen.BedrockOreDeclaration(name, dimension, material, chanceDivisor, indicatorFlower)`（另提供省略 `indicatorFlower` 的 4 参数构造器，默认为 `null`），并在 `AddonMaterialContributor` 新增 `default List<BedrockOreDeclaration> bedrockOres()`：

```java
// 例：行星附属在自定义火星维度为血石声明基岩矿
new BedrockOreDeclaration("adamantine", "planets:mars", "Adamantine", 8000, "planets:martian_lily")
```

- `name` 采用内置小写名称风格，同一维度内与内置基岩矿或其他附属重名时在启动阶段直接报错；`dimension` 接受任意合法 `namespace:path`。
- `material` 支持本附属声明了 `ores()` 的材料，也支持内置带有 `GENERATE_ORE` 或 `ORES` 形态标记的材料（如 `Adamantine`）；宿主会在注册阶段自动为这些材料补齐矿石方块形态。
- `chanceDivisor` 必须为正整数，表示 100% 密度下的基准每区块概率分母（`1 / chanceDivisor`）。在非主世界的自定义维度中直接使用声明分母（不做主世界地层深度修正），并同样遵循 `worldgen.bedrock.DensityPercent`、`DisabledDimensions`、`DisabledOres`、`ChanceOverrides` 配置；生成高度自动跟随目标维度的 `Level#getMinBuildHeight()` 基岩底板。
- `indicatorFlower` 可为 `null`（仅放粗矿石子）、省略命名空间的 GT6CE 指示花名（如 `"flower_orechid"`，自动规范化为 `"gt6ce:flower_orechid"`），或完整的 `namespace:path` 外部方块 ID（如 `"planets:martian_lily"`）。若运行期目标方块未注册，地表指示物放置会自动退回为粗矿石子。
- 内置数据包已为主世界和下界挂载 `gt6ce:gt_bedrock_ores`；为自定义维度声明基岩矿时，需由附属通过目标加载器的 biome modifier 为对应群系挂载 `gt6ce:gt_bedrock_ores`。声明后的基岩矿会自动进入 JEI / EMI 基岩矿图鉴、服务端快照同步与 `/locate gt6ce bedrock_ore` 找矿定位。

内置数据包为主世界、末地挂载矿脉，为主世界、下界、末地挂载散矿，为主世界、下界挂载基岩矿。给其他维度添加声明时，用目标加载器的 biome modifier 挂载对应的 `gt6ce:gt_ore_veins`、`gt6ce:gt_small_ores` 或 `gt6ce:gt_bedrock_ores` placed feature。

主世界附属大矿脉先使用内置矿脉保底网格的空格。其余声明共用独立的保底网格，网格边长随声明数量调整。两组附属都参与主世界额外矿脉的权重抽签，保底候选仍要求存在声明高度内的可用岩石。

末地附属大矿脉参与每格的权重抽签，并在各规划区获得一个附加候选。保底规划会先查附近，然后查同区内的岛屿，寻找声明高度范围内的有效宿主。该范围没有可用岩石时，区域可以没有这条矿脉。

进入世界或重载数据包时，服务端把各维度启用的矿物生成特性和可用高度范围同步给 JEI 与 EMI。未挂载对应特性、或在裁剪后没有可用高度的声明不会列入当前世界的图鉴。

矿物图鉴使用独立的可选同步通道。连接旧服务端时，原版维度沿用默认地形高度，自定义维度沿用附属声明。

## 机器配方数据包（API 1.7）

`gt6ce:machine` 向已有机器配方表追加或覆盖行，`gt6ce:machine_removal` 删除行。数据包路径按目标版本的配方目录（`data/<namespace>/recipes/`，1.21.1 为单数 `recipe/`）。处理顺序固定：恢复基线、重建标签与生成行、应用移除、最后应用追加；移除只能匹配基线和生成行，追加看到的是最终静态集合。同一行的显式 `priority` 决定查找优先级，较高者优先，相同值保持发布顺序。

### 格式

追加示例：

```json
{
  "type": "gt6ce:machine",
  "map": "gt.recipe.crusher",
  "item_inputs":  [{"item": "minecraft:stone", "count": 1}],
  "fluid_inputs": [{"tag": "forge:water", "amount": 1000}],
  "item_outputs": [{"tag": "forge:gravel", "count": 1, "chance": 10000}],
  "fluid_outputs":[{"fluid": "minecraft:water", "amount": 100}],
  "eu_per_tick": 16,
  "duration": 20,
  "special": 0,
  "priority": 5
}
```

- `map` 是内部配方表名（如 `gt.recipe.crusher`），不是注册 ID；未知名字拒绝该行。追加文档至少需要一个输入和一个输出。
- `item_inputs` / `item_outputs` 的条目必须且只能写一种身份：
  - `item`：物品注册 ID，格式为 `namespace:path`。
  - `tag`：标签 ID（不带 `#`）。输入标签表示任意成员；输出标签在加载时按注册 ID 字母序取首个成员作为具体产出，空标签拒绝该行。
  - `material` + `form`：材料名和形态名，加载时解析为具体物品。两者大小写不敏感；追加时名称未知或形态不存在会拒绝该行，移除条件则记录诊断且不匹配。
- `fluid_inputs` / `fluid_outputs` 的条目写 `fluid` 或 `tag` 二选一，不接受 `material`+`form`。
- `count` 省略为 1；追加时物品输入和输出都必须至少为 1。`chance` 省略为 10000（万分比），追加时必须至少为 1。
- `fluid_inputs` 的 `amount` 在追加时必填，0 表示只检查该流体存在、不消耗数量；移除时可省略，省略表示不限数量。`fluid_outputs` 的 `amount` 在追加时必须至少为 1。流体输出也接受 `tag`，同样取字母序首个成员。
- `material_input` 是整行的材料单位规则，不是普通输入槽：`{"material":"Steel","units":"2U","forms":["ingot","block"],"rounding":"whole_outputs"}`。`units` 支持 `2U`、`1/2U` 这样的精确分数；`forms` 必须显式列出；`rounding` 为 `whole_outputs` 或 `exact_ratio`。每行最多一条，占用第一个输入槽。
- `priority` 只用于追加；移除条件带 `priority` 会报错。省略或 0 表示普通行。
- 根对象中以 `_` 开头的键是注释或脚本标记，会被忽略；其他未知字段、重复身份和类型错误都会拒绝该行。
- `material_input` 与 `material`+`form` 是两种不同概念：前者是运行时按形态换算的材料单位规则，后者在加载时直接解析成一个具体物品。

移除示例：

```json
{
  "type": "gt6ce:machine_removal",
  "map": "gt.recipe.crusher",
  "item_inputs":  [{"item": "minecraft:stone"}],
  "item_outputs": [{"tag": "forge:gravel"}]
}
```

- `clear: true` 删除该表的全部静态行；它不能和匹配条件同时出现。
- 未写 `clear` 时至少要有一个匹配条件。所有列出的条件都必须匹配；匹配是集合分配而不是按顺序贪心，因此条件书写顺序不影响结果。
- 移除条件中的 `count` 省略表示不限数量；`chance` 省略或为 0 表示不限概率。

### Java API

`gregtech.api.addon.recipe` 提供完整文档模型。API 只接收 `Map<String,Object>` 形式的 JSON 树，不内置 JSON 解析器；宿主与 KubeJS 各自用已有解析器把文件解析成 Map 后传入，附属也可以使用自己已有的 JSON 库。

```java
import gregtech.api.addon.recipe.*;

var document = MachineRecipeDocuments.addition(Map.<String, Object>of(
        "type", MachineRecipeType.ADDITION,
        "map", "gt.recipe.crusher",
        "item_inputs", List.<Object>of(
                Map.<String, Object>of("material", "Steel", "form", "ingot", "count", 1L)),
        "item_outputs", List.<Object>of(
                Map.<String, Object>of("tag", "forge:gravel", "chance", 10000L)),
        "eu_per_tick", 16L,
        "duration", 20L));
String json = MachineRecipeDocuments.canonical(document); // 不含 "type"，写文件时自行补上
```

- `MachineRecipeDocuments.addition(...)` / `removal(...)` 解析并校验；`canonical(...)` 写出字段顺序稳定的 JSON。
- `MachineRecipeDocument`、`MachineRecipeRemovalDocument` 是公开记录；`ItemComponent`、`ItemResult`、`FluidComponent` 构造时校验 ID、材料名和数量。
- `MachineRecipeType.ADDITION`/`REMOVAL` 与 `MachineRecipeFields` 提供类型 ID 和字段名常量，避免附属复制字符串。
- 1.7 起这些类型不再位于 `gregtech.engine.recipe.data`；依赖旧内部包名的附属需要迁移到公开包。

### 让附属自己的数据包配方进入 overlay

1. 在模组构造阶段注册一个 `MachineRecipeDocumentType`：

```java
MachineRecipeDocumentTypes.register(new MachineRecipeDocumentType() {
    @Override public String id() { return "mymod:compressor"; }

    @Override public MachineRecipeDocument addition(Map<String, Object> json) {
        return MachineRecipeDocuments.addition(json);
    }
});
```

2. 附属用加载器 API 注册自己的 `RecipeType`/`RecipeSerializer`。配方对象（同时实现目标加载器的 `Recipe`）实现平台 API 的 `gregtech.api.addon.platform.MachineRecipeDocumentProvider`：

```java
public final class CompressorDocument implements MachineRecipeDocumentProvider {
    private final Map<String, Object> document;

    @Override public String documentType() { return "mymod:compressor"; }
    @Override public Map<String, Object> document() { return document; }
    @Override public String documentId() { return "mymod:compressor/example"; }
}
```

3. overlay 读取 `document()`，用注册的文档类型校验并得到一个追加或移除文档，然后按与内置类型相同的顺序、优先级和移除匹配规则应用。类型必须恰好返回追加或移除之一；未注册的类型和校验失败只记录诊断，不影响其他行。

注册在 `GregTechAddons.dispatchRecipesReady` 开始时关闭；重复 ID、迟注册和无效 `namespace:path` 直接报错。文档类型只负责把原始对象转成文档，不执行注册或世界访问。

### KubeJS

两个平台的 `gt6ce:machine` typed schema 使用与数据包相同的字段名，item 条目支持：

- 字符串：`"minecraft:stone"`、`"#forge:plates/steel"`；
- 对象：`{item, tag, material, form, count}`，其中身份三选一；输出还可带 `chance`；
- 平台原生物品栈或输出对象。

追加走 typed schema；移除用 `GT6CE.removeMachine(event, spec)`，整表清空用 `GT6CE.clearMap(event, map)`。脚本仍须使用目标平台匹配的 KubeJS 版本；两节点的序列化实现不同，不能照搬另一版本的语法。

## 材料目录与分解规则（API 1.6–1.10）

材料通过 `AddonMaterialContributor` 提交，系统设计边界见[材料系统设计](decisions/material-system/README.md)。附属可从 `link()` 回调开始调用 `GregTechMaterials.resolve(name)`，将规范名或别名解析为 `Optional<MaterialKey>`。未知材料、替代组和哨兵返回 `Optional.empty()`。材料初始化达到 `READY` 后，`GregTechMaterials.catalog()` 返回当前会话的不可变 `MaterialCatalogView`，可用 `find(key)` 读取具体材料，并通过 `MaterialView.property(MaterialProperties.MASS)` 读取以核子数计的材料质量。目录未就绪时会报告当前阶段。

在 `AddonMaterialContributor.materialInfo(registrar)` 中，`registerMetadata(...)` 可给任意真实材料添加本附属 namespace 的分类 tag、flag 和类型化值，`registerTagDeclaration(...)` 声明 tag 包含关系，`registerGroup(...)` 声明替代组及其材料／子组。附属可为已有材料提交形态、组成、工具属性和加工规则，也可引用其他材料作为产物。tag、组、自定义过程和 property key 须使用自身 addon id namespace。已有定义的冲突、未知引用、同 key 异类型、tag 包含环和组环均阻止材料初始化进入 `READY`。已有材料的基础定义不能以同名材料声明覆盖，提交扩展仍要通过冲突和形态有效性检查。

```java
MaterialMetadata metadata = MaterialMetadata.builder()
        .property(new PropertyKey<>(new DataKey(addonId, "hardness"), Integer.class), 3)
        .tag(new DataKey(addonId, "conductive"))
        .build();
MaterialTagDeclaration metals = new MaterialTagDeclaration(
        new DataKey(addonId, "metals"),
        Set.of(new DataKey(addonId, "conductive")));
MaterialGroupDeclaration family = new MaterialGroupDeclaration(
        new MaterialGroupKey(new DataKey(addonId, "family")),
        "Family",
        Set.of(new MaterialKey("Iron")),
        Set.of());
```

分类 tag 只表达描述关系，不会自动生成形态、启用燃料、允许回收或授权分解；替代组成员关系也只供明确声明了组匹配的消费者使用。API 1.7 起，`catalog().forms()`（`MaterialFormRulesView`）返回冻结的 item／block／fluid 定义期规则，`MaterialFormRule` 区分种类、默认材料量和显式附属请求；平台完成注册后，`catalog().formBindings()`（`MaterialFormsView`）返回实际 item／block／fluid 绑定，并包含 `ItemMaterialRegistry` 的显式统一物品。规则允许不等于实际注册，实际绑定也不推导配方或获取来源。

API 1.8 新增 `MaterialProcessKeys.DECOMPOSITION` 与 `MaterialDecompositionRule(Set<Route> routes, List<FluidBinding> fluids, boolean keepSolidInput)`，作为材料离心／电解分解路线的唯一类型化权威声明。附属应在 `AddonMaterialContributor#materialInfo(MaterialInfoTool.Registrar)` 中为自己拥有的材料注册：

```java
registrar.registerProcess(
        new MaterialKey("MyAlloy"),
        MaterialProcessKeys.DECOMPOSITION,
        MaterialProcessRule.anyForm(new MaterialDecompositionRule(
                Set.of(MaterialDecompositionRule.Route.CENTRIFUGE),
                List.of(new MaterialDecompositionRule.FluidBinding(
                        MaterialDecompositionRule.Phase.LIQUID, "gt6ce:molten.my_alloy", 1L, 144L)),
                true)));
```

- `FluidBinding` 按相态（`LIQUID` / `GAS`）分别声明绑定流体注册名及 `sourceUnits -> millibuckets` 换算比例，每种相态至多一条；
- `keepSolidInput` 控制在原生流体可用时是否保留固体粉末输入兜底；
- 旧 `MaterialDeclaration.centrifuge()`／`electrolyzer()` 快捷方法已弃用，仅在材料不存在类型化分解规则时生成一次默认兼容规则，不再与类型化规则求并集。

## 多方块声明（API 1.3）

在 `AddonMachineContributor.addonMachines()` 中提交 `controller.withStructure(layout)`。配方机、行为机和燃料发电机使用同一个 `MultiblockMachine` 声明；配方主控仍需指定 `largeRecipe()`，燃料主控仍需指定 `multi()`。结构的名称可以独立于机器类型，多个主控可复用同一份 `StructureLayout`。字符层图、固定单元与重复层继续使用既有布局 API。

这里的独立名称标识可复用模板，不是另一套运行时注册键。宿主为每个绑定生成以主控 `machineType` 命名的布局副本，后续注册和布局查找使用该键；原模板对象及其名称不会改变，也不会额外注册模板名称别名。例如，同一个 `shared_tower` 模板绑定两种主控后，会按各自的 `machineType` 注册。

```java
return List.of(recipeController.withStructure(sharedLayout),
               behaviorController.withStructure(sharedLayout));
```

此片段中的主控和布局需由调用方先构建。旧 `structureLayouts()` 从 API 1.3.0 起标记 `@Deprecated(forRemoval = false)`，仍是受支持的兼容入口，宿主会读取旧列表并将其与显式声明归一化；旧列表的布局名称必须等于主控 `machineType`。同一主控类型绑定不同结构、缺少必需结构、重复布局均会报错。

KubeJS 的 `addLayout()` 和对应 `structureLayouts()` 桥接同样保留并标记弃用，继续支持现有脚本。新脚本使用 `event.addMachine(controller.withStructure(layout))`，不再单独提交布局列表。

世界中的额外约束写入同一份布局，用 `require(StructureConstraint.exactly(match, count))` 限制实际选中的部件数量，用 `require(StructureConstraint.sameBlock(match))` 要求一组单元使用相同方块。`StructurePattern.count('A', min, max)` 只校验字符层图展开后的字符数量，两者不能互相代替。约束可以按匹配条件、角色或两者共同选择单元；标签选择的是由该标签声明匹配成功的单元，不会额外扫描其他单元的标签。

`StructureLayout` 的三参数构造器和 `LayoutCell` 的六参数构造器从 API 1.3.0 起标记 `@Deprecated(forRemoval = false)`，保留现有调用的源码和二进制兼容。新声明使用布局 builder、`LayoutCell.at` / `relative` 配合 `withDesign` / `withPorts`，或显式携带约束、端口的完整构造器。旧构造器分别产生无约束布局和无附加端口限制的单元；`equals` 包含约束，显式绑定归一化时保留约束。

数据包的约束与端口字段见[布局 JSON 与 KubeJS](#布局-json-与-kubejs)。约束随布局序列化并同步客户端；与候选数量明显不相容的约束会提前报错，但不对任意多条约束执行完整可满足性求解。

行为机通过 `context.structure().cells()` 读取最近成功匹配的完整单元快照：世界坐标、角色和方块状态，包含普通壁板、普通方块、空气与重复层；未成型时为空。原来的 `parts()` 仍只提供附属功能部件的操作接口。快照不会因读取而重新扫描世界，也不授予外部占用其他机器部件的权限。

结构端口用 `StructureRole` 指定基本权限，再用 `StructurePorts` 限制该位置。配方机、行为机和燃料主控复用同一份角色权限定义；`FLUID_INPUT`、`FLUID_IO`、`ITEM_IO` 也进入实际传输路径。角色限制不能把主控原本不可输出的输入槽变成输出槽。

```java
var ports = StructurePorts.builder()
        .itemInput(PortRule.faces(MachineFace.FRONT).slots(1).filter("minecraft:iron_ingot"))
        .fluidOutput(PortRule.faces(MachineFace.BACK).slots(2).filter("#minecraft:water"))
        .build();
pattern.where('P', CellMatch.part("steel_wall"), StructureRole.ITEM_FLUID_IO, ports);
```

这是声明片段：`pattern` 来自已有字符层图，主控必须真正拥有物品槽 1 和流体槽 2。完整可编译的双平台消费者见 `minecraft/src/test/java/gregtech/gametest/StructureApiTestAddon.java`，其声明和行为不引用内部执行类。

- 面相对主控，沿用 `MachineFace` 的 GT6 面编号；不是壁板自身朝向。限制了面的通道不接受无方向请求。未指定通道沿用角色权限，`PortRule.NONE` 关闭某个通道。
- 槽位从 0 开始，沿用该角色向外暴露的主控 handler 编号，不重新编号。通用配方机先列输入槽，再列输出槽；行为机按声明顺序；燃料主控流体槽 0 为燃料，其后是排放槽。未列槽位表示所有原本可用槽。
- 过滤条件支持资源 ID 和 `#tag`，多条按“满足任意一条”处理；省略表示任意资源。标签使用当前资源重载的结果，不复制成员表。暂不提供 NBT/组件表达式过滤。
- 能源目前只在单元级进一步限制接入面，类型、包大小、容量和过载仍由主控能源声明控制。行为机的物品、流体、能源回调会收到部件实际接入面；主控自身的面配置不被误用于壁板位置。
- 行为机使用 `context.energy().emitFromPorts(size, count)` 从成型结构中的普通能源输出部件送能，按邻居实际接受的整包扣减主控缓存。它遵守部件角色和面限制；自带能源缓存的附属部件继续用 `transferToPart`。燃料多方块声明了能源输出部件时从部件输出，未声明时保持原来的主控/偏移输出路径。原版聚变堆保留四个输出位置与尝试次序，并通过相同检查送出能源。
- 固定单元、重复层及替代部件使用同一组限制。普通装饰方块不能声明代理端口；自带库存/能源的附属功能部件仍使用 `LayoutPart` 自身规则，不能混用主控槽位。未提供独立流体槽访问的特殊主控会拒绝指定槽位或输出过滤配置，而不会静默放宽。
- 自动化能力在每次访问时检查成型状态及当前规则；拆除、失效、重载后缓存的旧能力不能继续按旧权限传输。主控内部处理、主动世界操作和原版漏斗/龙头手工路径仍使用各自接口，不能用它们冒充部件自动化权限。

旧布局和旧 `LayoutCell` 构造器默认无附加端口限制，不改注册 ID 或存档格式。

`MachineBehavior.onStructureFormed` 和 `onStructureBroken` 是服务器状态边沿回调；成型时绑定已可读，失效时视图已清空。区块卸载也会失效，重新加载并成型后再通知，不能把失效回调当作拆机掉落事件。单方块行为机不接收这两个结构回调。现有行为实现无需补方法；SDK 的默认方法保持源码兼容。

大型烘箱、聚变堆、大型物质生成机以及物流核心已使用公开约束。特殊主控的业务仍有内部实现，尚不能宣称所有 GT6 多方块都只依赖公开 API。继续迁移时应沿用现有声明、匹配缓存、部件归属及生命周期，不为附属另建一套结构识别。

API 1.3 增加默认方法和新声明类型，保留旧贡献入口；机器注册 ID、方块实体 ID 与存档数据格式未变。

## 主动输出与诊断（API 1.3）

主动输出和被管道抽取共用 `StructurePorts` 的面、槽位和物品/流体过滤，宿主实现见[engine](architecture/packages/engine.md#多方块运行时)。二者不能混为一谈：原版 GT6 蒸馏塔允许从多处壁板抽液，但主动排液固定在背面对应高度；部分主控拆坏结构后仍能排空缓存。这些原版行为由显式的 buffered 出口保留，不会把被动 CASING 改成能源输出口。原版热交换器无接收器时照常耗散热量。

行为机的 `context.energy().emitFromPorts(...)` 使用成型部件及端口规则；多方块调用 `emitTo(...)` 同样检查目标接收面对应的自身主控或有效输出部件，不能用任意远程坐标绕过壁板权限。单方块 `emitTo` 保持原有契约。

附属不需要引用内部追踪器。行为回调中按需调用 `context.structure().diagnose()`；独立工具可使用公共入口：

```java
List<StructureProblem> problems = AddonStructures.diagnose(serverLevel, controllerOrPartPos);
for (StructureProblem problem : problems) {
    player.sendSystemMessage(AddonStructures.describe(problem));
    if (problem instanceof StructureProblem.Count count) {
        int missing = Math.max(0, count.minimum() - count.actual());
        // 自定义 UI 可直接使用实际数量和上下限，不解析提示字符串。
    }
}
```

结果为不可变数据，区分错误方块（含全部可选方块或标签）、未加载区块、重复层不足、数量不足/超限、同组方块不一致、被其他主控占用、附加条件拒绝及无法诊断。包含世界坐标；不一致/占用还包含参照方块或占用主控坐标。`describe` 复用放大镜的本地化文本。

必须在逻辑服务端线程调用，适合玩家请求或工具操作，不应每 tick 扫描。查询不强制加载区块、不抢占部件、不触发成型回调；空结果只代表当前扫描未发现问题，不承诺之后的世界状态。普通方块返回 `Unavailable`，已关联部件转查所属主控；旧宿主不支持时明确抛出异常。数量是已成功匹配的单元数，未知区块不会被误报为数量不足。条件部件的工作许可仍由 `conditionsMet()` 提供，不当作结构搭建错误。

## 布局 JSON 与 KubeJS

数据包路径为 `data/<namespace>/gt6ce_layouts/<machineType>.json`。它替换已有机器的完整布局，不注册新的主方块；省略的旧单元、约束和端口规则不会自动继承；省略 `constraints` 表示无约束，省略 `ports` 表示无附加端口限制。重载后，运行时匹配缓存、部件归属和客户端预览一起失效并重建。

| 字段 | 含义 |
| --- | --- |
| `cells` | 固定单元数组。每项有整数 `right/up/back`、`match` 和 `role`；主方块为原点，不能再把原点写成部件。 |
| `match` | 已注册的部件名、方块 ID `namespace:block`、方块标签 `#namespace:tag`，或这些选择的数组；也支持 `air` 等现有匹配条件。 |
| `role` | `casing`、`item_input`、`fluid_output`、`item_fluid_io` 等 `StructureRole` 名称，忽略大小写；普通方块只能使用 `casing`。 |
| `design` | 可选部件外观编号，0–255；还会检查目标部件是否支持该编号。省略表示不改外观。 |
| `repeats` | 重复组数组：唯一的 `key`、锚点 `up`、份数 `min/max`、可选 `step`（1 或 -1）和 `cells`。组内 `up` 相对于锚点，`max=-1` 表示使用宿主的安全上限。 |
| `constraints` | 按实际匹配结果执行的数量与同类方块约束，见下。 |
| 单元的 `ports` | 该单元的接入限制；重复组单元也可声明，见下。 |

`constraints` 支持两种对象：`{"type":"count","match":"steel_wall","min":2,"max":4}` 和 `{"type":"same_block","role":"casing"}`。`match`、`role` 都是可选选择器；同时省略表示所有声明单元，同时提供时取交集。数量包含已匹配的重复层，不统计主方块。`max=-1` 表示无上限。`same_block` 要求选中单元使用相同方块注册身份，并不要求它们的朝向状态相同。未定义的字段、非法范围和无法选中任何声明单元的约束都会报错。

`ports` 的键为 `item_input`、`item_output`、`fluid_input`、`fluid_output`、`energy_input`、`energy_output`。每个键下可写：

- `faces`：相对主方块的 `front/back/left/right/top/bottom` 数组，省略为六面，空数组禁止该通道；受限时无方向能力请求不能绕过限制。
- `slots`：物品或流体聚合接口的零起始索引，空数组或省略表示不额外限制；流体输入槽在前、输出槽在后。槽位越界或主方块不能提供精确槽位访问时会报错。
- `filters`：物品/流体注册 ID 或 `#tag` 字符串数组，数组内取并集，和槽位、面、角色限制取交集；省略或空数组表示不过滤。

未知字段、未知资源 ID 和角色不支持的通道会报错。能源通道不能声明物品/流体的槽位和过滤。`ports` 只收紧角色权限，不能让纯壁板凭空拥有能源接口；同样不能让主方块的输入槽变成输出槽。

下面是可嵌入已有布局单元的字段片段，主方块必须确实拥有对应槽位：

```json
"ports": {
  "item_input": {"faces": ["front"], "slots": [0], "filters": ["minecraft:iron_ingot"]},
  "fluid_output": {"faces": ["back"], "slots": [2], "filters": ["#minecraft:water"]}
}
```

`GT6CE.layout(event, machineType, spec)` 接收完整布局对象或兼容的单元列表，使用和数据包相同的解析器，保留 `constraints` 与单元 `ports`，未知字段会报错。KubeJS 也可以通过目标版本的数据生成事件直接提交上述 JSON；Forge 插件接收 `DataPackEventJS`，NeoForge 插件接收 `KubeDataGenerator`。机器注册阶段的 Java builder 与数据生成阶段的 JSON 是不同入口，不能在配方事件中重新注册主方块。脚本运行仍须使用目标平台匹配的 KubeJS 版本；纯 JSON 解析测试不代表已验证全部脚本加载环境。

## 预览与部件交互

JEI/EMI 从已编译的布局生成示例和材料清单；零份可选重复组展示一份示例，因此避雷针预览保留中央杆。成型条件仍允许零份，建筑之杖按最小有效结构搭建；两者使用同一份声明，没有另建几何表。每个主方块物品只显示一个结构页面。

已成型且归属唯一的有效部件可打开已有主方块界面；普通方块、固定部件和实际匹配的重复层共用服务端验证。距离范围两平台均为点击位置中心的 8 格；拆除、结构失效、归属变化、权限丢失或超距关闭菜单。客户端不使用主方块坐标代替服务端部件锚点判定距离。潜行、工具、覆盖板和流体容器保留各自交互，不被开窗截获。该便捷交互是移植版的有意扩展，见[差异记录](decisions/parity/README.md)。

## KubeJS 与示例状态

开发运行用 `-PkubejsRuntime=true` 加载对应原生运行依赖；插件入口由各节点 `kubejs.plugins.txt` 声明。先看目标节点的插件、事件与声明处理代码，再决定脚本形态，不能照搬另一 MC 版本的语法。

当前工作树没有 `examples/addon-sample/` 或 `examples/kubejs-sample/`。本页不提供未经编译/运行验证的替代样例；将来新增可维护消费者示例放根 `examples/`，说明依赖、构建/运行命令与已验证平台，临时消费探针放 `work/`。
