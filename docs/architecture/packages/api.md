# API：契约与扩展声明

先区分 `api` 模块的纯契约与 Minecraft 层的游戏类型适配，再决定接口形态。`public` 不自动意味着可对外承诺长期兼容；以实际消费入口、SDK 内容和版本声明为准。

## 独立公共 API

源码入口为 [api/common/src/main/java/gregtech/api](../../../api/common/src/main/java/gregtech/api)，`common/` 接为 `:api`。模块使用 Java 17，core 和游戏侧 API 单向依赖它；SDK 构建与消费方式见 [Java 附属开发指南](../../addon/README.md#sdk-构建与依赖)，版本与迁移见 [API 版本与迁移](../../addon/migration.md)。以下表内路径相对于 `gregtech`。

| 包 | 应当承担 | 代表入口/关注点 |
| --- | --- | --- |
| `api` | API 包的总体契约说明 | `package-info.java` |
| `api.addon` | 附属发现、身份、生命周期、命名限制与 SPI | `GregTechAddon`、`GregTechAddons`；声明失败应有上下文 |
| `api.addon.material` | 附属材料和前缀的声明与注册 | `AddonMaterialContributor`、`MaterialRegistrar`、`MaterialDeclaration`、`PrefixDeclaration` |
| `api.addon.machine` | 燃料发电机、结构部件、布局绑定与机器调参声明 | `AddonMachine.withStructure` 显式绑定；`MultiblockMachine`、`FuelGenerator`、`FuelOutput`、`LayoutPart`、`AddonMachineContributor` |
| `api.addon.recipe` | 配方表、配方机、坩埚反应、保留输入与概率声明，以及 `gt6ce:machine` 数据包文档 | `AddonCrucibleContributor`、`RecipeMachine`、`CrucibleReactionDeclaration`、`RecipeOutputChances`、`MachineRecipeDocument`、`MachineRecipeDocuments`、`MachineRecipeDocumentType` |
| `api.addon.pipe` | 附属物品/流体管道的定义 | `ItemPipeDeclaration`、`FluidPipeDeclaration` |
| `api.addon.worldgen` | 矿脉、小矿与基岩矿生成声明、高度坐标系、宿主岩石偏好与命名规则 | `AddonWorldgenContributor`、`OreVeinDeclaration`（含可选 `hostRocks`）、`SmallOreDeclaration`、`BedrockOreDeclaration`、`HeightCoordinates` |
| `api.material` | 材料键、成分、信息与查询入口 | `MaterialKey`、`DataKey`、`MaterialComposition`、`Material`、`MaterialCatalog`、`GregTechMaterials`。保留 `GTMaterial` 供宿主兼容 |
| `api.material.form`、`.group`、`.property`、`.process` | 形态、组、属性和工艺模型 | `MaterialFormBindings`、`MaterialGroup`、`PropertyKey`、`MaterialProcessRule`、`SpecialProcessMethod` |
| `api.internal`、`api.internal.material` | 宿主接线、共享校验和兼容投影 | `AddonRuntime`、`InstalledService`、`AddonNames`、`MaterialBridge`、`MaterialProcessRules`、`PublishedMaterial`，附属不得依赖 |
| `api.energy` | 能源类型、输入声明与电压等级 | `EnergyType`、`EnergyInput`、`GTVoltageTiers` |
| `api.machine` | 机器面、方向掩码、输入输出、能源范围和热处理契约 | `MachineFace`、`MachineFaceMasks`、`MachineIo`、`EnergyRange`、`HeatHandler` |
| `api.multiblock` | 布局、单元、角色、重复段、匹配约束和位置端口规则 | `StructureLayout`、`StructurePattern`、`StructureConstraint`、`CellMatch`、`StructurePorts`；不直接查询世界 |
| `api.sensor` | 压力、温度、重量和进度等观测源 | `TemperatureSource`、`ProgressSensorSource` |
| `api.signal` | GT 信号的发送、接收和承载契约 | `GtSignalSource`、`GtSignalReceiver`、`GtSignalCarrier` |
| `api.crop` | 作物扫描协议 | `CropScanSource` |
| `api.mod` | 模组存在性等公共信息接口 | `ModData`；具体加载器绑定在启动阶段 |

`StructureGrid` 与 `RecipeMapSpec` 已移回宿主，分别位于 `gregtech.content.multiblock` 与 `gregtech.content.recipe`；它们不属于附属契约。`BasicMachineParameters` 和 `MachineControllerKind` 由宿主的 `gregtech.engine.machine` 管理。

`MachineRecipeDocuments` 只处理 `Map<String,Object>` 形式的 JSON 树并写出 canonical JSON；文件解析由宿主或附属的 JSON 库完成。自定义文档类型通过 `MachineRecipeDocumentTypes` 注册，在 `dispatchRecipesReady` 开始时关闭。

## Minecraft 层的 API

入口为 [api/minecraft/src/main/java/gregtech/api](../../../api/minecraft/src/main/java/gregtech/api)。共享源码保持 `0 //?` 且无加载器导入，不经 Stonecutter 预处理，由 `:api-platform:<node>` 直接分别编译为 Forge / NeoForge API；编译路径不包含 core 或模组 main 输出。

| 包 | 应当承担 | 边界 |
| --- | --- | --- |
| `api.addon.platform` | 附属使用的物品、流体（含版本中立 `AddonFluidStack`）、工具、能源、配方和结构接口 | 允许使用 Minecraft 公共类型，禁止加载器导入。`EnergyBlock` 接入能源网络，`AddonStructures` 提供结构诊断与变更通知，`MachineRecipeDocumentProvider` 让附属自有 RecipeType 的配方对象进入机器配方 overlay |
| `api.addon.platform.internal` | 宿主与平台查询入口之间的内部桥接 | 宿主在材料初始化前绑定一次 `AddonPlatform`。附属通过 `api.addon.platform` 的公开接口访问服务 |
| `api.platform.machine` | 游戏中的机器控制、自有 BE 组合协议与受限端口 | `MachineControl`；试验入口 `Machines.open`、`MachineParts`、`MachineRuntime`、`MachineStates`、组件存档键迁移 `MachineMigration` 与 `PlainFluidTank` / `PlainFluidPort`，不提供注册、原生能力或具体机器逻辑，见[自有机器运行时](../../addon/contracts.md#自有机器运行时试验) |
| `api.transport` | 游戏世界中管道的连接契约 | `FluidPipeConnectable`、`ItemPipeConnectable`；避免公开整个内部网络 |

## 宿主接入

先确认外部消费者需要什么，再定义最小契约；由 engine 提供执行，bootstrap/platform 绑定，content 消费。

宿主入口是 `ControllerDeclaration.multiblock(namespace, path, factory, binding)`。`ControllerBinding` 明确给出主控实体类、方块实体注册 ID 和结构工厂；配方机另外绑定单元布局供应器。声明在 `MultiblockRegistration` 注册后，共同驱动运行时识别、GuideME 3D 多方块指南和建筑之杖；独立主控的方块实体适用方块列表也从声明生成。启动时扫描实际方块注册表，校验漏登记、主控类/实体类型不匹配和空结构。

多方块声明、端口与查询诊断的外部契约见 [附属契约与边界](../../addon/contracts.md#机器与多方块) 与 [互操作与查询](../../addon/contracts.md#互操作与查询)；内部执行见[engine 多方块运行时](engine.md#多方块运行时)。

## 验收

- 公共契约只定义可消费的协议，不放注册执行、世界访问、客户端渲染或内部缓存。
- `api/common` 使用 Java 17，运行时仅依赖 JDK；`api/minecraft` 含游戏类型，由 `:api-platform:<node>` 分别编译，不依赖 core 或模组 main。
- 修改公开签名、默认方法、异常或生命周期声明时，说明二进制、源码与数据兼容影响；`public` 不自动意味着长期兼容。
- 扩展输入在进入运行时前验证身份、范围、冲突与引用。
- 修改后运行 JUnit 与 `apiContracts`；修改 `api/minecraft` 的共享游戏侧 API 时编译两个平台。`api/common` 运行时仅依赖 JDK，不需要平台编译。
- 格式检查的覆盖缺口见 [format](../../development/validation/checks/format.md)。

## 自动化测试范围

- JUnit
  - `api/common/src/test`：公共契约、能源、机器、材料、多方块与附属声明；包含显式结构绑定、数量与同类方块约束的失败校验。
  - `api/minecraft/src/test`：使用平台 SDK 和公共 API 的 JAR 编译并运行。通过 `MachineConsumerTest` 编译含双罐和按面路由的自有 BE，验证键与未绑定行为；`MachineStatesTest` 覆盖基本值和分区读写。
  - `apiContracts` 用打包后的 API JAR 运行外部消费者，检查签名闭包、材料字节码依赖方向、能源契约与宿主未绑定时的失败行为；它不属于 JUnit，但属于公共 API 的自动检查。
- GameTest
  - 公共契约层不使用 GameTest；平台运行期由 `MultiblockDeclarationTests` 检查原版主控声明、实体工厂与预览一致性，`MultiblockStructureApiTests` 检查附属声明注册、数量约束、同类方块、重复层及结构诊断，`MultiblockPortApiTests` 检查真实能力调用、四向旋转、槽位/资源过滤、模拟守恒、失效后的缓存视图、耗能条件部件与燃料发电。
