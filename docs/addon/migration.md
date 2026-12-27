# API 版本、迁移与能力边界

本页是仓库文档中**唯一维护 API 版本演进与旧入口迁移**的位置。当前分支的确切版本号以 [api/common/build.gradle](../../api/common/build.gradle) 为唯一代码权威，版本独立于 GT6CE 模组版本。

返回 [Java 附属开发指南](README.md)。

## 未发布：自有机器运行时试验

平台 SDK 增加[自有机器运行时](contracts.md#自有机器运行时试验)。已发布的公开签名、声明式附属与 SPI 不变，未使用试验接口的附属无须重编译或迁移；未调整已有注册 ID、存档或网络格式。仅主动使用新接口的附属需要同一次构建的目标 SDK 和主模组，不能只凭旧版本号判断可用。试验不承诺冻结接口或兼容未来格式，不要用新分区替换已发布机器的存档。

- **早期试验接口不兼容，需修改后重新编译**：移除 `LinkedPart`，把世界订阅与清理移入宿主的原生加载、区块卸载及移除回调。移除 `MachineParts.require/find`，改为传递直接引用。普通组件用 `new` 构造，按需传入 `runtime.context()`；`parts().add` 只接受 `StoredPart` 或 `TrackedPart`，其他对象会被拒绝。已有分区保留原键。移除 `Change.MENU` 和 `Change.SIGNAL`，由宿主直接更新菜单和红石。
- 相对基础试作，新增只读视图有效性检查、嵌套批处理、在线重读通知、分区迁移、物品与流体身份读写、无附加数据的罐和按面端口。公开接口扩展使用默认方法，原有单参数读写入口保留。已挂接的服务端状态读写和卸载须在服务端线程，读写不允许重入。只有 `gt.tracking` 而没有 `gt.machine` 的更新误传给 `load` 时抛出 `IllegalArgumentException`，应改接 `readTracking`。使用新 API 时一起更新主模组与 SDK。
- `void load(StateReader)` 的签名不变；新增可选的 `loadWithResult` 默认方法，不要求已有实现新增抽象方法。未实现结果报告的运行时在读取前抛出 `UnsupportedOperationException`。两个入口在提交后通知失败时都改抛 `MachineRuntime.ReloadNotificationException`，原异常见 `getCause()`，恢复步骤见[重读契约](contracts.md#自有机器运行时试验)。无跟踪组件也写空的 `gt.tracking`；旧接收端按无更新处理，旧发送端没有标记的空包仍须接到 `readTracking`。完整存档版本、字段与网络包 ID 均不变。
- 默认 `seal()` 仍写第 1 版根分区。新增 `MachineRuntime.seal(List<MachineMigration>)` 默认方法，不要求既有实现新增抽象方法。仅在显式传入非空迁移历史时提高本机根版本；改名时保留从第 1 版起的全部步骤，见[接线示例](contracts.md#自有机器运行时试验)。不支持迁移的运行时默认拒绝非空列表。组件内容和宿主字段仍分别通过提高 `storageVersion()` 写新版组件或 `bodyVersion`。机器根与组件外层只接受约定字段，扩展字段写进自己的 `body` / `data`。旧版宿主不一定能读新存档，升级前备份，回退时恢复原备份。
- 声明式配方机和燃料机沿用原有注册 ID、扁平 `gt.*` 存档和菜单协议，无需转换。缓存端口在卸载时暂停，恢复后按当前朝向重验，不会接管同位置的新机器。
- 主库的能源转换器、引擎、热机、专用主控和被动机器也沿用原注册标识和存档，不需要转换存档。重读面配置后应重新查询能力，已缓存的处理器不能改指另一份库存。
- **非 SDK 内部类不兼容**：构造工厂改由 `MachineDefinition` 冻结，不再使用 `GTEnergyBlockEntity`、`GTFacingMachineBlockEntity`、原配方机和燃料机的旧构造器、`setSpec` 或 `FuelGeneratorBlockEntity.create`。电动和磁通引擎合并为 `PistonEngineBlockEntity`；大型储罐尺寸由阀体规格决定，不再提供 `setSize`。转换器内部的 `retuneDevice` 不是重装组件或持久化改规格的入口。附属应使用 `RecipeMachine` / `FuelGenerator` 声明；完全自有的 BE 可嵌入 `Machines.open`，不要依赖主库父类和工厂。

## 版本演进摘要

| API 版本 | 主要变更 |
| --- | --- |
| **1.20.0**（当前） | 平台 SDK 新增版本中立不可变流体值对象 `AddonFluidStack`，替换 `AddonFluids` 与 `AddonRecipes` 中的加载器原生 `FluidStack`。`api/minecraft` 彻底移除加载器类型导入并脱离 Stonecutter 预处理。依赖旧签名的附属须同时升级公共 API 与对应平台 SDK 并重新编译，见[平台流体值对象迁移](#1200-平台流体值对象迁移) |
| **1.19.0** | GT 机器和线缆通过 `EnergyBlock` 支持附属主动供能。移除行为机、功能部件、部件主动供能和压缩气罐。依赖已移除入口的附属须自行迁移并重新编译，升级存档前请检查[受影响的注册项](#1190-机器扩展迁移) |
| **1.18.0** | 平台 SDK 新增 `AddonRecipes.InputChoices<T>`。读取、复制或修改配方输入的附属应检查局部候选槽 |
| **1.17.0** | 统一只读材料对象和目录，移除 `material.view` 与独立的材料加工查询入口。依赖旧签名的附属须更新 API 和对应平台 SDK 并重新编译 |
| **1.16.0** | 合并平台服务绑定，保留现有附属查询入口。配方机和行为机接受任意正整数层级。材料前缀的显示文本取消 64 字符和单行限制。附属 ID 与机器配方文档类型的命名空间均不得使用 `gt6ce`、`gregtech6` 或 `minecraft`。分离材料读写契约、坩埚和世界生成服务，统一声明键，移除历史签名。附属须迁移并重新编译 |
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

## 1.20.0 平台流体值对象迁移

本次变更不兼容旧源码和二进制签名，不影响存档与网络格式。请同时更新公共 API（`1.20.0`）与目标平台 SDK，将 `AddonFluids` 和 `AddonRecipes` 调用中的加载器原生 `FluidStack` 替换为 `gregtech.api.addon.platform.AddonFluidStack`，再重新编译。

| 原用法 | 迁移方式 |
| --- | --- |
| `new FluidStack(fluid, amount)` / `FluidStack.EMPTY` | 改用 `AddonFluidStack.of(fluid, amount)` 与 `AddonFluidStack.EMPTY`。`null` 流体、`Fluids.EMPTY` 或非正数量均归一化为 `AddonFluidStack.EMPTY` |
| `stack.getFluid()` / `stack.getAmount()` | 改用 `stack.fluid()` 与 `stack.amount()` |
| 原地修改 `stack.setAmount(n)` | `AddonFluidStack` 不可变；改用 `stack.withAmount(n)` 返回新实例（`<= 0` 或空栈返回 `EMPTY`） |
| `AddonFluids.fluid(...)` / `still(...)` 及 `gas`/`acid`/`plasma`/`magic`/`simple(FluidStack)` | 改为接收和返回 `AddonFluidStack`；与加载器自有 `FluidStack` 互转时通过 `AddonFluidStack.of(nativeStack.getFluid(), nativeStack.getAmount())` 与 `new FluidStack(addonStack.fluid(), addonStack.amount())` 转换 |
| `AddonRecipes.Line`、`Line.Builder`、`RecipeMap#find`、`Dynamic#find` 的流体栈参数与返回值 | 全部改为 `AddonFluidStack` / `AddonFluidStack[]` / `List<AddonFluidStack>`；`Line#equals` 与 `hashCode` 直接基于 `AddonFluidStack` 值语义 |

## 1.19.0 机器扩展迁移

本次变更不兼容旧源码和二进制签名，不保留行为机注册入口。请同时更新公共 API 和目标平台 SDK，删除 `META-INF/services/` 中对应 `BehaviorMachineContributor`、`BehaviorMachineClient`、`LayoutPartContributor`、`LayoutPartClient` 的服务文件，移除实现类对这些接口的引用，再重新编译。兼任多个 SPI 的实现类仍须为保留的接口单独声明服务。

| 原用法 | 迁移方式 |
| --- | --- |
| `BehaviorMachine`、`MachineBehavior` 和 `MachineBehaviorContext` | 标准加工改用 `RecipeMachine`，燃料发电改用 `FuelGenerator` 和 `FuelOutput`。需要独立加工逻辑、tick、库存、流体、状态保存、菜单或渲染时，由附属在加载器中自行实现和注册，不再由 GT 创建实例或提供上下文 |
| 行为机主控、结构回调和 `StructureAccess` | 标准多方块用 `largeRecipe()` 或 `multi()` 构建主控，再调用 `withStructure(layout)`。约束与端口规则保留。`AddonStructures.diagnose` 可按需诊断，不能代替运行期快照或成型回调 |
| `LayoutPart` 的 `PartSlots`、`PartTanks`、界面、字段、交互、tick、`energyOutput(...)` 和 `PartBehavior` | 仅保留普通外壳与[耗能条件部件](contracts.md#机器与多方块)。旧部件的主动缓冲输出、独立库存、逻辑和渲染由附属自行实现。标准主控的结构输出端口仍可用 |
| `CompressedGasTankDeclaration`、`compressedGasTanks()` 和 `pushCompressedGas` | 附属自行处理压缩、储存与输送。燃料发电机不再从相邻压缩气罐抽气，仍可通过正常流体入口输入燃料 |
| `EnergyOutput`、`gregtech.api.energy.EnergyTransfer`、`EnergyType.ANY`、`EnergyInput.Builder.anyType()` 和 `overload(boolean)` | 指定具体能源类型，不再用 `*` 或自定义过载开关。配方机副能源仍用 `auxiliaryEnergy(...)`。自有机器通过 [EnergyBlock 与信号协议](contracts.md#互操作与查询) 接入 |
| 自有机器向 GT 供能 | 可用 `instanceof EnergyBlock` 识别 GT 机器和线缆的方块实体，直接调用 `doEnergyInjection`。对 GT 原生端点，`AddonEnergy.inject` / `extract` 也会调用设备自身的传输入口，保留连接面和线损等规则 |
| 向附属默认端点传入未知或 `null` 能源类型 | 平台服务绑定后，`AddonEnergy` 与 `EnergyBlock` 的默认注入、抽取改为返回 `0`，不再抛异常。请按返回包数判断本次传输结果。自定义名称的支持范围见[互操作与查询](contracts.md#互操作与查询) |
| 直接构造 `LayoutPart` 或 `EnergyInput`、使用 `MachineFace.exceptFront()` | 两个构造签名已变，建议改用 builder，显式列出所需输入面。移除 `EnergyInput.dynamic()`、`EnergyInput.overload()` 和 `EnergyType.wildcard()` |
| `PartContext.controller()`、`PartContext.crucible()`、`CrucibleContent` 和 `CrucibleMold` | 不再提供主控或坩埚代理。坩埚反应的声明与移除仍使用 `AddonCrucibleContributor` |

**注册项和存档**：升级前备份世界，核对附属命名空间下原行为机、功能部件、主动供能部件和压缩气罐的方块、物品及对应方块实体。行为机和压缩气罐的方块实体路径默认为 `be_<id>`（`/` 换成 `_`），行为机还可能指定自定义路径。宿主移除 `gt6ce:addon_functional_part` 方块实体类型及 `gt6ce:behavior_machine`、`gt6ce:part` 菜单；`gt6ce:addon_energy_part` 仅供耗能条件部件使用。宿主不转换旧方块或 NBT；若附属没有处理原注册项和数据，已放置机器、容器内物品、流体及运行状态可能丢失。仅沿用注册名不能保证旧数据可读。

## 1.18.0 配方候选输入迁移

`AddonRecipes.Line` 保留旧方法签名。只使用单个标签的附属可以继续调用 `itemTags()`、`fluidTags()` 和 `withInputTags(...)`。内置配方中的部分标签已改为局部候选，因此这两张标签表为空时，输入仍可能有多种选项。

需要完整读取或复制输入时，将 API 和对应平台 SDK 一起更新到 1.18.0 并重新编译。改用 `itemChoices()` 和 `fluidChoices()` 读取所有分组槽。`withInputChoices(...)` 会整体替换两张表，省略的分组槽恢复为原来的具体栈。只改一个物品槽时，复制原表并保留流体表。例如将已有配方 `line` 的第一个普通物品槽改为接受任意木板，数量沿用原槽。

```java
var items = new java.util.HashMap<>(line.itemChoices());
items.put(0, AddonRecipes.InputChoices.tagged(net.minecraft.tags.ItemTags.PLANKS));
var updated = line.withInputChoices(items, line.fluidChoices());
```

旧方法 `withInputTags(...)` 只替换全部单标签声明。其他槽位的局部候选会保留，显式写入同一槽位的新标签则覆盖该槽原有候选。详见[配方输入候选](contracts.md#配方输入候选)。

## 1.17.0 材料查询迁移

`1.16.0` 的 `GregTechMaterials.catalog()` 返回 `MaterialCatalogView`，`1.17.0` 返回 `MaterialCatalog`。即便源码仍能编译，旧字节码也会因返回类型变化触发 `NoSuchMethodError`。请同时升级公共 API 与目标平台 SDK，并重新编译附属。材料查询变更不影响存档和网络格式。涉及非矿材料停注的存档另见[多余形态清理](../decisions/parity/illusion.md)。

| 之前的用法 | 迁移方式 |
| --- | --- |
| `MaterialView`、`MaterialSnapshot` 和 `MaterialCatalogView` | 从 `gregtech.api.material` 导入 `Material` 和 `MaterialCatalog`。在 `READY` 后用 `GregTechMaterials.find(key)` 或 `find(name)` 获取宿主发布的只读对象 |
| `catalog.tags()` 与 `MaterialGroupView` | 单个材料用 `material.tags()`、`hasTag(tag)`。反查用 `catalog.members(tag)`，替代组用 `catalog.group(key)` |
| `GregTechMaterials.forms()` 与 `MaterialFormRulesView` | `material.forms()` 只含物品形态，`material.formRules()` 还包含方块和流体。全局枚举用 `catalog.forms()` 与 `catalog.formRules()`，原生绑定用 `catalog.formBindings()` |
| `GregTechMaterials.processes()`、`catalog.processes()` 与 `MaterialProcessesView` | 先查材料，再用 `material.process(key)` 查单值、`material.processes(key)` 查全部、`material.processes(key, form)` 按输入形态过滤。用 `material.processKeys().contains(key)` 判断是否有规则 |
| `SpecialProcessesView` | `catalog.specialProcesses()` 按发布顺序返回声明列表，`catalog.specialProcess(id)` 按 ID 查找 |

## 1.16.0 材料 API 迁移

本次调整不兼容旧源码和二进制签名。更新 API 及对应平台 SDK 后，请修改导入、声明和服务文件，重新编译所有使用这些类型的附属。继续使用原来的材料名、前缀名与所有者 ID，存档标识和网络格式无需转换。

材料、前缀和特殊工艺声明会在传入必填键时检查空值。构建器可能在调用对应方法时就抛出带参数名的 `NullPointerException`，集合中的空元素会触发 `IllegalArgumentException`。前缀排除材料可用 `exclude(String)` 或 `exclude(MaterialKey)`。直接写 `exclude(null)` 无法选择重载，没有要排除的材料时请跳过调用。

| 之前的用法 | 迁移方式 |
| --- | --- |
| 从 `gregtech.api.addon.material` 导入所有材料类型 | 仅声明与注册留在原包。键、成分、信息和 `GregTechMaterials` 从 `gregtech.api.material` 导入。形态与 `GregTechPrefixes` 在 `.form`，组键在 `.group`，元数据与属性键在 `.property`，加工规则在 `.process`，快照及只读接口在 `.view` |
| `MaterialInfoTool.Registrar`、`tool()`、`composition()` | 注册参数改成 `MaterialRegistrar`，查询使用 `GregTechMaterials.tool(key)` 和 `GregTechMaterials.composition(key)`。燃料、熔炼和工具 Helper 只接受 `MaterialKey` |
| `MaterialDeclaration` 数值 ID、字符串材料引用 | 用 `MaterialDeclaration.builder(name)`，宿主分配 ID。直接构造时传 `MaterialKey`、`FormKey` 及相应键列表。成分、熔炼目标和前缀列表返回键，取原名用 `.name()` |
| `MaterialFormRequest` | 已移除。附属在 `materialInfo` 中调用 `registrar.registerForm(materialKey, formKey)`，无需构造请求对象。使用过该类型的附属须更换调用并重新编译 |
| 带 shape 的方块前缀重载 | 用 `PrefixDeclaration.builder(name)` 配置显示名、数量、贴图及材料，再调用 `.block(tagPath).build()`，仅支持立方体 |
| 重复声明工艺输入形态、流体数量 | 用 `SpecialProcessMethod.builder(namespace, path)` 和 `SpecialProcessValue.Target.builder()`。目标的 `rule()` 从输入数量表派生形态集合。流体输出使用 `FluidOutput(material, millibuckets, phases)`，按顺序传入相态键 |
| 材料服务中的 `crucibleReactions()` 和 `crucibleRemovals()` | 实现 `gregtech.api.addon.recipe.AddonCrucibleContributor` |
| 材料服务中的 `oreVeins()`、`smallOres()`、`bedrockOres()` | 实现 `gregtech.api.addon.worldgen.AddonWorldgenContributor` |

为每个使用的接口创建 `META-INF/services/<接口全限定名>`，逐行填写实现类全限定名。只在原材料服务保留同名方法会导致宿主无法发现这些反应或矿物声明。无需使用 `gregtech.api.internal` 下的宿主绑定接口。

## 旧入口迁移表

升级前请按目标加载器与运行时构建重新编译附属，并替换以下旧入口：

| 旧入口 | 状态 | 新替代方案 |
| --- | --- | --- |
| `AddonFluids`、`AddonRecipes` 中的加载器原生 `FluidStack` 签名 | 1.20.0 替换 | 改用版本中立不可变值对象 `AddonFluidStack`，见[平台流体值对象迁移](#1200-平台流体值对象迁移) |
| `gregtech.api.addon.platform.AddonLoader` | 1.16.0 移除宿主桥接类 | 流体查询使用 `AddonFluids`，配方表操作使用 `AddonRecipes` |
| `gregtech.api.addon.platform.AddonPlatform` | 1.16.0 移入 `platform.internal` | 通过 `AddonItems`、`AddonTools`、`AddonEnergy` 和 `AddonStructures` 使用对应功能。服务由宿主绑定 |
| `AddonLimits.MAX_TIER` | 1.16.0 弃用，仍为旧版附属保留值 `255` | 从机器声明读取实际层级，避免用旧常量校验层级或为所有层级分配数组 |
| `AddonRecipes.RecipeMap#addMaterial` | 1.16.0 补充返回值标注 `@Nullable` | 配方表拒绝注册时仍返回 `null`，使用返回的配方行前先判空 |
| `MaterialProperty` 中的 `DUST`、`INGOT`、`GEM`、`ORE`、`UNIT`、`BOULE`、`TOOL_HEAD` 及全部 `GENERATE_*` | 1.15.0 移除，对应元数据 Flag 一并移除 | 用 `MaterialDeclaration` 声明基础形态，通过 `GregTechMaterials.find(material).orElseThrow().formRules()` 查定义期资格，或通过 `catalog().formBindings().find(material)` 查实际绑定 |
| `GregTechAddons.apiVersion()` / `API_VERSION` / `apiMajor()` / `apiMinor()` / `GregTechAddon.Context.apiVersion()` | 1.14.0 移除 | 使用加载器依赖范围与配套 SDK 固定版本，不再在运行时按版本号分支 |
| `GregTechMaterialContributor` | 已移除 | `AddonMaterialContributor` |
| `AddonMaterialContributor` 的 `forms()` / `compositions()` / `metadata()` / `materialTags()` / `materialGroups()` / `processes()` 与 `MaterialInfoTool.forAddon()` | 已移除 | 在 `AddonMaterialContributor.materialInfo(MaterialRegistrar)` 中通过 typed registrar 提交 |
| `GregTechMaterials.find(String)` / `Material.resolve()` | 1.10.0 移除 | 在 `link()` 或就绪后用 `GregTechMaterials.resolve(name)` 获取 `Optional<MaterialKey>`，1.17.0 起就绪后可用 `GregTechMaterials.find(name)` 获取 `Optional<Material>` |
| `GregTechMaterials.find(int)` / `all()` / `invalid()` | 1.10.0 移除 | 就绪后枚举 `catalog().materials()`，必要时比对 `material.info().id()` |
| `Material.mass()` | 1.10.0 移除 | 在 `Material` 上读取 `property(MaterialProperties.MASS)` |
| 接受旧 `Material` 句柄的 `Registrar` 重载 | 1.10.0 移除 | 传入 `MaterialKey` |
| `BehaviorMachineMenuView.energy()` 和 `CrucibleMold.fillMold(...)` | 1.19.0 移除所属接口 | 见[机器扩展迁移](#1190-机器扩展迁移) |
| `MaterialDeclaration.centrifuge()` / `electrolyzer()` | 1.16.0 移除 | 在 `materialInfo(MaterialRegistrar)` 注册 `MaterialProcessKeys.DECOMPOSITION` |
| `AddonMachineContributor.structureLayouts()` / KubeJS `addLayout()` | 1.3.0 弃用，现已移除 | `controller.withStructure(layout)` |
| `StructureLayout` 三参、`LayoutCell` 六参构造器 | 1.3.0 弃用，现已移除 | 布局 builder、`LayoutCell.at` / `relative` 或完整构造器 |
| `gregtech.engine.recipe.data` 内部文档类 | 1.7.0 移出 | 公开包 `gregtech.api.addon.recipe` |

## 明确的能力边界与非公开类

当前版本**不提供**以下公开能力，附属不应通过反射或内部包绕过：

- 无公开的 Cover 注册 API；无新的工具身份注册 API（`AddonTools` 仅查询宿主已有工具）。
- 配方机与燃料发电机不提供自定义 Screen / Renderer SPI。独立界面与渲染由附属为自有机器实现。
- 无生产环境的生命周期 `reset` 入口（需要全新生命周期的测试须使用独立 JVM）。
- 以下类型属于宿主安装契约或内部专用模型，不属于附属可扩展 API，严禁依赖或替换：
  - 宿主通过 `AddonRuntime.Services`、`gregtech.api.addon.platform.internal.AddonPlatform` 和 `MaterialBridge.Host` 绑定服务。
  - 内部元数据与宿主专用类：`ModData`、`InstalledService`、`StructureGrid`、`RecipeMapSpec`
  - 移动到 API 包的可变模型或内部辅助类不自动获得长期兼容保证。
