# 机器组件与方块实体 OOP

- 状态：**提议，主库已统一机器宿主，SDK 仍在试验**。2026-12-27，kuzuanpa / Codex，基线 `79823842e`。不替代现行 [SDK 契约](../../addon/README.md)。
- 阅读顺序：[现状与 13 个公开协议](current.md) → 本页的编写方式与 API → [运行契约、迁移和验收](runtime.md)。
- [组件 API 问题记录与修复交接](review.md)：`770880937` 的回调异常复现、宿主查询计数、锁与生命周期评审，以及后续验收条件。
- [第二轮复审与修复交接](review-2.md)：`ff51b3119` 上的 MC-10～20、处理状态、下游 SDK 体验与[新上下文提示词](review-2.md#新上下文提示词)。
- SDK 试验范围：[宿主接入与状态装配](../../../api/minecraft/src/main/java/gregtech/api/platform/machine/MachineRuntime.java)、嵌套变更合并、按面端口、分区迁移与跟踪、物品栈、无附加数据的流体罐。可编译示例与限制见[自有机器运行时](../../addon/contracts.md#自有机器运行时试验)。
- 主库进度：[配方机、发电机、能源转换器、引擎、热机、专用主控和被动端口](runtime.md#当前试点)共用 `MachineDefinition` 和 `MachineBlockEntity`。标准配方机直接构造 `RecipeLine`，聚变堆只跑自己的执行器。实际入口见[主库内部组件](runtime.md#主库内部组件)。
- 下文区分主库写法和设计示意，不是可复制的 SDK 示例。内部基类、工厂与配方线不向附属发布，带附加数据的无损流体 SDK 仍未落地。

**机器就是那个真正放在世界里的 Java 方块实体。** 它拥有组件，决定何时做什么。组件封装可复用的状态、规则和操作，可以拿到真实宿主、调用宿主方法，也可以被宿主像普通字段一样调用。不再创建另一份“机器实体”，不以全局 ECS、事件总线或行为脚本解释器代替 Java 控制流。

判断一个功能该放哪，看它能否独立复用：罐能解释容量、模拟和真实写入；它不该知道聚变堆何时排空。聚变堆知道何时排空；它不该重复实现罐。点火倒计时可以是普通字段，不强制每个数字做成组件。

**组件按作者需要独立选择的行为划分，不按字段或每种操作划分。** 默认把一起配置、一起结算的规则放在同一个入口。配方机给输入组件传主副能源规格、面和停机条件，不用分别装配容量、欠费、轮询和仪表。内部可以有小对象，不要求逐一注册、存档。只有当所有权或结算时机不同才拆开：发电缓存按接收回执扣费，聚变脉冲却与接收量无关。不要在同一个大类里为两者叠加互斥的标志位。

## 编写机器时的三种选择

| 需求 | 作者写什么 | 不需要做什么 |
| --- | --- | --- |
| 只改配方表、壳体、面或参数 | 继续提交 `RecipeMachine` / `FuelGenerator`；宿主用工厂安装标准组合 | 为每个材质、层级、贴图派生 BE |
| 复用主流程，只改开始条件或产物去向 | 在自己的 BE 中组合 `RecipeLine`，传入方法引用、策略或直接在调用前后写代码 | 复制配方、能耗、缓存、自动 I/O 和存档逻辑 |
| 完全不同的过程 | 自己写 `tickServer`，只拿库存、结构、封包、覆盖板等需要的对象 | 继承一个不需要的配方机，再把大半功能 override 成空操作 |

这三种写法共用同一批底层对象。允许真正符合“是一种”的浅继承，例如两种塔共享工艺方法；**不为“有电”“有罐”“是多方块”各加一层父类**。普通组件由 BE 直接构造并持有。需要宿主访问或变更通知就传 `context`，不因复用一个对象而给它分配 ID。

### 标准配方机与焦炉

[基础配方机](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineBlockEntity.java)按是否参与结构跟踪区分单机和结构机。标准作业线与它的供能口一起装配；库存、端口和控制仍归宿主。以下简化示例展示同一份库存如何交给端口和配方线：

```java
inventory = new MachineInventory(recipeMap, spec.parallelLimit(), this::inventoryChanged);
ioPorts = new MachinePorts(
        context, inventory, faceConfig, this::facing, this::acceptsAutomaticInput, this::structureOk, this);
exposeGuardedItems(ioPorts::itemCapability);
exposeGuardedFluids(ioPorts::fluidCapability);

// 标准流程，省略供能、规则和自动输送的构造
line = new RecipeLine(context, spec, inventory, energyPort, activity, rules, limitFluidOutputs, autoTransfer);
```

宿主采样控制后调用 `line.step(...)`。[RecipeLine](../../../minecraft/src/main/java/gregtech/engine/machine/RecipeLine.java) 把同一份规格与库存交给 `RecipeProcessor`，动态开工条件由 `Rules` 提供。作业和能源一起读写，不另存库存或重复结算。

[焦炉](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/CokeOvenControllerBlockEntity.java)把点火倒计时留在 BE，仍写 `gt.coke_ignition`。`recipeStartAllowed` 只追加开工条件，不取代结构、光照、开关等校验，不暂停已开工作业。全部产物交付后、同 tick 尝试下一单前，`onProcessFinished` 续火一次；出口堵塞时不触发。焦炉替换排液路线并关闭物品输出。[蒸馏塔](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/DistillationTowerControllerBlockEntity.java)则在常规处理前分层排液，关闭常规排液路线，停机仍排液。

### 聚变堆：完全接管工作顺序

聚变堆只装结构、存储、端口、控制和覆盖板。`reaction` 是这台机器的私有 Java 状态机，也可直接写成字段和私有方法；**不构造 `RecipeLine` 或标准能源口**。构造时 `dedicatedStep()` 只绑定方法引用，不读取子类字段；服务端仍由宿主运行时调用这一步。以下为流程示意，充能入口是结构上的 LU 端口，不是主控每 tick 虚构的供能。

```java
@Override ServerStep dedicatedStep() {
    return this::tickFusion;
}

private void tickFusion(ServerLevel level) {
    boolean formed = shell.formed();
    panels.begin();
    try {
        boolean allowed = formed && panels.allows(previousActivity());
        clearActivity();
        if (!allowed) {
            reaction.breakContinuity();
            return;
        }
        passive = true;
        if (!reaction.hasJob() && !reserveReaction(level)) return;
        if (reaction.chargeRemaining() > 0) return;
        processing = true;
        if (!reaction.atEnd()) {
            emitPulseToRing(level);  // 沿用本机规则，不把电网背压变成进度门
            reaction.advance();
        }
        if (reaction.atEnd() && reaction.flushRemainder(storage)) {
            reaction.finish();
            completed = true;
            reserveReaction(level);  // 同配方连续运行的免启动逻辑留在本机
        }
    } finally {
        publishActivity();
        panels.end(formed, currentActivity());
    }
}
```

这里的 `finally` 是聚变工艺主动选择的盖板读写时序，不是所有机器都得遵守的框架阶段。`panels.end` 仅成型时跑盖板逻辑，信号则按当前状态刷新；宿主另保证基础清理与变更合并。`reaction` 改动要标记保存，客户端不推进。大坩埚可以直接写 `if (!shell.formed()) { coolWithoutStructure(); return; }`；无盖板、无配方的机器不会被塞进上述任一循环。

## 最小装配 API

### 依赖走字段，分区和端口才需要键

选择接线方式时，先问对象是否需要运行时替它做事：

| 用途 | 写法 | 键的意义 |
| --- | --- | --- |
| 同机协作，包括自己处理旧存档的组件 | 直接 `new` 或调用普通工厂，依赖用构造参数和方法引用 | 无需键，也不提供按键查依赖 |
| SDK 分区存档或跟踪 | `parts.add(key, factory)`，保留返回值；按需实现 `StoredPart`、`TrackedPart` | `PartKey` 标识本机分区，改名要考虑旧档 |
| SDK 对外的受限视图 | `parts.expose(key, provider)`，由 `runtime.port(key, face)` 查询 | `PortKey` 标识公开协议，与私有分区无关 |

- 定义、工厂可共享，实例与缓存归各自的 BE。先构造库存，再把库存传给加工和端口。相互协作可用更小的共享状态或延后调用的方法引用；不要在构造期执行回调。没有隐式排序、自动扫描或运行期反射。
- [PartContext](../../../api/minecraft/src/main/java/gregtech/api/platform/machine/PartContext.java) 的 `owner()` 返回真实 BE。专用行为优先传 `this::canVent`、`this::overheat` 或窄接口。同族约束明确时也可直接传有类型的 `this`，无需继承公共组件基类。
- [MachineParts](../../../api/minecraft/src/main/java/gregtech/api/platform/machine/MachineParts.java) 的两个键空间独立。命名空间 ID 在各自空间内唯一，声明类型用于校验，不按注册顺序覆盖。工厂返回本机的新实例，不能递归装配。`seal` 后不能增删分区或端口；升级件、盖板和动态罐组的变化由原对象管理。
- 每个协议只注册一个按世界面解析的提供者。多个来源由作者显式路由，`null` 面不自动授权。取得视图不等于永久获得权限，见[按操作复验](runtime.md#3-从存储到端口)。

例如 SDK 双罐由运行时保存，机器自带的冷却器只使用水罐。两罐可以是同一类型，不必为了区分用途再派生类：

```java
// FEED、WATER 分别是两个稳定的 PartKey<PlainFluidTank>。
var context = runtime.context();
var parts = runtime.parts();
feed = parts.add(FEED, c -> PlainFluidTank.create(c, 16_000));
water = parts.add(WATER, c -> PlainFluidTank.create(c, 4_000));
cooler = new Cooler(context, water, this::overheat);
parts.expose(FLUID, PlainFluidPort.route(context,
        face -> face == Direction.UP ? feed : face == Direction.NORTH ? water : null,
        face -> face == Direction.DOWN ? feed : null));
```

**多产线不等于多套宿主。** 主库可以分别构造两条 `RecipeLine`，传入独立或共享的库存。每条线必须独占本机的 `MachineEnergyPort`，不能直接共享启动欠费和每 tick 的供能、消散状态。重复绑定在构造时拒绝；需要共用电源时由宿主分别分配预算。宿主注册唯一的面路由，采样一次盖板，按固定或轮转顺序调用 `a.step(...)`、`b.step(...)`，再提交聚合状态。共用输入时后者必须看到前者已提交的变化；不能凭两份模拟结果重复扣料。若轮转位置影响公平性，由机器保存。

### 谁负责生命周期

**接入和卸载属于宿主，不属于每个组件。** 方块实体会离开世界、重新加载或被同位置的新实例替换，外部却可能还持有旧视图。因此 [MachineRuntime](../../../api/minecraft/src/main/java/gregtech/api/platform/machine/MachineRuntime.java) 需要知道本机何时能被访问；普通 Java 对象不需要再经历一轮挂接、退订和调度。

1. SDK 的 `Machines.open(owner, effects)` 与主库直接构造的 `DefaultMachineRuntime` 共用同一实现。构造运行时只保存本地引用，不发布 `this`。构造器建立字段和路由；**最外层工厂**在构造完成后调用 `seal()`，冻结端口与可选的分区版本。无世界预览也走这条路径。父构造器不调子类虚方法，运行后无 `setSpec` 重装。
2. 主库 [MachineBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MachineBlockEntity.java) 持有私有 runtime，向子类提供 `protected final PartContext context`、`parts` 和 `changed(...)`。原生回调转交 `attach()`、`detach(UNLOAD)` 或 `detach(REMOVE)`；需要世界索引的具体机器自行登记和清理。宿主唯一的服务端 ticker 调用 `runtime.serverTick(level, step)`，业务覆写 `tickServer`，显式调用组件，无需 `super.tick`。被动机器不注册 ticker。
3. 旧机成对覆写 `writeMachine/readMachine` 保留扁平键，跟踪更新另走 `writeUpdateTag/readUpdateTag`。选择 SDK 分区时，运行时读写已登记的存档和跟踪对象；宿主实现 `StoredPart` 时独占 `body`。各分区只拿到自己的 `StateReader/StateWriter`。详见[运行契约](runtime.md#当前试点)。
4. 附属可在自己的 BE 内持有 `Machines.open(this, effects)`，无需继承内部桥。宿主实现 `MachineEffects`，接收合并后的保存、库存和跟踪通知，立即失效原生能力缓存。注册、菜单、信号与渲染仍由宿主负责；`expose` 不自动注册加载器能力。原生 NBT 通过 `MachineStates.reader/writer(tag, lookup)` 适配。

### 哪些能力必须由 BE 自己实现

Java 的 `instanceof` 不能因构造了一个字段而改变。对 `MachineControl.Provider`、`EnergyBlock`、`HeatHandler`、传感器、信号、管线、结构等已有调用方，具体类显式选入，直接实现或用**小型默认方法接口**统一转发。以基础配方机的控制入口为例：

```java
@Override
public MachineControl machineControl(Direction side) {
    connect();
    return control.view();
}
```

- 对 GT 能源，外部发送者和接收者仍是 BE。标准转发接口交给组件做面、额定值和裸存取，保留 BE 自己的 `doEnergyInjection/Extraction` 门控恰好一次。内部走 `IEnergyBlock` 的环境/欠压策略；特殊线缆可自行覆写整个传输入口。不要将一个非 BE 组件交给现有网络充当发射者。
- 不能假定接口默认方法总会被调用。双节点的 `ComponentCoverHostMixin` 已给原版 BE 注入 `getCover`、`panels`、`componentItems` 等具体方法，类方法优先。新宿主必须显式覆写相应方法，或让 Mixin 识别并委托原生宿主，不能只加 `WithCovers` 默认方法。
- 对物品、流体、FE 等按能力查询的对象，内部桥经 `runtime.port` 得到受限视图。没有 `expose` 就没有该能力。`PortKey` 不要求全局注册，新增自定义协议还需要明确的 Java 消费入口；不能借它把内部对象全局公开。只需要直接接口的机器无需再把同一功能登记为端口。
- 默认方法若需要 public 访问器，访问器也只能返回受限视图，不能返回组件表或可直接改状态的内部实现。
- 可以有多个成品 BE 类，按**协议集合和行为**选工厂，不按每种材料建类，不靠生成所有接口组合。比如只在结构部件收 LU 的机器不因此在本体自动获得 LU 输入口。迁移旧类时还要检查原有 `instanceof` 对兼容回退的影响。

## 组件库和发布边界

| 可选组合 | 自己持有或负责 | 不负责 |
| --- | --- | --- |
| `ItemStore`、`Tank`、`PacketBuffer`、`HeatBuffer` | 槽/罐/包/热的单一权威、容量、读写、快照和保存 | 是否开工、朝向、渲染 |
| `ItemPorts`、`FluidPorts`、`PacketPorts`、`AutoIO` | 面路由、过滤、按约束搬运 | 另存一份资源、暴露裸存储 |
| `ControlPanel`、`CoverSet`、`ToolSettings` | 启停输入、板槽、工具配置及访问策略 | 猜测机器完成条件、接管 tick |
| `RecipeLine`、`FuelCycle` | 标准作业或燃料批次流程，调用而非复制已有算法 | 垄断机器执行，强制一台只有一条产线 |
| `StructureLink`、`PartProxy` | 接现有跟踪器、绑定与受限代理；匹配变化、成型边沿和布局重载时更新或失效缓存 | 第二个世界扫描器、复制主控库存 |
| 机器自己的类 | 决定装配顺序、调用顺序、特殊状态、交互、对外协议和观察口径 | 再写一份平台适配 |

- **`api/common`** 保留纯数据声明与现有协议。**`api/minecraft`** 试验包 `gregtech.api.platform.machine` 提供装配、驱动、状态读写、可选接口和可消费的标准组件契约。通过既有 [AddonPlatform](../../../api/minecraft/src/main/java/gregtech/api/addon/platform/internal/AddonPlatform.java) 绑定实现，附属只调公开门面。内部 `BasicMachineSpec`、`RecipeProcessor`、`GTFluidHandler`、`FluidAmount`、`TrackedMultiblock` 不进入 SDK。主库使用的具体组合包不必一开始全部承诺给附属。
- 试验 SDK 提供 `PlainFluidPort.fill(AddonFluidStack, TransferMode)` 和 `drain(int, TransferMode)`，限无附加数据的流体、单次 `int` mB。遇到带数据的流体，在修改前拒绝，不能悄悄去掉标记。通用端口必须保留完整身份和 `long` 数量，见[内部流体值](../../../minecraft/src/main/java/gregtech/engine/fluid/FluidAmount.java)；在无损 SDK 契约落地前不将简化口充当通用口。
- **`core`** 保留纯运算。**共享 `engine`** 实现 runtime、存储、端口与流程；**`content`** 提供实际规格、机器及工厂。[MachineDefinition](../../../minecraft/src/main/java/gregtech/content/multiblock/MachineDefinition.java) 绑定规格、BE ID、实体类、工厂、服务端 ticker 和可选 `ControllerBinding`，方块 ID 沿用 `ControllerDeclaration`，没有平行注册表。声明式机器和引擎由 `definition.create(type, pos, state)` 注入规格并冻结；方块自带规格的机器由 `fixed` 包装注册工厂，专用多方块沿用原注册入口并由 `finish` 冻结。被动机器不绑定 ticker。跨版本差异仍归 [bridge 和节点](../../architecture/stonecutter/design.md)。
- **不增加一个可以给任意第三方 BE 注入 tick 的 SPI。** 跨模组合作可通过机器作者公开的窄策略接口、组件库或明确开放的装配函数完成。只需互操作的附属连 runtime 都不用装。SDK 正式发布前，应有一个只依赖两个 API JAR 的自有 BE 消费者证明这些候选接口可独立使用。

与“继续加模板基类”相比，代价是要显式写几行装配和转发；与“所有组件自行订阅事件”相比，代价是作者要明确调用顺序。换来的是可单步跟踪的 Java 控制流、清晰的状态所有者，以及可以只替换一段行为而不影响全部机器的边界。
