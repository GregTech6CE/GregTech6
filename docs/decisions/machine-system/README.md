# 主库机器的组合机制

**方块实体持有状态，按需组合组件。** 例如，聚变堆与标准配方机共用库存和端口，但各自控制加工流程。主动机器在 `tickServer` 中显式调用组件，组件不单独订阅 tick。被动端口不注册 ticker，线网和管道由网络调度。

本文描述主模组内部实现。附属开发者请先看[机器接入选择](../../addon/README.md#机器接入选择)。

## 构造与生命周期

- **构造**：放置、读档和无世界预览共用 [MachineDefinition](../../../minecraft/src/main/java/gregtech/content/multiblock/MachineDefinition.java)。`create` 注入规格并校验声明，方块自带规格时用 `fixed` 包装工厂。最外层工厂通过 `finish` 调用 `seal()` 冻结端口。父构造器不调用可覆写的工艺方法，读档不重建库存。
- **挂接**：[MachineBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MachineBlockEntity.java) 在加载或放置后首次访问时挂接。区块卸载和 `setRemoved` 通过 `suspend()` 暂停访问，只有 `onLoad` 能恢复。确认换块后以 `retire()` 永久关闭旧句柄，拆除流程负责掉落。区块钩子只为机器登记待拆盖板；需要释放相邻供能设备的机型先解除控制，再由 `replaced()` 关闭端口、拆盖板。没有专用拆除步骤的机器在原生移除时补做，不把卸载当成拆机。
- **访问**：组件通过 `PartContext` 查询宿主并报告变更。[运行时](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/DefaultMachineRuntime.java) 按生命周期、线程及读写状态判断能否访问。挂接、外部调度、缓存端口提交、即时和批量通知前和可能换块的外部回调后，须核对区块与实体身份，不能强制加载区块。
- **世界调度**：裂变核芯先排出旧冷却液并入队。[ReactorNetwork](../../../minecraft/src/main/java/gregtech/content/nuclear/ReactorNetwork.java) 在世界 tick 末调度反应，每 20 tick 交换一次中子。核芯经 `networkStep` 独立合并变更。避雷针在结构跟踪挂接后登记，刷怪抑制场在服务端确认结构和范围后登记。暂停或移除时撤销排队与索引。

读档期间不开放端口。解码中途失败后，旧视图和重新查询都不得暴露半恢复状态；仅重新挂接不能解除隔离，须在同一宿主上完整重读或重建实例。

## 主库内部组件

**一项功能用一个组件，不同入口只增加接口。** 例如，GT、FE 和计量器可以看到同一份能量，但不各自留余额。只有确实能独立收支的存量才分别建实例，例如配方机的主电源和启动辅助电源。多个接口不意味着它们有相同的读写权限。

| 职责 | 组件与规则 |
| --- | --- |
| 库存与输送 | `MachineInventory` 持有 `MachineItemStore` 和 `MachineTanks`。加工、菜单、工具和 `MachinePorts` 共用槽罐。普通输入、专用输入、输出共用一套槽号。专用槽声明匹配条件、自动化权限和独立存档键；手动放入和快速移动在两端都使用同一准入条件。发酵机只在存档时拆为 `gt.inventory` 和 `gt.potion_input`。管道查询的 `getStackInSlot` 返回借用的只读栈，需要修改或跨回调留存时由调用方复制；结构部件仍向外隔离主控库存。长量罐按实际消耗扣减，不能把 `int` 匹配快照写回。 |
| 结构与控制 | `StructureLink` 负责[结构绑定](../../architecture/packages/engine.md#多方块运行时)。`ControlPanel` 向盖板和外部调用者提供启停、模式、活动与计量视图。已有开关的设备直接委托，中继每次解析目标，不复制开关状态。盖板读完上一 tick 的完成位后才能清零。 |
| 标准加工 | [基础配方机](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineBlockEntity.java) 始终装配 [MachineRecipeLine](../../../minecraft/src/main/java/gregtech/engine/machine/MachineRecipeLine.java)。加工线负责调度，`RecipeProcessor` 负责当次作业，`MachineObservation` 提供只读检查快照。取能后须复核工作条件，结构失效时不能推进或交付。 |
| 独立工艺 | [聚变堆](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/FusionReactorControllerBlockEntity.java) 复用库存、端口和控制，自行管理启动充能、EU 脉冲和产物交付。结构部件负责收取 LU 和输出 EU，主控不提供能源接口。LU 启动充能只在 LU 输入口查询。发电回调后先辨认原反应，不推进已重置的作业；已送出 EU 的原反应即使随后挂起也结算该步，但不再交付产物或开工。螺丝刀可设置仅向空槽输入、仅在输出清空时开工。 |
| 发电与热机 | 燃料发电机和大型燃气轮机共用 `FuelCycle`，在同一组 `MachineTanks` 上核对燃料和全部排气余量，经 `EnergyView.Refill` 存入整批能量。定额发电按实收包数扣减，热机自行决定热损失与轴功输出。 |

配方多罐、工艺进出罐和固定容量的燃料、排气罐均由 [MachineTanks](../../../minecraft/src/main/java/gregtech/engine/machine/MachineTanks.java) 管理。管道、工具和结构部件只选择可见罐和可执行的操作。未成型的结构可以核对声明罐数，不能借此访问内容。读写沿用各机型的键和数量格式；旧存量超过额定容量时，不把超出部分当作新增容量。

`RecipeProcessor` 开工时确定成本和产物。交付受阻时只重试剩余产物，不重复扣料或重新随机。焦炉交完全部产物才续火，允许同 tick 开下一批。蒸馏塔在加工前分层排液，停机时也能排液。

准入谓词和动态容量计算可能重入。先确定候选与容量，再复核原面、宿主、盖板和结构绑定，最后向同一份库存提交，不重复运行准入回调。盖板将模拟和执行分开时，要在模拟之前固定真实库存所有者，改绑后本次操作失败。

能量回执按面结算，电磁铁和冷却器的两面输出分别计量。接收方确认收包后，先在原账户记录这笔成本，再复验宿主；后续接收方或端口撤销抛错也必须结清已确认的部分、释放预留并传播异常。未返回回执的操作不推测成交量。

## 端口与能源

GT 通过公开的 `MachineControl.find` 查询控制，由宿主实现 `MachineControl.Provider` 按面选择视图。查询传感、信号、工具和检查能力时，优先使用实体直接实现的接口，否则按世界面查询宿主的 [ProtocolSlot](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/ProtocolSlot.java) 固定槽。附属可通过 `CompressionSensorSource` 读取配方机和聚变主控的罐组，通过 `EnergyBlock` 识别接电设备。

拆机先关闭端口，清空本地槽位后再生成掉落物，避免生成回调重复取放物品。组合式机器默认掉落空壳。设备只写出重新放置时需要恢复的字段，例如材料砧的耐久、粉末漏斗的模式、过滤器的黑名单标志与模板、模具的刻纹。不要先保存整份运行态再删减，也不需要向覆盖板系统登记业务字段。

战利品表和掉落修饰器决定产物。若结果中有多个本体，`BlockDrops.updateSelf` 只让其中一件继承原设备的载荷；例如一桶水掉落三个桶时，只有一个桶带水。燃料电池的充能型号没有电量标签时默认满电，因此多出的电池使用对应的空壳型号。覆盖板单独结算，`CoverDrops.capture` 只剥离本体物品中的覆盖板键。

**GT 能量与 FE 分开接入。** GT 的包大小、方向、欠压和过载判定由方块实体上的 `EnergyBlock` 负责，主库通过 [WithMachineEnergy](../../../minecraft/src/main/java/gregtech/content/blockentity/WithMachineEnergy.java) 复用判包和查询逻辑。不另设 GT 协议槽，避免同一实体有两套入口或两把传输锁。`ProtocolSlot.FE` 只承接加载器的 FE 能力。GT 热源按 `EnergyType.HU` 发送；保留公开的 `HeatHandler` 供直接查询、带符号加热或冷却，不用它发现邻接热源。若以后要移除该接口，须单独评估附属调用和有符号热量语义。

- [EnergyBuffer](../../../minecraft/src/main/java/gregtech/engine/machine/EnergyBuffer.java) 管理普通非负能量余额，按宿主指定的键读写。只有物理硬上限才截断；工作阈值、整批超收、过热和爆炸判定属于机型。通过 `dispatch` 发送时先预留，回调中能读取原存量，但只能取走未预留部分；回执后按工艺扣减。
- 转换节点的 GT、FE 和存档 `gt.buffer` 使用 `EnergyDeviceSlot` 的同一输入缓冲。调整输入额定值只限制后续接收，不抹掉原存量。转换损耗、转向、分拍输出、电池箱的逐槽充放电及坩埚的有符号热焓仍由各自的物理模型决定。
- `MachineEnergyPort` 负责配方机的判包、当 tick 主口预算、辅助供能和相邻供能控制。主口和可选辅助口均使用 `EnergyBuffer`，启动欠费是作业进度而非第三份储能。邻机报价后复核双方身份、方向和剩余需求，预留对应输入口再实际扣取。扣取回调中停机或挂起不撤销已成交的包；先记入原缓冲，待恢复后再加工。
- `WithMachineEnergy.Input` 委托配方机查询，`Receiver` 约束单能种输入，`Output` 通过 `EnergyView.Output` 读取定额推送信息，不接受反向抽取。`Capacitor` 让输入和输出共用一份存量与容量视图，`Thermal` 只向 GT 提供热量和容量读数。锅炉和换热器另行实现 `BufferedHeatHandler` 保留有符号热量操作。查询接口不授予写权限。直接入口和结构转发都必须在实际写入前确认宿主仍有效。

物品、流体和 FE 端口可缓存视图，不能缓存权限。每次访问都要检查宿主、朝向、盖板和结构绑定，`MachinePorts` 默认不开放 `null` 面，仅保留旧式手动投料的机型显式选择 `Access.UNSIDED`。结构角色与菜单独立授权。默认组件盖板由能力外层过滤，构造端口时传 `null`，不重复过滤。裸处理器由 `NativeMachinePorts` 包装；已有逐次校验的视图用 `exposeAlreadyGuardedItems` 或 `exposeAlreadyGuardedFluids`。

模拟只要求可读，实际提交必须可写并复核世界身份。龙头、漏斗和模具等直接访问路径也遵循这条规则。中继的 GT 能源查询与 FE 能力使用同一开放面；解析目标、试取物品或流体后重新确认该面。多方块部件在提交及跨罐传输时重新确认主控实例、角色、面和格位规则。

- **标准配方机能源墙**：[结构部件](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MultiblockPortBlockEntity.java) 校验归属、角色和方向，由主控的[主口](../../../minecraft/src/main/java/gregtech/engine/machine/MachineEnergyPort.java) 判包。沿用原版 `MultiTileEntityMultiBlockPart` 转发主控、`TileEntityBase01Root` 先检查接收条件再判定欠压的顺序。停机时模拟和执行均拒收；开机时欠压 EU 包返回全部包数但不增加储量，只有执行才记录欠压。独立计费部件与专用主控按各自规则结算。
- **大型锅炉**：主动排汽、管网输送、主控及结构蒸汽口的被动抽汽共享每刻排汽额度和同一条保压线。模拟和执行都只能抽取当前存量超过蒸汽容量一半的部分，读数仍显示完整存量和容量。
- **小换热器**：沿用原版 `MultiTileEntityGeneratorHotFluid.onTick2` 的顺序，先向上发送单位 HU 包，再扣除额定速率与原存量中的较小值。未接收的热量耗散。大换热器仍先按八路总额扣热，再逐口发送。

## 自动输送与余量结算

[MachineAutoIO](../../../minecraft/src/main/java/gregtech/engine/machine/MachineAutoIO.java) 按物品入、物品出、流体入、流体出的顺序执行选定路线。模拟本身不预留资源。物品和流体共用 `TransferSource.bind` 绑定本次交易的实际库存所有者，不缓存权限。扣取前复核路线与来源，外部写入后复核宿主和权限。中继在外部探测后复核原来绑定的目标实体和接入面，不把旧报价用于改向后的端口。部件改绑后不能向新主控扣取或退款。结构出口在每次实际插入前确认出口、接收方与过滤盖板仍有效；换壳、换机或改规则时停止后续传输，但已接收的数量仍从原槽罐扣除。

漏斗、队列漏斗、粉末漏斗和金属砧通过 [ItemDelivery](../../../minecraft/src/main/java/gregtech/engine/machine/ItemDelivery.java) 绑定本次交付的邻居。回调中不能再从原槽取货；接收方在入库时拆机，先从原槽扣除实收量，再掉落余量。普通漏斗的定量模式不跨槽凑数；队列漏斗自动化只允许首槽进、末槽出，手动整理不受这个限制。两种漏斗挂起或拆除后，缓存的槽位视图不可再读写；拆机掉落直接结算本地库存。向空气输出时，机器和结构出口都以物品实体生成成功为准，取消生成保留库存。

垃圾场共享同一个 `GarbageData`。输送期间其他出口只能取未预留的余量；回调内即使新增物品堆并触发最旧堆逐出，也不能改扣新的队首。物品和流体预留都只在本次调用内有效，不改变 `Items` 与 `Fluids` 存档。

按量抽液时跳过过滤器拒绝的流体，用带完整身份的模拟确认候选可抽，不能把只读可见的输入罐当成输出罐。工艺罐、配方机、核芯、旋转泵和储液桶用 [FluidDelivery](../../../minecraft/src/main/java/gregtech/engine/machine/FluidDelivery.java) 校验接收量并结算。等待回执时禁止经管道或工具再次取走同一份流体；便携桶在此时被采收，等结算后再执行原生掉落流程，保留工具收集和掉落事件取消的语义。预览掉落、无掉落移除和区块卸载都不产生额外物品。大小坩埚浇铸时同样禁止再次浇铸或抽取待结算材料。

直连普通接收方时，自动输出和多方块面出口按罐序尝试。下游模拟拒收时继续试下一种，首次实际发送后停止；换绑、撤权或换机时终止本轮。多方块面出口每次至多 1000 mB。接入[即时输送管网](../parity/fluid-distribution.md)时，单方块配方机逐罐登记可用量，多方块面出口只登记一种流体；登记时不扣液，世界 tick 末结算前复核宿主、出口和过滤条件。

自动输入的结算规则：

1. 物品余量退回原来源，退不回时掉落。流体按实际身份模拟目标容量与源端可抽量，持有真实储罐的传输锁，在确定的输入罐内预留空间，不另设暂存池。
2. 实抽前复核准入和预留。来源返回同种且不超过报价的流体后，直接按实收量计入预留罐，立即可供配方使用。回调中的转向、过滤规则修改、结构失效或临时挂起只影响后续交易，不撤销已经扣取的流体。
3. 若原宿主已永久拆除、预留罐内容已变或来源违规交付异种或超量流体，仅尝试退回原来源，不改写新库存。
4. 配方机皮搋子与自动输出共用传输锁，按输出罐、输入罐顺序每次只抽一罐，最多 1000 mB。专用工艺机保留各自的清罐或除垢规则，结算期间也不能通过工具清空库存。

## 存档与观察

- `writeMachine/readMachine` 按机型读写扁平键。聚变作业使用 `gt.fusion`，燃料机与 ZPM 放电器的缓存分别使用 `gt.energy` 和 `gt.zpm.buffer`。全量重读由 `loadDataAndAttachments` 将机器数据和回退盖板放在同一个 `loadFlat` 读档阶段。期间禁止端口访问，全部恢复后统一通知原生能力缓存。朝向、开放面或盖板变化用 `refreshPortAccess()`，不在读档中途直接清空原生缓存。
- `SAVE` 标记保存，`INVENTORY` 包含保存及库存通知，`TRACKING` 通知跟踪客户端。宿主在最外层批次按位合并通知，复用不可变的变更集合；权限变化立即生效。`FLAT` 默认发送完整更新，`FLAT_LOCAL` 不发送本地存档字段，仅多方块主控同步 `gt.formed_sync`。局部更新不能当全量存档读取。
- 菜单通过 `MachineMenuHost` 访问真实槽，服务端校验实体身份、距离和权限。Jade 通过 `MachineInspection` 取只读快照，不能触发结构扫描或开工。
- 大型蒸汽轮机的主控和结构壁板共用进汽计量。Jade 的平均输入（SU/t）按 0 号罐实收的蒸汽量计算，不计模拟和未接收的部分。
