# engine：执行、状态与算法

先读 core 中的规则，再查 Minecraft 层如何喂入世界与物品栈数据，以核心契约为基准而非从 BlockEntity 细节反推。

## core 中各包的职责

入口为 [core/gregtech/engine](../../../core/src/main/java/gregtech/engine)。这里可以保存状态、注册数据和执行计算，但不能依赖游戏类型。

| 包 | 应当承担 | 代表入口/边界 |
| --- | --- | --- |
| `engine` | 执行层总体说明 | `package-info.java`；不继续使用旧 internal 命名扩张实现 |
| `engine.addon` | 附属声明收集、校验、物化与共享服务绑定 | `AddonCoreServices`、`EarlyAddonContributors`、`AddonMaterials`、`AddonCrucibleReactions`、`AddonMachines`、`AddonPipes` |
| `engine.definition` | 定义目录的组织与查询机制 | `DefinitionCatalog`；内容行放 content |
| `engine.material` | 材料原子安装（`MaterialRegistryState`）、引用与组校验（`MaterialLinker`）、附属事实冻结、物品成分与回收纯裁决、多代发布版本号（`MaterialPublication`）、不可变视图 | `GTMaterialRegistry`、`MaterialRegistryState`、`MaterialLinker`、`MaterialInfoRegistry`、`ItemCompositionResolver`、`ItemRecoveryPlanner`、`MaterialPublication`、`MaterialViews` |
| `engine.prefix` | 材料形态/前缀的注册与解析 | `PrefixRegistry`、`BlockPrefixRegistry` |
| `engine.recipe` | 配方成本、并行与输出空间拟合、燃料批次、精确单位换算与材料分解纯计划、可合成性和界面坐标等共享机制 | `MachineWorkCost`、`ParallelFit`、`FluidFuelChargeMath`、`UnitConversion`、`MaterialDecompositionPlanner`；不能夹带游戏栈 |
| `engine.recipe.data` | 配方文档模型、组件、解析及校验 | `MachineRecipeDocuments`、`ItemComponent`、`FluidComponent` |
| `engine.machine` | 通用机器规格、供能、燃烧、执行与模型表解析规则 | `BasicMachineEnergy`、`BoilerSpec`、`MaterialFuelRules`、`OrthogonalMachineModels` |
| `engine.machine.crucible` | 坩埚能量、物料、温度与加工过程 | `CrucibleProcess`、`CrucibleMath`、`CrucibleMaterialStack` |
| `engine.multiblock` | 多方块处理、部件绑定、控制器与工具操作规则 | `PartBindings`、`LargeMachineProcessingRules`；世界探测在 Minecraft 层 |
| `engine.energy` | 能源转换、连接、存储状态和门控 | `EnergyBridge`、`EnergyGate`、`BatteryBoxState` |
| `engine.fluid` | 大容量流体状态、物性、通道与安全计算 | `LongFluidStorage`、`FluidPhysicalProperties`、`FluidPipeSafety` |
| `engine.inventory` | 批量存储状态、槽位和容器形态协议 | `BulkStorageState`、`InventorySlotLayout` |
| `engine.logistics` | 路由、功耗、长距离网络与访问集合 | `LongDistanceNetwork`、`LogisticsRoutingRules`、`RelayVisitSet` |
| `engine.block` | 通用面网格、掉落状态与方块规则计算 | `FaceGridSlab`、`StatefulBlockLoot` |
| `engine.tool` | 手工工作、工具损耗、锻造与扫描耗能规则 | `AnvilRecipeCost`、`ManualWorkRules`、`ElectricToolWearRules` |
| `engine.sensor` | 测量、平均、面板和控制算法 | `SensorMeasurements`、`SensorAverage`、`SensorControl` |
| `engine.nuclear` | 核相关纯计算 | `RodPhysicsMath`；世界伤害留在游戏层 |
| `engine.kubejs` | 脚本加载顺序、机器声明与布局文档规则 | `KubeJsLoadOrder`、`KubeJsMachineDeclarations`；不引入 KubeJS 类型 |
| `engine.compat` | 可选模组的适配规格和共享规则 | `CompatSpecs` 等；第三方 API 调用留在 Minecraft 层 |
| `engine.mod` | 模组身份与一次性初始化控制 | `GregTechIdentity`、`SetupOnce`；不成为业务逻辑杂物箱 |

材料 process 的两种附属提交入口都在 `MaterialInfoRegistry` 冻结前合并，统一检查命名空间、类型、基数和形态名称；附属可扩展任意真实材料。`MaterialViews` 只投影该快照并检查材料实际允许的形态，不再次汇总附属提交。

## Minecraft 中的执行适配

入口为 [minecraft/gregtech/engine](../../../minecraft/src/main/java/gregtech/engine)（对应跨版本门面、能力/栈适配器与薄基类统一位于 `minecraft/src/bridge/java/gregtech/bridge/`，详见[共享门面](platforms/facade.md)）。这些同名领域包允许游戏类型，但应尽量复用上表的纯规则。

