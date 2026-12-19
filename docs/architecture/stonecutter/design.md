# Stonecutter 设计：四层结构与归属

本文说明跨版本代码的四层组织结构与代码归属准则。

## 四层结构

```text
纯领域层（api/common + core；纯 Java 17，无 Minecraft/加载器依赖）
    ▲
    │
共享业务层（minecraft/src；两个版本都编译，只依赖版本中立 API）
    │
    ▼
共享薄基类与共享门面（minecraft/src；内部用 //? 吸收签名/数据/注册差异或转接节点实现）
    │
    ▼
节点实现（minecraft/versions/<node>/src；只在一个加载器编译）
```

- **纯领域层**：`api/common` 与 `core` 中的公共协议、纯 Java 内容定义、规则与状态；不依赖 Minecraft 或加载器类型，是跨版本稳定内核。
- **共享业务层**：位于共享输入 `minecraft/src` 的业务规则、内容定义、engine 逻辑，以及共享的 `client`/`mixin`/`event`/`network`/`compat` 包；两个版本都编译；不 import 节点类；新增公开签名不出现加载器类型（`GTBlocks`/`GTItems` 是已知例外）。
- **共享薄基类与共享门面**：位于共享输入 `minecraft/src` 的版本中立适配层。**共享门面**提供静态/视图 API，内部用 `//?` 吸收小差异或转接节点实现，同名方法必须同义且有调用点；**共享薄基类**承接 Java `@Override` 签名差异与抽象父类强约束，不携带业务字段或状态。
- **节点实现**：位于 `minecraft/versions/<node>/src`，只在一个加载器编译；承载加载器专属的注册、生命周期、capability、事件、网络、客户端入口、Mixin、KubeJS 接入。节点侧同名包只放加载器专属入口，共享同名包仍在共享输入。

平台能力的调用方向：共享业务层 → 共享薄基类与共享门面 → 节点实现；共享业务层与节点实现按需调用纯领域层。节点实现可以调用共享业务层的逻辑，但不能把加载器类型泄漏回共享层。共享业务层不得直接 import 节点实现；节点实现不引用另一节点专属实现。

源码层与模块依赖关系见[架构总览](../README.md)，平台边界的具体位置与验收见[平台边界](../packages/platforms.md)。

## 区分与归属

### 内容分类

- 材料、配方、机器规则、内容目录：共享代码。
- 通用 Block/BlockEntity/物品逻辑：共享代码。
- 共享 `client`/`mixin`/`event`/`network`/`compat` 逻辑：共享代码。
- 工具谓词、耐久、采集规则、栈数据、注册视图等版本中立 API：共享门面。
- 共享渲染/模型逻辑：共享代码。
- 加载器客户端入口：节点实现。
- 共享事件/网络逻辑：共享代码。
- 加载器事件/网络入口：节点实现。
- 注册、capability、生命周期、加载器专属 Mixin/KubeJS 接入：节点实现。

### 判断准则

- 两个版本都需要，且没有版本差异：共享代码。
- 两个版本都需要，差异只是签名、数据格式或注册归属：共享门面；门面必须是唯一路径，不能包两套注册路径。
- 两个版本都需要，但整类需要不同的加载器 API/生命周期：节点实现。
- 只有一个版本需要：节点实现。
- 共享代码需要 import 节点类：共享门面。
- 节点类只是转发共享代码中的方法：共享代码。
- 节点类只是共享代码的陈旧副本，或节点目录只是同一内容的第二套注册路径：共享代码；归类见[实现落点偏差](Placement/README.md)。

差异的裁决顺序、统一目标和平台 API 例外见[跨版本统一方针](unification-policy.md)。

## 共享门面

门面只在共享代码确实需要跨版本能力时建立。判断标准：

- 公开签名只出现版本中立类型，**不得向业务层泄漏 1.20.1 / 1.21.1 已分裂的类型**（如 `RecipeHolder`、`CraftingInput`、`ItemInteractionResult`、`RegistryFriendlyByteBuf` 及加载器事件类型）。
- 同名方法在两个版本同义；语义不同就改名，或在调用点显式选择。
- 门面必须做适配或有明确契约，不写纯转发。
- 新增门面必须有调用点；没有调用点的门面不构成边界。
- holder 类型只是 `DeferredHolder` / `RegistryObject` 的差异时，字段用 `Supplier<T>`；需要注册键时用 record 同时保存 key 与 supplier，或保留一个最小的 `//?`。

