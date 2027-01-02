# 易碎 API、静默陷阱与高版本演进清单

本文记录跨 `1.20.1 → 1.21.1 → 1.21.2–1.21.11 → 26.1 / 26.2` 的原版与加载器破坏面、跨平台静默语义陷阱、Mixin 脆弱域与多版本拆分观察对象。

## 一、已隔离的易碎类型与跨平台静默陷阱

以下高频破坏面在 `1.20.1 ↔ 1.21.1` 已分裂且在 `1.21.2–26.x` 持续重构，统一经由 `src/bridge` 与 `versions/<node>` 隔离，业务层不得绕开：

| 易碎类型 / 子系统 | 跨版本破坏轨迹（1.20.1 → 1.21.1 → 1.21.9+ / 26.x） | 隔离入口与跨平台静默陷阱 |
| --- | --- | --- |
| **流体、物品、能量传输**<br>`IFluidHandler` / `IItemHandler` / `IEnergyStorage` / `FluidStack` / `FluidUtil` | 1.20.1 Forge 包名 → 1.21.1 NeoForge 包名与 `FluidStack` 组件化 → **1.21.9+/26.1 事务型 Transfer API**（`ResourceHandler<FluidResource\|ItemResource>`、`EnergyHandler`、`ItemAccess`、`Transaction`/`SnapshotJournal`、`Capabilities.{Fluid,Item,Energy}.BLOCK`、`transfer.fluid.FluidUtil`） | 业务层使用 `GTEnergyStorage`、`GTItemHandler*`、`FluidKey`+`FluidAmount`+`GTFluidHandler*`；升 26.x 时在适配层补事务桥接。<br>**静默陷阱**：① `FluidStack#equals/hashCode` Forge 按值、NeoForge 按引用（不可作 `Map` 键，须用 `FluidKey`）；② `FluidStack.EMPTY` 构造形态不同，判空只用 `isEmpty()`；③ 空栈 `setAmount/grow/shrink` Forge 抛异常而 NeoForge 静默忽略；④ 空栈 `save` NeoForge 抛异常（须用 `saveOptional`）；⑤ 1.20.1 `SlotItemHandler` 查容量时会临时清空槽位（由 `GTItemSlot` 规避）；⑥ 26.1 `WorldlyContainerWrapper` 在 `side == null` 时跳过面检查，空 `validBlocks` 的共享 `BlockEntityType` 需按方块显式注册能力 |
| **Capability 暴露与查询**<br>`ForgeCapabilities` / `LazyOptional` / `RegisterCapabilitiesEvent` | 1.20.1 `LazyOptional` + `getCapability`/`invalidateCaps`/`reviveCaps` → 1.21.1 `RegisterCapabilitiesEvent` + `Level#getCapability` → 26.1 `Capabilities.{Item,Fluid,Energy}` | `GTBlockEntity` 声明式托管 + `BlockCapabilities` + `AdjacentCapabilityCache` + `Mc.invalidateCapabilities` |
| **物品 NBT / DataComponents**<br>`ItemStack#getTag` / 附魔 / 成书 / 药水 / 战利品 | 1.20.5 移除 `ItemStack` NBT 改 `DataComponents`；附魔改注册表 `Holder<Enchantment>`；`ItemStack#parseOptional` 替代 `of`；26.1 耐久值严格夹紧 `[0, maxDamage]`（`maxDamage=0` 时不能借用 damage 存子类型） | `StackData`、`StackCompat`、`BlockEntityData`、`BlockStateData`、`EnchantmentCompat`、`WrittenBookCompat`、`MobEffectCompat`、`LootCompat` |
| **注册表上下文与动态 `Holder`**<br>`HolderLookup.Provider` / `RegistryAccess` / `Holder<T>` | 1.20.1 `RegistryAccess` 已实现 `HolderLookup.Provider` 但原版方法大多未传入该参数 → 1.20.5+/1.21.1 Codec、NBT 序列化与动态附魔强制传入 `Provider` → 1.21.6+/26.1 BE 持久化切为内建上下文的 `ValueInput`/`ValueOutput` | 无 `Level` 路径（`getUpdateTag`、客户端 tooltip 等）经 `RegistryContext.current()`（活跃服务端 → 客户端连接 → 内置注册表基线）或 `currentActive()` 解析；跨快照附魔经 `EnchantmentCompat` 重绑定。<br>**静默陷阱**：① 服务端由 `WorldLoader` 构建、1.21.1 客户端由 `ClientboundRegistryDataPacket` 同步，重载或切换世界后即失效，**严禁静态缓存**；② `Holder` 身份跨注册表快照变化，`ItemEnchantments` 按身份比较，混用旧快照 `Holder` 会导致附魔匹配静默失效 |
| **高频 Tooltip 与方块交互**<br>`appendHoverText` / `BlockBehaviour#use` | 1.21.1 `use` 拆为 `useItemOn(ItemInteractionResult)` + `useWithoutItem`；**1.21.2 移除 `ItemInteractionResult`** 合并回 `InteractionResult`；**1.21.5 移除 `Block#appendHoverText`** 且 `Item#appendHoverText` 改用 `TooltipDisplay` + `Consumer<Component>` | `TooltipItem`、`TooltipBlock`、`InteractableBlock` + 4 个根类桥接 Mixin（升 1.21.5+ 移除 `BlockHooksMixin` 并在 `BlockItemHooksMixin` 分发 `TooltipBlock`） |
| **护甲、配方查询与自定义成分**<br>`ArmorItem` / `RecipeHolder` / `ICustomIngredient` | 1.21.1 引入 `RecipeHolder`/`CraftingInput` 与 `Registries.ARMOR_MATERIAL`；1.21.2+ `RecipeManager` 拆分 `RecipeMap`/`RecipeDisplay`/`RecipePropertySet`、移除 `replaceRecipes` 改 `ModifyRecipeJsonsEvent`；**26.x 移除 `ArmorItem`** 改 `Item` + `DataComponents.EQUIPPABLE` | `GTArmorItem` + `ArmorMaterialBridge`、`RecipeLookupCompat`、`CraftingRecipeCompat`、`GTCustomIngredient`、`GTCustomCraftingRecipe` |
| **网络、配置与事件总线**<br>`SimpleChannel` / `ForgeConfigSpec` / `@EventBusSubscriber` | 1.21.1 改 `CustomPacketPayload` + `StreamCodec` + `ModConfigSpec`；26.x 移除 `@EventBusSubscriber(bus = ...)`、拆出 `RegisterClientPayloadHandlersEvent` + `ClientPacketDistributor`、改 `Add{Client,Server}ReloadListenersEvent` | `PacketTransport`、`ConfigSpecBridge`、`EventBusBridge`、`ModBus` |
| **第三方模组联动**<br>Jade / JEI / EMI / KubeJS | 跨大版本协议与渲染参数频繁重构（如 1.21.2+/26.x `RecipeDisplay`/`SlotDisplay`、26.1 JEI `draw` 改 `GuiGraphicsExtractor`、Jade 改 `ResourceHandler`） | 查看器中立展示层收口于 `compat.common.dynamic`（0 EMI/JEI import，与 1.21.2+/26.x `RecipeDisplay`/`SlotDisplay` 对齐）；平台适配隔离在 `minecraft/versions/<node>/src/main/java/gregtech/compat/`（`0 //?`），`src/bridge` 禁入 |

