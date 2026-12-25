# Stonecutter 设计：四层结构、门面与语法生成

本文说明跨版本代码的四层组织结构与 `:minecraft` 三目录隔离布局、共享门面与薄基类清单、`HolderLookup.Provider` 基础、`//?` 语法与生成机制、构建期边界守卫，以及方案 A 永久地板边界。

## 四层结构

```text
纯领域层（api/common + core；纯 Java 17，0 //?，无 Minecraft/加载器依赖）
    ▲
    │
共享业务层（minecraft/src/main/java；纯 Java 17，严格 0 //?，脱离 Stonecutter 预处理直接参与双版本编译，只依赖版本中立 API）
    │
    ▼
共享薄基类与共享门面（minecraft/src/bridge/java；经 Stonecutter 处理并并入 sourceSets.main，集中承接 //?）
    │
    ▼
节点实现（minecraft/versions/<node>/src/main/java；只在一个加载器编译，严格 0 //?）
```

- **纯领域层**：`api/common` 与 `core` 中的公共协议、纯 Java 内容定义、规则与状态；不依赖 Minecraft 或加载器类型，严禁出现 `//?`，是跨版本稳定内核。
- **共享业务层**：位于 `minecraft/src/main/java` 的业务规则、内容定义、engine 逻辑（含版本中立的能量/物品/流体传输与存储抽象），以及共享的 `client`/`mixin`/`event`/`network`/`compat` 包；已物理脱离 Stonecutter 预处理、直接参与双版本编译，严格保持 0 `//?`；不 import 节点类；新增公开签名不出现加载器类型（`GTBlocks`/`GTItems` 是已知例外）。
- **共享薄基类与共享门面**：专用共享源根为 `minecraft/src/bridge/java`，经 `stonecutterGenerateBridge` 生成后并入 `:minecraft` 的 `sourceSets.main` 编译单元（不设独立 `bridgeTest`，共享测试统一留在 `minecraft/src/test`）。**共享门面与桥接适配器**提供静态/视图 API 或加载器接口双向适配，内部用 `//?` 吸收小差异或转接节点实现，同名方法必须同义且有调用点；**共享薄基类**承接 Java `@Override` 签名差异与抽象父类强约束，不携带业务字段或状态。
- **节点实现**：位于 `minecraft/versions/<node>/src`，只在一个加载器编译，严禁出现 `//?`；承载加载器专属的注册、生命周期、capability、事件、网络、客户端入口、双节点同构 ABI 基础值对象（`engine.fluid.FluidKey`）、版本分离 Mixin、第三方模组跨版本协议桥（`compat/{common,jade,jei,emi,kubejs}`）与节点专属旧存档迁移。

`:minecraft` 内部按三目录隔离模型组织源码：`minecraft/src/main/java`（业务）、`minecraft/src/bridge/java`（门面/薄基类）与 `minecraft/versions/<node>/src/main/java`（版本分离节点实现）。调用方向为：共享业务层 → 共享薄基类与共享门面 → 节点实现；共享业务层与节点实现按需调用纯领域层。节点实现可以调用共享业务层，但不得把加载器类型泄漏回共享层；节点之间保持隔离。

**当前落位说明**：41 个共享门面与桥接适配器（`Mc`、`LoaderHooks`、`ModelValues`、`ConfigSpecBridge`、`EventBusBridge`、`ModBus`、`WorldgenCodecs`、`BlockCapabilities`、`AdjacentCapabilityCache`、`EnergyAdapters`、`ItemHandlerCompat`、`ItemHandlerAdapters`、`FluidCompat`、`FluidAdapters`、`AddonRecipeMap`、`ToolDamage`、`ShearableCompat`、`ToolAttributeCompat`、`StackCompat`、`StackData`、`NbtCompat`、`HandlerNbt`、`BlockEntityData`、`BlockStateData`、`RegistryContext`、`EnchantmentCompat`、`WrittenBookCompat`、`LootCompat`、`MobEffectCompat`、`PlantSustain`、`DeferredRegistry`、`ArmorMaterialBridge`、`FluidTypeBridge`、`CraftingGridView`、`RecipeLookupCompat`、`CraftingRecipeCompat`、`VertexCompat`、`BakedQuadCompat`、`ClientFluidVisuals`、`BakedModelMap`、`ClientPackFacade`）、28 个共享薄基类（`GTBlockEntity`、`GTSavedData`、`GTBlock`、`GTDirectionalBlock`、`GTHorizontalDirectionalBlock`、`GTBaseRailBlock`、`GTBushBlock`、`GTFallingBlock`、`GTLiquidBlock`、`GTSaplingBlock`、`GTTransparentBlock`、`GTAbstractArrow`、`GTItem`、`GTBlockItem`、`GTArmorItem`、`GTArrowItem`、`GTTieredItem`、`GTCustomCraftingRecipe`、`GTShapedCraftingRecipe`、`GTShapelessCraftingRecipe`、`GTCustomIngredient`、`GTFlowingFluid`、`GTFluidHandlerItemStack`、`AddonPlatformAdapter`、`BuiltInPackResources`、`GTContainerScreen`、`GTBakedModel`、`GTBakedModelWrapper`）、3 个 0-`//?` 能力接口（`TooltipItem`、`TooltipBlock`、`InteractableBlock`）与 4 个单一职责根类桥接 Mixin（`ItemHooksMixin`、`BlockItemHooksMixin`、`BlockHooksMixin`、`BlockBehaviourHooksMixin`），共 76 个文件均已落位在 `minecraft/src/bridge/java`（保持原 `gregtech.*` 包路径；其中 `TooltipItem`、`TooltipBlock`、`InteractableBlock` 与 `HandlerNbt` 4 个文件本身为 0 `//?`，其余 72 个文件承载全部 `src/bridge` 的 `228` 处 `//?` 块）。