当前代表门面：

| 门面 | 所在包 | 职责 | 吸收的差异 |
| --- | --- | --- | --- |
| `Mc` | `platform` | 注册表/`ResourceLocation`/标签与战利品路径、实体/食物/音效/盆栽/短草/剪切动作/引燃/假玩家/开界面与日志平台 shim | 注册表与日志 API、单复数目录、`SoundEvent` ↔ `Holder<SoundEvent>`（零 `//?` 重载 `sound`）、`FoodProperties`（`foodNutrition`/`foodSaturationModifier`）、`pottedBlock`/`shortGrassBlock`/`canShearsHarvest`/`chestsItemsTag`/`woodenChestsItemsTag`、`igniteForSeconds`/`FakePlayerFactory`/`openMenu` 等 |
| `LoaderHooks` | `platform` | 模组加载查询、配置目录、加载器事件钩子与原版燃料燃烧时间查询 | `ModList`、`FMLPaths.CONFIGDIR`（`configDirectory`）、`ForgeEventFactory`/`ForgeHooks` ↔ `EventHooks`/`ItemStack#getBurnTime` |
| `EventRegistrar` / `BlockRightClickContext` | `platform` | 集中注册模组与游戏事件总线监听器及版本中立右键方块事件上下文 | `@EventBusSubscriber` / `IEventBus`、Forge ↔ NeoForge 事件类型与取消/结果语义 |
| `ModelValues` | `platform` | 服务端安全的模型属性键、构建器与只读视图（由薄基类桥接底层 `ModelData`） | Forge ↔ NeoForge `ModelData` / `ModelProperty` 包名与类型隔离 |
| `GTToolHelper` / `ToolInteractions` | `engine.tool` | 工具谓词、耐久、属性组件同步（`syncToolAttributes`）、采集规则与工具旋转/连接交互 | NBT 与数据组件、电动工具类型、1.21.1 `useItemOn` 结果映射与方块旋转/连接后的 `invalidateCapabilities` |
| `StackCompat` | `engine.stack` | 物品/流体身份比较、栈转形复制（`transmuteCopy`）、流体 handler | 数据组件、`ItemStack#transmuteCopy`、流体能力 |
| `StackData` | `engine.stack` | 物品自定义数据读写 | NBT 与数据组件 |
| `NbtCompat` | `engine.stack` | 物品/流体栈 NBT | provider 签名、序列化形状 |
| `HandlerNbt` | `engine.stack` | `ItemStackHandler` NBT | provider 签名 |
| `RegistryContext` | `engine.stack` | 无 level 路径按侧解析注册表上下文（`current` / `orCurrent` / `currentActive`） | `EffectiveSide` / `ServerLifecycleHooks` 包名与动态注册表访问 |
| `EnchantmentCompat` | `engine.stack` | 附魔查询/施加/跨快照重绑定、伤害加成、`postAttack`、诅咒与旧 ID 迁移 | `Enchantment` 动态注册表、`DataComponents.ENCHANTMENTS` / `Holder` 与攻击钩子 API |
| `WrittenBookCompat` | `engine.stack` | 成书内容读写与 JSON 往返导入导出 | 物品 NBT 标签 ↔ `DataComponents.WRITTEN_BOOK_CONTENT` / `Filterable` |
| `LootCompat` | `engine.stack` | 战利品表查找与物品栈数据写入战利品条目（`applyStackData`） | `LootDataManager` ↔ `ReloadableServerRegistries`、`SetNbtFunction` ↔ `SetComponentsFunction` |
| `MobEffectCompat` | `engine.effect` | 药水效果解析、奶桶净化与药水颜色查询（`potionColor`） | `MobEffect` ↔ `Holder<MobEffect>`、`PotionUtils` ↔ `PotionContents`、`curePotionEffects` ↔ `EffectCures.MILK` |
| `FluidCompat` | `engine.fluid` | 流体栈复制/替换/比对、元数据键（`dataKey`）、水瓶/桶流体与音效及宽化缓冲编解码 | `FluidStack` 组件/NBT、`PotionUtils` ↔ `PotionContents`、桶属性与 `FriendlyByteBuf` 宽化（隐藏 `RegistryFriendlyByteBuf`） |
| `ContentRegistrar` | `content.registry` | 加载器中立的物品/方块/方块实体注册视图 | 注册 API、BE 注册表归属 |
| `DeferredRegistry` | `content.registry` | 加载器中立延迟注册表与 `Entry`（兼 `Supplier<T>` 与 `ResourceKey`）封装 | `DeferredRegister`、`DeferredHolder` ↔ `RegistryObject` 与 `IEventBus` |
| `SpecialOreBlocks` | `content.registry` | 当前节点已注册特殊矿石方块集合与成员查询 | 1.21.1 `GTSpecialOreBlocks` ↔ 1.20.1 `GTIconSetBlocks` |
| `GTEngines` / `GTBasicMachines` / `GTBurningBoxes` / `GTSmeltery` / `GTHoppers` | `content.registry` | 机器、燃烧箱、熔炉与 hopper 家族目录 | 注册归属、holder 类型 |
| `GTManualStations` / `GTFluidPipes` / `GTTanks` / `GTMachineBlockItem` | `content.registry` / `content.block.machine` | 手动工作台、流体管道、储罐与管道物品（共享目录/物品类） | 注册归属、holder 类型、物品类依赖 |
| `GTFluids` / `GTFluidItems` | `content.registry` | 流体目录与流动流体解析（`flowingFluid`）、流体展示物品统一注册表查询 | `DeferredHolder` ↔ `RegistryObject`、`FluidType` 注册表键与 `BuiltInRegistries.ITEM` 统一查找 |
| `GTMenuTypes` | `content.registry` | 共享菜单目录 | 菜单工厂、holder 类型 |
| `CraftingGridView` | `content.recipe` | 合成网格只读视图与未裁剪形态转换槽位元数据 | `CraftingContainer` ↔ `CraftingInput` |
| `CraftingRecipeCompat` | `content.recipe` | 自定义合成配方序列化器包装、去重替换、成分 JSON、公共标签合并（`unionWithCommonTag`）与剩余物品计算（`CreosoteAxleRecipe.creosoteIngredient` 提供版本中立杂酚油容器成分） | `RecipeSerializer` Codec/`StreamCodec`、`RecipeHolder`、`c:` ↔ `forge:` 标签成分合并、裁剪网格剩余物品 |
| `RecipeLookupCompat` | `content.recipe` | `RecipeManager` 遍历/替换、烹饪配方构造与合成/冶炼配方查询 | `RecipeHolder`、`CraftingInput` / `SingleRecipeInput`、`DifferenceIngredient` |
| `GeneratedCraftingSink` | `content.recipe` | 生成合成配方的统一输出汇（运行时批处理与 1.21.1 数据包 JSON 写出） | `Recipe` ↔ `RecipeHolder`、`ShapedRecipePattern`、运行时注入路径 |
| `VertexCompat` / `BakedQuadCompat` | `client` | 顶点发射、纹理四边形绘制、`ModelPart` 染色与 `BakedQuad` 烘焙/换贴图 | `VertexConsumer` 改名与法线变换、`ModelPart.render`、`QuadBakingVertexConsumer` 与 AO 参数 |
| `ClientRegistrar` / `ClientRegistration` / `ClientEvents` | `client` | 阶段化客户端注册门面、按领域聚合分发入口与客户端游戏事件统一转发 | `BlockColor`/`ItemColor`(ARGB)、渲染器、界面、扩展、客户端事件与 `Dist.CLIENT` 接入 |
| `ClientFluidVisuals` | `client` | 客户端流体静态贴图与染色查询 | Forge ↔ NeoForge `IClientFluidTypeExtensions` 包名拆分 |
| `BakedModelMap` | `client` | 模型 map key、variant 回退与 missing 哨兵 | map key 类型、missing 哨兵 key |
| `ClientModelEvents` | `client` | `RegisterAdditional` 的模型注册 | plain `ResourceLocation` ↔ `STANDALONE_VARIANT` |
| `ClientPackFacade` | `client` | 共享库存资源包入口（委托 `BuiltInPackResources.createPack`）与 geometry loader key | geometry loader 注册 key（`ResourceLocation` ↔ `path`） |

