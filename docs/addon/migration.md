# API 版本、迁移与能力边界

本页是仓库文档中**唯一维护 API 版本演进与旧入口迁移**的位置。当前分支的确切版本号以 [api/common/build.gradle](../../api/common/build.gradle) 为唯一代码权威，版本独立于 GT6CE 模组版本。

返回 [Java 附属开发指南](README.md)。

## 版本演进摘要

| API 版本 | 主要变更 |
| --- | --- |
| **1.16.0**（当前） | 合并平台服务绑定，保留现有附属查询入口。配方机和行为机接受任意正整数层级。材料前缀的显示文本取消 64 字符和单行限制。附属 ID 与机器配方文档类型的命名空间均不得使用 `gt6ce`、`gregtech6` 或 `minecraft` |
| **1.15.0** | 退役 `MaterialProperty` 的固态形态与生成标记，统一使用材料声明和形态视图 |
| **1.14.0** | 移除自 `1.12.0` 起弃用的运行时版本查询成员（`GregTechAddons.apiVersion()` / `API_VERSION` / `apiMajor()` / `apiMinor()` 与 `GregTechAddon.Context.apiVersion()`）；版本约束统一交由加载器依赖范围与配套 SDK |
| **1.13.0** | `gregtech.api.addon.worldgen` 新增 `BedrockOreDeclaration`，`AddonMaterialContributor` 新增默认方法 `bedrockOres()`，支持在标准或自定义维度声明自然基岩矿与可选指示花 |
| **1.12.0** | `OreVeinDeclaration` 新增 `hostRocks` 与 `.withHostRocks(...)`（兼容旧 11/12 参构造器）；`AddonFluids` 新增只读查询 `simple(...)` |
| **1.11.0** | 新增 `HeightCoordinates` 枚举，为 `OreVeinDeclaration` 与 `SmallOreDeclaration` 增加现代绝对高度声明（保留旧 11/6 参构造器兼容） |
| **1.10.0** | 移除旧材料句柄及其注册重载，统一使用 `MaterialKey` 与 `MaterialInfoTool.Registrar`；`CrucibleMold.fillMold` 改接 `MaterialKey`；弃用 `BehaviorMachineMenuView.energy()` |
| **1.9.0** | 新增 `SpecialProcessMethod`、`SpecialProcessValue`、`SpecialProcessesView`；宿主内部类 `SpecialProcessMethods` / `SpecialProcessData` 等移回 `content` |
| **1.8.0** | 新增 `MaterialProcessKeys.DECOMPOSITION` 与 `MaterialDecompositionRule`，确立类型化离心/电解分解权威，弃用 `MaterialDeclaration.centrifuge()` / `electrolyzer()` |
| **1.7.0** | 公开 `gregtech.api.addon.recipe` 机器配方文档模型与 `MachineRecipeDocumentTypes`（移出内部 `engine.recipe.data`）；材料目录新增 `forms()` 与 `formBindings()` 视图 |
| **1.6.0** | 确立 `MaterialCatalogView`、`MaterialMetadata`、`MaterialTagDeclaration`、`MaterialGroupDeclaration` 与 `GregTechMaterials.resolve(...)` |
| **1.3.0** | 新增显式多方块绑定 `withStructure(layout)`、`StructureConstraint`、`StructurePorts`、`StructureAccess.cells()`、结构边沿回调与 `AddonStructures.diagnose` |

## 旧入口迁移表

升级前请按目标加载器与运行时构建重新编译附属，并替换以下旧入口：

