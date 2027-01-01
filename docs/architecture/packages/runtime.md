# 游戏运行时：装配、展示与接入

这里说明领域代码之外的横向包，以及 Block/BlockEntity 与规则层的连接。入口位于共享 [minecraft/gregtech](../../../minecraft/src/main/java/gregtech)及两个版本节点；core 另有少量纯契约和工具。

## 生命周期与横向包

| 包/入口 | 应当承担 | 不能成为 |
| --- | --- | --- |
| `gregtech.GregTechConfig` | 配置规格（经 `ConfigSpecBridge` 与加载器解耦）、目录准备与参数访问 | 动态修改注册表的通用入口 |
| Forge 的 `gregtech.GregTech` | 通过 `ModBus.of(...)` 将模组事件总线与 `ForgeContent` 传给共享启动入口 | 具体机器每 tick 的执行器 |
| NeoForge 的 `platform.neoforge.GregTechNeoForge` | 通过 `ModBus.of(...)` 将模组事件总线与 `NeoContent` 传给共享启动入口 | 从共享代码直接调用的跨平台门面 |
| `bootstrap` | `GregTechBootstrap` 决定共享顺序，`PlatformBootstrap` 定义平台操作，core 的 `InitializationStep` 描述初始化步骤 | 供附属调用的加载器专用 API |
| `bootstrap.ContentRegistration` | 共享内容家族的固定顺序与平台专属 hook | 直接持有加载器注册类型 |
| `bootstrap.content` | 共享内容初始化装配，如 `BlockBootstrap`、`FluidBootstrap`（流体、世界流体方块与流体展示物品统一注册） | 新的内容目录副本 |
| `bootstrap.registration` | 创造栏装配及原始内容分类顺序 | 在任意时刻可重复调用的注册工具 |
| `client` | 模型、渲染、颜色、tooltip、预览及客户端同步消费 | 服务端规则与权威库存状态 |
| `client.gui` | Screen、控件，以及既有 Menu、Slot 和转移逻辑 | 直接批准客户端请求的业务控制器 |
| `network` | 共享同步包定义、编解码与 `PacketTransport` SPI；节点侧由 `platform.forge.network.GTPackets` / `platform.neoforge.network.MachinePayloads` 负责通道注册与发送 | 绕过服务端权限的命令入口 |
| `event` | 原生事件订阅、筛选和转发（由 `EventRegistrar` 经 `EventBusBridge` 统一注册） | 与事件无关的大段领域算法 |
| `mixin` | 必要的原版/外部行为注入与访问器（共享根类桥接 Mixin 独立位于 `bridge.mixin` 与 `gregtech-bridge.mixins.json`，准入与注入红线见[Mixin 准入与兼容规范](../mixin/README.md)） | 有原生 API 时仍优先采用的替代方案 |
| `compat.common` | 可选集成共用的展示/接入辅助 | 令所有第三方类在基础启动时加载的集中入口 |
| `compat.dynamic` | 零查看器依赖的动态配方查看器中立层（公共底座及互不依赖的 `.crafting` / `.machine` 双子域） | 引入 EMI/JEI/客户端类或反向依赖 `MaterialAtlas` |
| `compat.jei`、`compat.emi` | 两类配方查看器的分类、展示、材料图鉴、矿脉图鉴与可用配方 | 决定服务端真实配方是否存在的来源 |
| `compat.guideme` | 可选 GuideME 引导手册注册（`GuideMeBridge` 零第三方 import 隔离）、`<gt6ce:MultiblockScene>` 3D 交互场景、分组可视化合金配方卡片 `<gt6ce:AlloyList>` 及行内图标/名称/悬停提示 `<gt6ce:ItemLabel>` 标签 | 强制依赖 GuideME 或引入 Mixin / 内部反射 |
| `compat.jade` | 机器与方块状态的服务端数据采集、客户端展示 | 无权限访问内部状态的通道 |
| `compat.kubejs` | 共享 KubeJS 启动事件与机器声明贡献器（`minecraft/src/main`），以及双节点原生 KubeJS 插件、事件和配方 schema 适配（`versions/<node>`） | core 对 KubeJS 的直接依赖 |
| `util` | core 的格式化与缓存；游戏层的掉落、放置和物料等既有工具 | 新领域业务的默认堆放处 |

