# 共享门面

共享门面是共享代码与节点实现之间的版本中立契约。

## 职责

共享门面是共享代码使用的版本中立 API，也是两个节点实现共同遵守的契约。共享代码通过门面使用加载器/版本能力，不直接 import 节点类；差异处理方式见[跨版本指南](../../versions.md)的“区分与归属”。

## 代码位置

共享门面与共享薄基类属于 `:minecraft` 共享输入。41 个共享门面与桥接适配器、28 个共享薄基类、3 个 0-`//?` 能力接口（`TooltipItem`、`TooltipBlock`、`InteractableBlock`）与 4 个单一职责无状态根类桥接 Mixin（`ItemHooksMixin`、`BlockItemHooksMixin`、`BlockHooksMixin`、`BlockBehaviourHooksMixin`），共 76 个文件现已位于专用源根 `minecraft/src/bridge/java`（保持原 `gregtech.*` 包路径，经 `stonecutterGenerateBridge` 生成并入 `sourceSets.main`，无独立 `bridgeTest`）；0-`//?` 共享业务接口、值对象、SPI 与装配（`EventRegistrar`、`BlockRightClickContext`、`PacketTransport`、`SpecialOreBlocks`、`ContentRegistrar`、`GTEnergyStorage`、`GTItemHandler`/`GTItemHandlerModifiable`/`GTItemStackHandler`/`GTItemHandlers`/`GTItemSlot`、`FluidAmount`/`GTFluidHandler`/`GTFluidHandlerItem`/`GTFluidTank`/`FluidTankGT`、`GTToolHelper`、`ToolInteractions`、`GeneratedCraftingSink`、`ClientRegistrar` 等）留在已脱离 Stonecutter 预处理的 `minecraft/src/main/java`（严格 0 `//?`）：