## 二、面向 `1.21.2–26.x` 的已知易碎面

以下原版 API 在 `1.20.1` 与 `1.21.1` 之间兼容，因此在 `src/main` 直接调用；但在 `1.21.2–26.x` 存在明确破坏性变更，新增代码须遵守下表纪律以控制升级成本：

| 易碎面 | 破坏版本与变化 | 分布与收口抓手 | 开发纪律与升级路径 |
| --- | --- | --- | --- |
| **资源标识**<br>`ResourceLocation` → `Identifier` | **26.1**：`ResourceLocation` 全局改名 `Identifier`（含 `ResourceLocationException` → `IdentifierException`、`ResourceKey#location()` → `identifier()`） | 全仓广泛使用（统一用 `.parse`/`.fromNamespaceAndPath`）；构造入口 `Mc.id(...)` | 优先通过 `Mc.id(...)` 构造，不在跨层接口无必要透传 `ResourceLocation`；升 26.x 时机械替换或集中收口 |
| **方块实体持久化**<br>`CompoundTag` + `HolderLookup.Provider` → `ValueInput` / `ValueOutput` | **1.21.5**：`CompoundTag` 读取改 `get*Or` / `getCompoundOrEmpty` / `getListOrEmpty` / `keySet()`、`putUUID/getUUID` 移除；**1.21.6 / 26.1**：BE 读写改 `ValueInput`/`ValueOutput`，`applyImplicitComponents` 改 `DataComponentGetter` | 宿主数据走 `GTBlockEntity#saveData`/`loadData` 与 `NbtCompat`；附件走 `saveAttachments`/`loadAttachments`，复制到物品时核对 `removeItemAttachments` | 不绕开 `GTBlockEntity` 覆写原生持久化方法；升 1.21.6+/26.1 可先在 `GTBlockEntity` 用 `ValueOutput#store(CompoundTag)` / `ValueInput#read(CompoundTag.CODEC)` 一次桥接 |
| **世界存档 `SavedData`** | **1.21.5+**：`SavedData.Factory` + `save` 改 `SavedDataType<T>(id, factory, codec)`（注意原版保存 `SavedData` 早于区块 BE，必要时在 `LevelEvent.Save` 刷新脏标记） | 收口于 `GTSavedData` + `NbtCompat#computeSavedData` | 新增世界级持久化继承 `GTSavedData`，单点升级 |
| **方块移除与形态更新**<br>`onRemove` / `updateShape` | **1.21.2**：`updateShape` 新增 `LevelReader`、`ScheduledTickAccess`、`RandomSource`；**1.21.5**：`onRemove` 移除，拆为 `BlockEntity#preRemoveSideEffects` 与 `BlockBehaviour#affectNeighborsAfterRemoval` | `content.block`、`content.transport` 与机器/容器方块 | 严禁放入根类 Mixin；升 1.21.2+/1.21.5+ 时在 `GTBlock` / `GTBlockEntity` 提供受保护钩子 |
| **注册属性**<br>`Properties#setId` | **1.21.2**：`Item.Properties` 与 `BlockBehaviour.Properties` 构造对象前必须显式调用 `.setId(ResourceKey)` | `content.registry`、`DeferredRegistry`、`ContentRegistrar` | 保持方块/物品经统一工厂注册，不散落裸 `new Block`/`new Item`；升 1.21.2+ 在注册工厂集中注入 `setId` |
| **交互结果枚举**<br>`InteractionResult` / `InteractionResultHolder` | **1.21.2**：移除 `ItemInteractionResult` 与 `InteractionResultHolder`，统一归入 `InteractionResult`（新增 `TRY_WITH_EMPTY_HAND` / `SUCCESS_SERVER`） | 方块右键在 `InteractableBlock`；物品右键在 `content.item` | 方块右键统一实现 `InteractableBlock`；物品右键升 1.21.2+ 时集中改签名 |
| **模型管线**<br>`BakedModel` / `BakedQuad` / `ModelData` | **1.21.4**：物品拆至数据驱动 `ItemModel`（`assets/<ns>/items/*.json`）+ `ItemStackRenderState`（**GUI 缓存陷阱**：贴图、顶点色与形变须写入 `appendModelIdentityElement`，动态模型须 `setAnimated()`）；方块重构为 `BlockStateModel` / `DynamicBlockStateModel` + `QuadCollection` | `client` 模型包；`GTBakedModel*`、`ModelValues`、`BakedModelMap`、`ClientPackFacade` | `src/main` 禁止直接引用加载器 `ModelData` 或 `ModelResourceLocation`；升 1.21.4+ 沿客户端门面与薄基类替换实现 |
| **方块实体与世界渲染**<br>`BlockEntityRenderer` / `RenderType` / `PoseStack` / `VertexConsumer` | **1.21.5**：着色器 JSON 改 `RenderPipeline`；**1.21.9+/26.1**：BER 拆为**提取/提交两阶段**（`BlockEntityRenderState` + `extractRenderState` + `submit(SubmitNodeCollector, CameraRenderState)`）；区块渲染层拆出 `ChunkSectionLayer`，光照改 `LightCoordsUtil.pack`，线条需 `setLineWidth`；**26.2**：轮廓自定义事件改 `SubmitNodeCollector` | `client` 渲染器包；`VertexCompat`、`BakedQuadCompat` | 渲染数据提取与状态计算分离，不在渲染回调修改世界/BE 状态；升 1.21.9+/26.1 逐批迁至 `BlockEntityRenderState` |
| **GUI 与屏幕**<br>`GuiGraphics` / `Screen` / `AbstractContainerScreen` | **1.21.5**：`blit` 引入 `RenderPipelines.GUI_TEXTURED`；**26.1**：`GuiGraphics` 改名 `GuiGraphicsExtractor`（`render`→`extractRenderState`、`drawString`→`text`、文字强制 ARGB、`pose()` 改 2D 矩阵、`nextStratum()` 替代 Z 偏移、`mouseClicked` 改 `MouseButtonEvent`、`AbstractContainerScreen` 构造增宽高）；**26.2**：`Minecraft.screen`/`getOverlay()` 迁至 `client.gui` | `client.gui` 与 `compat.{emi,jei}`；`GTContainerScreen`、`GuiTemplate` | 界面绘制经 `GTContainerScreen` 与 `GuiTemplate` 封装，不扩散原始 `PoseStack`/OpenGL 状态操作 |
| **注册表、网络、菜单与世界微调**<br>`BuiltInRegistries` / `FriendlyByteBuf` / `Level` / `Player` | **26.1**：`BuiltInRegistries.*.get` → `getValue`；`level.isClientSide` → `isClientSide()`、`getMinBuildHeight()` → `getMinY()`；`serverPlayer.serverLevel()` → `level()`；`displayClientMessage` → `sendSystemMessage`/`sendOverlayMessage`；`hasPermissions` → `permissions().hasPermission(...)`；`GameProfile#getId/getName` → `id()/name()`；`ClickType` → `ContainerInput`；`ChunkPos.x/z` → `x()/z()`；`getBurnTime` 需 `level.fuelValues()`；无混淆 Mojmap + Java 25 | `content`、`engine`、`network`、`worldgen`；高频入口在 `Mc`、`LoaderHooks`、`PacketTransport` | 高频平台查询经由 `Mc`/`LoaderHooks` 收口，不自行构造假 `Level` 子类或反射适配 |

