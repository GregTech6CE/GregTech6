# 机器组件 API 第二轮复审与修复交接

2026-12-27 · Codex · 评审基线 `ff51b3119`，对照组件化前的 `79823842e`。**原评审只做了临时复现，修复状态和正式回归见[接手表](#接手顺序与状态)。** [第一轮处理结果](review.md)记录了 MC-01～09 的修复和保留项；本文接着编号。建议与验收目标不替代[运行契约](runtime.md)或[试验 SDK 契约](../../addon/contracts.md#自有机器运行时试验)。下文反例的源码行号和观测值以评审基线为准，接手时按符号核对当前版本。

**结论：保留运行时，缩小它向不同使用者暴露的能力。** 主库和附属共用 [DefaultMachineRuntime](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/DefaultMachineRuntime.java#L27)，没有发现旧、新两套 ticker 同时推进同一台机器。重复主要发生在能源准入、输入结算、发通知和配方适配。最严重的问题不能靠再查一次“宿主还在吗”解决：还需要知道本次交付的量是否仍可取、是否仍在向原对象结账、机器是否仍允许工作。

## 接手顺序与状态

先修重复交付、扣错资源或越权操作，再简化接口。MC-10～16 在基线上均已用临时探针复现。下表跟踪后续修复与正式回归，保留下文的基线反例。

| 顺序 | 状态 | 修复证据或下一步 |
| --- | --- | --- |
| 1a · MC-10 | 已修复 | [EnergyDeviceBehaviorTests](../../../minecraft/src/test/java/gregtech/gametest/EnergyDeviceBehaviorTests.java) 用已注册的致密殷钢换热器（额定 64 HU，初始 32 HU）走真实 tick。两端 GT 实收 / 同步抽热 / 剩余从 `32 / 32 / 0` 变为 `32 / 0 / 0`。另验 80 HU 时为 `64 / 16 / 0`、无人接收、部分接收、卸载与恢复回调、交付中换块。 |
| 1b · MC-11 | 已修复 | [MachineAutoIOTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineAutoIOTest.java) 走 `serverTick`，目标水 / 普通熔岩 / 回收水（mB）：两端修前全收时 t=0 为 `500 / 0 / 500`，t=10 为 `1000 / 0 / 0`；部分接收时为 `125 / 375 / 500`。改为在原堆预留、按实收扣量后，两个时点全收均为 `500 / 500 / 0`，部分接收均为 `125 / 500 / 375`。另验同身份跨池、重入抽取与追加、满堆淘汰、异常释放、读档。 |
| 2a · MC-12 | 已修复 | [MachineAutoIO](../../../minecraft/src/main/java/gregtech/engine/machine/MachineAutoIO.java) 每轮核对原端口和主控实例。抽液回调中 A 改绑 B、接收机失去成型时，500 mB 全部待入，B 收到 0；仍绑定 A 时照常先尝试退款。保留部分退款、待入、卸载与拆机语义。 |
| 2b · MC-13 | 已修复，含同代理改绑 | [MachineAutoIOTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineAutoIOTest.java)：邻面、定点每次扣物前复核路线和同面绑定。停用、转向、同 BE 换处理器、空提取后换源均留下第二槽 8 铁锭，不变组取完。同一代理从 A 改绑 B 后，关闭输入则掉落 3 件，保持开启则只收已取的 3 件，B 的 5 件不动。定点使用加载器能力缓存，[真实木桶](../../../minecraft/src/test/java/gregtech/content/blockentity/machine/ControllerLifecycleTests.java)的两个槽能连续取到 3 + 5 件。 |
| 3 · MC-14 | 已修复 | [MultiblockPortTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MultiblockPortTest.java)、[MultiblockPortApiTests](../../../minecraft/src/test/java/gregtech/gametest/MultiblockPortApiTests.java)：标准配方墙由主口判包，停机拒收 4 EU，开机仅实收记欠压；384/512 时对 256 EU 的需求、模拟与执行均为 1。保留过载双锁、方向限制、专机和条件部件计费。 |
| 4 · MC-15 | 已修复 | [LargeRecipeEnergyTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/LargeRecipeEnergyTest.java) 走整次 tick。供能后只复查工作条件，正常从 8 推到 264，断开时保留 8/1024；已到终点也等恢复才交付原产物，不重掷。 |
| 5 · MC-16 | 已修复 | [MultiblockPortTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MultiblockPortTest.java) 检查正常清外观 1 次，发布中替换的旧墙 0 次，嵌套卸载保留暂停语义。[ControllerLifecycleTests](../../../minecraft/src/test/java/gregtech/content/blockentity/machine/ControllerLifecycleTests.java) 验证大换热器只在仍可写时修正旧朝向。 |
| 6a · MC-17 | 已修复 | [MachineBlockEntityTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineBlockEntityTest.java)：扁平宿主只提供端口登记，区分自守卫视图和裸处理器，保留冻结和暂停。SDK 的分区往返仍由 [MachineRuntimeTests](../../../minecraft/src/test/java/gregtech/gametest/MachineRuntimeTests.java) 覆盖。 |
| 6b · MC-18 | 已修复 | [HopperStateTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/HopperStateTest.java)：普通、队列漏斗全量读档替换库存，跟踪包缺键保留、显式空清零。模式切换只标脏一次，不通知比较器，保留跟踪与近距直发；移除五类机器相邻的重复标脏。 |
| 7a · MC-19 | 已修复 | [RecipeProcessorJobStateTests](../../../minecraft/src/test/java/gregtech/gametest/RecipeProcessorJobStateTests.java)、[MachineRecipeExecutionTests](../../../minecraft/src/test/java/gregtech/gametest/MachineRecipeExecutionTests.java)：删除 `Binding` 和三组转发接口，处理器直接用规格和库存，作业与供能共同装配和读档。聚变堆只绑定专用步骤，主控不再模拟 16 TU 容量；保留结构 LU、`gt.fusion` 与兼容键 `gt.energy=0`。 |
| 7b · MC-20 | 已修复 | [MachineAutoIOTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineAutoIOTest.java) 验证中继复用独立快照、仍隔离裸栈；[GTFluidCoreTest](../../../minecraft/src/test/java/gregtech/engine/fluid/GTFluidCoreTest.java) 验证 int 罐值解码与容量策略分离。燃料罐直接恢复超额旧值，不构造伪大罐，不合并长量罐格式。 |
| SDK · 冻结前独立处理 | 待独立消费者验证 | 先用仅依赖两份项目 API JAR 的自有 BE 验证完整接线，再决定是否改签名。见[下游体验](#三下游开发者是否好用)。 |

### 首批修复验收（2026-12-27）

仅 MC-10、11。共享实现和两端测试均以 `ff51b3119` 为起点；修复不改注册 ID、存档键、网络协议或 SDK。以下结果按 Forge 1.20.1 / NeoForge 1.21.1 排列，Gradle 使用 `--offline`。

- **执行且通过**：`compileBothPlatforms`、双端主模组及平台 API 的 `compileJava`、`checkFormat`、`spotlessCheck`。主模组 `test` 实跑 302 / 297 项，含 [MachineAutoIOTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineAutoIOTest.java) 的 6 项 `dump*` 回归；平台 API 各 13 项命中缓存，公共 API、core、buildtools、worldgen-tools 任务为 `UP-TO-DATE`。JUnit XML 无失败或跳过。MC-10 修后 `runGameTestServer` 全套 420 / 435 项通过；两项合并验收的游戏日志确认 421 / 436 项必测通过（Forge 为重跑结果）。
- **执行但失败或阻塞**：两端修前 GameTest 均只有 MC-10 新用例失败。MC-11 修前定向 `test --tests 'gregtech.engine.machine.runtime.MachineAutoIOTest.dump*'` 两端各 4 项失败，修后复测均通过，再补满堆回调淘汰和异常释放。合并验收时 Forge 首次运行仅[裸变压器顶部进水断言](../../../minecraft/src/test/java/gregtech/gametest/MachineEnvironmentalHazardTests.java#L505)失败，早于两个新增用例所在批次；仅换全新运行目录重跑未复现，原因未定，未修改该场景。
- **尚未执行**：独立客户端连接专服、真实跨区块卸载回载、第三方管道与性能测试。MC-11 的两个调度时点用模拟世界接真实 `FluidTankGT`；[FluidToolAccessTests](../../../minecraft/src/test/java/gregtech/gametest/FluidToolAccessTests.java) 用独立 `GarbageData` 接游戏内青铜储罐的顶部端口，检查卸载、恢复和收水回调，不依赖测试世界全局堆的初始内容。

### MC-13～20 验收（2026-12-27）

从 `cf35520f8` 接手。保留注册 ID、旧存档键、网络协议、SDK 与既有主控继承关系。主库内部接线有变化：依赖旧 `parts` 字段的派生类需改用[端口登记方法](runtime.md#主库内部组件)，依赖 `Workflow` 或手写 `RecipeProcessor.Config/IO/Gate` 的代码改用[标准作业线或专用步骤](README.md#标准配方机与焦炉)并重编译。未改变 SDK 的分区登记方式。

- **执行且通过**：`route.py check` 与改动路由（content、engine、platforms）、`git diff --check`，离线运行 `compileBothPlatforms`、两端主模组与平台 API 的 `compileJava`、`checkFormat`、`spotlessCheck`。按 Forge 1.20.1 / NeoForge 1.21.1 排列：主模组 JUnit 实跑 328 / 323 项；平台 API、公共 API、core、buildtools、worldgen-tools 的 `test` 均为 `UP-TO-DATE`，全部 XML 无失败、错误或跳过。分别在全新目录运行 `runGameTestServer`，日志确认 423 / 438 项必测全过，含原版木桶连续取物、旧档重读、焦炉同 tick 续批、聚变等待与交付。
- **执行但失败或阻塞**：修前两端定向 JUnit 各复现 MC-13 的 9 项、MC-14 的 3 项、MC-15 的 1 项、MC-16 的 2 项、MC-18 的 5 项、MC-20 的中继快照 1 项。首次本地 Gradle 缓存锁只读，授权后恢复；测试夹具同名字段和 MC-15 恢复 tick 重复触发断开的问题已修正。MC-17、19 及罐解码按结构约束和行为回归验收，不将设计问题计作修前运行失败。
- **尚未执行**：独立客户端连接专服、真实跨区块卸载回载、第三方管道、独立附属与性能或查询次数对比。同步改绑、卸载与直接发包使用可控夹具；不据此推断游戏内触发频率或客户端收包次数。

### MC-12 与 MC-13 同代理改绑验收（2026-12-27）

主控实例只在单次拉取内用于核对归属，退款和扣取仍走当前受限端口。原生包装、盖板和中继不截断归属检查；不更改注册、存档、网络协议或 SDK。见[自动输入结算](runtime.md#主库内部组件)。

- **执行且通过**：`route.py check`、`git diff --check`；Forge 1.20.1 / NeoForge 1.21.1 离线执行 `compileBothPlatforms`、双端主模组和平台 API 的 `compileJava`、`checkFormat`、`spotlessCheck`。主模组 JUnit 实跑 339 / 334 项，含 `MachineAutoIOTest` 各 49 项；其他模块 `test` 为 `UP-TO-DATE`，全部 XML 无失败、错误或跳过。另验中继退物模拟后改绑、下一轮才可从新主控抽液。`runGameTestServer` 日志确认 424 / 439 项必测通过。[真实钢墙用例](../../../minecraft/src/test/java/gregtech/content/blockentity/machine/ControllerLifecycleTests.java)让两台主控成型，在扣液回调中改绑一块额外的墙并转动接收机。恢复后接收机收到全部待入量，旧墙句柄另写的 1 mB 进入 B，证明退款没有被误送给可写的新主控。
- **执行但失败或阻塞**：修前定向 JUnit 两端各 8 项中 6 项失败、同主控退款对照 2 项通过。临时探针的模拟世界缺少掉落所需的随机源，改在副本记录 `Block.popResource` 参数后双端均确认掉落 3 个铁锭。正式 JUnit 同样检查掉落调用，不以虚拟世界代替实体生成。首次 Gradle 缓存锁只读和 Spotless 换行问题均已处理并复验。
- **尚未执行**：手动客户端连接专服、真实跨区块卸载回载、第三方不透明代理及独立 SDK 附属接线。不推断结构自然改绑的触发频率。

## 新上下文提示词

按任务选择一段复制到新会话。第一段只做复核，第二段授权实施首批修复。

### 继续只读评审

```text
请继续只读评审 GregTech6 组件化统一机器 API，不修改仓库文件。
先运行 git status --short，遵循 AGENTS.md，阅读 docs/decisions/machine-system/review-2.md 和同目录 review.md 的处理结果、runtime.md。
对照 ff51b3119 与当前实现，不重复第一轮已关闭项。沿实际回调和下游调用路径，优先核对 MC-10～16 反例在当前版本是否仍成立，再评估 MC-17～20 和试验 SDK 的使用成本。区分必要保护、重复防御、治标不治本、真正并行的实现和有意区分的契约。不要假定 work/ 探针存在。
按风险列出仍成立的发现、被推翻或已修复的结论、证据位置、最小改法与回归条件；区分模拟复现、源码推断和游戏内验证，按仓库规范报告验证范围。
```

### 开始首批修复

```text
请接手 GregTech6 组件化统一机器 API 的第二轮评审，先只修复 MC-10 和 MC-11。
先运行 git status --short，保留所有已有改动。遵循 AGENTS.md 和目录 README，阅读 docs/decisions/machine-system/review-2.md 的接手表、首批回归和两条反例，对照同目录 review.md 的第一轮处理结果、runtime.md 及当前代码。基线是 ff51b3119；若已有修复，先核对回归证据，不重复改。不要依赖 work/ 下的本机探针。
按 MC-10、MC-11 顺序逐项进行，每项先通过真实调用路径写出能失败的共享回归，再最小修复并复测。MC-10 验证同一份 HU 不会经 GT 和 extractHeat 交付两次，保留无人接收也耗热的规则。MC-11 验证同步插入普通熔岩不会改变本次回收水的扣款来源，部分拒收余量仍归原池。不要用限幅、全局锁或重复查宿主掩盖结算错误。
不顺带改 MC-12 及后续项、SDK 或其他机器。保持服务端权威、旧档、注册 ID、网络协议和第一轮修复；确需改变契约先说明影响并征求确认。
按实际改动运行 python tools/validation/route.py route --changed <路径...>，遵守命中的验收要求，覆盖 Forge 1.20.1 和 NeoForge 1.21.1。把修前失败、修后结果和未测范围更新到交接表，按“执行且通过、执行但失败或阻塞、尚未执行”汇报。不要提交或推送。
```

## 首批回归怎么写

测试放在共享测试源码集。可借用 [MachineRuntimeTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineRuntimeTest.java#L98) 的注册表引导和服务端夹具。若真实方块构造依赖完整注册，优先用已注册的 GameTest 机器，不要为了测试开放生产字段。

- **MC-10**：让上方 `EnergyBlock.doEnergyInjection(HU, DOWN, 1, 32, true)` 记录实收并在返回前同步抽热。初始 32 HU、无新燃料，调用源机 `tick()`。分别记录 GT 实收、嵌套提取、剩余量；全收回调组修前为 `32 / 32 / 0`，目标 `32 / 0 / 0`。无接收或只收一部分时仍耗去本次发出的 32 HU。单测 [HeatBuffer](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/HeatBufferTest.java) 的数值边界不能覆盖发放顺序。
- **MC-11**：沿用 [回收与读档夹具](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineAutoIOTest.java#L298)，用 `GarbageData.recoverInput` 放入 500 mB 水。让 `BlockCapabilities.fluidHandler(below, UP)` 返回容量 1,000 mB 的单种流体罐 `FluidTankGT`，用 `setOnChanged` 注册回调，仅首次收水时执行 `data.trash(FluidAmount.of(Fluids.LAVA, 500))`。让 `GarbageData.get(level)` 指向同一份数据，分别在 `gameTime=0`、`10` 调用 `EnderGarbageDumpBlockEntity.serverTick`。**第一次后**目标应有水 500，普通堆熔岩 500，回收水 0；**第二次后**目标不能混入熔岩，三项不变。另测只收部分水时的来源、余量和存档往返，不能用“两个池加起来没少”作为唯一断言。

## 一、优先修的行为问题

以下均有 Forge 1.20.1 与 NeoForge 1.21.1 两端对照。用模拟世界控制同步回调，证明给定顺序下的行为，**不表示已测得游戏内触发频率**。

### MC-10 · P1 · 小换热器的 32 HU 可以交付两次

[小换热器](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/HeatExchangerBlockEntity.java#L85) → [同步能源调用](../../../minecraft/src/main/java/gregtech/engine/energy/EnergyTransfer.java#L38) → [HeatBuffer](../../../minecraft/src/main/java/gregtech/engine/machine/HeatBuffer.java#L26)；本机探针 `heat`。

- 输入 32 HU，额定 32，空燃料罐。无重入：上方收 32，账面剩 0。上方收到时同步调源机 `extractHeat(32, false)`：上方仍收 32，额外提取也成功 32，账面仍为 0。
- `79823842e` 已先发后扣，可能出现负账；现在限幅后不会变负，但外层实际扣到 0，交付量仍超出初值。对象锁不能阻止同线程从另一个协议重入。
- **改法**：这台机器即使无人接收也消耗所发热量，照[大换热器](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/LargeHeatExchangerControllerBlockEntity.java#L255)先扣、按实际扣量发。不要照搬到按回执扣费的发电机。回归无人收、部分接收、回调抽热、同步换块。

### MC-11 · P1 · 机器回收液进入全局堆后可能扣错流体

[回收堆排序](../../../minecraft/src/main/java/gregtech/content/world/GarbageData.java#L147) → [末影垃圾堆自动输出](../../../minecraft/src/main/java/gregtech/content/blockentity/inventory/EnderGarbageDumpBlockEntity.java#L102)；本机探针 `recovery`。

- 普通堆空，仅回收水 500 mB。下方真实 `FluidTankGT` 第一次收水时通过 `onChanged` 同步向普通堆追加一次 500 mB 熔岩。自动输出先模拟取水，外调后却重新从当前队首扣量，扣掉了熔岩。在 `gameTime=0`、`10` 两次调度后，下方共 **1,000 mB 水**，两堆都空。无追加对照为 500 mB 水。
- 原输出算法早已存在；`ff51b3119` 增加普通堆优先于回收堆的次序后，仅追加就能换队首，不需要非法回执。影响的是管理员回收路径，不是每次正常拉液。
- **改法**：让 `GarbageData` 在调用外部之前占用本次实际来源和数量，回执后只将未收余量放回原池，不能依赖索引不变。回归同身份跨池、回调插入、同步重入取出、部分接收、满堆及存取往返。不要为了修这个错误删掉拒退余量的持久化。

### MC-12 · P1 · MC-01 仍把“同一个处理器”当成“能退回原处”

[来源与退款](../../../minecraft/src/main/java/gregtech/engine/machine/MachineAutoIO.java#L301) → [适配器比较](../../../minecraft/src/bridge/java/gregtech/bridge/fluid/FluidAdapters.java#L60) → [稳定的部件视图](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MultiblockPortBlockEntity.java#L421) → [每次重选主控](../../../minecraft/src/main/java/gregtech/engine/multiblock/StructurePortHandlers.java#L187)；本机探针 `refund`。

给 A、B 各一组真实 [MachineTanks](../../../minecraft/src/main/java/gregtech/engine/machine/MachineTanks.java#L165)，各有一进一出，允许水。用一个 `StructurePortHandlers.fluids` 视图连接，模拟主控解析。A 的输出罐起始 500 mB，其他罐空。A 扣液时触发回调：

| 回调 | A 输出 | A 输入 | B 输入 | 拉液机输入 | 待入 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 不变 | 0 | 0 | 0 | 500 | 0 |
| 拉液机失去成型 | 0 | 500 | 0 | 0 | 0 |
| 拉液机失去成型，且代理从 A 改绑 B | 0 | 0 | 500 | 0 | 0 |

这里总量守恒，但**第三行把 A 的液体退给 B**，这是 P1 的原因。第二行同一主控退到输入罐符合现有按处理器退款的约定，是否改变这一点需要另行决定。即使没有改绑，`fill` 也是一次向输入罐的新操作，不是输出罐 `drain` 的逆操作。改绑由探针注入，未证明完整世界的结构调度会在此刻改绑。

**改法**：保留扣液前的实时校验；扣液后优先使用已有待入机制保管有效回执。只有能证明可返还给原来源时才做逆向写入；不要试图靠解包更多第三方包装器证明。若改变目前“先尝试退款”顺序，需显式调整运行契约和既有部分退款测试，不能顺手更改。

### MC-13 · P1 · 物品分支仍能在停用、转向或换源后继续取下一槽

[物品输入](../../../minecraft/src/main/java/gregtech/engine/machine/MachineAutoIO.java#L169) 与 [流体输入](../../../minecraft/src/main/java/gregtech/engine/machine/MachineAutoIO.java#L324)；本机探针 `items`。

来源第 0 槽一瓶药水，第 1 槽 8 铁锭。第一次提取的 `onContentsChanged` 中分别关闭物品输入、把正面从北转南、在同一实体同面把定点处理器 A 切为 B。停用、转向和不变对照走 `io.run(io.adjacent())`，换源走 `io.inputItemsAt(W, UP)`（`W` 为来源位置），未单测定点不变对照。四组中，旧源第 1 槽都从 8 变 0，机器都收到 8 铁锭。即使允许第一笔在途物品入槽，也解释不了为什么还能发起第二次提取。

**改法**：只共享物品与液体的“当前路线仍允许、来源绑定仍有效”判断，特别在下一次扣取前复核；不要为物品复制一套液体暂存账本。已取物品独立处理安全退回或掉落。接收量、同一 BE 换能力、两种路线、空提取后换源都要测。

### MC-14 · P1 · 墙和主控对同一个能源包给出不同答案

[部件准入](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MultiblockPortBlockEntity.java#L452) / [欠压转发](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MultiblockPortBlockEntity.java#L482) → [通用包门控](../../../minecraft/src/main/java/gregtech/engine/energy/EnergyBlockDefaults.java#L24) → [主口](../../../minecraft/src/main/java/gregtech/engine/machine/MachineEnergyPort.java#L240)；对照 [结构需求公式](../../../minecraft/src/main/java/gregtech/engine/multiblock/MultiblockPortOwner.java#L72) 和 [配方机公式](../../../core/src/main/java/gregtech/engine/machine/BasicMachineEnergy.java#L14)。本机探针 `power`。

沿用 [LargeRecipeEnergyTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/LargeRecipeEnergyTest.java#L65) 的同种 EU 主副口配置，主口 128–512、副口 1–8，增加实际 `MultiblockPortBlockEntity` 的注入路径，固定归属、成型、默认面规则。

- 开机给 4 EU：墙和直调主控结构口都按规则吞 1 包；按先墙后直调的顺序，主控 `isEnergyInsufficient()` 分别返回 `false`、`true`。墙用 `null` 面回报，恰好落到旧无面优先副口的语义。
- 停机给 4 EU：墙仍返回 1，主控正面与直调结构口都返回 0；墙给 256 EU 返回 0。问题不是“欠压要不要吞”，而是停机时本来就不应进入吞包分支。
- 已存 384/512，查询 256 EU：主控正面需求 1，墙需求 0，墙模拟却接 1。结构默认向下取整，配方机向上取整。
- 已接入、主控不在批次内，384 EU × 1，墙模拟/执行对主控位置的 `getBlockEntity` 各 **4/6** 次，另查部件位置各 1 次。固定了归属和成型，因此不是完整结构扫描的次数，也不是耗时。

**改法**：墙负责归属、角色、方向和成型；标准配方机对“主口”统一作停机、包范围、欠压提示、需求和实际收包判定。避免先按通用端点判包，再用 `null` 面猜主副口。保留其他控制器各自的计费策略、锁和外部回调后的有效性复查。

### MC-15 · P1 · 取能期间失去成型，已有作业仍推进

[开工前采样](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineBlockEntity.java#L418) → [主动取能](../../../minecraft/src/main/java/gregtech/engine/machine/MachineEnergyPort.java#L310) → [继续加工](../../../minecraft/src/main/java/gregtech/engine/machine/RecipeLine.java#L87)；本机探针 `job`。

大型配方机夹具实际走 `tick()`，作业进度 8/1024，邻居交付 256 EU × 1。对照组变为 264；取能回调调用 `structureFormedChanged(false)`、`onStructureBroken()` 后也变为 264，仍显示活动。`supply` 重查停机和宿主，[startJob](../../../minecraft/src/main/java/gregtech/engine/machine/RecipeProcessor.java#L305) 检查结构，但已有作业不走开工门。仅验证带主动轮询的夹具，不外推所有机型。

**改法**：可能外调的供能步骤结束后、推进或交付之前，复查本机继续工作的条件。失效时保留作业和已掷产物，单独按原策略结算本 tick 能源。不要重跑点火、开工或上 tick 完成位采样，也不要重新扫描结构。

### MC-16 · P1 · 基类已断开，子类仍向旧位置写世界

[部件 onLoad](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MultiblockPortBlockEntity.java#L243) → [外观更新](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MultiblockPortBlockEntity.java#L265)；本机探针 `stale`。

能力发布回调中让旧部件 `replaced()`，同位置返回新实体，当前方块的 `CRUCIBLE_FORMED=true`。外层 `super.onLoad()` 返回后旧部件已不可写，但仍调用了一次 `level.setBlock` 清外观。正常加载对照也调用一次。只验证了发起写调用，未在真实世界测显示结果。同类静态风险：[大换热器](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/LargeHeatExchangerControllerBlockEntity.java#L62) 用旧状态修正旧档朝向。

**改法**：不要把 `super.onLoad()` 返回当成接入成功。参照[避雷针](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/LightningRodControllerBlockEntity.java#L37)在服务端写世界前确认仍可写；不要在嵌套卸载后无条件清除 `chunkUnloading`。回归首次放置、卸载、同位替换、正常回载。

## 二、哪些复杂度应该删，哪些该保留

### MC-17 · P2 · 主库扁平宿主还暴露了不会保存的组件登记入口

[MachineBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MachineBlockEntity.java#L69) 将整个 `MachineParts` 暴露给子类，[冻结](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/DefaultMachineRuntime.java#L72)也会创建分区，但[原生读写](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MachineBlockEntity.java#L233)只转给扁平钩子。本机探针 `flat` 从最小 `FLAT` 子类登记一个 `PlainFluidTank`，灌入 500 mB，默认 `saveData` 得到 `{}`，新实例重读后为 0。独立 SDK 走 `runtime.save/loadWithResult` 则能恢复。

共享生产代码中 42 个直接子类均为扁平格式，未发现当前机器用 `parts.add` 依赖分区存档。**这是写新子类的陷阱，不是现有 42 类都丢档。** 让 `parts` 私有，只向子类提供端口登记；对已有自守卫视图与裸 handler 的包装保留区别。不要为此恢复 MC-07 已删的第三种格式，也不要双写。

### MC-18 · P2 · 漏斗的通知和读档仍有两套惯例

本机探针 `hopper`：

- [普通漏斗](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/HopperBlockEntity.java#L574) 切换一次模式，在 tick 外触发 2 次 `blockEntityChanged`。`setChanged()` 后紧接 [syncMachineToClient](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MachineBlockEntity.java#L270)，后者又调一次。共享主库 5 类共 16 处相邻调用；先去掉重复标脏，按需把纯配置变更从库存通知拆开。近距直发有独立目的，未证明客户端一定收两份包。
- 普通漏斗原有 8 铁锭，分别全量重读和读跟踪包 `Items:[]`，均残留 8；队列漏斗两次都归零。[普通漏斗](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/HopperBlockEntity.java#L645) 和 [队列漏斗](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/QueueHopperBlockEntity.java#L602) 对空槽约定不同，完整读档见各自 687/668 行。统一“替换库存”读法；局部更新须区分省略 `Items` 与显式空列表。两项均是旧逻辑延续。

### MC-19 · P2 · 配方适配和专机继承还没拆干净

- [RecipeLine](../../../minecraft/src/main/java/gregtech/engine/machine/RecipeLine.java#L38) 的 `new RecipeProcessor(binding, binding, binding)` 是唯一生产构造点。[Binding](../../../minecraft/src/main/java/gregtech/engine/machine/RecipeLine.java#L149) 用 25 个方法实现三种接口，大量转交 `spec`、`inventory`、`rules`。旧机的三个匿名适配器搬到了一个内部类。拆开“调度与作业算法”有价值；三份独立注入在生产中没有体现。建议让处理器直接读固定规格和库存，只保留真正动态的策略，先用旧作业重读、同 tick 连续开工、专机测试约束行为。
- [聚变堆](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/FusionReactorControllerBlockEntity.java#L37) 确实没有第二条作业线，但通过 `Workflow.DEDICATED` 继承[基础机的标准能源口等装配](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineBlockEntity.java#L145)，又[覆写五个能源入口](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/FusionReactorControllerBlockEntity.java#L209)关闭能力。标准流程还在基类判空，忘记实现专用 tick 到运行才报错。优先把标准作业和其供能作为一个可选组合，由标准机持有，不要再加工作流枚举或一层父类。保留旧键和 `instanceof` 对外语义。

### MC-20 · P2 · 有针对性的过度防御

- [中继 ItemRelay](../../../minecraft/src/main/java/gregtech/content/blockentity/CapabilityRelayBlockEntity.java#L119) 自行 `copy()` 却未声明 `Snapshot`，[NativeMachinePorts](../../../minecraft/src/main/java/gregtech/engine/machine/NativeMachinePorts.java#L68) 因而再复制；下游若已是 `MachinePorts.Items` 还会复制一次。静态路径，不是分配耗时。让中继对目标用 [GTItemHandler.snapshot](../../../minecraft/src/main/java/gregtech/engine/inventory/GTItemHandler.java#L14)，自身保证独立后声明 `Snapshot`；保留对外部裸栈的隔离。
- [FuelTanks](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/FuelTanks.java#L92) 为绕过[原生读取时的容量截断](../../../minecraft/src/bridge/java/gregtech/bridge/stack/NbtCompat.java#L175)临时构造 `Integer.MAX_VALUE` 的罐再复制内容。[MachineTanks](../../../minecraft/src/main/java/gregtech/engine/machine/MachineTanks.java#L90) 则先读罐再恢复额定值。`GTFluidTank` 与 `FluidTankGT` 的 int/long、过滤和旧档格式不同，不宜机械合并。宜分离“解码流体值”和“按本机规格接纳”，避免伪造容量。
- **保留**：持有视图每次操作复验、回调后复验、端点原有锁、结算防重入、分区隔离和旧档保护。没有锁竞争或大规模计时证据。普通 SDK 现取/持有视图填液仍为 5/3 次查宿主，与 MC-04 修后口径相同。不要缓存整 tick 授权。

## 三、下游开发者是否好用

**声明式机器不受影响；自有 BE 的局部语法清楚，完整接线还不够自解释。** [编译示例](../../../api/minecraft/src/test/java/gregtech/api/contracts/MachineConsumerTest.java#L75) 的字段、方法引用和 `TransferMode.EXECUTE` 可以保留。它不含加载器接线；[GameTest](../../../minecraft/src/test/java/gregtech/gametest/MachineRuntimeTests.java#L141) 在原版木桶上手动接入，`invalidatePorts` 为空。两者都不能证明独立附属只靠这两个 JAR 就能轻松接完整能力。

1. **先让错误用法更难写。** `770880937` 移除私有按键查找后，[PartKey](../../../api/minecraft/src/main/java/gregtech/api/platform/machine/PartKey.java#L10) 仍需 `Class<P>`。`parts.add(new PartKey<>("demo:x", Object.class), c -> new Object())` 能编译，要到 [PartTable](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/PartTable.java#L44) 才发现既不保存也不跟踪。考虑私有登记按稳定 ID + 工厂推导类型；若要编译期限制，可用已有角色的共同上界。`PortKey` 仍需异构取回，不应照删。
2. **宿主角色要讲清楚。** 本机探针 `sdk` 的宿主同时实现 `StoredPart` 与 `TrackedPart`。完整存档有 `body={n:42}`，跟踪却是 `gt.tracking={}`。原因是只自动识别宿主 `StoredPart`，[跟踪只遍历已登记组件](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/PartState.java#L230)，而登记 `this` 又被拒绝。这符合当前登记范围，但容易误读。先给最小状态对象示例，别悄悄改变跟踪格式。
3. **面路由不等于过滤，也不是完整原生端口。** 按示例，北面名为 `water` 的空罐可收 100 mB 熔岩，北面不能排出。这不是接口违约，而是示例没有过滤。[PlainFluidPort](../../../api/minecraft/src/main/java/gregtech/api/platform/machine/PlainFluidPort.java#L11) 只有灌入和按量抽取；[原生接口适配](../../../minecraft/src/bridge/java/gregtech/bridge/fluid/FluidAdapters.java#L83) 还要枚举、内容、容量、合法性、按流体身份抽取。附属通常还得再写一次方向与访问判断。先用双平台独立 BE 接通一进一出、转向、旧视图和重读，再决定补哪些受限查询。不要向外暴露裸罐或丢弃带数据的流体。

私有登记的两种写法对照，**第二行是提议，不是现有 API**：

```java
var feed = parts.add(new PartKey<>("demo:feed", PlainFluidTank.class), c -> PlainFluidTank.create(c, 16_000));
// var feed = parts.add("demo:feed", c -> PlainFluidTank.create(c, 16_000));
```

若支持简写，宜在试验冻结前确定，保留原入口或明确重编译要求；ID、存档版本与迁移历史不能因语法简化改变。不建议为这几行引进 DSL、反射注册或通用事务框架。

## 复核与限制

以下是 **`ff51b3119` 第二轮评审**的记录，不是修复后的通过证明，也不沿用第一轮 GameTest 结果。

- **执行且通过**：Git 历史与调用链对照。下列定向 Gradle 任务中，主模组每端 100 项实际执行，平台 API 每端 6 项命中缓存，XML 无失败或跳过。临时探针在两端各输出 31 行 `CHECK`，逐行对比一致。**这只证明两端观测相同，不是 31 个通过的 JUnit 用例。**
- **执行但失败或阻塞**：MC-10～16 在所述夹具中出现行为反例，现有定向测试未拦住。首次 Gradle 尝试因缓存锁只读被阻，授权后完成；主动取能探针初次触发未初始化的材料目录，后改为模拟不需点火。探针记录实际值，不以退出码判定业务正确。
- **尚未执行**：本轮未跑全量测试、GameTest、真实区块卸载回载、远程客户端、第三方管道、独立附属加载或大规模性能测试。小换热器探针跳过原生注册构造，注入真实运行时和热缓存，走真实 `tickServer`、`EnergyTransfer` 和 `extractHeat`。结构相关探针控制归属或成型，未建造完整多方块。

本机临时材料位于忽略目录 `work/machine-review.dKFX9ets/`（`ReviewProbe.java`、`final-forge.log`、`final-neo.log`）。探针名供本机检索，脚本依赖当时的 Gradle worker 类路径和 JDK；新检出无须有该目录。应按上文的输入、回调、预期与对照建立正式回归，不把探针或日志作为项目依赖。

在仓库根目录运行下列命令可复查当时选取的已有用例（`--offline` 要求本机已缓存依赖）。它**不会**运行上述临时探针，也不能替代新增测试、[按改动路径验收](../../development/validation/README.md)或[机器验收矩阵](runtime.md#当前覆盖与剩余工作)。

```bash
./gradlew --offline \
  :minecraft:1.20.1-forge:test --tests 'gregtech.engine.machine.runtime.*' --tests 'gregtech.engine.energy.MachineEnvironmentalConfigAndChecksTest' \
  :api-platform:1.20.1-forge:test --tests 'gregtech.api.contracts.MachineConsumerTest' --tests 'gregtech.api.platform.machine.MachineStatesTest' \
  :minecraft:1.21.1-neoforge:test --tests 'gregtech.engine.machine.runtime.*' --tests 'gregtech.engine.energy.MachineEnvironmentalConfigAndChecksTest' \
  :api-platform:1.21.1-neoforge:test --tests 'gregtech.api.contracts.MachineConsumerTest' --tests 'gregtech.api.platform.machine.MachineStatesTest'
```