| 旧入口 | 状态 | 新替代方案 |
| --- | --- | --- |
| `gregtech.api.addon.platform.AddonLoader` | 1.16.0 移除宿主桥接类 | 流体查询使用 `AddonFluids`，配方表操作使用 `AddonRecipes` |
| `gregtech.api.addon.platform.AddonPlatform` | 1.16.0 移入 `platform.internal` | 通过 `AddonItems`、`AddonTools`、`AddonEnergy` 和 `AddonStructures` 使用对应功能。服务由宿主绑定 |
| `AddonLimits.MAX_TIER` | 1.16.0 弃用，仍为旧版附属保留值 `255` | 从机器声明读取实际层级，避免用旧常量校验层级或为所有层级分配数组 |
| `AddonRecipes.RecipeMap#addMaterial` | 1.16.0 补充返回值标注 `@Nullable` | 配方表拒绝注册时仍返回 `null`，使用返回的配方行前先判空 |
| `MaterialProperty` 中的 `DUST`、`INGOT`、`GEM`、`ORE`、`UNIT`、`BOULE`、`TOOL_HEAD` 及全部 `GENERATE_*` | 1.15.0 移除，对应元数据 Flag 一并移除 | 用 `MaterialDeclaration` 声明基础形态，通过 `catalog().forms().rules(material)` 查定义期资格，或通过 `catalog().formBindings().find(material)` 查实际绑定 |
| `GregTechAddons.apiVersion()` / `API_VERSION` / `apiMajor()` / `apiMinor()` / `GregTechAddon.Context.apiVersion()` | 1.14.0 移除 | 使用加载器依赖范围与配套 SDK 固定版本，不再在运行时按版本号分支 |
| `GregTechMaterialContributor` | 已移除 | `AddonMaterialContributor` |
| `AddonMaterialContributor` 的 `forms()` / `compositions()` / `metadata()` / `materialTags()` / `materialGroups()` / `processes()` 与 `MaterialInfoTool.forAddon()` | 已移除 | 在 `AddonMaterialContributor.materialInfo(Registrar)` 中通过 typed registrar 提交 |
| `GregTechMaterials.find(String)` / `Material.resolve()` | 1.10.0 移除 | 在 `link()` 或就绪后用 `GregTechMaterials.resolve(name)` 获取 `Optional<MaterialKey>`，就绪后经 `catalog().find(key)` 读 `MaterialView` |
| `GregTechMaterials.find(int)` / `all()` / `invalid()` | 1.10.0 移除 | 就绪后枚举 `catalog().materials()`，必要时比对 `MaterialView.info().id()` |
| `Material.mass()` | 1.10.0 移除 | 在 `MaterialView` 上读取 `property(MaterialProperties.MASS)` |
| 接受旧 `Material` 句柄的 `Registrar` 重载与 `CrucibleMold.fillMold(Material, ...)` | 1.10.0 移除 | 传入 `MaterialKey` |
| `BehaviorMachineMenuView.energy()` | 1.10.0 弃用 | `storedEnergy()`（返回完整 `long`） |
| `MaterialDeclaration.centrifuge()` / `electrolyzer()` | 1.8.0 弃用 | 在 `materialInfo(Registrar)` 注册 `MaterialProcessKeys.DECOMPOSITION` |
| `AddonMachineContributor.structureLayouts()` / KubeJS `addLayout()` | 1.3.0 弃用，现已移除 | `controller.withStructure(layout)` |
| `StructureLayout` 三参、`LayoutCell` 六参构造器 | 1.3.0 弃用，现已移除 | 布局 builder、`LayoutCell.at` / `relative` 或完整构造器 |
| `gregtech.engine.recipe.data` 内部文档类 | 1.7.0 移出 | 公开包 `gregtech.api.addon.recipe` |

## 明确的能力边界与非公开类

当前版本**不提供**以下公开能力，附属不应通过反射或内部包绕过：

- 无公开的 Cover 注册 API；无新的工具身份注册 API（`AddonTools` 仅查询宿主已有工具）。
- 配方机与燃料发电机未暴露自定义 Screen / Renderer SPI（需要自定义界面或渲染时应使用 `BehaviorMachine`）。
- 无生产环境的生命周期 `reset` 入口（需要全新生命周期的测试须使用独立 JVM）。
- 以下类型属于宿主安装契约或内部专用模型，不属于附属可扩展 API，严禁依赖或替换：
  - 宿主通过 `AddonRuntime.Services`、`gregtech.api.addon.platform.internal.AddonPlatform` 和 `MaterialInfoTool.Host` 绑定服务。
  - 内部元数据与宿主专用类：`ModData`、`InstalledService`、`StructureGrid`、`RecipeMapSpec`
  - 移动到 API 包的可变模型或内部辅助类不自动获得长期兼容保证。
