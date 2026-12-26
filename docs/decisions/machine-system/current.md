# 现状：方块实体的公开面和实际耦合

基线：`master` 的 `79823842e`（2026-12-26），公共 API [1.20.0](../../../api/common/build.gradle)。这是对该快照的静态分析，不是新兼容承诺。设计见[机器组件与方块实体 OOP](README.md)。后续试验已增加 SDK 运行时，主库用 [MachineDefinition](../../../minecraft/src/main/java/gregtech/content/multiblock/MachineDefinition.java) 代替原配方机族工厂；以下保留基线时的行为与依赖，当前进度见[试点说明](runtime.md#当前试点)。

## 附属可以依赖什么

[公共库](../../../api/common/src/main/java/gregtech/api)仅依赖 JDK，[平台 SDK](../../../api/minecraft/src/main/java/gregtech/api)可用 Minecraft 类型。**两者都没有导出可继承的机器 BE，也没有通用 BE 工厂、tick、存档、菜单或组件挂载接口。** SDK 签名里直接提到 `BlockEntity` 的是 `MachineControl.find` 和 `SensorContext.target`，不代表只有这两个接入点。下表按可挂到 BE 上的 GT 接口计数，不计返回对象、查询服务、声明模型、原版接口或宿主内部类。

| 层 | 协议（共 13 项） | 入口与容易误解的语义 |
| --- | --- | --- |
| SDK | [EnergyBlock](../../../api/minecraft/src/main/java/gregtech/api/addon/platform/EnergyBlock.java) | `isEnergyType`、`getEnergyTypes`、按面接收/发射、需求/供给、包大小范围、储能查询。向接收面调 `doEnergyInjection` / `doEnergyExtraction`，不是裸存取钩子。`size` 是有符号包大小，`amount` 和返回值是包数，`execute=true` 才执行；[AddonEnergy](../../../api/minecraft/src/main/java/gregtech/api/addon/platform/AddonEnergy.java) 是服务入口。 |
| SDK | [MachineControl.Provider](../../../api/minecraft/src/main/java/gregtech/api/platform/machine/MachineControl.java) | `machineControl(side)` 可无结果；`find` 排除已移除实体。返回 `MachineControl`，按 `available` 和 `supportsSwitch/Mode/Progress` 分辨启停、模式、进度；另有运行/活动、储能读数和外部信号。它不等价于覆盖板的就绪、完成判定。 |
| SDK | [ItemPipeConnectable、FluidPipeConnectable](../../../api/minecraft/src/main/java/gregtech/api/transport) | 方块或 BE 通过 `canConnectItemPipe` / `canConnectFluidPipe` 选择自动连接。面朝向管道；不是物品/流体 handler，也不禁止扳手手动接管。 |
| 公共库 | [HeatHandler](../../../api/common/src/main/java/gregtech/api/machine/HeatHandler.java) | `heatStored/heatCapacity/temperatureK`、`insertHeat/extractHeat`；有符号 HU，**`simulate=true` 是模拟**。热量、温度、GT 能源包不是同一个量。 |
| 公共库 | [TemperatureSource、WeightSensorSource、CompressionSensorSource、ProgressSensorSource](../../../api/common/src/main/java/gregtech/api/sensor) | `temperatureK/maximumK`、`weightKilograms`（不含外壳）、`gibblValue/gibblMaximum`、`progressValue/progressMaximum`。按绝对面读取原始量；[进度解析](../../../minecraft/src/main/java/gregtech/engine/sensor/ProgressSources.java)依次检查公开源、内部 Provider、支持进度的控制口。只读源不授予控制权。 |
| 公共库 | [GtSignalSource、GtSignalReceiver、GtSignalCarrier](../../../api/common/src/main/java/gregtech/api/signal) | `gtSignal` 的方向是**线指向目标**；Receiver 是排除自反馈的标记；`signal()` 用细分单位，`UNIT` 等于一档原版红石强度。实现 Carrier 不等于注册入线网。 |
| 公共库 | [CropScanSource](../../../api/common/src/main/java/gregtech/api/crop/CropScanSource.java) | `cropScanData` 和 `setCropScanLevel` 供[作物扫描](../../../core/src/main/java/gregtech/content/tool/OriginalCropScan.java)使用，属于 BE 互操作，不是机器基类职责。 |

辅助 API 与实例行为应分开看：

- [AddonMachineContributor](../../../api/common/src/main/java/gregtech/api/addon/machine/AddonMachineContributor.java) 通过 ServiceLoader 交纯数据。`AddonMachine` 看似可任意实现，但 [AddonMachineDeclarations.resolve](../../../core/src/main/java/gregtech/engine/addon/AddonMachineDeclarations.java) 解开 `MultiblockMachine` 后只接收 [RecipeMachine](../../../api/common/src/main/java/gregtech/api/addon/recipe/RecipeMachine.java) 和 [FuelGenerator](../../../api/common/src/main/java/gregtech/api/addon/machine/FuelGenerator.java)。走 `largeRecipe()` / `multi()` 并显式 `withStructure(layout)`；[LayoutPart](../../../api/common/src/main/java/gregtech/api/addon/machine/LayoutPart.java) 是外壳或耗能条件部件。`recipeTables`、管道声明、[MachineTuningContributor](../../../api/common/src/main/java/gregtech/api/addon/machine/MachineTuningContributor.java)（仅内置调参）不是实例注入。
- [机器值对象](../../../api/common/src/main/java/gregtech/api/machine)与[能源声明](../../../api/common/src/main/java/gregtech/api/energy)包括 `MachineCasing`、`MachineIo`、`MachineFaceMasks`、`IoTarget`、`EnergyType`、`EnergyInput`、`EnergyRange`、`GTVoltageTiers`。`BlockFace` 是世界绝对面，`MachineFace` 是机身相对面，不能拿两者的序号互转。
- [结构 API](../../../api/common/src/main/java/gregtech/api/multiblock) 定义图案、角色、约束、重复段和端口；[AddonStructures](../../../api/minecraft/src/main/java/gregtech/api/addon/platform/AddonStructures.java) 的 `diagnose/describe/notifyChanged` 用于工具诊断与变更通知，不提供成型句柄。`diagnose` 是完整检查，不能当 tick 查询。另有 [AddonSensorContributor、AddonSensor、SensorContext](../../../api/minecraft/src/main/java/gregtech/api/addon/platform) 让传感器采样目标，以及 `AddonRecipes` 等配方与资源服务。
- [现行附属契约](../../addon/contracts.md#机器与多方块)要求特殊机器由附属自行注册。旧 `BehaviorMachine`、功能部件和上下文回调已在 [1.19.0 移除](../../addon/migration.md#1190-机器扩展迁移)。不能按老版本设计假定这些入口仍在，也不能把 `gregtech.api.*.internal` 当成 SDK。

## 宿主的 Java public 面

以 javac 解析生产源码，沿顶层类的 `extends` 追到原版 `BlockEntity`。只计类本身声明的方法，含静态与重写，不含构造器、继承未重写、匿名类、Mixin 注入或编译器生成成员。**这是迁移工作量的一个指标，不是接口或注册 ID 数。**

| 源码范围 | 类数 | 直接声明 public / protected 方法 |
| --- | ---: | ---: |
| `minecraft/src/main/java` | 108（99 具体、9 抽象） | 2050 / 559 |
| 其中 `content.blockentity.machine` | 47（43 具体、4 抽象） | 1136 / 292，仅为上行子集 |
| `src/bridge` 的 `GTBlockEntity` | 1 抽象 | 14 / 13，按检出源码中激活的 Forge 分支 |
| 节点独有 | 1 具体 | 7 / 1，Forge 旧矿石迁移用 [OreBlockEntity](../../../minecraft/versions/1.20.1-forge/src/main/java/gregtech/platform/forge/registry/OreBlockEntity.java) |

共享代码 107 类沿用内部 [GTBlockEntity](../../../minecraft/src/bridge/java/gregtech/bridge/blockentity/GTBlockEntity.java)，例外是 [TreeHoleBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/TreeHoleBlockEntity.java)。下图只列代表路径，省略 `BlockEntity` 后缀。

```text
MC BlockEntity
└─ GT  (bridge)
   ├─ GTEnergy
   │  ├─ BasicMachine → LargeRecipeMachine → DistillationTowerController → CryoDistillationController
   │  │                                 └→ FusionReactorController
   │  ├─ EngineBase → PistonEngine → KineticElectricEngine / KineticFluxEngine
   │  ├─ GTFacingMachine → BurningBox / SolidBurningBox
   │  ├─ AxialGenerator → LargeDynamoController / LargeTurbineController
   │  ├─ AutoTool → AutoHammer / AutoIgniter
   │  ├─ SmeltingCrucible → LargeCrucibleController
   │  └─ MultiblockPort → AddonEnergyPart
   ├─ FuelGenerator → FuelTurbine
   ├─ CapabilityRelay → EnergyRelay → Extender / DungeonPortal
   └─ Pipe → ItemPipe / FluidPipe
```

| 内部入口（不可作为附属基类消费） | 今天绑定在一起的职责 |
| --- | --- |
| [GTBlockEntity](../../../minecraft/src/bridge/java/gregtech/bridge/blockentity/GTBlockEntity.java) | `saveData/loadData`、`writeUpdateTag/readUpdateTag/handleDataPacket`、模型、三类能力查询与失效。负责平台签名，不是通用玩法宿主。 |
| `GTEnergyBlockEntity`（已移除，能源职责见 [WithMachineEnergy](../../../minecraft/src/main/java/gregtech/content/blockentity/WithMachineEnergy.java)） | `IEnergyBlock` 包门控与环境防护，同时做 `begin/endMachineChanges`、脏标记、客户端同步。后几项与是否接电无关。 |
| [BasicMachineBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineBlockEntity.java) | 1413 行，11 个直接接口，99 个 public、45 个 protected 方法。`setSpec`、库存/罐、主副能源、配方、点火、自动 I/O、工具、覆盖板、控制、检查、菜单、存档和网络都经过它。 |
| [LargeRecipeMachineBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/LargeRecipeMachineBlockEntity.java) | 继承全部单方块执行流程，再叠加 `TrackedMultiblock`、`MultiblockPortOwner`、`MultiblockToolTarget`、条件部件和输出路由。 |
| [FuelGeneratorBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/FuelGeneratorBlockEntity.java) | 附属燃料机自己做燃料/废气、缓冲、发电和控制；只扣实际被接收的输出。不是内置引擎的基类。 |
| [CapabilityRelayBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/CapabilityRelayBlockEntity.java)、[管道](../../../minecraft/src/main/java/gregtech/content/transport/pipe) | 代理目标、访问防环、按面能力或网络调度；这些对象未必有配方、主控或独立逐块 ticker。 |

## 沿真实路径定位问题

1. **创建不止一种。** [GTBasicMachines](../../../minecraft/src/main/java/gregtech/content/registry/GTBasicMachines.java) → [ControllerDeclarations](../../../minecraft/src/main/java/gregtech/content/multiblock/ControllerDeclarations.java) 按名字/种类选族 → `RecipeControllerFamily` 把工厂泛型绑在 Basic 上 → [BasicMachineBlock](../../../minecraft/src/main/java/gregtech/content/block/machine/BasicMachineBlock.java) 创建后 `setSpec`。聚变构造器里也调它；每次都会重建库存。另有 [MultiblockRegistration](../../../minecraft/src/main/java/gregtech/content/registry/MultiblockRegistration.java) 的读档工厂和无世界启动校验，裸构造不能订阅世界或访问邻居。
2. **已有组合，依赖方向仍指向大类。** 基线中的 [RecipeProcessor](../../../minecraft/src/main/java/gregtech/engine/machine/RecipeProcessor.java) 已有 `Config/IO/Gate`，Basic 为此写了约百行转接；[MachineEnergyPort](../../../minecraft/src/main/java/gregtech/engine/machine/MachineEnergyPort.java) 与 [MachineAutoIO](../../../minecraft/src/main/java/gregtech/engine/machine/MachineAutoIO.java) 各有 Host。[Covers](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineCovers.java)、[Tools](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineTools.java)、当时的 `BasicMachineIOPorts` 又直接持有 Basic。仅把字段平移到更多类，不能让燃料机单独复用控制和盖板。现在的 [MachinePorts](../../../minecraft/src/main/java/gregtech/engine/machine/MachinePorts.java) 和自动输送接线见[试点进度](runtime.md#主库内部组件)。
3. **同一继承关系表达了完全不同的需求。** [焦炉](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/CokeOvenControllerBlockEntity.java) 要改点火、容量和出口；[蒸馏塔](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/DistillationTowerControllerBlockEntity.java) 要在停机判断前按物种排液，并禁用正常排液；[聚变堆](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/FusionReactorControllerBlockEntity.java) 却换了整个 ticker、另存一套绑定和作业，还要覆写继承来的本体能源入口使其拒绝传输。[大坩埚](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/LargeCrucibleControllerBlockEntity.java) 未成型仍要冷却。全局“未成型/停机就 return”不可行。
4. **类型本身参与玩法。** [EnergyTransfer](../../../minecraft/src/main/java/gregtech/engine/energy/EnergyTransfer.java) 要求发送者是实体，接收者若是 `EnergyBlock` 就不走 `EnergyCompat`。[信号线](../../../minecraft/src/main/java/gregtech/content/blockentity/energy/SignalWireBlockEntity.java) 先跳过 Receiver 再读 Source。[TrackedMultiblock](../../../minecraft/src/main/java/gregtech/engine/multiblock/tracking/TrackedMultiblock.java) 默认把 `this` 转成 BE。只有组件实现协议会查不到；给所有机器一次性实现全部协议则改变原行为。
5. **隐式消费者比继承树更容易漏。** [ComponentCoverFallback](../../../minecraft/src/main/java/gregtech/content/cover/ComponentCoverFallback.java) 通过包名、反射及活跃集补覆盖板；[CoverDrops](../../../minecraft/src/main/java/gregtech/content/cover/CoverDrops.java) 按基类与特例删随物 NBT。[多方块菜单](../../../minecraft/src/main/java/gregtech/engine/multiblock/MultiblockMenus.java)、[旁观菜单](../../../minecraft/src/main/java/gregtech/engine/inventory/SpectatorMenus.java)、[容器](../../../minecraft/src/main/java/gregtech/engine/inventory/menu/BasicMachineContainerMenu.java)和 [Jade](../../../minecraft/src/main/java/gregtech/compat/jade/BasicMachineJadeProvider.java) 也认识具体类型。改父类之前必须把这些判断改成等价的显式选择。

因此优先解开三处绑定：**装配不依赖配方基类，状态不依赖投影它的菜单/能力，工作流程不依赖通用生命周期。** 不是为了减少类数而删除有语义的继承、旧版兼容或已验证的算法。