平台细节与验收见[共享门面](../packages/platforms/facade.md)。`CoverStackData`（`content.cover`）已收敛在 `StackData` / `NbtCompat` 之上，内部不再保留 `//?`（除覆盖板剥离规则 `detached` 外，其余转发方法仍为过渡辅助）。共享目录/物品类的落点偏差案例见[实现落点偏差](Placement/README.md)。

## 共享薄基类（签名适配）

静态工具门面无法消除 Java `@Override` 签名与抽象父类强约束。共享薄基类作为共享业务层与原版父类之间的极薄适配层，集中承接此类跨版本签名差异：

- **职责边界**：仅用于吸收 `1.20.1` / `1.21.1` 原版覆写签名、构造参数与强制 `MapCodec` stub 差异。
- **签名不泄漏**：暴露给子类的受保护钩子签名只使用版本中立类型或共享视图（如 `HolderLookup.Provider`、`InteractionResult`、`CraftingGridView`），不得向业务子类泄漏 `RecipeHolder`、`CraftingInput`、`ItemInteractionResult`、`RegistryFriendlyByteBuf` 或加载器事件类型。
- **硬性约束**：禁止向薄基类塞入业务字段、持久化状态或特定机器规则；不得破坏既有继承层次，仅在确实需要统一原版覆写签名的子类链路中插入。
- **行为等价**：薄基类只做参数转发、空 `provider` 适配与最小 stub（见 [BlockCodec](BlockCodec/README.md)、[Interaction](Interaction/README.md)），不改变运行时逻辑。