| 门面 | 所在包 | 源根 | 职责 | 吸收的差异 |
| --- | --- | --- | --- | --- |
| `Mc` / `LoaderHooks` / `ModelValues` | `platform` | `src/bridge` | 注册表/标签/实体/食物/音效/剪切动作/假玩家/开界面/能力失效通知 shim、配置目录、模组加载、加载器事件钩子与服务端安全模型数据视图 | 注册表与日志 API、单复数路径、`SoundEvent`/`Holder`、`FoodProperties`、`invalidateCapabilities`（1.21.1 `Level#invalidateCapabilities` ↔ 1.20.1 `GTBlockEntity#invalidateBlockCapabilities`）、`FMLPaths`、`ForgeEventFactory`/`ForgeHooks` ↔ `EventHooks`、`ModelData`/`ModelProperty` |
| `ConfigSpecBridge` / `EventBusBridge` / `ModBus` / `WorldgenCodecs` | `platform` | `src/bridge` | 配置规格构建与安全默认值读取、模组总线句柄封装、模组/游戏事件总线桥接与世界生成结构/放置编解码器工厂 | `ForgeConfigSpec` ↔ `ModConfigSpec`、`IEventBus` 包名与事件类型/取消语义、1.20.1 `Codec` ↔ 1.21.1 `MapCodec` |
| `EventRegistrar` / `BlockRightClickContext` | `platform` | `src/main` | 0 `//?` 模组与游戏业务事件集中装配（委托 `EventBusBridge`/`ModBus`）及版本中立右键方块事件上下文 | 业务事件装配与加载器事件总线解耦（无 `//?`） |
| `BlockCapabilities` / `AdjacentCapabilityCache` | `engine.capability` | `src/bridge` | 消费侧方块/实体能力查询（`itemHandler` / `entityItemHandler` / `fluidHandler` / `energyStorage`，返回版本中立 `GTItemHandler` / `GTFluidHandler` / `GTEnergyStorage`）与六向邻接能力失效缓存 | `ForgeCapabilities` + `LazyOptional` ↔ `Capabilities.*Handler.BLOCK`/`ENTITY` + `BlockCapabilityCache` 与双向适配 |
| `EnergyAdapters` / `GTEnergyStorage` | `engine.energy` | `src/bridge` / `src/main` | 版本中立能量存储契约 `GTEnergyStorage`（`src/main`）与原生 `IEnergyStorage` 双向适配器 `EnergyAdapters`（`src/bridge`） | Forge ↔ NeoForge `IEnergyStorage` 包名隔离 |
| `ItemHandlerCompat` / `ItemHandlerAdapters` / `GTItemHandler*` | `engine.inventory` | `src/bridge` / `src/main` | 版本中立物品传输与槽位体系（`GTItemHandler`/`GTItemHandlerModifiable`/`GTItemStackHandler`/`GTItemHandlers`/`GTItemSlot` 位于 `src/main`）、原生 `IItemHandler` 双向适配器与玩家主背包插入助手（`src/bridge`） | `IItemHandler` / `ItemStackHandler` / `SlotItemHandler` / `ItemHandlerHelper` / `PlayerMainInvWrapper` 包名与接口隔离 |
| `ToolDamage` / `ShearableCompat` / `ToolAttributeCompat` | `engine.tool` | `src/bridge` | 物品耐久消耗与损毁事件通知、可剪切方块掉落提取、主手战斗属性修饰符构建与组件同步 | 1.20.1 `broadcastBreakEvent` ↔ 1.21.1 `EquipmentSlot`、`IForgeShearable` ↔ `IShearable`、1.20.1 `HideFlags`/`Multimap` ↔ 1.21.1 `ItemAttributeModifiers` |
| `GTToolHelper` / `ToolInteractions` | `engine.tool` | `src/main` | 0 `//?` 工具谓词、耐久、采集规则与工具旋转/连接交互 | 已解耦至 `ToolDamage` / `ToolAttributeCompat` / `ShearableCompat` / `Mc` |
| `StackCompat` / `StackData` / `NbtCompat` / `HandlerNbt` / `BlockEntityData` / `BlockStateData` / `LootCompat` | `engine.stack` | `src/bridge` | 物品/流体身份比较、栈转形复制（`transmuteCopy`）、自定义数据、方块实体/方块状态载荷、栈/`GTItemStackHandler` NBT（`HandlerNbt` 为 0 `//?`）、`NbtCompat#saveFluidOrNull`/`loadFluid`/`computeSavedData` 与战利品数据写入（`applyStackData`） | 数据组件（`CUSTOM_DATA`/`BLOCK_ENTITY_DATA`/`BLOCK_STATE`）、流体能力、provider 签名、序列化形状、`DimensionDataStorage#computeIfAbsent` ↔ `SavedData.Factory` 与 `SetNbtFunction` ↔ `SetComponentsFunction` |
| `RegistryContext` / `EnchantmentCompat` / `WrittenBookCompat` / `MobEffectCompat` | `engine.stack` / `engine.effect` | `src/bridge` | 无 level 注册表上下文、附魔查询/重绑定/攻击钩子、成书数据读写与药水效果/颜色（`potionColor`） | `EffectiveSide`/`ServerLifecycleHooks`、动态附魔、`MobEffect` `Holder`、`DataComponents.ENCHANTMENTS`/`WRITTEN_BOOK_CONTENT` 与 `PotionUtils` ↔ `PotionContents` |
| `FluidCompat` / `FluidAdapters` / `FluidAmount` / `GTFluidHandler*` | `engine.fluid` | `src/bridge` / `src/main` | 共享 0-`//?` 流体值与处理器体系（`FluidAmount`/`GTFluidHandler`/`GTFluidHandlerItem`/`GTFluidTank`/`FluidTankGT`，底层身份由双节点同构 ABI 的 `FluidKey` 提供）、原生 `FluidStack`/`IFluidHandler` 双向转换与水瓶/桶/缓冲辅助（`src/bridge`） | `FluidStack` 组件/NBT、`IFluidHandler` 包名、`PotionUtils` ↔ `PotionContents`、桶属性与 `FriendlyByteBuf` 宽化（隐藏 `RegistryFriendlyByteBuf`） |
| `AddonPlatformAdapter` / `AddonRecipeMap` | `engine.addon` | `src/bridge` | 附属平台 SPI 薄基类与 `AddonRecipes.RecipeMap` 实时视图，在公开 SDK 边界转换 `FluidStack` ↔ `FluidAmount` | 公开 `api/minecraft` `FluidStack` 签名 ↔ 共享引擎 `FluidAmount` |
| `PlantSustain` | `content.block` | `src/bridge` | 土壤承载植物判定与植物方块谓词适配（`Query` / `Result` / `isVanillaOrLoaderPlant`） | 1.20.1 `IPlantable` / `PlantType` ↔ 1.21.1 `BlockState` / `TriState` |
| `DeferredRegistry` / `ArmorMaterialBridge` / `FluidTypeBridge` | `content.registry` | `src/bridge` | 加载器中立延迟注册 `Entry` 封装、护甲材质注册与 `FluidType` 注册表键/构造桥接 | `RegistryObject` ↔ `DeferredHolder`、1.21.1 `Registries.ARMOR_MATERIAL` ↔ 1.20.1 内联 `ArmorMaterial`、`FLUID_TYPES` 注册键 |
| `ContentRegistrar` / `SpecialOreBlocks` | `content.registry` | `src/main` | 0 `//?` 加载器中立注册视图与特殊矿石集合 SPI（`SpecialOreBlocks.bind`） | 注册 API、`ForgeContent` 绑定 `GTIconSetBlocks::all` ↔ `NeoContent` 绑定 `GTSpecialOreBlocks::all` |
| `GTEngines` / `GTBasicMachines` / `GTBurningBoxes` / `GTSmeltery` / `GTHoppers` / `GTFluids` | `content.registry` | `src/main` | 机器、燃烧箱、熔炉、hopper 与流体家族目录（复用 `GTFlowingFluid` / `FluidTypeBridge`） | 注册归属、holder 类型 |
| `CraftingGridView` / `RecipeLookupCompat` / `CraftingRecipeCompat` | `content.recipe` | `src/bridge` | 合成网格视图、配方查询、序列化器/Codec/`StreamCodec` 包装、自定义成分判定（`isCustomIngredient`）与运行时替换 | `CraftingContainer` ↔ `CraftingInput`、`RecipeHolder`、`isCustom()` ↔ `!isVanilla()`、Codec/`StreamCodec` |
| `GeneratedCraftingSink` / `RuntimeRecipeBatch` / `RuntimeRecipeLifecycle` | `content.recipe` | `src/main` | 0 `//?` 生成配方输出汇（含 `plainShaped`，数据包 JSON 写出委托节点 `CraftingDatapackTarget`）与统一运行时配方批处理编排 | 双节点运行时注入统一与 1.21.1 数据包写出分离 |
| `PacketTransport` | `network` | `src/main` | 0 `//?` 共享同步包线传输 SPI（由 Forge `GTPackets` 与 NeoForge `MachinePayloads.transport()` 绑定） | Forge `SimpleChannel` ↔ NeoForge `CustomPacketPayload` / `PacketDistributor` |
| `JadeCompatIds` / `JadeBridge` / `CompatCommonBridge` / `JeiBridge` / `EmiBridge` | `compat.{jade,common,jei,emi}` | `versions/<node>` | 第三方模组与兼容数据包薄协议桥（0 `//?`）；`src/bridge` 永久禁入 `gregtech/compat/`，业务展示与数据填充留在 `src/main`（严格 0 `//?`；流体/物品传输走 `FluidAmount`/`GTFluidHandler`/`GTItemHandler`，Jade 栈 NBT 走 `NbtCompat`） | Jade 11 ↔ 15、JEI 15 ↔ 19、EMI 1.20 ↔ 1.21、KubeJS 2001 ↔ 2101 与数据包标签/配方键差异 |
| `VertexCompat` / `BakedQuadCompat` / `ClientFluidVisuals` / `BakedModelMap` / `ClientPackFacade` | `client` | `src/bridge` | 顶点发射、`BakedQuad` 烘焙/换贴图、客户端流体贴图/染色查询、模型 map 与 geometry loader 注册/解析统一桥接（pack 构造已收敛至 `BuiltInPackResources`） | `VertexConsumer` 改名、`QuadBakingVertexConsumer`、`IClientFluidTypeExtensions`、`ModelResourceLocation`、missing 哨兵与 `IGeometryLoader`/`IUnbakedGeometry` |
| `ClientRegistrar` / `ClientRegistration` / `ClientEvents` / `ClientModelEvents` | `client` | `src/main` | 0 `//?` 阶段化客户端注册接口、按领域聚合分发、客户端游戏事件统一转发与附加模型事件注册 | 颜色(ARGB)/渲染器/界面/扩展/客户端事件注册与 `Dist.CLIENT` 隔离 |

