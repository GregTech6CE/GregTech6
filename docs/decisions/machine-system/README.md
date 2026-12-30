# 主库机器的组合机制

**方块实体持有状态，按需组合组件。** 主动机器在 `tickServer` 中显式调用组件，组件不单独订阅 tick。被动端口不注册 ticker，线网和管道由网络调度。

本文描述主模组内部的组合 API。[宿主测试](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineBlockEntityTest.java)展示装配和按面查询，内置机器仍使用原有工厂和基类。附属开发者请先看[机器接入选择](../../addon/README.md#机器接入选择)。

## 构造与生命周期

- **构造**：放置、读档和无世界预览共用 [MachineDefinition](../../../minecraft/src/main/java/gregtech/content/multiblock/MachineDefinition.java)。`create` 注入规格并校验声明，方块自带规格时用 `fixed` 包装工厂。最外层工厂通过 `finish` 调用 `seal()` 冻结端口。父构造器不调用可覆写的工艺方法，读档不重建库存。
- **挂接**：[MachineBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MachineBlockEntity.java) 在加载或放置后首次访问时挂接。区块卸载和 `setRemoved` 通过 `suspend()` 暂停访问，只有 `onLoad` 能恢复。确认换块后以 `retire()` 永久关闭旧句柄，拆除流程负责掉落。
- **访问**：组件通过 `PartContext` 查询宿主并报告变更。[运行时](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/DefaultMachineRuntime.java) 按生命周期、线程及读写状态判断能否访问。挂接、外部调度、缓存端口提交、即时和批量通知前和可能换块的外部回调后，须核对区块与实体身份，不能强制加载区块。
- **世界调度**：外部调度器通过 `networkStep` 独立合并变更。暂停或移除时撤销排队与索引。

读档期间不开放端口。解码中途失败后，旧视图和重新查询都不得暴露半恢复状态；仅重新挂接不能解除隔离，须在同一宿主上完整重读或重建实例。

## 主库内部组件

同一份状态只由一个组件管理。读取、输入、输出和工具操作按需提供接口，不能为每个入口另建库存、罐或能量余额。

| 职责 | 组件与规则 |
| --- | --- |
| 库存与输送 | `MachineInventory` 持有 `MachineItemStore` 和 `MachineTanks`。加工、菜单、工具和 `MachinePorts` 共用槽罐。普通输入、专用输入、输出共用一套槽号。专用槽声明匹配条件、自动化权限和独立存档键；手动放入和快速移动在两端都使用同一准入条件。发酵机只在存档时拆为 `gt.inventory` 和 `gt.potion_input`。管道查询的 `getStackInSlot` 返回借用的只读栈，需要修改或跨回调留存时由调用方复制；结构部件仍向外隔离主控库存。长量罐按实际消耗扣减，不能把 `int` 匹配快照写回。 |
| 结构与控制 | `StructureLink` 负责[结构绑定](../../architecture/packages/engine.md#多方块运行时)。`ControlPanel` 区分启停、可工作、运行、加工和完成。盖板读完上一 tick 的完成位后才能清零。 |
| 发电与热机 | `FuelCycle` 通过 `EnergyView.Refill` 向同一份 `EnergyBuffer` 存入整批能量。定额发电按实收包数扣减，热机自行决定热损失。 |

准入谓词和动态容量计算可能重入。先确定候选与容量，再复核原面、宿主、盖板和结构绑定，最后向同一份库存提交，不重复运行准入回调。盖板将模拟和执行分开时，要在模拟之前固定真实库存所有者，改绑后本次操作失败。

能量回执按面结算。接收方确认收包后，先在原账户记录这笔成本，再复验宿主；后续接收方或端口撤销抛错也必须结清已确认的部分、释放预留并传播异常。未返回回执的操作不推测成交量。

## 端口与能源

[ProtocolSlot](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/ProtocolSlot.java) 优先使用实体直接实现的接口，否则按世界面查询宿主的固定槽。控制统一通过公开的 `MachineControl.find` 查询，由宿主实现 `MachineControl.Provider` 按面选择视图。接电设备通过 `WithMachineEnergy` 保留 `EnergyBlock` 接口，供附属识别。

**GT 能量与 FE 分开接入。** GT 的包大小、方向、欠压和过载判定由方块实体上的 `EnergyBlock` 负责，主库通过 [WithMachineEnergy](../../../minecraft/src/main/java/gregtech/content/blockentity/WithMachineEnergy.java) 复用判包和查询逻辑。不另设 GT 协议槽，避免同一实体有两套入口或两把传输锁。`ProtocolSlot.FE` 只承接加载器的 FE 能力。GT 热源按 `EnergyType.HU` 发送；保留公开的 `HeatHandler` 供直接查询、带符号加热或冷却，不用它发现邻接热源。若以后要移除该接口，须单独评估附属调用和有符号热量语义。

- `WithMachineEnergy.Input` 只委托查询，不另存能量。此阶段的内置配方机仍由 `MachineEnergyPort.Host` 提供规格和工作条件，主口预算、辅助供能与启动欠费随宿主迁移再接入组件。
- [EnergyBuffer](../../../minecraft/src/main/java/gregtech/engine/machine/EnergyBuffer.java) 保存非负的跨 tick 余量，按宿主指定的键读写。只有物理硬上限才截断；工作阈值、整批超收、过热和爆炸判定属于机型。发送时先预留，回调中能读取原存量，但只能取走未预留部分；回执后按工艺扣减。坩埚有符号热焓与多能种转换节点保留各自的物理模型。
- `Receiver` 约束单能种输入，`Output` 通过 `EnergyView.Output` 读取缓冲的定额推送信息，不接受反向抽取。`Capacitor` 让输入和输出共用一份存量与容量视图，不据此授予读写权限。直接入口和结构转发都必须在实际写入前确认宿主仍有效。

物品、流体和 FE 端口可缓存视图，不能缓存权限。每次访问都要检查宿主、朝向、盖板和结构绑定，`MachinePorts` 默认不开放 `null` 面，仅保留旧式手动投料的机型显式选择 `Access.UNSIDED`。结构角色与菜单独立授权。默认组件盖板由能力外层过滤，构造端口时传 `null`，不重复过滤。裸处理器由 `NativeMachinePorts` 包装；已有逐次校验的视图用 `exposeAlreadyGuardedItems` 或 `exposeAlreadyGuardedFluids`。

按量抽液跳过被盖板拒绝的流体，再以指定流体模拟确认候选可抽。结构端口在预览后和每个罐提交前复核归属、角色、面与过滤规则。

多方块上的漏斗和龙头按面重新查询主控的 `ProtocolSlot.FLUID_TOOL`，不能只识别直接实现工具接口的对象。自管开关和附件的宿主实现 `PanelCoverHost.Controlled`；`RecipePanels` 的红石查询由机壳接管。主模组的组合式机器默认掉落空壳，不携带工作库存和能量。

## 存档与观察

- `writeMachine/readMachine` 按机型读写扁平键。全量重读将机器数据与附件放在同一个 `loadFlat` 阶段，期间禁止端口访问，读完再通知原生能力缓存。永久替换先关闭端口再生成盖板掉落，区块卸载不掉落。
- `SAVE` 标记保存，`INVENTORY` 包含保存及库存通知，`TRACKING` 通知跟踪客户端。宿主在最外层批次按位合并通知，复用不可变的变更集合；权限变化立即生效。`FLAT` 默认发送完整更新，`FLAT_LOCAL` 不发送本地存档字段，仅多方块主控同步 `gt.formed_sync`。局部更新不能当全量存档读取。
- 菜单通过真实槽处理器操作库存，服务端须校验实体身份、距离和权限。观察接口只读，不触发结构扫描或开工。
