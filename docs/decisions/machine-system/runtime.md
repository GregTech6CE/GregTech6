# 运行契约、迁移和验收

这是[机器组件与方块实体 OOP](README.md)提案的一部分。下列编号章节是目标契约，不是已完成清单。涉及的现状和源码入口见[基线分析](current.md)。

## 当前试点

- [运行时](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/DefaultMachineRuntime.java)同时服务 SDK 和主库。宿主接入、失效和变更合并不依赖分区存档。登记了分区、宿主实现了 `StoredPart` 或提供了迁移历史时，`seal` 创建 [PartState](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/PartState.java)；没有这些声明的宿主只有显式调用分区 `save/load` 才创建它。
- SDK 的版本、隔离、物品与流体限制见[接线契约](../../addon/contracts.md#自有机器运行时试验)。默认 `seal()` 保持 `gt.machine` 根版本 1。用 `seal(List<MachineMigration>)` 显式声明从 1 开始的连续改名步骤，先按版本重映射组件区，再分别迁移组件内容和宿主 `body`（第 1 版省略 `bodyVersion`）。冻结时校验历史与已安装的存档键，读档时拒绝新旧键并存、未知键和未来版本。只移动存档键，不改跟踪协议，不提供任意根数据重写。
- [MachineDefinition](../../../minecraft/src/main/java/gregtech/content/multiblock/MachineDefinition.java) 有三种接线。配方机、声明式燃料机与引擎由 `create` 注入规格并核对声明；方块自带规格的机器用 `fixed` 包装注册工厂，放置也调用注册类型的 `create`；已有多方块注册器从方块反查工厂，直接在方块工厂返回前调用 `finish`。三条路径均在最外层构造完成后校验方块并冻结一次。不要绕过工厂直接构造在线实体。
- [MachineBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MachineBlockEntity.java) 负责生命周期、服务端分发、变更通知、端口和存取桥接。`onLoad` 或放置当 tick 首次访问接入；区块卸载和 `setRemoved` 暂停后只由 `onLoad` 恢复。证实换块的 `replaced` 路径永久关闭；端口还要校验当前位置仍为本机。能力发布可同步卸载或替换实体；部件恢复外观、大换热器修复旧朝向等操作不能以 `super.onLoad()` 返回作为授权，须在写世界前确认仍可写。业务在 `tickServer` 内显式调用组件，被动机器不注册 ticker。运行时只合并保存、库存和跟踪通知；信号由机器和盖板按业务时序刷新，菜单沿用原有差量轮询。
- 机器运行时不自动授予供能、控制、盖板或配方能力。主库的 `MachineBlockEntity` 通过 `CoveredBlockEntity` 接入覆盖板，安装面由 `CoverAdmission` 判定。原来的能源父类和通用朝向父类已移除；电动和磁通活塞引擎共用 [PistonEngineBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/PistonEngineBlockEntity.java)，两种燃烧室只共享燃烧室本身的库存、朝向和热输出。工作台、自动工具、模具、漏斗、罐、代理等按需装配端口。纯导线、传动轴、管道保留网络调度；只保存放置物状态的电池等不是转换器。
- [FuelTanks](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/FuelTanks.java) 复用保留原生数据的 `GTFluidTank`，按面能力、结构和工具共享同一组罐，保留原无面入口与龙头先尾气后燃料的顺序。沿用原注册 ID 与 `gt.*` 字段，不另写一份 `gt.machine`。`NbtCompat.readTankContents` 只解码原生 int 罐的流体值，燃料机恢复时保留超过新额定容量的余量，直到消耗或取出。普通原生读罐沿用各平台原有容量规则，长量罐的旧档格式另行处理。涡轮在线工作与结构端口以跟踪器为准，旧档的 `gt.formed` 不授予工作权限，成型跟踪包不再进入全量读档。燃料机还装配下述发电、批次和开关组件。原生能源发送者、结构跟踪、覆盖板托管和掉落仍归宿主。

### 主库内部组件

以下是共享 Minecraft 层的实际入口，**不是新增 SDK 接口**。机器直接构造和调用普通字段，需要宿主检查或通知时传入 `context`。扁平宿主不向子类开放 `MachineParts`。用 `exposeItems`、`exposeFluids` 或 `exposeEnergy` 为裸处理器建立受限视图，已有逐操作校验的视图用 `exposeGuardedItems` 或 `exposeGuardedFluids` 直接登记，不再包一层。注册 ID、菜单和网络包不变。旧机由 `writeMachine/readMachine` 读写原有扁平键，不双写 `gt.machine`；这条兼容路径不自动获得 SDK 分区的快照回滚、隔离与逐版迁移。

主库 `MachineBlockEntity` 只接扁平存档，SDK 宿主自行调用运行时分区接口。`FLAT` 保留旧机的全量更新，`FLAT_LOCAL` 不隐式发包，有专用跟踪数据的机器另写更新钩子。扁平全量读档与分区读档共用运行时的访问检查，读取期间新查询与已持有的端口视图均不可访问半成品。在线重读成功后，运行时先重新开放端口，再失效原生缓存，让同步回调看到新配置。局部跟踪包不走全量重读。普通和队列漏斗全量读档都替换库存；跟踪包省略 `Items` 时保留原库存，显式空列表则清空。纯模式变更只请求保存，不触发库存比较器通知；原来的跟踪更新和 64 格内直发仍保留。

| 入口 | 交给组件 | 留给宿主 |
| --- | --- | --- |
| [MachineItemStore](../../../minecraft/src/main/java/gregtech/engine/machine/MachineItemStore.java)、[MachineTanks](../../../minecraft/src/main/java/gregtech/engine/machine/MachineTanks.java) | 分别持有普通输入、药水输入、输出槽和保留原生数据的长量罐。全量重读清空缺项，恢复配置容量但保留超额。工具取液先查输出再查输入 | [MachineInventory](../../../minecraft/src/main/java/gregtech/engine/machine/MachineInventory.java) 组合两者，负责配方匹配顺序、扣料和 `gt.inventory`、`gt.potion_input`、`gt.tanks_inputN`、`gt.tanks_outputN` 映射。宿主保留菜单、掉落、自动合成程序与特机旧档迁移 |
| [MachinePorts](../../../minecraft/src/main/java/gregtech/engine/machine/MachinePorts.java) | 绑定宿主实例和世界面，按操作重查朝向、面掩码、闸门、盖板方向与过滤。结构按角色或指定罐给出视图。外部读取物品返回副本；`GTItemHandler.Snapshot` 已返回独立栈，结构、能力中继和原生视图直接转交，其他处理器由包装层复制；输送时拒绝经端口重入写入 | 提供朝向、选料和壳体成型条件；原单机无面入口、附件和手持工具各走自己的规则。结构部件还通过 `StructurePortHandlers` 收紧权限。更换宿主后旧句柄永久失效；无世界预览可读槽数，不可写入 |
| [NativeMachinePorts](../../../minecraft/src/main/java/gregtech/engine/machine/NativeMachinePorts.java) | 为已有物品、流体、FE 处理器建立按世界面缓存的视图。每次校验宿主、读写权限和当前处理器身份；关闭后重开同一绑定可复用，旧句柄不能接管另一个库存 | 路由须在绑定不变时返回同一处理器，单独决定无面权限；实际菜单、工具和结构出口不因注册能力而扩大权限。模具和浇铸盆用 [MoldAutomation](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MoldAutomation.java) 共享浇铸与取件规则 |
| [EnergyDeviceSlot](../../../minecraft/src/main/java/gregtech/content/blockentity/energy/EnergyDeviceSlot.java)、[LaserConversion](../../../minecraft/src/main/java/gregtech/content/blockentity/energy/LaserConversion.java) | 固定装配的设备槽持有转换行为、输入缓存和反向状态；激光器的 GT 与 FE 入口共享额度 | 转换器决定面、过载和发送顺序。激光发射不按接收量退还，ZPM 放电器则复用发电缓存 |
| [HeatBuffer](../../../minecraft/src/main/java/gregtech/engine/machine/HeatBuffer.java)、[ProcessTanks](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/ProcessTanks.java) | 有符号热量交换、成对工艺罐及输入输出视图；保留长量、流体数据和各机旧键 | 锅炉自行处理危险阈值；换热器和引擎决定何时换热、回水或排气。小换热器先从共享热缓存扣除本次输出，再向上发送实际扣量；未接收的 HU 耗散，回调只能提取剩余热量 |
| [ShaftOutput](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/ShaftOutput.java) | 后轴结构出口、成功输出计量及转子显示 | 轴向发电机与燃气轮机分别决定堵转时的扣量，不把所有机器改成按回执扣费 |
| [MachineAutoIO](../../../minecraft/src/main/java/gregtech/engine/machine/MachineAutoIO.java) | 从端口取同一份库存，按物品入、物品出、流体入、流体出执行 `Routes`。邻面与定点拉取共用收料规则；邻面输出按实际接收量扣账 | 配方线决定调用时机。宿主在构造时选择邻面、定点来源或结构出口；工具只持有开关。焦炉关闭物品输出，蒸馏塔在常规处理前分层排液，关闭常规排液以免重复 |
| [StructureLink](../../../minecraft/src/main/java/gregtech/engine/multiblock/tracking/StructureLink.java) | 接入现有跟踪器，持有部件绑定和条件引用；每次匹配成功都刷新引用，不依赖成型位翻转。区块卸载暂停，真正拆除才释放归属 | 大型配方机逐格认领；聚变堆、涡轮、内爆机和大坩埚整组认领。普通格与端口均按布局认领。主控决定何时要求条件满足；耗能部件仍自行收能、扣费和保存。不完整结构的工具绑定不授予物料传输权 |
| [MachineEnergyPort](../../../minecraft/src/main/java/gregtech/engine/machine/MachineEnergyPort.java) | 构造时固定主副口规格与相对面，运行时读取朝向、停机和输入上限。主副口按世界面分流、额定与过载、轮询、启动欠费、TU、消散与输入统计。主副同种时无面优先副口；大型配方机控制器仍按面选择额定范围，标准配方机的结构能源输入明确走主口。部件执行面与归属限制，结构口按主口处理停机、欠压与收包；需求按剩余空间向上取整到整包。保留 `gt.energy`、`gt.aux_energy`、`gt.startup_energy` | 实体持有 GT 协议身份。标准配方机的墙不再提前吞欠压包；独立收费部件与非标准控制器保留自己的门控。嵌套的 `StartupCharge` 供直接按包充能，不是另一个周期缓存 |
| [GeneratedEnergy](../../../minecraft/src/main/java/gregtech/engine/machine/GeneratedEnergy.java)、[FuelCycle](../../../minecraft/src/main/java/gregtech/engine/machine/FuelCycle.java) | 复用 `FluidFuelBatch` 计划，复核燃料、尾气和缓存再提交。两包是燃料机的补充目标，不截断超过阈值的一整批；发送期间防重入，仅按实际接收包数扣账 | 先判成型和开关，再燃烧、发送、更新外观。出口用真实 BE 的方法引用。燃料机只写 `gt.energy`，不另存组件副本 |
| [ControlPanel](../../../minecraft/src/main/java/gregtech/engine/machine/ControlPanel.java) | 区分开关意愿、可工作、被动运行、正在处理和刚完成。按面组合外部信号与邻居红石，最后一个控制面生效；先读上次完成位，再清除。对外仅给 `MachineControl` 视图 | 燃料机使用简易开关和 `gt.stopped`；配方机保留 `gt.control_stopped`、`gt.external_signals` 与 `gt.cover_ticks`。显式选入 `PanelCoverHost.Controlled` 的宿主自行采样和驱动附件，探测器、火把、中继器的红石输出统一由 `PanelCoverRuntime` 更新 |
| [RecipeLine](../../../minecraft/src/main/java/gregtech/engine/machine/RecipeLine.java) | 作业线绑定独占的能源口，`RecipeProcessor` 直接读固定规格与库存，动态条件来自 `Rules`；按需探测可工作，驱动能量预算、开工、进度、剩余交付、完成回调和自动 I/O。匹配结果还要核对同 tick 的配方修订和输入失效 | [基础配方机](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineBlockEntity.java)控制前置、成型、盖板与环境检查。[焦炉](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/CokeOvenControllerBlockEntity.java)仅在开工时要求点火，交付后可在同 tick 续火开下一批 |
| [MachineInfo](../../../minecraft/src/main/java/gregtech/engine/machine/MachineInfo.java) | `builder().line(...).lineWhen(...).include(...).build()` 冻结有序定义；`emit` 按传入的当次读数生成文本，隐藏行不求值 | [机器工具](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineTools.java)复用模式提示，两种热交换机复用[双罐读数](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/TankInspection.java)。何时检查、对谁显示由交互入口决定 |

[WithMachineEnergy](../../../minecraft/src/main/java/gregtech/content/blockentity/WithMachineEnergy.java) 在真实 BE 上复用 GT 门控、锁、环境防护与电容器发现。[CoverDrops.Machine](../../../minecraft/src/main/java/gregtech/content/cover/CoverDrops.java) 显式选入机器随物数据清理，ZPM 保留原例外。普通打开、部件代理与旁观入口共用 [RecipeMenuHost](../../../minecraft/src/main/java/gregtech/engine/inventory/menu/RecipeMenuHost.java)，菜单仍使用真实槽；Jade 通过 [RecipeInspection](../../../minecraft/src/main/java/gregtech/engine/machine/RecipeInspection.java) 获取按需快照，不持有可写库存。

内部接线不再需要 `MachineAutoIO.Host` 及逐路覆写。单机使用 `autoIO.adjacent()`，特机可用 `routes.withOutputs(...)` 替换两条输出，`Routes.NONE` 表示不执行该路。结构出口仍由 [StructureOutputs](../../../minecraft/src/main/java/gregtech/engine/multiblock/StructureOutputs.java) 区分成型部件与 GT6 缓存排空规则，不借用主控无面权限。

取能回调若停机，结束本次配方步进，不推进或清空既有进度；主口按停机规则消散，副口保留实收量，复机后再付启动费。供能后失去成型或工作条件时，按原策略消散本 tick 主口预算，但不推进、交付或重掷已有作业；只复查成型镜像与条件，不重扫结构或重采上次完成位。配方机自动推物时，邻居若在接收中替换主机，先扣已接收量，再掉落普通槽余量，不再写下一个目标槽。

邻面和定点输入每轮只从一个资源所有者拉取。除了原实体和同面能力，结构端口还通过 [TransferSource](../../../minecraft/src/main/java/gregtech/engine/machine/TransferSource.java) 核对主控**实例**，不以坐标或代理对象代替。机器端口、盖板和能力中继透传这项检查，不跨轮缓存主控，也不绕过端口权限。物品按实体和面缓存能力；定点拉液允许同一宿主同一面为同一底层能力重建盖板包装。未声明动态归属的外部能力仍依赖提供方按加载器契约失效，无法识别其内部静默换源。

- 每次扣取前复核来源和路线。交付后复验宿主、成型、自动输入开关和路线；邻面重查当前方向与盖板，定点来源检查接收机朝向。若来源改绑或失效，已取的合规物品或流体仍可入机，但本轮到此为止，即使回执为空也不从新主控继续扣取。
- 余量只能通过仍属于原所有者的原端口退回。物品在退款模拟、执行和逐槽插入时都要复核，退不回的部分按原规则掉落。流体按实际交付量结算，异种或超量交付不入罐。同一主控仍可通过输入罐接收退款，不要求写回原输出罐。退回量小于零或超过请求量仍报错，不能替谎报数量的邻居保证回滚。
- 正常交付的拒退余量由仍可写的机器保管，即使此时已经失去成型。下次允许输入时先按当前路线尝试入罐，成功后本次不再抽取；无法入罐时跳过同一流体，其他流体仍可进空罐。待处理笔数以输入罐数为上限，满额时在扣液前停止拉取。
- 拆机时尚存的余量、收到回执时已失去宿主的余量，以及异种或超量交付未能退回的部分，交给 [GarbageData](../../../minecraft/src/main/java/gregtech/content/world/GarbageData.java) 的独立回收记录。管理员可通过末影垃圾堆在普通流体堆之后取回。相同完整流体身份合并，不受普通垃圾的 256 堆淘汰和单堆 `int` 上限影响；不同身份不自动过期。单纯卸载不转移机器已经持有的余量。
- 末影垃圾堆向下自动输出时，只选第一个有可用量的堆。调用接收方前，在原堆预留本次输出（最多 16,000 mB）；同步查询和抽取只能看到未预留的量。按回执从原堆扣除实收量，未收部分不重新排队。预留只在调用期间有效，不新增存档字段，普通堆仍按原规则淘汰。

[聚变堆](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/FusionReactorControllerBlockEntity.java)沿用独立执行器和 `gt.fusion`，不构造标准作业线及供能口。保留兼容键 `gt.energy=0`，不写标准作业的空进度与待交付字段；主控不报告标准能量容量，LU 债务仍由结构充能口报告。成型且开关允许后可预留作业，欠 LU 时仅被动运行；只有充足时才进入处理，已达终点的重试只交余量，不再发 EU。火把与中继器按同一被动运行读数取值，发电脉冲和外观仍另算。与标准配方机一样，实际扣液只应用匹配快照的消耗差额，不将 int 匹配余数写回长罐。

## 1. 生命周期：先构造，后接世界

| 状态或入口 | 允许做什么 | 不允许做什么 |
| --- | --- | --- |
| 构造、`seal` | 确定规格、键、直接依赖、端口、持久化字段和 ticker 模式。放置/读档/无世界探针走同一工厂 | 在父构造器中调可覆写方法，访问邻居，缓存真实世界，重复设置规格 |
| 已冻结，未接入 | 新放置可用默认状态；读档时先迁移、解码，再做机器级交叉校验；允许无世界保存与结构预览 | 依赖首次 tick 才有库存；按存档类型名反射创建组件 |
| `attach` | 验证实体仍是该位置的当前实例，开放相应侧的访问并失效原生能力缓存 | 客户端写服务端状态；为补齐邻居而强加载区块 |
| 已接入 | 服务端步骤、交互、自动化、控制和结构边沿回调；客户端只读视图及本地显示 | 将世界写操作调度到任意线程；给同一业务绑定两个 ticker |
| `detach(UNLOAD)` | 关闭访问、清理待发通知、失效原生能力缓存。仍可保存，恢复后可重新接入 | 掉物、解包库存、把暂离当拆除或永久销毁结构所有权 |
| 方块替换与 `detach(REMOVE)` | 原生替换/掉落路径按一次性拆卸策略完成结算，释放归属；拒绝旧引用和新操作 | 将一般的 `setRemoved` 当作掉落证明；重复掉落；让旧 BE 句柄指向同位置新 BE |

- 接线层应兼容“先有 level 后 load”、全量重复读档和无 NBT 新放置。挂接不依赖 ticker；重复通知幂等。接入时若原生缓存失效回调抛错，运行时关闭访问并保留原异常；卸载或移除时先关闭访问，再通知原生缓存，重入查询不能重开端口。即使失效回调抛错，宿主也要完成结构清理和原生卸载。实际替换方块时，配方机仍要结算掉落，后续清理异常附在首次异常上。浇铸等直接 Java 入口同样验证当前宿主，多份材料逐次检查目标，不能通过旧引用熔毁替换物。
- 世界索引与订阅由实际使用它们的 BE 管理，不由运行时逐个挂接或逆序回滚。[避雷针](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/LightningRodControllerBlockEntity.java)在服务端加载时登记；[刷怪抑制场](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/VonDaGraaggControllerBlockEntity.java)则等服务端步骤确认成型与有效范围后才登记，不能仅凭存档的显示值启动。两者都在区块卸载和实体移除时清理。结构跟踪单独区分暂停和释放归属。
- 首次放置允许结构查询懒接入。卸载后即使原位还有同一实体、跟踪器已被清除，查询和失效通知也不得重建跟踪。只由原生 `onLoad` 请求恢复，等能力发布回调结束、宿主可写后再恢复结构。回调内再次卸载取消请求；若随后又收到加载，外层返回前可重试一次，仍未成功则等下次接入。
- `serverTick` **只包住**线程/侧别/存活检查、拒绝重入、变更批处理和 `try/finally` 清理。它不替机器判定“允许工作”。显式调用处就是业务顺序。过载等回调可能在本次调用中移除 BE，下一步外部写操作和收尾通知都要重验。异常不能静默吞掉、自动重试或假装有跨世界回滚。
- `changed(SAVE)` 只标记存档；`INVENTORY` 包含保存和库存/比较器通知；`TRACKING` 只通知跟踪客户端。状态既要保存又要同步则显式标两项。嵌套操作最外层合并提交，外部管道写入等不依赖下一个 tick 才生效。缓存版本、关闭端口等**影响本次调用正确性**的变化立即可见，不跟着延迟。
- 工作流程用直接字段，不按组件 ID 查依赖，不在 tick 排序、反射、生成全量 NBT 做差分或分配通用事件对象。管线/线网已有按世界调度的路径不改成逐 BE ticker。

## 2. 工作流不是框架生命周期

标准 `RecipeLine` 沿用 [BasicMachineBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineBlockEntity.java) 的可观察时序，迁移时按同一输入逐 tick 对照：

1. 更新相邻供能开关和本机前置逻辑，开始处理盖板。结构不成立时清工作指示、停止并刷新信号，不执行盖板工作；结构成立时先让自动开关读**上一 tick**完成位，再清除它。关机仍处理应运行的盖板和信号。
2. 依规格处理 TU、按现有节奏轮询主副能源。若作业已完成但出口堵塞，在最低能量判断**之前**重试剩余产出。否则电力不足时按本机恒能策略处理进度，不能全局清空作业。
3. 通过开工门、配方匹配、成本/并行和输入复核后，提交实际消耗，固定该批成本、启动欠费和**仅掷一次**的产物。支付启动费后才推进。产出可部分写入，已写部分立即从待交付量中扣掉。只有剩余为零才发完成通知、清作业；保持原先允许连续开工的条件。按原分支做自动 I/O、耗散、盖板、活动状态、信号与环境检查。
4. 加工缓存是派生值，不是事实来源。库存、工具设置、配方发布或布局变更要使相关缓存失效。计算期间若已失效，旧计划不能覆盖新版本；消费前复核。重载后新作业查新表，已投入的批次保留自身记录，不从下批输入重算成本或重掷结果。

保留 [RecipeProcessor](../../../minecraft/src/main/java/gregtech/engine/machine/RecipeProcessor.java)、[MachineWorkOutputs](../../../minecraft/src/main/java/gregtech/engine/recipe/MachineWorkOutputs.java)、[MachineInventory](../../../minecraft/src/main/java/gregtech/engine/machine/MachineInventory.java) 已验证过的算法边界。逐步用不可变规格、直接库存引用和窄策略替换大段 Host 转发。**作业、待交付清单、启动欠费各有且只有一个保存者**；后两项可分别归作业和能源组件，但清除/取消必须由同一工作流协调，遵守原机器的工具复位规则。

例：一单锁定 5 个产物，首次写入 3 个。卸载前库存增加 3，待交付为 2；重载、断电、重新开放出口时只能再写 2，不能再次消耗输入或触发两次完成。对 3,000,000,000 mB 的罐，`int` 快照上消耗 1000 后，真实剩余应为 2,999,999,000 mB，未参与的罐完全不改。

不把标准作业抽象强加给其他机器。附属燃料机用 [FluidFuelBatch](../../../minecraft/src/main/java/gregtech/engine/recipe/FluidFuelBatch.java) 校验燃料和废气空间，按实收扣发电缓存；[旋转动能引擎](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/KineticRotationEngineBlockEntity.java) 按自身耗散规则排空 RU；聚变按周期发脉冲。三者不能偷偷共用“没人接收就暂停”。

## 3. 从存储到端口

**组件内的可变资源、同机可信调用、对外受限视图是三件不同的事。** 直接字段可协作，外部消费者只拿所需的操作，不拿数组、可写槽表或组件容器。本设计不是给任意模组 Java 代码提供沙箱；它让正常调用路径不会误授权限。

```text
世界面或无面查询 → 真实 BE / 已加载且有效的代理
                 → 当前朝向、方向、结构角色和位置规则
                 → 盖板、闸门、槽/罐、资源过滤与容量
                 → 在同一路径模拟或执行 → 返回实际结果
```

- `TransferMode.SIMULATE / EXECUTE` 用于新接口。模拟不改资源、进度、脏位、随机数或世界，不保留额度；同一初态下与执行给出相同预测。执行重验。物品接口明确返回剩余栈或取出栈；流体注明 mB，内部大罐用 `long`，SDK 的 [AddonFluidStack](../../../api/minecraft/src/main/java/gregtech/api/addon/platform/AddonFluidStack.java) 单次传输量是 `int`。物品栈和带数据的流体不能因适配丢失身份；不能无损表达时拒绝该映射，不能只用流体名重建。
- `HeatHandler` 的 `simulate`、`EnergyBlock` 的 `execute` 语义相反，在边界转换一次。GT 按有符号包大小和包数计费，沿用 [EnergyBlockDefaults](../../../minecraft/src/main/java/gregtech/engine/energy/EnergyBlockDefaults.java) 和 [EnergyGate](../../../core/src/main/java/gregtech/engine/energy/EnergyGate.java) 的拒绝、欠压吞包与抽取规则；设备自行处理过压、损耗和极性。接受包数不等于储量增量。检查负量、零、`Long.MIN_VALUE` 和乘加溢出，不能用 FE 替代 GT 语义。
- 同机多资源提交先做无副作用计划，再核对版本、输入、容量并在禁止同一操作重入的短区间内变更；观察通知放到一致状态之后。面对**外部** handler，模拟成功不代表执行成功，不能假设能撤销邻居写入。先确保本地可保留未获接收的量，按实际回执记账，退回失败留在明确的可保存缓冲或按原机掉落规则处置。中继有访问防环和 `finally` 释放。
- `StructureOutputs` 负责路由与按回执扣量，来源宿主在整个调用期间拒绝被动端口、工具及其缓存视图重入取出。配方机走 `MachinePorts.structureOutput`，大锅炉和大换热器走 `ProcessTanks.pushStructure`，大型储罐保护同一实体罐。基岩钻机和配方机在接收回调中被拆除时，延迟到按回执扣量后才掉落剩余物。
- `null` 是独立的无面查询，不是内部权限。新端口默认拒绝未配置的无面操作；旧单机的无面视图按原契约保留，不能拿它绕开结构过滤。主动输出和外部抽取共用适用的面、角色、过滤与闸门；手持工具、传感、控制、菜单分别按自身规则，不把只读诊断变成运输授权。
- 可缓存绑定宿主和世界面的**活视图**，不可缓存裸库存、转发目标或永久的权限判定。每次操作重验当前实体、加载、成型、朝向与规则；同一部件布局关闭后旧视图拒绝，恢复后同一视图也应恢复。宿主已被替换则旧视图永久拒绝。暴露面/拓扑变更先换规则再失效平台缓存，失效监听可能重入。库存数值、灯光和进度变化不全局失效。
- `runtime.port` 只能守住取得视图的入口，无法拦截调用方以后对任意 Java 接口的调用。标准端口的每个写操作先检查 `PartContext.canMutate()`，再重验该操作的权限；自定义端口也要遵守并测试。它不是对离线解码、客户端渲染或特定配方能否启动的判定。
- 复用 [GTBlockEntity](../../../minecraft/src/bridge/java/gregtech/bridge/blockentity/GTBlockEntity.java) 的 Forge 七槽 `LazyOptional` 与 [NeoContent](../../../minecraft/versions/1.21.1-neoforge/src/main/java/gregtech/platform/neoforge/registry/NeoContent.java) 的按位置失效和注册。后者只遍历本体 `GTBlockEntities.allTypes()` 并检查 `GTBlockEntity`。独立附属自己接原生 provider，不能把加载器类型带入 SDK。

### 多方块和交互

- [StructureTracking](../../../minecraft/src/main/java/gregtech/engine/multiblock/tracking/StructureTracking.java) 仍是成型权威。`StructureLink` 复用增量检查、声明与归属，失效立即关传输，重评成功后再开；不要每 tick 重新扫描。即使成型位没变，匹配单元被替换也要刷新绑定、设计和端口。区块卸载暂停和结构拆毁分别处理。不完整结构可有工具定位，不能因此放行物料。
- [普通部件](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MultiblockPortBlockEntity.java)只代理主控资源，`StructurePorts` 只能在角色范围内收紧权限。[耗能条件部件](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/AddonEnergyPartBlockEntity.java)却有自己的输入缓存、扣费和保存，主控停机不能让它免费。沿用 [StructurePortHandlers](../../../minecraft/src/main/java/gregtech/engine/multiblock/StructurePortHandlers.java) 的按操作解析。
- 龙头和漏斗的权限独立于自动化管道，但缓存的工具视图同样要在每次使用时重验宿主。部件转发控制或工具操作时还要重查归属和成型；[通用扩展器](../../../minecraft/src/main/java/gregtech/content/block/misc/ExtenderBlockEntity.java)按次解析目标并防环。即使主控仍在线，中继自身暂停后也不能再代发控制指令。
- 标准交互按扳手旋转 → 面板/装拆/功能盖板 → 机器工具 → 手持流体容器 → 机器余下交互及菜单短路，只有 `PASS` 才继续。特机在明确位置直接插入 Java 分支。客户端可预测是否接管，消耗物品、改机、开窗只在服务端。控制信号、就绪、运行、活动、完成及显示灯不能折叠成一个布尔值。

## 4. 存档、随物数据、同步分别设计

| 通道 | 内容与所有者 | 示例约束 |
| --- | --- | --- |
| 世界保存 | 旧机由 BE 映射扁平键；SDK 分区由登记的组件和宿主各自保存。完整读取先还原默认值并校验，再统一启用 | 规格决定槽数和容量；旧罐超额内容保留、限制继续灌入，不用客户端或 NBT 提高额定值 |
| 方块随物与掉落 | 每机显式指定随物保留、单独掉落、丢弃或其他原机策略 | 同一份内容不能既带走又掉出。便携罐、模具刻型、ZPM 特例和盖板分别验收 |
| 区块初始及跟踪更新 | 仅显示必需字段，完整快照、差量和显式清空分开 | 省略不等于清空，不将局部更新送入默认 `loadData`。基础机只需盖板/成型等，不能顺带广播库存 |
| 容器与检查 | 菜单观察者按需获槽、进度、流体差量；Jade 和传感器读独立快照 | 不让只读观察触发运算、扣料或掷产物。客户端请求只表达意图，服务端重验目标、身份、距离、权限及范围 |
| 运行时缓存 | 邻居、结构绑定、能力、负查找和监听令牌 | 不存档，不向客户端授权；重新接入后重建 |

**兼容优先于统一格式。** 首轮组件化使用按机型指定的字段映射，不改已发布 NBT。例：焦炉 `ignitionTicks` 映射到 `gt.coke_ignition`；库存映射到 `gt.inventory`、`gt.tanks_inputN`、`gt.tanks_outputN`；作业保留 `gt.progress`、`gt.max_progress`、`gt.pending_outputs` 等；聚变继续读写 `gt.fusion`。保留焦炉旧 `gt.items` 迁移；低温塔使用现行槽罐键，不迁移[重置前格式](../../compatibility/save-and-version.md)。两个写入者认领同一字段应在校验时失败，不做新旧双写。

自动拉液沿用 `gt.pending_fluid_input`：缺键表示空，单笔仍用原生流体复合标签，多笔用同类标签列表。主世界 `gregtech_garbage` 的可选 `RecoveredInputs` 单独保存原生 `Fluid` 身份和 `long Amount`（mB），不改普通 `Fluids`。旧档直接读取，无须迁移；旧版不能识别多笔余量和独立回收记录，降级请还原升级前备份。

全新机型可使用独立区域，示意如下；组件 ID 是完整字符串，不依赖类名、顺序或数组下标：

```text
gt.machine = {
  version: 1,
  body:  { ...机器私有字段... },
  parts: { "demo:feed": { version: 1, data: {...} },
           "demo:water": { version: 1, data: {...} } }
}
```

按根版本和组件版本逐步迁移；缺失的新增可选项用显式默认值。键改名先迁移再解码，冲突拒绝。未知或未来版本、无法恢复的必需资源数据应保留原区并停机告警，禁止以空状态继续加工、覆写存档或自动掉落。恢复依赖或显式迁移后再开机。新格式不保证旧版可读，首次切换前备份，回退用原备份。

SDK 的 `load` 是纯本地恢复，不允许通知邻居、扣费或操作世界。先关闭对外读写、暂停观察通知，再迁移并校验输入树，按登记顺序载入组件，最后载入本机字段并校验组合约束。对 `/data` 等运行中完整重读，先保留上一次有效快照，失败按原快照恢复；初次加载或恢复失败则隔离。只有整机有效才重建派生缓存、重开端口并发一次必要通知。更新既有对象的内部数据，不换掉业务字段持有的组件实例。

分区与旧扁平格式都拒绝在服务端步骤、批处理、通知或状态读写中重读，也拒绝已替换的宿主重读。分区格式可通过 `loadWithResult` 判断应用、拒绝或隔离；已提交后通知失败不回滚，关闭访问并保留异常原因。空的跟踪更新也要写 `gt.tracking` 标记，不能与未初始化的空存档混淆。见 [SDK 契约与恢复步骤](../../addon/contracts.md#自有机器运行时试验)。

不因 Java 拆分类改动网络 ID、菜单 ID、现有包布局或字段尺度。保留 [MultiblockMenuAccess](../../../minecraft/src/main/java/gregtech/engine/inventory/MultiblockMenuAccess.java) 的服务器点击锚点、8 格范围、同一控制器与部件权限复核。新协议若确有需要，另做协议版本与升级方案。共享代码保持 Java 17，客户端类型不出客户端入口。

## 5. 落地顺序与退出条件

1. **先固定行为。** 为代表机器记录旧存档、输入输出、每 tick 进度/能量、状态灯、完成沿、盖板和菜单结果。补上同时覆盖放置、无世界构造、读档、重载及拆卸的测试。先把按 `BasicMachineBlockEntity` / `GTEnergyBlockEntity` 判断的菜单、掉落、Jade、环境等调用点改成等价窄契约。盖板原生托管和 fallback 在 tick、Mixin 拦截、保存、掉落、同步上只能各选一个所有者。
2. **先在主库试验。** 在现有类内嵌入 runtime，先拆库存/罐与面端口、变更合并，随后抽取配方流程。用普通配方机 + 焦炉证明复用，用附属燃料机证明无配方基类也能复用罐和控制。新旧只在独立测试世界对照，同一 BE 不双跑，不保留永久转发壳。
3. **用反例检验自由度。** 迁移蒸馏塔、聚变堆和大坩埚，分别检验执行顺序、完全替换与未成型工作。只有绑定、菜单、掉落和旧档均等价才移除对应旧基类/分支。保留 [配方机](../../../minecraft/src/main/java/gregtech/content/registry/GTBasicMachines.java) 的 `namespace:be_<id>` 与 [燃料机](../../../minecraft/src/main/java/gregtech/content/registry/FuelGeneratorRegistration.java) 将 `/` 替换成 `_` 的不同规则，不能擅自统一。
4. **最后冻结 SDK。** 用独立附属 BE 验证自定义组件、双罐、能力与生命周期；另测老声明式附属不改源码即可工作。首版只加经验证的接入点，不改旧接口抽象方法、SPI 或服务文件，不恢复旧行为机。发布时独立评审源码/二进制兼容、双节点 SDK 和消费者，更新 [API 迁移记录](../../addon/migration.md)。内部类改父类不保证非 SDK 使用者兼容，应列替代入口。

### 当前覆盖与剩余工作

- [MachineBlockEntityTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineBlockEntityTest.java) 检查扁平重读期间的视图关闭和失效回调抛错后的原生移除；[ControllerLifecycleTests](../../../minecraft/src/test/java/gregtech/content/blockentity/machine/ControllerLifecycleTests.java) 用成型结构检查避雷针索引、刷怪抑制场及同实例恢复；[MultiblockPortApiTests](../../../minecraft/src/test/java/gregtech/gametest/MultiblockPortApiTests.java) 检查缓存的中继控制视图。
- [MachineRuntimeStateTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineRuntimeStateTest.java) 和 [MachineRuntimeTests](../../../minecraft/src/test/java/gregtech/gametest/MachineRuntimeTests.java) 覆盖分区迁移、冲突隔离与异常恢复；[RecipeProcessorJobStateTests](../../../minecraft/src/test/java/gregtech/gametest/RecipeProcessorJobStateTests.java) 和 [FluidToolAccessTests](../../../minecraft/src/test/java/gregtech/gametest/FluidToolAccessTests.java) 验证旧焦炉、低温塔及燃料机扁平键与重读。
- [RecipeLineTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/RecipeLineTest.java) 和 [MachineAutoIOTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineAutoIOTest.java) 模拟邻居回调停机与换块；[RecipeDisplayTests](../../../minecraft/src/test/java/gregtech/gametest/RecipeDisplayTests.java) 区分菜单活槽、检查副本与长量流体差量。
- [LargeCrucibleCavityTests](../../../minecraft/src/test/java/gregtech/gametest/LargeCrucibleCavityTests.java) 检查大坩埚未成型时只散热，不加工或接受新物品；[MultiblockDeclarationTests](../../../minecraft/src/test/java/gregtech/gametest/MultiblockDeclarationTests.java) 对比轴出口阻塞时各机的结算。[EnergyNodeCapabilityLifecycleTests](../../../minecraft/src/test/java/gregtech/gametest/EnergyNodeCapabilityLifecycleTests.java) 检查 GT/FE 和端口生命周期。
- 尚需验证真实跨区块离开与回载、远程客户端同步和性能；模拟成型位的工艺测试不能替代完整结构与电网验收。无损通用流体 SDK 与正式发布另行验收。

### 最小验收矩阵（计划，不是测试结果）

| 范围 | 已有测试入口 | 还要证明 |
| --- | --- | --- |
| 装配与宿主生命周期 | [MachineRuntimeTest](../../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineRuntimeTest.java)、[GTBlockEntityCapabilityTest](../../../minecraft/src/test/java/gregtech/bridge/blockentity/GTBlockEntityCapabilityTest.java) | 双罐隔离、键冲突、冻结、失效回调异常时关闭访问、世界索引清理、卸载再挂、过载中途移除、无双 tick、批处理与缓存重入 |
| 配方与存档 | [RecipeProcessorJobStateTests](../../../minecraft/src/test/java/gregtech/gametest/RecipeProcessorJobStateTests.java)、[MachineRecipeExecutionTests](../../../minecraft/src/test/java/gregtech/gametest/MachineRecipeExecutionTests.java) | 旧档往返、缺能和恒能、催化剂、长罐、概率和互斥产物、部分提交后重载、同 tick 续火、未知版本保护 |
| 结构与端口 | [MultiblockDeclarationTests](../../../minecraft/src/test/java/gregtech/gametest/MultiblockDeclarationTests.java)、[MultiblockStructureApiTests](../../../minecraft/src/test/java/gregtech/gametest/MultiblockStructureApiTests.java)、[MultiblockPortApiTests](../../../minecraft/src/test/java/gregtech/gametest/MultiblockPortApiTests.java) | 四向及无面、模拟无副作用、持有同一句柄禁用再恢复、跨区块暂停、条件部件、仅代理不复制、控件和运输分权 |
| 特机与外部 | [EnergyDeviceBehaviorTests](../../../minecraft/src/test/java/gregtech/gametest/EnergyDeviceBehaviorTests.java)、[FilterCoverTests](../../../minecraft/src/test/java/gregtech/gametest/FilterCoverTests.java)、[LargeCrucibleCavityTests](../../../minecraft/src/test/java/gregtech/gametest/LargeCrucibleCavityTests.java) | 塔停机排液一次，聚变 LU 充能/连续反应/堵产物不重发 EU，坩埚未成型散热，GT/FE 分流、盖板不重复、权限和掉落守恒 |

实施阶段按[验证路由](../../development/validation/README.md)执行 API 消费者、双节点编译、JUnit、GameTest 与专服/远程客户端验收。对比迁移前后相同场景的空闲、满载、堵塞机器实例数量、每 tick 时间/分配、能力失效次数、发包量及卸载后残留引用；不以静态代码行数代替性能或行为验证。
