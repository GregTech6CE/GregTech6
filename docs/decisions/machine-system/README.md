# 机器组件与方块实体 OOP

- 状态：**提议，主库已统一机器宿主，SDK 仍在试验**。2026-12-27，kuzuanpa / Codex，基线 `79823842e`。不替代现行 [SDK 契约](../../addon/README.md)。
- 阅读顺序：[现状与 13 个公开协议](current.md) → 本页的编写方式与 API → [运行契约、迁移和验收](runtime.md)。
- SDK 试验范围：[装配与生命周期](../../../api/minecraft/src/main/java/gregtech/api/platform/machine/MachineRuntime.java)、嵌套变更合并、按面端口、分区迁移与跟踪、物品栈、无附加数据的流体罐。可编译示例与限制见[自有机器运行时](../../addon/contracts.md#自有机器运行时试验)。
- 主库进度：[配方机、发电机、能源转换器、引擎、热机、专用主控和被动端口](runtime.md#当前试点)共用 `MachineDefinition` 和 `MachineBlockEntity`。标准配方流程由 `RecipeLine.installProcess` 装配，聚变堆只跑自己的执行器。实际入口见[主库内部组件](runtime.md#主库内部组件)。
- 下文展示设计方向，不是可复制的 SDK 示例。整线便捷入口 `RecipeLine.install` 与无损带数据流体 SDK 仍未落地；内部基类与工厂不向附属发布。

**机器就是那个真正放在世界里的 Java 方块实体。** 它拥有组件，决定何时做什么。组件封装可复用的状态、规则和操作，可以拿到真实宿主、调用宿主方法，也可以被宿主像普通字段一样调用。不再创建另一份“机器实体”，不以全局 ECS、事件总线或行为脚本解释器代替 Java 控制流。

判断一个功能该放哪，看它能否独立复用：罐能解释容量、模拟和真实写入；它不该知道聚变堆何时排空。聚变堆知道何时排空；它不该重复实现罐。点火倒计时可以是普通字段，不强制每个数字做成组件。

**组件按作者需要独立选择的行为划分，不按字段或每种操作划分。** 默认把一起配置、一起结算的规则放在同一个入口。配方机给输入组件传主副能源规格、面和停机条件，不用分别装配容量、欠费、轮询和仪表。内部可以有小对象，不要求逐一注册、存档。只有当所有权或结算时机不同才拆开：发电缓存按接收回执扣费，聚变脉冲却与接收量无关。不要在同一个大类里为两者叠加互斥的标志位。

## 编写机器时的三种选择

| 需求 | 作者写什么 | 不需要做什么 |
| --- | --- | --- |
| 只改配方表、壳体、面或参数 | 继续提交 `RecipeMachine` / `FuelGenerator`；宿主用工厂安装标准组合 | 为每个材质、层级、贴图派生 BE |
| 复用主流程，只改开始条件或产物去向 | 在自己的 BE 中组合 `RecipeLine`，传入方法引用、策略或直接在调用前后写代码 | 复制配方、能耗、缓存、自动 I/O 和存档逻辑 |
| 完全不同的过程 | 自己写 `tickServer`，只拿库存、结构、封包、覆盖板等需要的对象 | 继承一个不需要的配方机，再把大半功能 override 成空操作 |

这三种写法共用同一批底层对象。允许真正符合“是一种”的浅继承，例如两种塔共享工艺方法；**不为“有电”“有罐”“是多方块”各加一层父类**。单纯的值对象、算法或一次性辅助函数不必登记到组件表。

### 标准配方机与焦炉

`RecipeLine` 是可选的普通 Java 组合对象，内部复用现有 `RecipeProcessor` 等实现。当前[基础配方机](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/BasicMachineBlockEntity.java)在构造器中安装库存、端口、供能与控制，把直接引用交给 `installProcess`，在采样控制后调用 `line.step(...)`。它显式选择单机、结构机或专用工艺，不靠 `instanceof` 猜测。目标是将标准组合进一步简化为 `RecipeLine.install(parts, spec, RecipeOptions.standard())`，不存第二份库存或复制子组件存档。

焦炉写法如下。特殊逻辑和字段仍在 BE；`CokeOutlets` 只是已有输出策略的候选封装。`WithStructure` 是宿主内部可选接口，向现有结构跟踪协议转发，不是另一层机器父类。

```java
final class CokeOven extends MachineBlockEntity implements WithStructure {
    private final StructureLink shell;
    private final RecipeLine line;
    private int ignitionTicks;

    CokeOven(BlockEntityType<?> type, BlockPos pos, BlockState state, CokeSpec spec) {
        super(type, pos, state);
        shell = parts.add(SHELL, c -> new StructureLink(c, spec.layout()));
        line = RecipeLine.install(parts, spec.recipe(), RecipeOptions.standard()
                .structure(shell)
                .startWhen(() -> ignitionTicks > 0)
                .onFinished(this::ignite)
                .fluidOutput(new CokeOutlets(shell))
                .itemOutput(ItemOutput.NONE));
    }

    @Override public StructureLink structure() { return shell; }

    @Override protected void tickServer(ServerLevel level) {
        if (ignitionTicks > 0) {
            ignitionTicks--;
            changed(Change.SAVE);
        }
        line.tick(level);
    }

    private void ignite() { // 服务端点火交互也调用它
        ignitionTicks = IGNITION_TICKS;
        changed(Change.SAVE);
    }

    @Override protected void saveMachine(StateWriter out) {
        out.putInt("ignition", ignitionTicks);
    }

    @Override protected void loadMachine(StateReader in) {
        ignitionTicks = in.boundedInt("ignition", 0, IGNITION_TICKS, 0);
    }
}
```

`startWhen` 只**追加**开工条件，不取代结构、光照、开关等原有校验，不暂停已开工作业。`onFinished` 在全部产物提交后、同 tick 尝试下一单之前恰好一次，故能续火；被堵住时不触发。无限输出罐容量由 `CokeSpec` 给出。若改成蒸馏塔，在 `line.tick` 前显式调用分层排液并关闭常规排液，停机仍排液，不必覆写空方法。

### 聚变堆：完全接管工作顺序

聚变堆只装结构、存储、端口、控制和覆盖板。`reaction` 是这台机器的私有 Java 状态机，也可直接写成字段和私有方法；**没有安装 `RecipeLine`**。以下为关键流程，充能入口是结构上的 LU 端口，不是主控每 tick 虚构的供能。

```java
@Override protected void tickServer(ServerLevel level) {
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

### 实例有名字，调用走字段

```java
record PartKey<P>(String id, Class<P> type) {}
record PortKey<A>(String id, Class<A> type) {}

interface MachineParts {
    <P> P add(PartKey<P> key, Function<PartContext, P> create);
    <P> P require(PartKey<P> key);
    <P> Optional<P> find(PartKey<P> key);
    <A> void expose(PortKey<A> key, SidedPort<A> provider);
}

interface PartContext {
    BlockEntity owner();
    boolean canMutate();         // 当前实例已接入、可用，且在逻辑服务端线程
    void changed(Change change);
    void invalidatePorts();       // 对外形状改变；普通数值变动不要调用
}

interface SidedPort<A> {
    @Nullable A view(@Nullable Direction worldFace);
}

enum Change { SAVE, INVENTORY, TRACKING, MENU, SIGNAL }
```

- **每个 BE 拥有一个装配表**，定义和工厂可共享，实例与缓存不可共享。`PartKey` 的命名空间 ID 在该 BE 内唯一且稳定，`Class<P>` 校验返回类型，不是查找键；禁止同 ID 异类型、重复、空结果、错类型和冻结后安装。`find` 仅对真正缺失返回空。错误带机器 ID、键、预期/实际类型和装配阶段，不按先后覆盖。
- **依赖通常就是构造参数。** 先构造库存，再把库存传给加工和端口。组合包需要从装配表取依赖时，`require` 只读已安装对象，缺失/前向引用立即失败，禁止工厂内递归装配。相互协作通过更小的共享状态或延后调用的方法引用表达；不在构造期执行回调。没有隐式依赖排序、自动扫描或运行期反射。
- `owner()` 返回真实 BE，不是功能受限的影子世界。需要专用行为时优先传 `this::canVent`、`this::overheat` 或窄接口；确有同族约束可直接传有类型的 `this`，不把强转和几十个 Host 方法散回通用组件。组件也可以是任意自定义类，无需继承公共组件基类。
- `PartKey` 是私有装配与持久化身份，`PortKey` 是本机愿意暴露的**协议**，两者不互推。外人不能凭 ID 查可写组件。`expose` 每协议只能注册一个按面解析器；多个同类组件由作者显式路由或组合，不能“第一个获胜”。`port` 对未暴露的协议返回空，键类型冲突则报错。原版/GT 接口身份另见下节。
- 组件拓扑在构造后冻结，不意味着功能固定。可拆装升级件、可更换盖板、动态罐组由一个稳定组件管理内部槽和规则；需要扩缩容量时先定义资源保留/拒绝策略。多条产线可为每组分配独立键前缀，由主循环显式调用，不设全局“唯一处理器”。

例如同类双罐和一条局部自定义规则：

```java
private static final PartKey<Tank> FEED = new PartKey<>("demo:feed", Tank.class);
private static final PartKey<Tank> WATER = new PartKey<>("demo:water", Tank.class);

// 具体 BE 构造器内；两个 Tank 是普通 final 字段
feed  = parts.add(FEED,  c -> new Tank(c, 16_000));
water = parts.add(WATER, c -> new Tank(c,  4_000));
cooler = parts.add(COOLER, c -> new Cooler(c, water, this::overheat));
parts.expose(FLUID, FluidPorts.route(feed, water, this::currentFaces));
```

`Cooler` 不需要懂得查询世界上的机器类型，也不需要知道输出罐。装配顺序只决定依赖是否已经就绪，不决定 `cooler.cool()` 在工作前还是工作后执行。

**多产线不等于多套宿主。** 标准 `install` 是单线便捷写法；可拆开使用 `RecipeLine.installProcess(parts, prefix, storage, power, rules)`，它只装本线作业，不安装端口、控制、盖板或 ticker。双线机显式给 A/B 传独立或共享的存储、预算，自己注册唯一的面路由，做一次盖板采样，按固定或轮转顺序调用 `a.step(...)`、`b.step(...)`，再把聚合状态提交一次。共用输入时后者必须看到前者已提交的变化；不能凭两份模拟结果重复扣料。若轮转位置影响公平性，由机器保存。

### 谁负责生命周期

平台 SDK 提供可嵌入的 `MachineRuntime`，主模组内部的 [MachineBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MachineBlockEntity.java) 继承 `GTBlockEntity`。两者共用同一实现，不给所有 `GTBlockEntity` 分配容器。下面是宿主需要接线的逻辑签名，非第二套原生生命周期：

```java
interface MachineRuntime {
    MachineParts parts();
    void seal();
    void seal(List<MachineMigration> migrations); // 可选的逐版组件改名，实际为默认方法
    void attach();
    void detach(DetachReason reason);
    void serverTick(ServerLevel level, ServerStep step);
    <A> @Nullable A port(PortKey<A> key, @Nullable Direction face);
    void save(StateWriter out);
    void load(StateReader in);
    void writeTracking(StateWriter out);
    void readTracking(StateReader in);
}

interface MachineEffects {
    void flushChanges(Set<Change> changes);
    void invalidatePorts();
}

interface ServerStep { void run(ServerLevel level); }
interface StoredPart { void save(StateWriter out); void load(StateReader in); }
interface LinkedPart { void attach(); void detach(DetachReason reason); }
interface TrackedPart { void writeTracking(StateWriter out); void readTracking(StateReader in); }
```

1. `Machines.open(owner, effects)` 创建空 runtime，只保存本地引用，不发布 `this`。构造器装配；**最外层工厂**在构造完成后调用 `seal()`。它校验键、端口和声明角色，预先整理各可选接口的有序列表。无世界预览也走这条路径。父构造器不调子类虚方法，运行后无 `setSpec` 重装。
2. 内置便利基类持有私有 runtime、`protected final MachineParts parts` 和 `changed(...)`。绑定到方块的唯一 ticker 进入不可覆写的分发器，调用 `runtime.serverTick(level, this::tickServer)`，回调预先绑定。业务只覆写 `protected void tickServer(ServerLevel)`；不用 `super.tick`，组件不被自动 tick。被动机器不注册 ticker。
3. 内置基类在现有桥的保存、读取、同步、能力查询和卸载路径做一次转发。默认由 runtime 保存 `StoredPart` 组件；宿主实现同一接口时独占 `body`。旧机成对覆写 `writeMachine/readMachine` 保留扁平键，跟踪更新另走 `writeUpdateTag/readUpdateTag`。未实现任何角色接口的对象只在显式调用时做事。`StateReader/Writer` 限定到本机或单个组件，不提供其他组件的根标签。
4. 附属若已有别的父类，仍可在自己的 BE 中持有 `Machines.open(this, effects)`，工厂封装 `seal`，把相同入口转交 runtime，自行对接注册、节点原生能力、NBT、菜单和渲染。`MachineEffects` 由宿主实现：负责合并后的存档/比较器/观看者通知和即时失效原生能力缓存；内部基类已接好，附属按自己的缓存与菜单实现。自己的字段可照旧保存。**不要求附属继承内部桥，也不声称安装组件就会自动注册加载器能力。** SDK 可提供 `MachineStates.reader/writer(tag, lookup)` 工厂，`lookup` 在 Forge 1.20.1 可空。

### 哪些能力必须由 BE 自己实现

Java 的 `instanceof` 不能在安装组件后改变。对 `MachineControl.Provider`、`EnergyBlock`、`HeatHandler`、传感器、信号、管线、结构等已有调用方，具体类显式选入，直接实现或用**小型默认方法接口**统一转发。以控制为例：

```java
interface WithControl extends MachineControl.Provider {
    ControlPanel controls();

    @Override default @Nullable MachineControl machineControl(Direction side) {
        return controls().view(side);
    }
}
```

- 对 GT 能源，外部发送者和接收者仍是 BE。标准转发接口交给组件做面、额定值和裸存取，保留 BE 自己的 `doEnergyInjection/Extraction` 门控恰好一次。内部走 `IEnergyBlock` 的环境/欠压策略；特殊线缆可自行覆写整个传输入口。不要将一个非 BE 组件交给现有网络充当发射者。
- 不能假定接口默认方法总会被调用。双节点的 `ComponentCoverHostMixin` 已给原版 BE 注入 `getCover`、`panels`、`componentItems` 等具体方法，类方法优先。新宿主必须显式覆写相应方法，或让 Mixin 识别并委托原生宿主，不能只加 `WithCovers` 默认方法。
- 对物品、流体、FE 等按能力查询的对象，内部桥经 `runtime.port` 得到受限视图。没有 `expose` 就没有该能力。`PortKey` 不要求全局注册，新增自定义协议还需要明确的 Java 消费入口；不能借它把内部对象全局公开。只需要直接接口的机器无需再把同一功能登记为端口。
- 接口默认方法需要 public 访问器，故 `ControlPanel` 等返回类型只提供受限接口，不返回组件表或可直接改状态的内部实现。不想公开额外访问器时，BE 直接覆写 `machineControl`，从私有字段取视图即可。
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