当前代表薄基类：

| 薄基类 | 所在包 | 统一钩子与职责 | 吸收的差异 |
| --- | --- | --- | --- |
| `GTBlockEntity` | `content.blockentity` | `saveData` / `loadData` / `writeUpdateTag` / `readUpdateTag` / `handleDataPacket` / `buildModelData` 及无组件读写辅助 | `saveAdditional` / `load`(`loadAdditional`) / `getUpdateTag` / `handleUpdateTag` / `onDataPacket` 的 `HolderLookup.Provider` 签名与 `getModelData` 差异 |
| `GTBlock` / `GTDirectionalBlock` / `GTHorizontalDirectionalBlock` | `content.block` | `useBlock` / `appendTooltip` / `onPlayerWillDestroy` / `onGetCloneItemStack` / `GTBlock#onGetExpDrop`；后两者集中承接 `MapCodec` stub | `use` ↔ `useItemOn`/`useWithoutItem`、`appendHoverText` `TooltipContext`、`playerWillDestroy` 返回值、`getCloneItemStack` 与 `getExpDrop` 参数及 1.21.1 抽象 `codec()` |
| `GTItem` / `GTBlockItem` | `content.item` | `appendTooltip`（带/不带 `HolderLookup.Provider` 重载）、`onGetUseDuration` 与 `GTBlockItem#customItemRenderer`（服务端安全延迟 lambda） | `appendHoverText` 的 `Level` ↔ `Item.TooltipContext`、`getUseDuration` 1 参 ↔ 2 参、1.20.1 `initializeClient` 自定义物品渲染器接入 |
| `GTCustomCraftingRecipe` / `GTShapedCraftingRecipe` / `GTShapelessCraftingRecipe` | `content.recipe` | `onMatches` / `onAssemble` / `onGetRemainingItems` 及跨版本构造/工厂适配 | 构造器 `id` 与 `ShapedRecipePattern`、`CraftingContainer` ↔ `CraftingInput`、`RegistryAccess` ↔ `HolderLookup.Provider` |
| `BuiltInPackResources` | `engine.resource` | 虚拟内置资源包/数据包薄基类、`descriptor(String)` 与 `createPack` 工厂（统一 `VirtualAssetPackResources` / `SharedInventoryModelPack`） | `AbstractPackResources` 构造器与 `Pack.readMetaAndCreate`（`PackLocationInfo` / `PackSelectionConfig`） |
| `GTContainerScreen` | `client.gui` | 统一 1.20.1 背景绘制与 `onMouseScrolled` / `forwardMouseScrolled` 滚轮适配 | `renderBackground` 自动调用时机与 `mouseScrolled` 3 参 ↔ 4 参 |
| `GTBakedModel` / `GTBakedModelWrapper` | `client` | `quads` / `renderTypes` / `particleIcon` / `ambientOcclusionOverride` / `modelData` 统一钩子 | `IDynamicBakedModel` / `BakedModelWrapper` 的 `ModelData`、`ChunkRenderTypeSet` 与 `TriState` AO 签名 |