表中是代表入口；完整判断标准见[Stonecutter 设计](../../stonecutter/design.md#判断准则)，完整门面与位于 `minecraft/src/bridge/java` 的 28 个共享薄基类清单（`GTBlockEntity`、`GTSavedData`、`GTBlock`、`GTDirectionalBlock`、`GTHorizontalDirectionalBlock`、`GTBaseRailBlock`、`GTBushBlock`、`GTFallingBlock`、`GTLiquidBlock`、`GTSaplingBlock`、`GTTransparentBlock`、`GTAbstractArrow`、`GTItem`、`GTBlockItem`、`GTArmorItem`、`GTArrowItem`、`GTTieredItem`、`GTCustomCraftingRecipe`、`GTShapedCraftingRecipe`、`GTShapelessCraftingRecipe`、`GTCustomIngredient`、`GTFlowingFluid`、`GTFluidHandlerItemStack`、`AddonPlatformAdapter`、`BuiltInPackResources`、`GTContainerScreen`、`GTBakedModel`、`GTBakedModelWrapper`）及 3 个能力接口 + 4 个单一职责根类桥接 Mixin 见[共享门面](../../stonecutter/design.md#共享门面)与[共享薄基类与根类能力桥接](../../stonecutter/design.md#共享薄基类与根类能力桥接)。其中 `GTBlockEntity` 统一承接方块实体声明式能力托管（`get{Item,Fluid,Energy}Capability` 返回版本中立 `GTItemHandler`/`GTFluidHandler`/`GTEnergyStorage`，配合 `invalidateBlockCapabilities`/`invalidateBlockCapability`），`GTItem` 与 `GTBlockItem` 通过 `createFluidHandler`（返回 `GTFluidHandlerItem`）收口物品流体能力，`minecraft/src/main/java` 已全面达成 0 `//?` 并物理脱离 Stonecutter 预处理，详见[方块实体声明式能力托管](../../stonecutter/design.md#方块实体声明式能力托管)。`CoverStackData` 已收敛在 `StackData` / `NbtCompat` 之上，内部不再保留 `//?`。

共享 BE 类型通过 `ContentRegistrar.blockEntity` 排队（纳入 `GTBlockEntities.allTypes()`，1.21.1 由 `NeoContent.capabilities` 统一注册块能力）；节点专属 BE 类型（如 Forge 旧存档迁移 `OreBlockEntity`）留在节点类。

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
- 共享单元测试与 GameTest：`minecraft/src/test`（含 `ConfigSpecBridgeTest`、`PacketSyncCodecTest`、`SpecialOreBlocksTest` 等 JUnit 5 单元测试，以及通过 `runGameTestServer` 运行的 GameTest）。
- 应覆盖：版本中立行为、同名方法语义、输入/输出契约、序列化往返。
- 门槛：新增门面必须有契约测试；涉及注册/能力/数据组件的门面补对应节点 GameTest。