`minecraft/src/main/java`（`1,449` 个 Java 文件）已完成全量传输与流体边界隔离并达成 **0 `//?`**，已在构建层物理脱离 Stonecutter 预处理：
- **能量传输**：`GTEnergyStorage`（`src/main`）+ `EnergyAdapters`（`src/bridge`）隔离 `IEnergyStorage`。
- **物品传输**：`GTItemHandler`、`GTItemHandlerModifiable`、`GTItemStackHandler`、`GTItemHandlers`、`GTItemSlot`（`src/main`）+ `ItemHandlerAdapters` / `ItemHandlerCompat`（`src/bridge`）隔离 `IItemHandler` / `ItemStackHandler` / `SlotItemHandler`。
- **流体传输**：双节点 0-`//?` 同构 ABI 的 `FluidKey`（`minecraft/versions/{1.20.1-forge,1.21.1-neoforge}/src/main/java/gregtech/engine/fluid/FluidKey.java`，分别封装 Forge NBT 与 NeoForge `DataComponentPatch`）+ 共享 0-`//?` `FluidAmount`、`GTFluidHandler`、`GTFluidHandlerItem`、`GTFluidTank`、`FluidTankGT`（`src/main`）+ `src/bridge` 适配器与门面（`FluidAdapters`、`FluidCompat`、`AddonPlatformAdapter`、`AddonRecipeMap`、`GTFluidHandlerItemStack`、`GTItem`、`GTBlockItem`、`NbtCompat`、`StackCompat`、`ClientFluidVisuals`）；1.21.1 节点不再使用的 `NativeMachineTankData` 已删除。
- **方块掉落统一与 API 边界**：`SmeltingCrucibleBlock#getDrops` 在 1.20.1 与 1.21.1 上统一无条件返回 `List.of(new ItemStack(this))`（与同族熔炼/机器方块一致）；版本异构 Mixin 与第三方兼容协议桥位于 `minecraft/versions/<node>/src/main/java`（0 `//?`），`src/bridge` 永久禁入 `gregtech/compat/`；`api/minecraft/src` 保持公开 `FluidStack` 签名不变（`24` 个文件、`3` 个含 `//?`、`3` 处方案 A 永久地板导入，待清理为 `0`）。

源码层与模块依赖关系见[架构总览](../README.md)，平台边界的具体位置与验收见[平台边界](../packages/platforms.md)。

## 判断准则

- 两个版本都需要，且没有版本差异 → **共享业务层**。
- 两个版本都需要，差异仅在 API 签名、数据格式或注册归属 → **共享门面**（或承接 `@Override` 签名的**共享薄基类**）；门面必须是唯一路径，不能包两套注册路径。
- 两个版本都需要，但整类依赖不同加载器生命周期/入口 → **节点实现**。
- 只有一个版本需要（含单一节点旧存档迁移类）→ **节点实现**。
- 共享代码需要 import 节点类 → **收进共享门面**。
- 节点类只是转发共享代码，或只是共享代码的陈旧副本 / 第二套注册路径 → **迁入共享代码并删除旧节点路径**。