## 三、Mixin 脆弱域账本

Mixin 准入阶梯、MixinExtras 规范、外部模组特例护栏与存量排他注入清退白名单统一维护在[Mixin 准入与兼容规范](../mixin/README.md)与[白名单台账](../mixin/whitelist.md)；本节仅聚焦跨大版本升级时的目标类脆弱度。

| 子系统领域 | 落位源根 | 代表目标类与注入形态 | 脆弱度与维护要点 |
| --- | --- | --- | --- |
| **根类能力桥接** | `src/bridge`（`gregtech.bridge.mixin` / `gregtech-bridge.mixins.json`） | `Item`、`BlockItem`、`Block`、`BlockBehaviour`（`@Inject`） | **高**：吸收 `appendHoverText`（1.21.5）与 `useItemOn`（1.21.2）签名变化，不扩充新的根类桥接 Mixin |
| **客户端渲染、搜索与旁观** | `src/main` + `1.20.1` | `LiquidBlockRenderer`、`TerrainParticle`、`GameRenderer`、`Gui`、`ClientLanguage`、`SuffixArray`、`CreativeModeInventoryScreen` | **高**：受 1.21.4–26.1 渲染与搜索管线重构冲击最大；`SuffixArrayMixin` 检测到 `jecharacters`/`modernfix` 时由 `GTMixinConfigPlugin` 退让 |
| **储罐延后与采集掉落** | `src/main` + 双节点 | `Block`、`CommonHooks` | **高**：双端 `TankHarvestMixin` 在储液桶交付期间延后原生 `dropResources`（无工具重载、Forge 含 `dropXp` 重载、NeoForge 常规重载），升级时用 `TankAutoOutputTests` 核对结算及事件取消；`AutoCollectDropMixin` 含 `@Redirect`，高版本优先改事件或 `@WrapOperation`；`EnchantmentHarvestMixin`（手动工具采集转换与火焰附加 III 熔炼）为**中**（覆盖板物理/信号/踩踏、破坏/掉落与侧向能力门控均已迁至宿主原生实现，双端 0-Mixin） |
| **配方与形态转换** | `src/main` + 双节点 | `RecipeManager`、`RecipeBookComponent`、`ServerPlaceRecipe`、`CraftingInput`、`RecipeCache`、`FullTextSearchTree`、`ServerPlayerGameMode` | **高**：受 1.21.2+ 配方册、`RecipeMap` 与 `CraftingInput` 大改影响 |
| **坩埚空腔物理保护** | `src/main` | `BaseFireBlock`、`FireBlock`、`BlockItem`、`BucketItem`、`SolidBucketItem`、`FlowingFluid`、`FallingBlockEntity`、`SmallFireball` | **中**（`FallingBlockEntity`、`SmallFireball` 含 `@Redirect`，为**高**） |
| **工具、耐久、战斗与矿车** | `src/main` + 双节点 | `AbstractMinecart`、`AbstractArrow`、`Item`、`ItemStack`、`DamageSource`、`EnderMan`、`Entity`、`LivingEntity` | **高**：`AbstractMinecartSpeedCapMixin` 受 1.21.2 矿车物理重写影响、`MaterialArrowEnchantmentMixin` 含 `@Redirect`；其余**中** |
| **世界生成、矿脉与结构缓存** | `src/main` | `LevelChunk`、`ServerLevel`（仅 `@Unique`）、`BlockStateBase`、`ItemStack`、`Entity`、`OreFeature`/`ScatteredOreFeature`、`OreVeinifier` | **低–中** |
| **第三方兼容 Mixin** | `src/main` + 双节点 | Jade `HarvestToolProvider`、Polymorph `AbstractRecipeData`/`RecipeCache`、`EmiFocusHookMixin`（EMI 公开类 `EmiApi#pruneSources`/`pruneUses`，`@Pseudo`、`remap = false`、`require = 0`） | **中–高**：绑定外部模组类，随联动模组升级核对；均由 `GTMixinConfigPlugin` 按目标模组存在性条件加载，`EmiFocusHookMixin` 另受 `compat.emi_focus_lookup` 开关保护，未命中静默降级 |
| **1.20.1 封包上限扩容** | `1.20.1` | `ClientboundCustomQueryPacket`、`Varint21FrameDecoder`、`Varint21LengthFieldPrepender` | **低（1.21+ 不需要）**：用于绕过 1.20.1 登录阶段 `S2CRegistry` 与大配方表封包/帧长上限；使用 `Math.max` 并在 `packetfixer`/`xlpackets` 存在时由 `GTMixinConfigPlugin` 退让 |
| **状态表内存优化** | `src/main` | `StateHolder#populateNeighbours` | **中**：检测到 `ferritecore` 时由 `GTMixinConfigPlugin` 退让 |
| **Accessor 与 Mixin 插件** | `src/main` + 双节点 | `BaseSpawner`、`Ingredient`/`TagValue`（仅 Forge 静态配方只读检查）、`PotionBrewing`/`Mix`、`GTMixinConfigPlugin` | **低–中** |

## 四、未来扩版拆分观察清单

接入第 3 个大版本（如 `1.21.4+` 或 `26.x`）时，以下 `src/bridge` 文件最易因三版本并行而分支膨胀，优先拆为 `minecraft/versions/<node>` 同名同接口实现（`0 //?`）：

- **事件与 NBT 编解码**：`EventBusBridge`、`NbtCompat`（分支密集，且受 1.21.5+ NBT 重载与 26.x 事件总线拆分影响）。
- **原生矿石炉桥**：`NativeOreIngredient` 在 Forge 经自定义序列化器、NeoForge 经 `MapCodec` 和网络流传递单个物品 ID；拒绝未知、空气、非原生矿石和无有效代表栈的物品。保持不可简化，按同一物品实栈解析母岩；普通工作台槽不走该协议。
- **配方与自定义成分**：`RecipeLookupCompat`、`CraftingRecipeCompat`、`GTCustomIngredient`（受 1.21.2+ `RecipeMap` 与配方体系重构影响）。
- **方块实体与栈数据**：`GTBlockEntity`、`StackCompat`、`StackData`（受 1.21.6+/26.1 `ValueInput`/`ValueOutput` 与组件变更影响）。
