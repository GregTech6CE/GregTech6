# 共享门面

共享门面是共享代码与节点实现之间的版本中立契约。

## 职责

共享门面是共享代码使用的版本中立 API，也是两个节点实现共同遵守的契约。共享代码通过门面使用加载器/版本能力，不直接 import 节点类；差异处理方式见[跨版本指南](../../versions.md)的“区分与归属”。

## 代码位置

共享门面与共享薄基类属于 `:minecraft` 共享输入。25 个纯 `//?` 共享门面与全部 14 个纯共享薄基类现已位于专用源根 `minecraft/src/bridge/java`（保持原 `gregtech.*` 包路径，经 Stonecutter 生成并入 `sourceSets.main`，无独立 `bridgeTest`）；0 `//?` 共享接口（`BlockRightClickContext`、`ContentRegistrar`、`ClientRegistrar` 等）及尚未拆分的混合/内容目录门面（`EventRegistrar`、`GTToolHelper`、`ToolInteractions` 等）暂留在 `minecraft/src/main/java`，按后续阶段继续拆分与收敛：

| 门面 | 所在包 | 源根 | 职责 | 吸收的差异 |
| --- | --- | --- | --- | --- |
| `Mc` / `LoaderHooks` / `ModelValues` | `platform` | `src/bridge` | 注册表/标签/实体/食物/音效/剪切动作/假玩家/开界面/能力失效通知 shim、配置目录、模组加载、加载器事件钩子与服务端安全模型数据视图 | 注册表与日志 API、单复数路径、`SoundEvent`/`Holder`、`FoodProperties`、`invalidateCapabilities`（1.21.1 `Level#invalidateCapabilities` ↔ 1.20.1 `GTBlockEntity#invalidateBlockCapabilities`）、`FMLPaths`、`ForgeEventFactory`/`ForgeHooks` ↔ `EventHooks`、`ModelData`/`ModelProperty` |
| `EventRegistrar` / `BlockRightClickContext` | `platform` | `src/main` | 模组与游戏事件总线集中注册（混含业务事件装配）及 0 `//?` 右键方块事件上下文 | `@EventBusSubscriber`/`IEventBus`、事件类型与取消/结果语义 |
| `BlockCapabilities` | `engine.capability` | `src/bridge` | 消费侧方块与实体能力查询（`itemHandler` / `entityItemHandler` / `fluidHandler` / `energyStorage`） | `ForgeCapabilities` + `LazyOptional` ↔ `Capabilities.*Handler.BLOCK`/`ENTITY` |
| `ToolDamage` | `engine.tool` | `src/bridge` | 物品耐久消耗与损毁事件通知（`slot` / `hurtAndBreak` / `broadcastBreak`） | 1.20.1 `broadcastBreakEvent` 回调 ↔ 1.21.1 `EquipmentSlot` 重载与 `onEquippedItemBroken` |
| `GTToolHelper` / `ToolInteractions` | `engine.tool` | `src/main` | 工具谓词、耐久、属性组件同步（`syncToolAttributes`）、采集规则与工具旋转/连接交互 | NBT 与数据组件、电动工具类型、1.21.1 `useItemOn` 映射（能力失效通知走 `Mc.invalidateCapabilities`） |
| `StackCompat` / `StackData` / `NbtCompat` / `HandlerNbt` / `BlockEntityData` / `BlockStateData` / `LootCompat` | `engine.stack` | `src/bridge` | 物品/流体身份比较、栈转形复制（`transmuteCopy`）、自定义数据、方块实体/方块状态载荷、栈/`ItemStackHandler` NBT、`NbtCompat#computeSavedData` 与战利品数据写入（`applyStackData`） | 数据组件（`CUSTOM_DATA`/`BLOCK_ENTITY_DATA`/`BLOCK_STATE`）、流体能力、provider 签名、序列化形状、`DimensionDataStorage#computeIfAbsent` ↔ `SavedData.Factory` 与 `SetNbtFunction` ↔ `SetComponentsFunction` |
| `RegistryContext` / `EnchantmentCompat` / `WrittenBookCompat` / `MobEffectCompat` | `engine.stack` / `engine.effect` | `src/bridge` | 无 level 注册表上下文、附魔查询/重绑定/攻击钩子、成书数据读写与药水效果/颜色（`potionColor`） | `EffectiveSide`/`ServerLifecycleHooks`、动态附魔、`MobEffect` `Holder`、`DataComponents.ENCHANTMENTS`/`WRITTEN_BOOK_CONTENT` 与 `PotionUtils` ↔ `PotionContents` |
| `FluidCompat` | `engine.fluid` | `src/bridge` | 流体栈复制/比对、元数据键（`dataKey`）、水瓶/桶流体与音效、宽化缓冲编解码 | `FluidStack` 组件/NBT、`PotionUtils` ↔ `PotionContents`、桶属性与 `FriendlyByteBuf` 宽化（隐藏 `RegistryFriendlyByteBuf`） |
| `DeferredRegistry` | `content.registry` | `src/bridge` | 加载器中立的延迟注册 `Entry` 封装 | `RegistryObject` ↔ `DeferredHolder` |
| `ContentRegistrar` / `SpecialOreBlocks` | `content.registry` | `src/main` | 0 `//?` 加载器中立注册视图与节点特殊矿石集合查询 | 注册 API、`GTSpecialOreBlocks` ↔ `GTIconSetBlocks` |
| `GTEngines` / `GTBasicMachines` / `GTBurningBoxes` / `GTSmeltery` / `GTHoppers` / `GTFluids` | `content.registry` | `src/main` | 机器、燃烧箱、熔炉、hopper 与流体家族目录（含 `GTFluids.flowingFluid`） | 注册归属、holder 类型 |
| `CraftingGridView` / `RecipeLookupCompat` | `content.recipe` | `src/bridge` | 合成网格视图与配方查询门面 | `CraftingContainer` ↔ `CraftingInput`、`RecipeHolder` |
| `CraftingRecipeCompat` / `GeneratedCraftingSink` / `RuntimeRecipeBatch` / `RuntimeRecipeLifecycle` | `content.recipe` | `src/main` | 配方序列化/自定义成分判定（`isCustomIngredient`）/替换、生成配方输出汇（含 `plainShaped`）与统一运行时配方批处理编排 | `isCustom()` ↔ `!isVanilla()`、Codec/`StreamCodec` 与双节点运行时注入统一 |
| `JadeCompatIds` | `compat.jade` | `src/main` | 包私有的 3 个 Jade 内置提供器 `ResourceLocation` 常量容器（`UNIVERSAL_ITEM_STORAGE` / `UNIVERSAL_FLUID_STORAGE` / `CORE_OBJECT_NAME`；Jade 栈 NBT 走 `NbtCompat`） | `snownee.jade.api.Identifiers`（Jade 11）↔ `snownee.jade.api.JadeIds`（Jade 15） |
| `VertexCompat` / `BakedQuadCompat` / `ClientFluidVisuals` / `BakedModelMap` / `ClientPackFacade` | `client` | `src/bridge` | 顶点发射、`BakedQuad` 烘焙/换贴图、客户端流体贴图/染色查询、模型 map 与 geometry loader key 适配（pack 构造已收敛至 `BuiltInPackResources`） | `VertexConsumer` 改名、`QuadBakingVertexConsumer`、`IClientFluidTypeExtensions`、`ModelResourceLocation`、missing 哨兵与 loader key |
| `ClientRegistrar` / `ClientRegistration` / `ClientEvents` / `ClientModelEvents` | `client` | `src/main` | 0 `//?` 阶段化客户端注册接口、按领域聚合分发、客户端游戏事件统一转发与附加模型事件注册 | 颜色(ARGB)/渲染器/界面/扩展/客户端事件注册与 `Dist.CLIENT` 隔离 |