## 装配顺序

两端构造器都通过 `ModBus.of(...)` 调用 `GregTechBootstrap.start`。它先绑定模组查询、平台服务和加载器服务（含各节点 `PlatformBootstrap#bind` 绑定的 `PacketTransport` 与配置规格），再准备标签、材料前缀、机器与燃料配方表。`MaterialPrefixes.bootstrap()` 按声明顺序发布内置物品和方块前缀。此前查询目录或写入附属前缀会报告缺少 DATA 步骤。独立工具也应先发布前缀，再调用 `GTMaterialRegistry.init()`。材料入口在收集附属声明前绑定 `AddonCoreServices`。

材料就绪后，`ContentRegistration.bootstrap` 按家族排队，`GTRecipeSerializers.queue()` 统一排队自定义成分、配方类型与配方序列化器。`GregTechBootstrap.submit` 负责挂接注册器和监听器。原生对象要等对应注册事件执行后才能使用。

并行的 `commonSetup` 先绑定原版与模组物品成分，再发布材料形态、加载机器配方并派发[附属回调](../../addon/README.md#显式注册gregtechaddon)。回调返回后仍会检查输出所有权、解析结构方块并校验多方块。发射器和花盆交互由该事件的 `enqueueWork` 执行。四条延后离心配方保留在 `FMLLoadCompleteEvent.enqueueWork` 中。

服务端启动、标签更新和数据包同步都通过 `RecipePublication` 发布配方。仅登录同步且配方表未变时复用结果；若同一张表收到标签更新，则用保留的原始输入重建，不能以上次已删行、已加炉桥的结果作为新输入。机器配方覆盖失败后，登录同步沿用恢复后的基线，下一次服务端标签更新再尝试覆盖。停服时 `MachineRecipeLifecycle` 主动移除该服务器的记录。

`SetupOnce` 之类控制的是执行次数，不是所有初始化天然可交换的证明；静态字段首次访问也可能触发加载。重构时核对材料、前缀、流体、物品、机器和配方的依赖链。

## 内容注册

`bootstrap.ContentRegistration` 依次排队注册物品、方块（含共享流体 `FluidBootstrap`、`GTSpecialOreBlocks`、`GTPlants`、`GTBlackSands`、`GTGrassSoils` 与 `GTPanels`）、机器、共享剩余图标方块（`GTRemainingIconBlocks`）、平台 `remainingBlocks` 钩子、附属多方块部件、菜单和创造栏。在具名方块、机器与 `GTRemainingIconBlocks` 完成后，平台 `remainingBlocks` 供单节点迁移对象接入（Forge 在此注册旧矿石迁移 `OreBlockEntity`）。

共享物品与方块家族通过 `ContentRegistrar` 排队，通常提供 `register(ContentRegistrar)` 入口，通过 `RegisteredItem`、`RegisteredBlock` 或 `RegisteredBlockEntity` 句柄取结果。`ContentRegistrar.shared()` 将内置命名空间映射到 `GTItems.ITEMS`、`GTBlocks.BLOCKS` 与 `GTBlocks.BLOCK_ITEMS`，附属命名空间使用独立的注册表。附属方块实体通过 `GTBlockEntities.entities(namespace)` 排队。

菜单声明由 `GTMenuTypes.registerAll()` 排队。`GregTechBootstrap.submit` 统一挂接流体、物品、方块、方块实体、菜单、护甲材质、创造栏、声音、投射物、世界生成与配方序列化器（`GTRecipeSerializers`）注册器，再调用平台的 `submit(ModBus)`。NeoForge 的 `NeoContent.submit` 分别挂接附魔效果类型、`GTFluidComponents`、`MachinePayloads.register` 和 `NeoContent.capabilities`，后者遍历 `GTBlockEntities.allTypes()` 为全部 `GTBlockEntity` 统一注册物品/流体/能量块能力，并调用 `FluidCapabilities.register` 登记物品流体能力。

共享注册表（`GTBlockEntities`、`GTFluids`）与节点物品能力适配器（如 `FluidCapabilities`）可以使用平台注册类型。共享内容家族通过 `ContentRegistrar` 注册，不能直接写 `GTBlocks` 或 `GTItems`。黑砂、特殊矿石和荧光睡莲的物品成分统一由 `MaterialItemCompositions.registerCommon` 登记。

新增内容家族时：

1. 在定义层（`core` 或共享 `minecraft/src`）提供数据与工厂；
2. 家族类实现唯一的共享注册入口，只使用 `ContentRegistrar`；
3. 把入口加到 `ContentRegistration` 的对应阶段；单节点迁移对象在具名方块与共享剩余图标方块之后接入 `remainingBlocks`。
4. 确实需要新的注册对象类型（方块实体、Menu、能力等）时，只扩展平台适配层，不复制共享顺序；共享 BE 类型优先用 `ContentRegistrar.blockEntity` 排队，节点专属 BE 类型留在节点类。

## 世界对象如何接规则

Block 处理放置、形状和交互分发；BlockEntity 保存实例状态、执行 tick、持久化和邻接连接。将可独立表达的材料/耗能/配方规则交给 engine，将设备参数交给 content 定义，再将需要展示的状态同步到客户端。现有具体类可能承担更多历史职责，修改时逐步收敛。

持久数据与网络展示数据分别考虑：变更 NBT/数据组件要检查读旧数据、缺字段、范围与版本差异；包协议的检查项见下方验收。

## 运输网络的快照与调度

`ItemPipeNetwork`/`ItemPipeNetworks`、`ElectricNetwork`/`ElectricNetworks` 与 `FluidPipeTickPhases` 共用一套骨架：

- 组件快照按“双向连接 + `hasChunkAt` + `isRemoved`”建立；成员共享一个 `Membership`，`invalidate()` 为 O(1)，下一次需要时重建。
- 每 level 一个 `State`（`WeakHashMap`）加 `LevelTickEvent`；这些方块实体不注册逐方块 ticker。
- 快照记录 chunk liveness，遍历或投递前按 chunk 检查一次；chunk 消失即整体失效。
- 生命周期挂点固定：`onLoad` → `joined`，`setRemoved`/`onChunkUnloaded` → `left`，连接位变化 → `invalidate`/唤醒。

电网的 `lastWattage`、`transferredAmperes` 与烧毁冷却按 level tick 窗口惰性推导，读取时计算且不持久化；烧毁由 `ElectricNetworks` 的每 tick 队列执行。流体管道空闲调度只决定是否执行 `serverTick`，保留 `FluidPipeTickPhases` 的 `PENDING` 顺序与两相位。新增放置、破坏、扳手、覆盖板或区块加载路径时，必须接到对应的失效或唤醒钩子；漏接会表现为陈旧投递或休眠管道不分配。

## 客户端与可选集成

公用入口不能在专用服务端加载 `net.minecraft.client` 类型。模型、Screen 和渲染初始化要沿已有客户端入口接入；不要把视觉修正顺手改成服务端规则。

双端使用的 `BasicMachineContainerMenu`、`MachineMenuTransfers`、`SlotInput` 位于 `engine.inventory.menu`，与客户端 Screen 分离。配方机菜单通过 `MachineMenuHost` 访问库存，操作由服务端校验。Jade 的 `BasicMachineJadeProvider` 仅在 `MachineBlockEntity` 上注册服务端回调，覆盖标准配方机、聚变堆和结构部件。部件只沿已有绑定查主控；通过 `MachineInspection` 取快照，不用菜单的可写槽处理器。

GUI 模板、碎片图标与 JEI/EMI 的布局接入见 [GUI 模板指南](../../development/gui-templates.md)，平台差异见[平台包](platforms.md)。

第三方集成沿配置与现有入口条件加载，`compileOnly` 只说明编译依赖形态，不能保证类加载安全。

配方查看器（EMI / JEI）默认仅允许调用公开 API 制品，严禁内部实现类反射、`@Overwrite`/`@Redirect`、触碰 `EmiRecipes$Manager` 等后台索引热路径或劫持原版 `CraftingMenu` 转移器；一般能力缺失优先通过提升最低支持版本下界与调整自身数据结构解决。

**唯一受控例外**：鉴于 EMI 上游尚未提供等价于 JEI `IRecipeManagerPlugin` 的动态查询焦点 API（`emilyploszaj/emi#652`），参照社区通行做法（`StarT-Core`、`emi-discovery`、`Reliable-EMI`），允许在客户端保留**唯一**条件加载的 fail-safe 展示层 Mixin `EmiFocusHookMixin`，对公开类 `dev.emi.emi.api.EmiApi#pruneSources` / `pruneUses` 做非侵入式 `@Inject(at = @At("RETURN"), cancellable = true, require = 0)` 探测。该例外必须同时满足：`@Pseudo`、`remap = false`、`require = 0`、由 `GTMixinConfigPlugin` 在仅检测到 `emi` 模组时启用、受客户端配置开关 `compat.emi_focus_lookup`（默认 `true`）控制，并在未命中、关闭或异常时静默回退至静态摘要与既有优先级。除上述唯一焦点钩子外，**未经专项 PR 评审严禁新增任何其他 EMI/JEI 钩子、Mixin 或内部反射**。动态配方查看器的完整四层架构、中立层契约与新增家族接入清单见[动态配方查看器框架](../dynamic-recipe-viewers.md)。

## 材料形态同步与查看器刷新

`OnDatapackSyncEvent` 在服务端配方发布后、原版配方同步前，通过[主通道](../../compatibility/save-and-version.md#3-加载器协议与配置下界)发送 `PacketSyncMaterialForms`。每次以完整的本代数据包裁决替换上一代：传递可读代次、是否处于降级基线、物品 ID 与绑定值或排除；零条也发包。名称及 ID 上限 256 个 ASCII 字符、每物品最多 32 个角色，最多每 48 个物品分一包。接收时检查批次偏移、总量、重复键和角色类型，所有批次到齐才应用。客户端不解析服务端数据包文件，也不传输栈提取器。

远程连接按下表在客户端主线程的最后一个 `HIGHEST` 事件应用一次，先装入本代裁决再构建本地材料、配方和提示索引。服务端降级时客户端也采用安全基线。只接受当前连接的递增代次；断线清理未完成批次和远程索引，不把旧世界的代次带给新服务器。集成服客户端复用服务端静态表，不二次发布。

| 场景 | 形态同步包之后的原版事件 | GT 查看器处理 |
| --- | --- | --- |
| Forge 登录 | 配方 → 标签 | JEI 可能先注册分类，等待标签后用公开 `IRecipeManager.addRecipes` 注册材料与机器页 |
| NeoForge 登录 | 当前标签 → 配方 | 配置期可能跨越一次重载，远端登录在形态包后补发本代标签，配方事件才完成发布 |
| 两端重载 | 标签 → 配方 | 在配方事件完成发布 |

### 查看器的失败恢复

独立客户端的机器配方 overlay 失败后，`MachineRecipeClient` 在 `HIGHEST` 优先级同步恢复到基线（早于 EMI 原生 `NORMAL` 监听器的重载触发），EMI 仅依靠原生重载流程重新枚举配方，不反射调用内部重载器；JEI 在客户端队列通过公开 `IRecipeManager` 更新已注册的机器配方集合。需要在 JEI-only、EMI-only 与双装的远程客户端分别验证失败路径。

进入世界或重载数据包时，服务端在 `OnDatapackSyncEvent` 阶段通过 `PacketSyncOreGeneration` 与 `PacketSyncStructureLayouts` 同批下发矿脉摘要与多方块结构布局。`OreGenerationSummary` 保存快照；客户端 `StructureLayoutClient` 更新后会令 `ControllerStructureLayouts` 失效，供 GuideME 的 `LytMultiblockScene` 轮询重建；单装 JEI 时由 `RecipeViewerRefresh` 经公开 `IRecipeManager` 刷新矿物图鉴页面。

## 验收

- 初始化改动核对[装配顺序](#装配顺序)与[内容注册](#内容注册)，包括静态字段首次访问引起的加载。
- 客户端隔离按[上述边界](#客户端与可选集成)检查，区分 Screen 与双端 Menu/Slot。
- 客户端只负责展示与交互入口；真实槽位、库存、权限与配方由服务端 Menu 和服务端状态决定。修改 GUI 模板后先做静态预览，再在客户端与专用服务端分别确认。
- 网络包检查方向、解码上限、执行线程、目标实体有效性与请求者权限；Mixin 按[Mixin 准入与兼容规范](../mixin/README.md)与[白名单台账](../mixin/whitelist.md)检查两个节点的配置、注入器类型、目标签名、插件门控与未命中行为。
- 可选集成沿配置与现有入口条件加载；分别验证未安装目标模组与安装匹配版本。
- 配方查看器（EMI / JEI）仅允许调用公开 API 制品，严禁内部实现类反射与非受控钩子；唯一允许的受控例外为条件加载的 fail-safe 展示层 `EmiFocusHookMixin`（目标 `dev.emi.emi.api.EmiApi#pruneSources`/`pruneUses`，须具备 `@Pseudo`、`remap = false`、`require = 0`、`GTMixinConfigPlugin` 模组存在守卫、客户端配置开关 `compat.emi_focus_lookup` 与静默回退路径，仅因 EMI 缺失上游动态查询焦点 API `emilyploszaj/emi#652` 且沿用社区通行做法）。未经专项 PR 评审不得新增任何其他 EMI/JEI 钩子、Mixin 或内部反射；最低支持版本下界与双端模组清单声明保持一致。
- 运输网络快照只在布局变化时失效，空闲电线/管道不执行 tick；外部 fill/drain、覆盖板、扳手、邻居变化和区块加载都必须接到失效或唤醒钩子。
- 共享 Minecraft 输入遵循 Stonecutter 条件与版本资源路径；渲染、GUI、网络与 Mixin 的结论不能用单平台结果推出另一平台。

### 材料与查看器人工验收

两端分别用远程客户端和集成服验证。涉及查看器时区分单装 JEI、单装 EMI 与双装；实际渲染和转移不能用后端配方测试替代。

1. 在公开铁杆标签中额外加入木棍。普通标签槽仍能接收；锯铁杆制螺栓的焦点反查、标签角标、轮播、工作台填格及样板转移都应包含木棍，但铁杆形态转换必须拒绝它。带动态角色或耐久限制的行不可承诺无损转移。
2. 用[形态数据包](../../modpack/item-forms.md)在同一物品上依次切换普通矿、富集矿、排除和移除声明，每步执行 `/reload`。比对服务端实际产量和查看器；仅属通用矿石标签时，第三方原配方应恢复。核对分子扫描仪的铁锭候选也能随绑定增删。
3. 让客户端在资源包确认时等待，服务端重载后再登录；换到另一台声明不同的服务器，确认不出现前一连接的材料和配方。集成服每代只发布一次。强制机器覆盖失败后，客户端应保留本代标签、不展示失效的派生行，下一次有效重载应恢复。

## 自动化测试范围

- JUnit
  - 附属声明的收集、校验与冲突；KubeJS 纯声明规则；配置解析与默认值（含 `ConfigSpecBridgeTest`）。
  - 网络包编解码 roundtrip（含 `PacketSyncCodecTest`、`PacketSyncMaterialFormsTest`）与 `MaterialSyncInboxTest` 的双端时序、集成服隔离和跨连接检查；注册 ID 唯一性；GUI 模板与别名 JSON 的结构与引用检查。
  - 语言键完整性（`en_us` 与 `zh_cn` 的新增、缺失、重复键）。
- GameTest
  - 注册存在性与基础方块实体交互；Menu/Slot 的服务端侧交互与库存校验；正交机器表行映射与虚拟资源目录完整性由 `:core` 的 `MachineModelIntegrityTest` 与 `VirtualResourcesIntegrityTest` 覆盖。
  - 实际客户端渲染、Screen、贴图视觉与 JEI/EMI/Jade 图标表现不纳入自动测试，保留人工验收。
- 现有测试集
  - `api/common/src/test` 的附属声明测试与 `api/minecraft/src/test` 的平台契约测试。
  - 客户端渲染、GUI 外观、真实客户端-服务端同步与 Mixin 保留人工验收。
