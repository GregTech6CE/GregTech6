# 主库机器的组合机制

**方块实体持有状态，按需组合组件。** 例如，聚变堆与标准配方机共用库存和端口，但各自控制加工流程。主动机器在 `tickServer` 中显式调用组件，组件不单独订阅 tick。被动端口不注册 ticker，线网和管道由网络调度。

本文描述主模组内部实现。附属开发者请先看[机器接入选择](../../addon/README.md#机器接入选择)。

## 构造与生命周期

- **构造**：放置、读档和无世界预览共用 [MachineDefinition](../../../minecraft/src/main/java/gregtech/content/multiblock/MachineDefinition.java)。`create` 注入规格并校验声明，方块自带规格时用 `fixed` 包装工厂。最外层工厂通过 `finish` 调用 `seal()` 冻结端口。父构造器不调用可覆写的工艺方法，读档不重建库存。
- **挂接**：[MachineBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MachineBlockEntity.java) 在加载或放置后首次访问时挂接。区块卸载和 `setRemoved` 暂停访问，只有 `onLoad` 能恢复。确认换块才永久关闭旧句柄并结算掉落。
- **访问**：组件通过 `PartContext` 查询宿主并报告变更。[运行时](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/DefaultMachineRuntime.java) 按生命周期、线程及读写状态判断能否访问。挂接、外部调度、缓存端口提交、批量通知前和可能换块的外部回调后，须核对区块与实体身份，不能强制加载区块。
- **世界调度**：裂变核芯先排出旧冷却液并入队。[ReactorNetwork](../../../minecraft/src/main/java/gregtech/content/nuclear/ReactorNetwork.java) 在世界 tick 末调度反应，每 20 tick 交换一次中子。核芯经 `networkStep` 独立合并变更。避雷针在结构跟踪挂接后登记，刷怪抑制场在服务端确认结构和范围后登记。暂停或移除时撤销排队与索引。

## 主库内部组件

| 职责 | 组件与规则 |
| --- | --- |
| 库存与输送 | `MachineInventory` 持有 `MachineItemStore` 和 `MachineTanks`。加工、菜单、工具和 `MachinePorts` 共用槽罐。对外提供物品快照；长量罐按实际消耗扣减，不能把 `int` 匹配快照写回。 |
| 结构与控制 | `StructureLink` 负责[结构绑定](../../architecture/packages/engine.md#多方块运行时)。`ControlPanel` 区分启停、可工作、运行、加工和完成。盖板读完上一 tick 的完成位后才能清零。 |
| 标准加工 | [基础配方机](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineBlockEntity.java) 始终装配 [RecipeLine](../../../minecraft/src/main/java/gregtech/engine/machine/RecipeLine.java)。每条线独占一个 `MachineEnergyPort`，管理当次 tick 的主口预算和跨 tick 的启动欠费。取能后须复核工作条件，结构失效时不能推进或交付。 |
| 独立工艺 | [聚变堆](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/FusionReactorControllerBlockEntity.java) 复用库存、端口和控制，自行管理启动充能、EU 脉冲和产物交付。结构部件负责收取 LU 和输出 EU，主控不提供能源接口。螺丝刀可设置仅向空槽输入、仅在输出清空时开工。 |
| 发电与热机 | 燃料机用 `FuelCycle`、`FuelTanks` 和 `GeneratedEnergy` 结算批次，按实收包数扣减缓存。热机按需组合 `HeatBuffer`、`ProcessTanks` 和 `ShaftOutput`。 |

`RecipeProcessor` 开工时确定成本和产物。交付受阻时只重试剩余产物，不重复扣料或重新随机。焦炉交完全部产物才续火，允许同 tick 开下一批。蒸馏塔在加工前分层排液，停机时也能排液。

## 端口与能源

GT 查询控制、传感、信号、工具、检查和掉落时，优先使用实体直接实现的接口，否则按世界面查询宿主的 [ProtocolSlot](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/ProtocolSlot.java) 固定槽。掉落策略是拆除后仍可读的元数据。附属可通过 `CompressionSensorSource` 读取配方机和聚变主控的罐组，通过 `EnergyBlock` 识别接电设备。

物品、流体和 FE 端口可缓存视图，不能缓存权限。每次访问都要检查宿主、朝向、盖板和结构绑定，`null` 面不自动放行。裸处理器由 `NativeMachinePorts` 包装；已有逐次校验的视图用 `exposeGuardedItems` 或 `exposeGuardedFluids`。

- **标准配方机能源墙**：[结构部件](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MultiblockPortBlockEntity.java) 校验归属、角色和方向，由主控的[主口](../../../minecraft/src/main/java/gregtech/engine/machine/MachineEnergyPort.java) 判包。停机时模拟和执行均拒收；开机时欠压 EU 包返回全部包数但不增加储量，只有执行才记录欠压。独立计费部件与专用主控按各自规则结算。
- **小换热器**：先扣除不超过额定速率的可用热量，再向上发送单位 HU 包。未接收的热量耗散。原因见[与原版的时序差异](../parity/README.md#其他差异)。

## 自动输送与余量结算

[MachineAutoIO](../../../minecraft/src/main/java/gregtech/engine/machine/MachineAutoIO.java) 按物品入、物品出、流体入、流体出的顺序执行选定路线。模拟不预留资源。扣取前复核路线与来源，外部写入后复核宿主和权限。部件改绑后不能向新主控扣取或退款。

1. 按实际交付量入库。余量先退原来源，物品退不回时掉落。
2. 合规流体退不回且宿主仍可写时，在本机[暂存](../../compatibility/block-entities-shims.md#自动抽液暂存)。每种完整流体身份最多一笔，总笔数不超过输入罐数。恢复输入时优先入罐，不重复抽取待入流体。
3. 结构失效本身不造成损耗。暂存量随区块保存，拆机时损耗。若抽液或退款期间宿主已失效，或来源交付异种、超量流体，只损耗无法退回的部分。

## 存档与观察

- `writeMachine/readMachine` 按机型读写扁平键。聚变作业使用 `gt.fusion`，燃料机与 ZPM 放电器的缓存分别使用 `gt.energy` 和 `gt.zpm.buffer`。全量重读期间禁止端口访问，读完再通知原生能力缓存。
- `SAVE` 标记保存，`INVENTORY` 包含保存及库存通知，`TRACKING` 通知跟踪客户端。最外层批次合并通知，权限变化立即生效。`FLAT` 默认发送完整更新，`FLAT_LOCAL` 不隐式发包。局部更新不能当全量存档读取。
- 菜单通过 `RecipeMenuHost` 访问真实槽，服务端校验实体身份、距离和权限。Jade 通过 `RecipeInspection` 取只读快照，不能触发结构扫描或开工。
