# 机器组件 API 问题记录与修复交接

续篇：[第二轮复审与修复交接](review-2.md)从 MC-10 开始，包含 `ff51b3119` 上的新反例和[新上下文提示词](review-2.md#新上下文提示词)。本页保留第一轮基线与 MC-01～09 的处理结果。

2026-12-27 · Codex · 评审基线 `770880937`（`api(machine): simplify code`），对照组件化前的 `79823842e`。**以下复现、计数与行号均为评审基线，当前处理见下节。** 下列优先级和改法是建议，不替代[运行契约](runtime.md)或[试验 SDK 契约](../../addon/contracts.md#自有机器运行时试验)。

**最明确的过度防御是同一次操作反复查世界，不是组件普遍加锁或靠异常控制流程。** 另有两个同步回调场景会破坏结算或生命周期。建议先为 MC-01、MC-02 补失败用例并分别修复，再用 MC-03、MC-04 的计数基线验证精简效果。锁和 SDK 接口单独决策，不与正确性修复捆绑。

## 处理结果（2026-12-27）

- **MC-01**：`318233bca` 修复了只出不进的来源拒退时抛错。后续补修在退款前重查同面处理器，入罐前重查方向、开关和盖板；待入量按流体身份分别重试。无法留在机器里的余量单独持久化，不参与普通垃圾的截断和淘汰。见[结算与存档契约](runtime.md#4-存档随物数据同步分别设计)。`MachineAutoIOTest` 覆盖 500 mB 中退回 125、回收 375（普通堆仅剩 100 容量）、回收堆满、长量存取、同实体换罐、转向、关闭输入和多罐阻塞；`GTBlockEntityCapabilityTest` 验证原生处理器重新包装时的身份。
- **MC-02**：`318233bca` 修复了恢复中再卸载时外层继续接入的问题。后续补修使宿主暂停状态独立于跟踪器是否存在，查询和失效通知都不能唤醒已暂停的主控。发布期间收到的重载请求在运行时真正接入后恢复一次。`MachineBlockEntityTest` 区分首次放置、无跟踪器卸载和嵌套回载；`ControllerLifecycleTests` 用避雷针验证清除移除标志不等于回载。
- **MC-03、04**：`318233bca` 已修补。双节点按下表口径复测：空闲 tick 6 次（盖板前处理 0）、检查快照 1 次、GT 模拟 / 执行 2 / 4 次、SDK 现取 / 已有视图 5 / 3 次、批次通知 3 次。仅为查询计数，不代表耗时。
- **MC-05**：大型配方机由 `MachinePorts.Items` 复制一次。结构和原生视图按 `GTItemHandler.Snapshot` 契约转交，未声明的处理器仍复制。部件能源查询在单次调用内传递已解析的主控，不跨调用缓存。回归：`MachineAutoIOTest` 对照裸库存与已复制视图，`MultiblockPortApiTests` 通过实际部件修改返回栈并检查主控库存。
- **MC-06**：`MachineEnergyPort` 构造时接收固定规格，不再有未配置状态。动态朝向、停机与上限仍由宿主提供。回归：`MachineEnergyPortTest`、`RecipeLineTest`、`LargeRecipeEnergyTest`。
- **MC-07**：42 个直接子类均显式选择扁平格式，移除内部宿主三参构造器和分区接线。旧机键、局部同步及 SDK 的分区实现不变。回归：`MachineBlockEntityTest`、`MachineRuntimeTest`。直接依赖内部类的代码需改用显式扁平格式或自行接入 SDK 分区，并将能源规格移入构造调用后重编译。
- **MC-08**：保留端点锁。已接入的服务端由运行时检查所属线程，无世界探测则仍走设备规则；`MachineEnvironmentalConfigAndChecksTest` 明确检查原始钩子持锁。没有竞争证据，不换锁，也不移除结算防重入。
- **MC-09**：保留 SDK 默认方法兼容旧实现。主库 `DefaultMachineRuntime` 已由简写委托完整方法，不需要让外部实现为此新增抽象方法。

MC-01、02 补修前，Forge 上新增的 9 个回调与结算用例均能复现问题。补修后 `compileBothPlatforms`、`checkFormat`、`spotlessCheck` 通过。Forge / NeoForge 主模组 JUnit 从 285 / 280 项增至 296 / 291 项，全部通过，无跳过；平台 API 测试任务复用缓存（各 13 项）。两端独立运行目录的 `runGameTestServer` 日志分别确认 419 / 434 项必测通过。仍未测真实跨区块回载、远程客户端、第三方管道或大规模性能。

## P1：两个已复现的回调问题

以下结果在 Forge 1.20.1 和 NeoForge 1.21.1 的 Mockito 模拟世界中一致。复现的是给定回调顺序下的行为，不能据此推算真实世界的发生频率。

### MC-01 自动拉液后结构失效，合法输出口也会触发异常

**入口**：[MachineAutoIO.pullFluids](../../../minecraft/src/main/java/gregtech/engine/machine/MachineAutoIO.java#L225) → [MachinePorts.canTransfer](../../../minecraft/src/main/java/gregtech/engine/machine/MachinePorts.java#L71) → [拒退分支](../../../minecraft/src/main/java/gregtech/engine/machine/MachineAutoIO.java#L245)。

1. 宿主已接入、成型，空输入罐容量 1,000 mB。东侧邻居只允许抽取，持有 500 mB 水，反向 `fill` 返回 0。
2. 在 `serverTick` 内调 `inputFluids(EAST)`。邻居的 `drain(EXECUTE)` 扣除并返回约定的 500 mB，返回前同步令宿主的成型判定变为假。邻居仍在原位，流体身份和数量没有变化。
3. 对照组不改变成型状态：来源剩 0，输入罐收到 500 mB。触发组：来源和输入罐均为 0，`IllegalStateException: Fluid source rejected return of uncommitted input` 传出服务端步骤。

**原因**：抽取成功后，本机按新权限拒收，却依赖来源支持反向写入才能保住这笔流体。退回失败时没有保存余量的地方。只处理违规邻居、吞异常或取消成型复验都不能解决问题。

**接手与验收**：从 [MachineAutoIOTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineAutoIOTest.java) 增加上述对照。先明确已抽出、尚未入罐的流体由谁保管，以及卸载、换块时如何结算。验证正常、拒退、部分退回、失去成型和拆机路径：已抽量等于已入罐量、实际退回量和可追溯余量之和，不重复扣取，不越权入罐，正常状态变化不应抛出上述异常。若增加持久化余量，另测旧档缺键、存取往返、完整流体身份与拆机不重复结算。

### MC-02 恢复期间再次卸载，结构跟踪器被重新创建

**入口**：[MachineBlockEntity.onLoad](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MachineBlockEntity.java#L147) → [DefaultMachineRuntime.attach](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/DefaultMachineRuntime.java#L112) → [StructureLink.attach](../../../minecraft/src/main/java/gregtech/engine/multiblock/tracking/StructureLink.java#L26)。

1. 使用安装了 `StructureLink` 的服务端宿主，先 `onLoad()` 再 `onChunkUnloaded()`。此时 `canMutate() == false`，旧跟踪器的 `unloading() == true`。
2. 同实例再次 `onLoad()`，让首次能力失效回调同步调用一次 `onChunkUnloaded()`。此时区块和位置查询仍返回原实例，尚未 `setRemoved()`。
3. 回调已暂停运行时，外层 `onLoad()` 却继续执行 `shell.attach()`。结果是宿主仍不可写，旧跟踪器被替换，新跟踪器为 `UNKNOWN` 且不再标记卸载。**没有观察到结构已经重新成型。**

**接手与验收**：在 [MachineBlockEntityTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineBlockEntityTest.java) 补重入用例，考虑在 `connect()` 返回后仅为仍有效的服务端宿主恢复跟踪。再次卸载后不得重建活跃跟踪或重开端口；后续真正的 `onLoad()` 应能恢复一次。用 [ControllerLifecycleTests](../../../minecraft/src/test/java/gregtech/content/blockentity/machine/ControllerLifecycleTests.java) 回归正常卸载、恢复和移除。不要把首次放置允许懒接入与卸载后禁止查询唤醒合并成一个判断。

## P1：重复查询宿主的高频路径

[DefaultMachineRuntime.current](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/DefaultMachineRuntime.java#L96) 在已接入且有效时会核对线程、世界、移除标志、区块与当前位置的实体身份。`canRead()` 和 `canMutate()` 都经过这条路径。

双节点探针在每次操作前清空模拟 `ServerLevel` 调用记录，只统计参数为宿主位置 `BlockPos.ZERO` 的调用。下表数字表示 **`hasChunkAt` 和 `getBlockEntity` 各自的次数**，不含邻居，不是耗时、区块加载次数或性能目标。

| 编号 | 单次操作与条件 | 各调用次数 | 观察结果 |
| --- | --- | ---: | --- |
| MC-03 | 普通配方机，无盖板、无能源、不需点火，预热 1 tick 后测游戏时间 2 的非轮询 tick | 12 | 其中 6 次来自盖板前处理 |
| MC-03 | 同机 `inspectionStatus()` | 4 | 启停、活动、进度、最大进度各读一次 |
| MC-04 | 同机 GT 正面输入，256 EU × 1 包，模拟 / 执行，本机批处理之外 | 3 / 6 | 均返回 1 包，仅执行后储能增加 256 EU |
| MC-04 | SDK 普通罐，顶面灌入 100 mB 水，现取端口 / 使用已有视图 | 6 / 4 | 两种均收 100 mB；卸载后旧视图收 0 |
| MC-04 | SDK 同一 `batch` 依次报告 `INVENTORY` 和 `SAVE` | 4 | 包括批次进入与退出；`INVENTORY` 已隐含保存 |

### MC-03 无盖板仍逐面获取控制器

[PanelCoverRuntime.beforeTick](../../../minecraft/src/main/java/gregtech/content/cover/PanelCoverRuntime.java#L239) 先调 `control(side)`，后判断盖板行为。原来基础机的 `available()` 只检查移除标志，现在 [ControlPanel.available](../../../minecraft/src/main/java/gregtech/engine/machine/ControlPanel.java#L86) 会查世界。[检查快照](../../../minecraft/src/main/java/gregtech/engine/machine/RecipeInspection.java#L13) 也逐字段经过外部控制视图。

**接手与验收**：先按盖板是否需要控制器决定是否查询，空面不得为控制器查宿主。保留选择器、停机盖板、上一 tick 完成位和信号刷新时序。同机检查可一次验证后读取本地字段，不改变完成时显示的进度；对外持有的控制视图仍要按次复验。

### MC-04 能源、流体和通知重复校验

- GT 执行路径：[入口锁与 permitsTransfer](../../../minecraft/src/main/java/gregtech/content/blockentity/WithMachineEnergy.java#L72) 1 次 → [原生门控](../../../minecraft/src/main/java/gregtech/engine/energy/EnergyBlockDefaults.java#L24) 调接收判定 1 次 → [canInject](../../../minecraft/src/main/java/gregtech/engine/machine/MachineEnergyPort.java#L223) 重走接收判定并检查执行权限 2 次 → [changed](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/DefaultMachineRuntime.java#L237) 和立即 [flush](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/DefaultMachineRuntime.java#L198) 各 1 次。重复的是身份检查，不是能源扣账。
- SDK 路径：[PartTable.port](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/PartTable.java#L66) 在提供者前后检查，随后[面路由](../../../api/minecraft/src/main/java/gregtech/api/platform/machine/PlainFluidPort.java#L35)、[罐](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/DefaultPlainFluidTank.java#L65)和通知再检查。该罐是试验 SDK 的例子，不代表所有主库流体口。

**接手与验收**：优先合并没有外部回调的连续检查，避免为同批已登记的变更重复查世界。外部操作入口、直接调用罐、可能切换宿主的回调之后和最终通知仍需保证有效性。不能按整 tick 缓存授权。复测计数，同时回归错误面、模拟无副作用、欠压吞包、过载换块、主副口选择、卸载后的旧视图和嵌套通知。

## P2 / P3：静态发现与待决策项

这些条目来自源码及历史对照，未测得实际分配成本或锁竞争。P2 可在相应模块改动时处理，P3 需先决定兼容边界。

| 编号 | 发现 | 建议与验收边界 |
| --- | --- | --- |
| MC-05 · P2 | 大型配方机经结构部件读取可见非空槽，[MachinePorts](../../../minecraft/src/main/java/gregtech/engine/machine/MachinePorts.java#L198) → [StructurePortHandlers](../../../minecraft/src/main/java/gregtech/engine/multiblock/StructurePortHandlers.java#L102) → [NativeMachinePorts](../../../minecraft/src/main/java/gregtech/engine/machine/NativeMachinePorts.java#L68) 各调用一次 `copy()`。[部件能源查询](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MultiblockPortBlockEntity.java#L441) 也经 `isEnergyType`、`portAllows` 重复解析主控。 | 明确哪层提供独立副本；不能直接移除其他裸处理器所需的隔离。仅在同次无回调操作内复用已解析主控。修改返回栈不得改库存，角色、面、过滤和成型复验不得失效。 |
| MC-06 · P2 | [能源口](../../../minecraft/src/main/java/gregtech/engine/machine/MachineEnergyPort.java#L105) 可先构造后配置并保留未配置分支；[唯一生产构造点](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineBlockEntity.java#L153) 紧接着就配置。 | 考虑构造时传入固定规格，保留动态朝向、停机和额定上限的读取。回归无世界预览和旧档恢复。 |
| MC-07 · P2 | 共享生产源码中，直接继承 [MachineBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MachineBlockEntity.java#L76) 的 42 个类均选择 `FLAT` 或 `FLAT_LOCAL`，没有使用默认 `COMPONENTS` 接线。 | 如仍无主库用户，可推迟宿主的分区适配。不要删 SDK 的迁移、隔离与回滚；不能改旧机扁平键或把局部更新当全量读档。 |
| MC-08 · P3 | [WithMachineEnergy](../../../minecraft/src/main/java/gregtech/content/blockentity/WithMachineEnergy.java#L73) 的对象锁沿用旧 `GTEnergyBlockEntity`，结构输入还可能嵌套[主控锁](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineBlockEntity.java#L847)。Java 监视器可重入，不能阻止同线程回调。 | [现有测试](../../../minecraft/src/test/java/gregtech/engine/energy/MachineEnvironmentalConfigAndChecksTest.java#L262) 明确要求持锁。先核查线程、无世界调用与兼容要求，再决定是否缩小范围。结算期间的 `transferring`、`sending`、`pushing` 防重入不能用监视器代替。 |
| MC-09 · P3 | [MachineRuntime](../../../api/minecraft/src/main/java/gregtech/api/platform/machine/MachineRuntime.java) 同时提供两种 `seal` 及 `load` / `loadWithResult`，部分默认方法抛 `UnsupportedOperationException`。仓库内唯一实现已覆盖这些方法。 | 这是[早期试验兼容取舍](../../addon/migration.md)，不是正常 tick 的异常来源。冻结前决定是否改为简写委托完整方法；若更改抽象方法或返回类型，须记录源码与二进制影响、重编译要求，并验证双节点 SDK 消费者。 |

## 评审基线验证记录与交接

**执行且通过**：基线双节点定向 JUnit，每节点主模组 80 项、平台 SDK 6 项，共 172 项，未跳过。仓库根目录复跑命令如下，`--offline` 要求已有依赖缓存：

```bash
./gradlew --offline \
  :minecraft:1.20.1-forge:test --tests 'gregtech.engine.machine.runtime.*' --tests 'gregtech.engine.energy.MachineEnvironmentalConfigAndChecksTest' \
  :api-platform:1.20.1-forge:test --tests 'gregtech.api.contracts.MachineConsumerTest' --tests 'gregtech.api.platform.machine.MachineStatesTest' \
  :minecraft:1.21.1-neoforge:test --tests 'gregtech.engine.machine.runtime.*' --tests 'gregtech.engine.energy.MachineEnvironmentalConfigAndChecksTest' \
  :api-platform:1.21.1-neoforge:test --tests 'gregtech.api.contracts.MachineConsumerTest' --tests 'gregtech.api.platform.machine.MachineStatesTest'
```

**执行但失败或阻塞**：MC-01、MC-02 的额外探针不满足预期行为，不在上述 JUnit 用例中。原始探针、命令和输出仅留在本机忽略目录 `work/component-overdefense.VHnTSfUw/`，依赖当次 Gradle worker 类路径。新检出应按文中条件使用 [MachineRuntimeTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineRuntimeTest.java) 的注册表初始化和模拟世界夹具重建用例，不依赖该目录。

**尚未执行**：本次评审未跑 GameTest、真实跨区块卸载回载、远程客户端、第三方管道联动或大规模机器性能测试。后续修改按[验证路由](../../development/validation/README.md)和[机器验收矩阵](runtime.md#当前覆盖与剩余工作)选择检查。关闭条目时补上修复提交、回归用例、双节点结果和仍未覆盖的场景，保留上述基线供对比。