表中是代表入口；完整判断标准见[Stonecutter 设计](../../stonecutter/design.md#判断准则)，完整门面与位于 `minecraft/src/bridge/java` 的 14 个共享薄基类清单（`GTBlockEntity`、`GTSavedData`、`GTBlock`、`GTDirectionalBlock`、`GTHorizontalDirectionalBlock`、`GTItem`、`GTBlockItem`、`GTCustomCraftingRecipe`、`GTShapedCraftingRecipe`、`GTShapelessCraftingRecipe`、`BuiltInPackResources`、`GTContainerScreen`、`GTBakedModel`、`GTBakedModelWrapper`）见[共享门面](../../stonecutter/design.md#共享门面)与[共享薄基类](../../stonecutter/design.md#共享薄基类)。其中 `GTBlockEntity` 统一承接方块实体声明式能力托管（`get{Item,Fluid,Energy}Capability` 与 `invalidateBlockCapabilities`/`invalidateBlockCapability`），详见[方块实体声明式能力托管](../../stonecutter/design.md#方块实体声明式能力托管)。`CoverStackData` 已收敛在 `StackData` / `NbtCompat` 之上，内部不再保留 `//?`。

共享 BE 类型通过 `ContentRegistrar.blockEntity` 排队（纳入 `GTBlockEntities.allTypes()`，1.21.1 由 `NeoContent.capabilities` 统一注册块能力）；节点专属 BE 类型留在节点类。

`Mc` 是平台 shim；共享代码使用其 `logger()`、物品/方块/流体注册表辅助方法及 `Mc.invalidateCapabilities(level, pos)` 能力失效通知。

`GTBlocks`/`GTItems` 是共享输入中的原生注册表，公开字段带加载器类型；共享代码可直接读取，新增代码优先通过 `ContentRegistrar`。

## 设计准则

- 新增门面与薄基类的公开签名只出现版本中立类型，不得向业务层泄漏 1.20.1 / 1.21.1 已分裂的类型（如 `RecipeHolder`、`CraftingInput`、`ItemInteractionResult`、`RegistryFriendlyByteBuf` 及加载器事件类型）；`GTBlocks`/`GTItems` 是已知例外。
- 同名方法在两个版本必须同义；语义不同就改名，或在调用点显式选择。
- 不写纯转发：门面方法必须做适配或有明确契约。
- 新增门面必须有调用点；没有调用点的门面不构成新代码的边界。
- 不维护第二套业务规则；需要核心规则时调用 core/共享 Minecraft 层。
- 需要外部可调用桥接时，使用 `api.addon.platform` 契约及 `engine.addon` 绑定，不扩张门面职责。

## 验收

- 契约测试覆盖版本中立行为。
- 双平台编译通过；新增门面的公开签名无加载器类型（`GTBlocks`/`GTItems` 例外）。
- 同名方法的输入/输出语义一致；调用点覆盖。
- 新增门面应补契约测试；没有测试覆盖时需说明原因。

## 自动化测试范围

- API 契约 JUnit：`api/minecraft/src/test`（`:api-platform`）。
- 共享规则 JUnit：`core/src/test`、`api/common/src/test`。
- 共享 GameTest：`minecraft/src/test`，通过 `runGameTestServer` 运行。
- 现有覆盖：`minecraft/src/test` 的 GameTest 与 `api/minecraft/src/test` 的 addon API JUnit；门面契约测试为待补。
- 应覆盖：版本中立行为、同名方法语义、输入/输出契约、序列化往返。
- 门槛：新增门面必须有契约测试；涉及注册/能力/数据组件的门面补对应节点 GameTest。