| 包 | 应当承担 |
| --- | --- |
| `engine` | 当前的 `GTWaterloggable` 等游戏侧协议；新增内容优先归入具体子领域 |
| `engine.addon` | `AddonPlatformServices` 直接继承 `AddonPlatform` 绑定附属平台服务并派发能源/流体请求，`AddonRecipeMap` 提供 `AddonRecipes.RecipeMap` 实时视图（两者均位于 `src/main`，`0 //?`，在公开 SDK 边界转换 `AddonFluidStack` ↔ `FluidAmount`），`AddonMachineRuntime` 将声明转换为配方表与机器规格。同包还负责机器索引与互斥输出审计 |
| `engine.block` | 世界与显示所需的面坐标、方向变换 |
| `engine.data` | 游戏内数据端口，如 `UsbDataPort` |
| `engine.energy`、`engine.energy.item` | 世界能源网络、版本中立能源存储（`GTEnergyStorage`）、物品能源与面配置；跨版本适配器位于 `bridge.energy.EnergyAdapters` |
| `engine.fluid` | 游戏流体端口、容器、显示绑定、危险、渲染层适配与版本中立流体体系（`FluidAmount`、`GTFluidHandler`、`GTFluidHandlerItem`、`GTFluidTank`、`FluidTankGT`）；跨版本适配器与薄基类位于 `bridge.fluid`（`FluidAdapters`、`FluidCompat`、`GTFluidHandlerItemStack`）；双节点 0-`//?` 同构 ABI 的 `FluidKey` 位于 `minecraft/versions/<node>/src/main/java/gregtech/engine/fluid/` |
| `engine.inventory` | 游戏物品库存、方块内容、大容量存储面、物料形态适配与版本中立物品传输/槽位体系（`GTItemHandler`、`GTItemHandlerModifiable`、`GTItemStackHandler`、`GTItemHandlers`、`GTItemSlot`）；跨版本适配器位于 `bridge.inventory`（`ItemHandlerAdapters`、`ItemHandlerCompat`） |
| `engine.machine`、`engine.machine.crucible` | [机器组件](../../decisions/machine-system/runtime.md#主库内部组件)：库存与罐（`MachineItemStore`、`MachineTanks`、`MachineInventory`）、按面端口与自动输送（`NativeMachinePorts` 保护已有原生处理器，配方机使用 `MachinePorts`、`MachineAutoIO`）、配方线及状态机（`RecipeLine`、`RecipeProcessor`、`RecipeLookup`）、额定输入、热量交换（`HeatBuffer`）、发电缓冲与燃料批次、开关、检查信息；另含坩埚物品输入 |
| `engine.machine.runtime` | 主库和 SDK 共用 `DefaultMachineRuntime`，负责宿主访问检查、端口失效与变更合并。`PartTable` 管理分区声明和按面端口；按需创建的 `PartState` 负责组件改名、分区迁移、回滚与跟踪。`DefaultPlainFluidTank` 复用长罐提供无附加数据的 SDK 存储。无组件调度或依赖查找，不替宿主注册 ticker |
| `engine.material` | ItemStack 的材料归属、候选快照、等价、统一和表现绑定；`ItemMaterialRegistry` 同时提供遍历与单物品查询 |
| `engine.multiblock` | `ControllerDeclaration` / `ControllerBinding` 关联主控、实体类型与结构；端口归属、工具目标和机器连接 |
| `engine.multiblock.tracking` | 结构模式编译、足迹、世界变化跟踪、聚合及客户端成形同步；`StructureConstraints` 把公共约束编译为缓存检查，`StructureLink` 管理单个主控的绑定和条件部件引用 |
| `engine.recipe` | 游戏配方对象、输入匹配、查询表、产出与 GUI 布局 |
| `engine.sensor` | 将游戏物品质量、机器进度等转为传感器源 |
| `engine.tool` | 游戏工具类型、附魔、交互目标与实际操作适配；跨版本适配门面位于 `bridge.tool`（`ToolDamage`、`ToolAttributeCompat`、`ShearableCompat`） |
| `engine.transport` | 管道与连接件的共享连接判定和放置点击面上下文（`PipeConnections`、`PlacementClickContext`） |

版本节点仅保留加载器相关的少量同包补充；检查[平台指南](platforms.md)及两个节点的实际类，不把共享包直接搬进 core。

## 多方块运行时

`StructureTracking` 决定是否成型。`StructureLink` 在匹配回调中按主控选定的整组或逐格策略更新 `PartBindings`，包括成型位未变但部件换了实例的情况。工作条件按需询问当前部件，不在 tick 中重扫结构。工具可定位到未成型主控，不代表其资源端口开放。

结构数量与同类方块规则从公共 `StructureConstraint` 进入统一匹配缓存，不再由具体主控重复扫描世界。`SameBlock` 还要求监视方块身份变化，即使旧、新方块同属一个标签也不能沿用先前结果。区块卸载造成的失效不是物品掉落事件。

成型后的部件外观由声明的 `design` 进入 `StructureTracker` 持有的 `StructureDesigns` 缓存。主控只在工作状态改变时调用 `StructureTracking.refreshDesigns`，不为动画重新认领或扫描整座结构；GT6 的方向和工作状态编号由 `OriginalMultiblockDesigns` 解释。结构失效时恢复部件原有外观，即使该部件仍保留工具路由；区块卸载期间不发送外观更新以避免意外加载区块。部件通过现有 `gt.design` 更新包同步，客户端同时更新模型数据、渲染层和区块网格。

`StructurePortHandlers` 将公开 `StructurePorts` 转为代理壁板的侧面、槽位和资源过滤。`StructureTracker` 只保存成功匹配单元的附加规则，规则不写入 NBT；能力视图每次重新读取当前主控和规则。`MultiblockPortOwner.portFluidTank` 必须对应聚合 handler 的同一物理槽，不能把“只允许槽 2”降级成任意槽填充。无法提供精确槽的主控在加载声明时拒绝这类限制。注册及数据包重载都提前验证规则，而不是留待管道第一次传输才发现错误。

`StructureOutputs` 执行主动输出，复用单元端口限制与实时邻居能力；`StructureOutput` 区分有效部件出口和 GT6 原有缓存排空出口。内置目标与分层分配位于 content 的 `OriginalMultiblockOutputRules`，通用配方主控复用已有的 `IoTarget`，执行器不按机器名分支。转换器仍负责能量扣减和原版耗散。

`StructureDiagnostic` 按同一编译定义进行按需只读扫描，产出公开的 `StructureProblem`。附属通过 `AddonStructures.diagnose` 查询；放大镜复用同一结果和本地化格式。诊断不得触发 claim、改变成型状态或加载未知区块。

`MultiblockMenus` 将已成型结构部件的普通右键交给主控现有菜单；库存、流体和菜单同步仍属于主控。`StructureWatchIndex.formedController` 读取成功匹配的非空气单元，包含普通方块和实际匹配的重复层，不重新扫描结构；没有唯一归属的共享普通壁板不自动选主控。`MultiblockMenuAccess` 为每次开窗保存点击位置，距离按该部件计算，并持续检查主控身份、结构成型和部件归属。覆盖板、工具、液体容器和潜行交互优先；没有 GUI 的主控不生成新菜单。

## 验收

- 核心规则优先在 core 验证，世界适配还需双平台编译与相关游戏场景。
- 纯算法接收明确数值或值对象，说明单位、上下限、溢出和模拟/实际执行语义；能源、流体、材料量不能当作无意义的“数量”混用。
- 库存或资源转移需验证失败路径和守恒，世界网络需考虑邻接变化与区块卸载；跨 tick 状态明确谁持有、谁保存、何时失效，避免不受控静态集合持有世界或实体。
- 机器、配方、能源、流体、物流的具体场景以 [content 验收](content.md#验收)为准；本包补充执行顺序、状态机、并行、成本与门控。

## 自动化测试范围

- JUnit
  - `MachineRuntimeTest`、`MachineBlockEntityTest`、`MachineRuntimeStateTest` 验证分区和端口冲突、宿主接入与卸载、扁平重读的重入限制、换块异常清理、服务端批处理、分区迁移、重读结果和通知失败后的访问关闭；`PlainFluidTankTest` 验证双罐、长量、空跟踪包与按面权限。
  - `MachineEnergyPortTest`、`LargeRecipeEnergyTest`、`GeneratedEnergyTest`、`ControlPanelTest`、`MachineInfoTest` 覆盖主副输入和旧档、轮询与模拟、按回执扣账、过载移除、充能、外部信号与只读检查。
  - `RecipeLineTest` 检查能源口独占、取能回调中停机后的进度和欠费；`StructureOutputSettlementTest` 检查结构输出回调中的重复提取、异常释放和拆机余量；`MachineAutoIOTest` 检查路线顺序、重入、定点拉取、真实回执、换块掉落与目标失效；`StructureLinkTest` 检查认领冲突、未加载单元、同位替换和重复拆除。
  - 配方成本、并行、输出空间与燃料批次；机器供能、燃烧与状态机。
  - 能源转换、门控与存储状态；物流路由与批量存储。
  - 流体状态、物性与管道安全；材料化学与形态解析。
  - `core/src/test` 覆盖配方、机器、能源、物流、流体与材料等规则；其余为待补范围。
- GameTest
  - `MachineRuntimeTests` 从平台 SDK 进入，验证双罐和带数据物品重读，以及真实宿主在步骤中被替换后，已发出的视图、查询和待发通知失效。
  - 机器 tick、配方执行、多方块、能源传输等运行时场景由 content 的 GameTest 覆盖；本包不重复建用例。