## Provider 基础

`HolderLookup.Provider` 是 Codec 解析注册表条目时使用的上下文。1.20.5 起物品/流体栈的序列化改为 Codec 驱动，编解码需要它；1.20.1 的序列化方法不接收它。

- `HolderLookup.Provider` 在 1.20.1 已经存在，`RegistryAccess extends HolderLookup.Provider`；缺的是 vanilla 方法重载，不是类型本身。
- 服务端由 `WorldLoader` 构建，客户端在 1.21.1 由 `ClientboundRegistryDataPacket` 同步（1.20.1 随登录包下发）。
- 重载或切换世界后可能失效，不能缓存到静态字段。
- 无 level 路径（`getUpdateTag`、客户端 tooltip 等）通过共享门面 `RegistryContext` 按侧解析：`RegistryContext.current()` 按“当前服务端 → 客户端连接 → 内置注册表基线”顺序返回非空上下文（如 `FluidDisplayBinding`），`RegistryContext.currentActive()` 按当前逻辑侧返回活跃世界/连接上下文（如 `GTToolEnchantments` 处理 1.21.1 动态附魔注册表），无活跃世界时返回 `null`。
- `Holder` 身份跨快照会变；`ItemEnchantments` 按身份比较，跨快照混用需要重新解析。

## //? 的归属

`//?` 是共享输入内的条件编译，不是一层。它只承载平台 API 运行时差异：API 签名、数据格式、注册表、能力、网络、事件生命周期。注册归属差异由共享门面收敛为唯一路径，不保留为 `//?`。行为差异见 [`docs/decisions/parity/`](../../decisions/parity/README.md)；Stonecutter 文档只记录代码写法差异，不重复记录行为实现。

- 能收进门面的差异，不留在业务代码。
- 能由共享薄基类吸收的原版覆写签名与强制 `MapCodec` stub，收进薄基类，不在子类重复复制。
- 同一调用在两个版本都有同名同义方法时，直接调用共享方法。
- 分支两侧必须同义；确需不同行为时写明原因并分别验证。
- 具体语法、输入与生成见[用法](usage.md)。

### 方案 A 永久地板与全量扫描入口

除可收敛的 `Actionable Backlog`（薄基类、直接去除、共享门面、随正文消除）外，以下四类加载器/第三方边界差异按**方案 A 永久地板**（`FLOOR_KEEP`）口径认账保留，不纳入待清理队列：

- Capability 暴露与查询（`ForgeCapabilities` ↔ `Capabilities`、`LazyOptional` ↔ `Optional`、`getCapability` 及对应 import）；
- 纯 Loader 1:1 包名切换（`net.minecraftforge.*` ↔ `net.neoforged.neoforge.*` 等 import 与正文 FQCN，暂不引入构建期源码文本替换）；
- 第三方 Mod 联动（`compat/` 下 Jade / JEI / EMI / KubeJS 跨版本适配）；
- Mixin 目标签名差异（`mixin/`）。

全量闭环扫描、二维归因矩阵与硬违规检查入口见 [`tools/stonecutter/audit_stonecutter_matrix.py`](../../../tools/stonecutter/audit_stonecutter_matrix.py)（用法见 [stonecutter 工具文档](../../../tools/stonecutter/README.md)），跨版本系统性治理总纲见 [issue #422](https://github.com/GregTech6CE/GregTech6/issues/422)。

## 与节点实现的关系

节点实现只在对应加载器编译，负责注册、生命周期、capability、事件、网络、客户端入口、Mixin 与 KubeJS 接入。调用方向与边界见[四层结构](#四层结构)。

节点页面：

- [平台边界](../packages/platforms.md)
- [Forge 实现](../packages/platforms/forge.md)
- [NeoForge 实现](../packages/platforms/neoforge.md)