跨版本裁决顺序与保留 `//?` 的四条门槛见[跨版本裁决原则](README.md#跨版本裁决原则)。

## 共享门面

门面只在共享代码确实需要跨版本能力时建立：公开签名只出现版本中立类型，不得向业务层泄漏 `RecipeHolder`、`CraftingInput`、`ItemInteractionResult`、`RegistryFriendlyByteBuf` 或加载器事件类型；同名方法双端同义；不写纯转发；必须有真实调用点。

当前核心门面（完整边界与验收见[共享门面](../packages/platforms/facade.md)）：

| 门面 | 所在包 | 源根 | 职责 | 吸收的差异 |
| --- | --- | --- | --- | --- |
| `Mc` | `platform` | `src/bridge` | 注册表/`ResourceLocation`/标签与战利品路径、实体/食物/音效/盆栽/短草/剪切动作/引燃/假玩家/开界面、方块实体能力失效通知与日志平台 shim | 注册表与日志 API、单复数目录、`SoundEvent` ↔ `Holder<SoundEvent>`、`FoodProperties`、`pottedBlock`/`shortGrassBlock`/`canShearsHarvest`、`chestsItemsTag`/`woodenChestsItemsTag`、`igniteForSeconds`/`FakePlayerFactory`/`openMenu`、`invalidateCapabilities`（1.21.1 `Level#invalidateCapabilities` ↔ 1.20.1 `GTBlockEntity#invalidateBlockCapabilities`） |
| `LoaderHooks` | `platform` | `src/bridge` | 模组加载查询、配置目录、加载器标识（`loaderId`）、加载器事件钩子与燃料燃烧时间查询 | `ModList`、`FMLPaths.CONFIGDIR`、`"forge"` ↔ `"neoforge"`、`ForgeEventFactory`/`ForgeHooks` ↔ `EventHooks`/`ItemStack#getBurnTime` |
| `ModelValues` | `platform` | `src/bridge` | 服务端安全的模型属性键、构建器与只读视图（由薄基类桥接底层 `ModelData`） | Forge ↔ NeoForge `ModelData` / `ModelProperty` 包名与类型隔离 |
| `ConfigSpecBridge` | `platform` | `src/bridge` | 加载器中立的配置规格构建与默认值安全读取（未绑定配置文件时返回默认值） | `ForgeConfigSpec` ↔ `ModConfigSpec` |
| `EventBusBridge` / `ModBus` | `platform` | `src/bridge` | 模组总线句柄封装（`ModBus`）与模组/游戏事件总线监听器桥接，屏蔽加载器事件类 | `IEventBus` 包名、生命周期事件、游戏事件总线注册、优先级与取消/结果语义 |
| `WorldgenCodecs` | `platform` | `src/bridge` | 结构类型与结构放置类型编解码器工厂桥接 | 1.20.1 `Codec` ↔ 1.21.1 `MapCodec` 返回类型 |
| `EventRegistrar` / `BlockRightClickContext` | `platform` | `src/main` | 0 `//?` 业务事件装配入口（委托 `EventBusBridge`/`ModBus`）与版本中立右键方块事件上下文 | 业务事件集中编排与右键上下文值对象（无 `//?`） |
| `BlockCapabilities` / `AdjacentCapabilityCache` | `engine.capability` | `src/bridge` | 消费侧方块/实体能力查询（`itemHandler` / `entityItemHandler` / `fluidHandler` / `energyStorage`，直接返回版本中立 `GTItemHandler` / `GTFluidHandler` / `GTEnergyStorage`）与六向邻接能力失效缓存 | `ForgeCapabilities` + `LazyOptional` ↔ `Capabilities.*Handler.BLOCK`/`ENTITY` + `BlockCapabilityCache` 与双向适配器转换 |
| `EnergyAdapters` | `engine.energy` | `src/bridge` | `GTEnergyStorage`（`src/main`）与原生 `IEnergyStorage` 的双向适配器（`toNative` / `fromNative`） | Forge ↔ NeoForge `IEnergyStorage` 包名隔离 |
| `ItemHandlerCompat` / `ItemHandlerAdapters` | `engine.inventory` | `src/bridge` | 玩家主背包堆叠插入助手，以及 `GTItemHandler`（`src/main`，含 `GTItemHandlerModifiable`、`GTItemStackHandler`、`GTItemHandlers`、`GTItemSlot`）与原生 `IItemHandler` 双向适配器 | `IItemHandler` / `ItemHandlerHelper` / `PlayerMainInvWrapper` 加载器包名与接口隔离 |
| `ToolDamage` / `ShearableCompat` / `ToolAttributeCompat` | `engine.tool` | `src/bridge` | 物品耐久消耗与损毁通知、可剪切方块掉落提取、主手战斗属性修饰符构建与同步 | 1.20.1 `broadcastBreakEvent` ↔ 1.21.1 `EquipmentSlot`、`IForgeShearable` ↔ `IShearable`、1.20.1 `HideFlags`/`Multimap` ↔ 1.21.1 `ItemAttributeModifiers` |
| `GTToolHelper` / `ToolInteractions` | `engine.tool` | `src/main` | 0 `//?` 工具谓词、耐久、采集规则与工具旋转/连接交互 | 已解耦至 `ToolDamage` / `ToolAttributeCompat` / `ShearableCompat` / `Mc` |
| `StackCompat` / `StackData` / `NbtCompat` / `HandlerNbt` / `BlockEntityData` / `BlockStateData` | `engine.stack` | `src/bridge` | 物品/流体身份比较、`transmuteCopy`、流体 handler、自定义数据、方块实体/方块状态载荷、栈/方块实体/`GTItemStackHandler` NBT 编解码（`HandlerNbt` 本身 0 `//?`；`NbtCompat` 含 `saveFluidOrNull`/`loadFluid`/`computeSavedData`） | 数据组件（`CUSTOM_DATA`/`BLOCK_ENTITY_DATA`/`BLOCK_STATE`）、流体能力、`HolderLookup.Provider` 签名、序列化形状与 `DimensionDataStorage#computeIfAbsent` ↔ `SavedData.Factory` |
| `RegistryContext` / `EnchantmentCompat` / `WrittenBookCompat` / `LootCompat` | `engine.stack` | `src/bridge` | 无 level 注册表上下文（`current` / `currentActive`）、动态附魔读写/重绑定/攻击钩子、成书数据与战利品表/条目数据写入（`applyStackData`） | `EffectiveSide`/`ServerLifecycleHooks`、动态附魔与 `Holder`、`WRITTEN_BOOK_CONTENT`、`LootDataManager` ↔ `ReloadableServerRegistries`、`SetNbtFunction` ↔ `SetComponentsFunction` |
| `MobEffectCompat` | `engine.effect` | `src/bridge` | 药水效果解析、奶桶净化与药水颜色查询（`potionColor`） | `MobEffect` ↔ `Holder<MobEffect>`、`PotionUtils` ↔ `PotionContents`、`curePotionEffects` ↔ `EffectCures.MILK` |
| `FluidCompat` / `FluidAdapters` | `engine.fluid` | `src/bridge` | `FluidAmount`（`src/main`）与原生 `FluidStack` 转换/比对、元数据键、水瓶/桶流体与音效、宽化缓冲编解码，以及 `GTFluidHandler`/`GTFluidHandlerItem`（`src/main`，含 `GTFluidTank`/`FluidTankGT`）与原生 `IFluidHandler`/`IFluidHandlerItem` 双向适配 | `FluidStack` 组件/NBT、`IFluidHandler` 包名、`PotionUtils` ↔ `PotionContents`、桶属性与 `FriendlyByteBuf` 宽化 |
| `FluidKey` | `engine.fluid` | `versions/<node>` | 0 `//?` 双节点同构 ABI 不可变流体身份（`Fluid` + 可选附加元数据），供 `src/main` 的 `FluidAmount` 与流体系统直接复用 | 1.20.1 Forge `CompoundTag` ↔ 1.21.1 NeoForge `DataComponentPatch` |
| `AddonRecipeMap` | `engine.addon` | `src/bridge` | 附属公开 API `AddonRecipes.RecipeMap` 实时视图实现，在 SDK 边界把 `FluidStack` 转为 `FluidAmount` 交给共享引擎 | `FluidStack` 公开 API 参数 ↔ 内部 `FluidAmount` |
| `PlantSustain` | `content.block` | `src/bridge` | 土壤承载植物判定与植物方块谓词适配（`Query` / `Result` / `isVanillaOrLoaderPlant`） | 1.20.1 `IPlantable` / `PlantType` ↔ 1.21.1 `BlockState` / `TriState` |
| `DeferredRegistry` / `ArmorMaterialBridge` / `FluidTypeBridge` | `content.registry` | `src/bridge` | 加载器中立延迟注册 `Entry` 封装、护甲材质注册桥接与 `FluidType` 注册表键/构造桥接 | `RegistryObject` ↔ `DeferredHolder`、1.21.1 `Registries.ARMOR_MATERIAL` ↔ 1.20.1 内联 `ArmorMaterial`、`ForgeRegistries` ↔ `NeoForgeRegistries` `FLUID_TYPES` |
| `ContentRegistrar` / `SpecialOreBlocks` | `content.registry` | `src/main` | 0 `//?` 物品/方块/BE 注册视图与特殊矿石集合 SPI（由节点通过 `SpecialOreBlocks.bind` 绑定） | 注册 API、`ForgeContent` 绑定 `GTIconSetBlocks::all` ↔ `NeoContent` 绑定 `GTSpecialOreBlocks::all` |
| `GTEngines` / `GTBasicMachines` / `GTBurningBoxes` / `GTSmeltery` / `GTHoppers` / `GTManualStations` / `GTFluidPipes` / `GTTanks` / `GTFluids` / `GTFluidItems` / `GTMenuTypes` | `content.registry` | `src/main` | 机器、流体、展示物品与菜单的共享目录（单一注册路径） | 注册归属、holder 类型与 `BuiltInRegistries` 统一查找 |
| `CraftingGridView` / `RecipeLookupCompat` / `CraftingRecipeCompat` | `content.recipe` | `src/bridge` | 合成网格视图、配方表查询、序列化器/Codec/`StreamCodec` 适配、自定义成分判定与运行时配方批处理辅助 | `CraftingContainer` ↔ `CraftingInput`、`RecipeHolder`、`ShapedRecipePattern`、`isCustom()` ↔ `!isVanilla()` 与 Codec/`StreamCodec` |
| `GeneratedCraftingSink` / `RuntimeRecipeBatch` / `RuntimeRecipeLifecycle` | `content.recipe` | `src/main` | 0 `//?` 生成配方输出汇（含 `plainShaped`，数据包 JSON 写出委托节点 `CraftingDatapackTarget`）与统一运行时配方批处理编排 | 1.20.1 `List<Recipe<?>>` ↔ 1.21.1 `List<RecipeHolder<?>>`（由 `RecipeLookupCompat` 与节点 `CraftingDatapackTarget` 吸收） |
| `PacketTransport` | `network` | `src/main` | 0 `//?` 共享同步包线传输 SPI（由节点 `GTPackets` / `MachinePayloads.transport()` 绑定） | Forge `SimpleChannel` ↔ NeoForge `CustomPacketPayload` / `PacketDistributor` |
| `JadeCompatIds` / `JadeBridge` / `CompatCommonBridge` / `JeiBridge` / `EmiBridge` | `compat.{jade,common,jei,emi}` | `versions/<node>` | 第三方模组与兼容数据包薄协议桥（0 `//?`，双端原生编译）；对应 `src/main/java/gregtech/compat/` 仅保留 0 方法体 `//?` 的业务展示与数据填充 | Jade 11 ↔ Jade 15、JEI 15 ↔ JEI 19、EMI 1.20 ↔ 1.21、KubeJS 2001 ↔ 2101 与 Forge ↔ NeoForge 数据包标签/配方键差异 |
| `VertexCompat` / `BakedQuadCompat` / `ClientFluidVisuals` / `BakedModelMap` / `ClientPackFacade` | `client` | `src/bridge` | 顶点发射、`ModelPart` 染色、`BakedQuad` 烘焙/换贴图、流体静态贴图/染色查询、模型 map/missing 哨兵与 geometry loader 注册/解析统一桥接 | `VertexConsumer` 改名、`QuadBakingVertexConsumer`、`IClientFluidTypeExtensions`、`ModelResourceLocation` 与 `IGeometryLoader`/`IUnbakedGeometry` 适配 |
| `ClientRegistrar` / `ClientRegistration` / `ClientEvents` / `ClientModelEvents` | `client` | `src/main` | 0 `//?` 阶段化客户端注册接口、按领域聚合分发、客户端事件统一转发与附加模型事件注册 | 颜色(ARGB)/渲染器/界面/事件注册与 `Dist.CLIENT` 隔离 |

## 共享薄基类与根类能力桥接

共享薄基类用于吸收特定原版子类的 `@Override` 签名、构造参数与 1.21.1 抽象 `MapCodec` stub 差异，严禁塞入业务字段或持久化状态。仅当某项原版根类钩子同时满足“高频横跨多条原版继承树（避免为每个原版子类造空壳 `GT*` 基类）”且“跨大版本签名持续演进（如 tooltip 与方块右键交互）”时，才通过 0-`//?` 能力接口配合无状态、单一职责的根类桥接 Mixin 单点转发；低频或仅集中于已有薄基类继承树的钩子（`onGetUseDuration`、`onPlayerWillDestroy`、`onIsPathfindable` 等）以及构造/父类/生命周期拆分差异一律留在薄基类，保留编译期 `@Override` 检查。下表 28 个共享薄基类与 7 个能力接口/根类 Mixin 均位于 `minecraft/src/bridge/java`（保持原 `gregtech.*` 包路径）：

| 薄基类 / 根类桥接 | 所在包 | 统一钩子与职责 | 吸收的差异 |
| --- | --- | --- | --- |
| `TooltipItem` + `ItemHooksMixin` / `BlockItemHooksMixin` | `content.item` / `mixin` | 物品与方块物品 tooltip（`appendTooltip`，保持方块 tooltip 先于方块物品 tooltip）能力接口及根类单点 Mixin 分发 | `Item#appendHoverText` / `BlockItem#appendHoverText`（`TooltipContext` ↔ `Level`） |
| `TooltipBlock` / `InteractableBlock` + `BlockHooksMixin` / `BlockBehaviourHooksMixin` | `content.block` / `mixin` | 方块 tooltip（`appendTooltip`）与右键交互（`useBlock`）能力接口及根类单点 Mixin 分发 | `Block#appendHoverText`、`BlockBehaviour#use` ↔ `useItemOn`/`useWithoutItem` |
| `GTBlockEntity` | `content.blockentity` | `saveData` / `loadData` / `writeUpdateTag` / `readUpdateTag` / `handleDataPacket` / `buildModelData` 及声明式能力托管（`get{Item,Fluid,Energy}Capability` 返回版本中立 `GTItemHandler`/`GTFluidHandler`/`GTEnergyStorage`，`resolve{Item,Fluid,Energy}Capability` 与 `resolveGTFluidCapability` 适配至原生能力，`invalidateBlockCapabilities` / `invalidateBlockCapability`） | `saveAdditional` / `load`(`loadAdditional`) / `getUpdateTag` / `handleUpdateTag` / `onDataPacket` 的 `HolderLookup.Provider` 签名、`getModelData` 差异，以及 1.20.1 `final getCapability`/`invalidateCaps`/`reviveCaps`（7 槽 `LazyOptional` 缓存）↔ 1.21.1 `NeoContent.capabilities` 经 `GTBlockEntities.allTypes()` 统一注册块能力 |
| `GTSavedData` | `engine.stack` | 世界 `SavedData` 薄基类，通过抽象 `saveData(CompoundTag, @Nullable HolderLookup.Provider)` 统一持久化写出 | `SavedData#save(CompoundTag)` ↔ `SavedData#save(CompoundTag, HolderLookup.Provider)`（加载入口 `SavedData.Factory` 在 `NbtCompat#computeSavedData`） |
| `GTBlock` / `GTDirectionalBlock` / `GTHorizontalDirectionalBlock` / `GTBaseRailBlock` / `GTBushBlock` / `GTFallingBlock` / `GTLiquidBlock` / `GTSaplingBlock` / `GTTransparentBlock` | `content.block` | 9 个方块薄基类，承接 `onGetCloneItemStack` / `onGetExpDrop` / `PlantSustain` 植物承载、`onPlayerWillDestroy`、`onIsPathfindable`、液体/落沙/树苗/透明方块构造及 1.21.1 抽象 `MapCodec` stub（高频 tooltip 与右键交互已剥离至 `TooltipBlock`/`InteractableBlock` + 根类 Mixin，原 `GTRotatedPillarBlock` 已移除） | `getCloneItemStack`、`getExpDrop`、`canSustainPlant`、`playerWillDestroy`（`void` ↔ `BlockState`）、`isPathfindable`、液体 `pickupBlock`/构造、树苗 `TreeGrower`、`GlassBlock` ↔ `TransparentBlock` 及 1.21.1 抽象 `codec()` |
| `GTAbstractArrow` | `content.entity` | 投射物箭矢薄基类，统一箭矢构造与默认拾取物品栈钩子 | 1.20.1 ↔ 1.21.1 `AbstractArrow` 构造器与 `getDefaultPickupItem` 签名 |
| `GTItem` / `GTBlockItem` / `GTArmorItem` / `GTArrowItem` / `GTTieredItem` | `content.item` | 5 个物品薄基类，承接 `onGetUseDuration`、`createFluidHandler`（返回 `GTFluidHandlerItem`）、`mainhandCombatStats`、`allowsEnchanting`、`onCanBeDepleted`、`GTBlockItem#customItemRenderer` / `onVerifyComponentsAfterLoad` 及护甲/箭矢/等级工具专属差异（高频 tooltip 已剥离至 `TooltipItem`） | `Item#getUseDuration`（1 参 ↔ 2 参）、1.20.1 `initCapabilities` 经 `FluidAdapters` 委托 `createFluidHandler`、1.20.1 `initializeClient` / `Multimap` 属性 ↔ 1.21.1 `verifyComponentsAfterLoad` / `ItemAttributeModifiers`、`ArmorMaterial` `Holder`、`ArrowItem#createArrow`/`asProjectile` 与 `Tier` 适配 |
| `GTCustomCraftingRecipe` / `GTShapedCraftingRecipe` / `GTShapelessCraftingRecipe` / `GTCustomIngredient` | `content.recipe` | 3 个合成配方薄基类（`onMatches` / `onAssemble` / `onGetRemainingItems`）与自定义成分薄基类 `GTCustomIngredient`（含 `Type<T>` 双端注册绑定） | 构造器 `id`、`ShapedRecipePattern`、`CraftingContainer` ↔ `CraftingInput`、`RegistryAccess` ↔ `HolderLookup.Provider`、1.20.1 `IIngredientSerializer` ↔ 1.21.1 `IngredientType` |
| `GTFlowingFluid` | `content.registry` | 流动流体薄基类（`Source`、`Flowing` 与 `Properties`） | `ForgeFlowingFluid` ↔ `BaseFlowingFluid` |
| `GTFluidHandlerItemStack` | `engine.fluid` | 实现 `GTFluidHandlerItem` 的物品栈流体存储薄基类（内部组合加载器 `FluidHandlerItemStack`） | 1.21.1 `VESSEL_CONTENTS` `DataComponentType` 构造参数与加载器 `FluidStack` 隔离 |
| `AddonPlatformAdapter` | `engine.addon` | 继承 `AddonPlatform` 的附属平台桥接薄基类，在 SDK 边界把 `FluidStack` 转为 `FluidAmount`（委托子类 `resolveFluid` 与 `FluidCompat`） | 公开 `AddonPlatform` `FluidStack` 签名 ↔ 共享引擎 `FluidAmount` |
| `BuiltInPackResources` | `engine.resource` | 虚拟内置资源包/数据包薄基类、`descriptor(String)` 与 `createPack` 工厂 | `AbstractPackResources` 构造器与 `Pack.readMetaAndCreate`（`PackLocationInfo` / `PackSelectionConfig`） |
| `GTContainerScreen` | `client.gui` | 统一 1.20.1 背景绘制与 `onMouseScrolled` / `forwardMouseScrolled` 滚轮适配 | `renderBackground` 调用时机与 `mouseScrolled` 3 参 ↔ 4 参 |
| `GTBakedModel` / `GTBakedModelWrapper` | `client` | `quads` / `renderTypes` / `particleIcon` / `ambientOcclusionOverride` / `modelData` 统一钩子 | `IDynamicBakedModel` / `BakedModelWrapper` 的 `ModelData`、`ChunkRenderTypeSet` 与 `TriState` AO 签名 |

### 方块实体声明式能力托管

所有共享 `GTBlockEntity` 子类通过基类声明式暴露物品、流体与能量块能力，不再在共享业务类编写 `ForgeCapabilities` / `LazyOptional` / `invalidateCaps` / `reviveCaps` 样板，也不再在 NeoForge 节点维护逐家族方块实体能力注册类：

- **声明钩子**：子类按需覆写受保护钩子 `getItemCapability(@Nullable Direction)`（返回 `GTItemHandler`）、`getFluidCapability(@Nullable Direction)`（返回 `GTFluidHandler`）、`getEnergyCapability(@Nullable Direction)`（返回 `GTEnergyStorage`），默认返回 `null` 表示不支持；`GTBlockEntity` 内部经 `ItemHandlerAdapters` / `FluidAdapters` / `EnergyAdapters` 适配为加载器原生能力。
- **1.20.1 Forge 托管**：`GTBlockEntity` 以 `public final` 固化 `getCapability`、`invalidateCaps` 与 `reviveCaps`，内部使用 7 槽（6 个方向 + `null` 无向）惰性缓存并管理 `LazyOptional` 生命周期；子类禁止覆写这三个加载器方法。覆盖板侧向拦截由 `ComponentCoverCapabilitiesMixin` 统一以 `@Mixin(GTBlockEntity.class)`（`require = 1`）挂接，不再维护逐类 Mixin 目标列表。
- **1.21.1 NeoForge 统一注册**：`NeoContent.capabilities` 遍历 `GTBlockEntities.allTypes()` 为全部已注册 `BlockEntityType` 统一绑定 `Capabilities.ItemHandler.BLOCK`、`Capabilities.FluidHandler.BLOCK` 与 `Capabilities.EnergyStorage.BLOCK`，并通过 `resolveItemCapability` / `resolveFluidCapability` / `resolveEnergyCapability`（在 `isRemoved()` 后返回 `null`）分发；12 个旧的 NeoForge 方块实体能力注册类已删除，`FluidCapabilities` 仅保留 5 项物品流体能力（`registerItem`）注册，其中 `WoodenBucketItem` 与 `PortableFluidContainerItem` 统一调用 `GTItem#createFluidHandler` / `GTBlockItem#createFluidHandler`。
- **双端失效对等**：动态切换暴露面或底层 handler 时，子类调用 `invalidateBlockCapabilities()`（全槽失效）或 `invalidateBlockCapability(side)`（单面失效）；外部调用方统一使用 `Mc.invalidateCapabilities(level, pos)`（1.21.1 调用 `Level#invalidateCapabilities(pos)`，1.20.1 若目标为 `GTBlockEntity` 则调用 `invalidateBlockCapabilities()`）。

## Provider 基础

`HolderLookup.Provider` 是 Codec 解析注册表条目时使用的上下文。1.20.5 起物品/流体栈与方块实体序列化改为 Codec 驱动，编解码需要它；1.20.1 中该类型已存在（`RegistryAccess extends HolderLookup.Provider`），缺的是 vanilla 方法重载。

- 服务端由 `WorldLoader` 构建，客户端在 1.21.1 由 `ClientboundRegistryDataPacket` 同步；重载或切换世界后会失效，**禁止缓存到静态字段**。
- 无 level 路径（`getUpdateTag`、客户端 tooltip 等）通过 `RegistryContext` 按侧解析：`RegistryContext.current()` 按“当前服务端 → 客户端连接 → 内置注册表基线”返回非空上下文；`RegistryContext.currentActive()` 按当前逻辑侧返回活跃世界上下文（无活跃世界时返回 `null`）。
- `Holder` 身份跨注册表快照会变化；`ItemEnchantments` 按身份比较，跨快照混用需经 `EnchantmentCompat` 重新绑定。

## 语法与生成

### 源码输入目录

| 输入 | 路径 | 是否经 Stonecutter | 约束与说明 |
| --- | --- | --- | --- |
| 主模组共享业务源码 | `minecraft/src/main/java/` | 否 | 纯 Java 17，严格 0 `//?`（`1,449` 个 Java 文件）；`minecraft/build.gradle` 从 `stonecutterPrepare`/`stonecutterGenerate` 排除 `java/**` 并直接将 `parent/src/main/java` 挂入 `sourceSets.main.java`，`compileJava` 依赖 `stonecutterGenerateBridge` 而非 `stonecutterGenerate` |
| 主模组共享资源输入 | `minecraft/src/main/resources/` | 是 | 仅对 `**/*.json` 与 `**/*.mcmeta` 启用条件处理，并在完整 JSON 文档中自动双向替换 `forge:composite` ↔ `neoforge:composite` |
| 主模组共享门面与薄基类输入 | `minecraft/src/bridge/java/` | 是 | 已承接 41 个共享门面与桥接适配器、28 个共享薄基类、3 个 0-`//?` 能力接口与 4 个单一职责根类桥接 Mixin（共 76 个文件，其中 72 个含 `//?`），经 `stonecutterGenerateBridge` 生成后并入 `:minecraft` `sourceSets.main`；无独立 `bridgeTest` |
| 主模组共享测试输入 | `minecraft/src/test/` | 是 | 共享 JUnit 5 单元测试与 GameTest（经 `stonecutterGenerateTest` 生成） |
| 主模组节点输入 | `minecraft/versions/<node>/src/<sourceSet>/` | 否 | 仅在单一加载器编译，严格 0 `//?` |
| 游戏侧 API 共享输入 | `api/minecraft/src/main/` | 是 | 由 `:api-platform:<node>` 处理；保持公开 `FluidStack` 签名不变，`24` 个文件中待清理 `//?` 为 `0`（仅余 `3` 处方案 A 永久地板 `FluidStack` 导入切换） |
| 公共 API 与纯领域层 | `api/common/`、`core/` | 否 | 纯 Java 17，严格 0 `//?` 且禁止引用 Minecraft/加载器类型 |

节点由 [settings.gradle](../../../settings.gradle) 定义：`1.20.1-forge` 与 `1.21.1-neoforge`。

### `//?` 写法规范

```java
//? if >=1.21.1 {
/*        return handler.serializeNBT(lookup);
*///?} else {
        return handler.serializeNBT();
//?}
```

- **结构完整与括号对称**：分支保持完整语法片段；两侧 `{`/`}` 净增量必须一致，禁止用空分支的 `//? if >=1.21.1 { //?} else { ... //?}` 替代单侧 `//? if <1.21.1 { ... //?}`。
- **导入与注解位置**：所有条件 `import` 必须位于类 Javadoc 之前；类级注解（如 `@EventBusSubscriber`）的 `//?` 紧贴类声明之前。
- **非活动分支注释纪律**：活动节点为 `1.20.1-forge`，非活动 `>=1.21.1` 分支整体包裹在 `/* ... *///?}` 中；分支内注释优先使用 `//`，避免内嵌 `*/` 提前截断块注释。
- **共享调用直写**：两版本有同名同义方法时直接调用共享方法，构造器、常量与版本无关逻辑保持单份。
- **资源侧规则**：[minecraft/build.gradle](../../../minecraft/build.gradle) 仅对 `**/*.json` 与 `**/*.mcmeta` 启用条件处理，并在完整 JSON 文档中自动双向替换 `forge:composite` ↔ `neoforge:composite`（Java 文本块不参与替换）。

### 增量生成与 Spotless

- `minecraft/src/main/java` 已物理脱离 Stonecutter 预处理：[minecraft/build.gradle](../../../minecraft/build.gradle) 从 `stonecutterPrepare` 与 `stonecutterGenerate` 中排除 `java/**`，将 `parent/src/main/java` 直接挂入 `sourceSets.main.java`，并让 `compileJava` 仅依赖 `stonecutterGenerateBridge`（不再依赖 `stonecutterGenerate`）。`stonecutterGenerate` 仅处理 `minecraft/src/main/resources`（如 `forge:composite` ↔ `neoforge:composite` JSON 替换），`stonecutterGenerateTest` 处理 `minecraft/src/test`，`stonecutterGenerateBridge` 将 `minecraft/src/bridge/java` 输出到 `build/generated/stonecutter/bridge/java` 后并入 `:minecraft` `sourceSets.main.java` 一并编译（禁用独立的 `bridge` 编译/打包任务，不产生重复类输出）。所有生成任务均采用增量同步（[incremental-stonecutter.gradle](../../../gradle/incremental-stonecutter.gradle)），仅重写变更文件并清理失效产物。**生成副本不是修复位置**，所有修改回到共享输入或节点输入。
- 根构建快捷入口（[stonecutter-native.gradle](../../../gradle/stonecutter-native.gradle)）：`./gradlew compileBothPlatforms` 编译双节点主源码，`./gradlew assembleBothPlatforms` 组装双节点发行包。GameTest 模板只维护一份 `minecraft/src/test/templates/*.nbt`，由 `processTestResources` 按节点映射到 `structures/` 或 `structure/`。
- Spotless 覆盖 `minecraft/src/main/java`（现已全部进入 Spotless 格式化范围）与 `minecraft/src/bridge/java`，统一排除 `**/generated/**` 及含 `//?` 的共享 Java 文件；删除文件内最后一个 `//?` 后该文件会进入 Spotless 范围，格式化 diff 变大属预期。
- **构建期边界守卫**（定义于 [architecture-checks.gradle](../../../gradle/architecture-checks.gradle)，注册为根工程任务并挂入 `./gradlew check`，不额外引入数值棘轮）：
  - `checkCorePurity`（同时挂入 `:core:check`）：扫描 `api/common/src/main/java` 与 `core/src/main/java`，存在任意 `net.minecraft.*` / `net.minecraftforge.*` / `net.neoforged.*` 导入或任意 `//?` 标记即失败。
  - `checkBridgeBoundaries`（同时挂入 `:minecraft:<node>:check`）：
    - 对 `minecraft/src/main/java` 执行 `[MAIN_STONECUTTER_MARKER]`（严禁 `//?`）与 `[MAIN_DUPLICATE_NODE_PATH]`（禁止与任意版本节点 `src/main/java` 同路径重名）；
    - 对版本节点源码（`minecraft/versions/*/src/main/java` 与 `minecraft/versions/*/src/test/java`）执行 `[VERSION_NODE_STONECUTTER_MARKER]`（严禁 `//?`；因此其版本节点扫描范围含 `src/test/java`，当前共 `135` 个文件 = `69` Forge main + `61` NeoForge main + `5` NeoForge test，而本地审计脚本 `audit_stonecutter_matrix.py` 仅扫描节点 `src/main/java`，共 `130` 个文件）；
    - 禁止版本节点存在 `src/bridge/**`（`[VERSION_NODE_BRIDGE_OVERRIDE]`）与 `minecraft/src/bridge/resources/**`（`[BRIDGE_FORBIDDEN_RESOURCES]`）；
    - 对 `minecraft/src/bridge/java` 执行重名路径（`[BRIDGE_DUPLICATE_PATH]`）、禁止测试类（`[BRIDGE_FORBIDDEN_TEST]`）、禁止落入具体业务内容/装配/兼容包（`[BRIDGE_FORBIDDEN_PACKAGE]`，涵盖 `content/blockentity/{machine,sensor,misc,inventory,energy,tool}`、`content/{nuclear,bumble,plant,food,hazard,damage,material,multiblock,machine,cover,transport,storage,energy,fluid,world,worldgen,loot,book,logistics,creative}`、`event`、`compat`、`bootstrap`、`engine/machine`）及禁止导入上述业务包（`[BRIDGE_FORBIDDEN_IMPORT]`）的确定性校验（无 Java 文件时正常通过）。

### vcsVersion 与 active

| 配置 | 位置 | 当前值 | 含义 |
| --- | --- | --- | --- |
| `vcsVersion` | [settings.gradle](../../../settings.gradle) | `1.20.1-forge` | 版本控制中保留的分支形态 |
| `stonecutter.active` | [minecraft/stonecutter.gradle](../../../minecraft/stonecutter.gradle)、[api/minecraft/stonecutter.gradle](../../../api/minecraft/stonecutter.gradle) | `1.20.1-forge` | 当前编译与生成的活动节点 |

日常开发保持两者均为 `1.20.1-forge`；确需临时切换活动节点时，提交前必须恢复为 `1.20.1-forge` 并确认无意外改写。

## 方案 A 永久地板

除可收敛的 `Actionable Backlog`（薄基类、直接去除、共享门面、随正文消除）外，以下四类加载器与第三方边界差异按**方案 A 永久地板**（`FLOOR_KEEP`）口径认账保留，不纳入常规清理队列：

1. **Capability 暴露与注册**：`ForgeCapabilities` ↔ `Capabilities`、`LazyOptional` ↔ `Optional`、`getCapability` / `invalidateCaps` / `reviveCaps` / `initCapabilities` 及对应 import。跨方块查询已由 `BlockCapabilities` 与 `AdjacentCapabilityCache` 收敛，方块实体能力暴露已由 `GTBlockEntity` 声明式托管，物品流体能力已由 `GTItem#createFluidHandler` / `GTBlockItem#createFluidHandler` 收口；**`minecraft/src/main/java` 整体保持 0 `//?`**，全仓 `capability-api` 共 `12` 块且全部集中在 `minecraft/src/bridge`（`AdjacentCapabilityCache` `6`、`BlockCapabilities` `2`、`GTBlockEntity` `2`、`GTItem` `1`、`GTBlockItem` `1`）。
2. **纯 Loader 1:1 包名导入切换**：顶部 `import` 中 `net.minecraftforge.*` ↔ `net.neoforged.neoforge.*` 的 1:1 数据与能力接口替换（由审计脚本 `FLOOR_LOADER_TYPE_RE` 精确限定为 `fluids.{FluidStack,FluidType,FluidUtil,FluidTank,capability.{IFluidHandler,IFluidHandlerItem,templates.FluidTank,*},*}`、`items.{IItemHandler,IItemHandlerModifiable,ItemStackHandler,ItemHandlerHelper,SlotItemHandler,wrapper.{InvWrapper,RangedWrapper},*}`、`energy.{IEnergyStorage,EnergyStorage,*}` 及 `capabilities.*` / `common.capabilities.*` / `common.util.LazyOptional`，不引入构建期源码文本替换）。业务层 `minecraft/src/main/java` 经 `GTEnergyStorage` / `GTItemHandler*` / `FluidAmount` / `GTFluidHandler*` 与双节点 `FluidKey` 隔离后已不再需要此类导入，该地板现仅存在于 `minecraft/src/bridge` 与 `api/minecraft/src`（`3` 处公开 `FluidStack` 签名导入保留不变）。
3. **第三方 Mod 联动**：`compat/` 下 Jade / JEI / EMI / KubeJS 跨版本协议桥已全部收口至 `minecraft/versions/<node>/src/main/java/gregtech/compat/`（0 `//?`，双端原生编译），`minecraft/src/main/java/gregtech/compat/` 已整体归零（0 `//?`，统一使用 `FluidAmount`/`GTFluidHandler`/`GTItemHandler` 与 `NbtCompat`）。
4. **Mixin 目标签名差异**：含版本/加载器差异的共享 Mixin 已全部收口至 `minecraft/versions/<node>/src/main/java/gregtech/mixin/`（0 `//?`）与 `minecraft/src/bridge/java/gregtech/mixin/`（4 个单一职责根类桥接 Mixin），`minecraft/src/main/java/gregtech/mixin/` 保持 0 `//?`。

`SmeltingCrucibleBlock#getDrops` 已在双端统一无条件返回 `List.of(new ItemStack(this))`（与同族熔炼及机器方块一致），`minecraft/src/main/java` 全目录不再保留任何 `//?` 条件块。

全量闭环扫描、二维归因矩阵与 14 项硬违规检查由本地审计工具提供，详见 [Stonecutter 静态审计工具](../../../tools/stonecutter/README.md)。

## 相关页面

- [平台边界](../packages/platforms.md)
- [共享门面](../packages/platforms/facade.md)
- [Forge 实现](../packages/platforms/forge.md)
- [NeoForge 实现](../packages/platforms/neoforge.md)
- [Stonecutter 静态审计工具](../../../tools/stonecutter/README.md)
