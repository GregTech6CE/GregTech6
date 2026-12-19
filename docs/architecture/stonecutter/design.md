# Stonecutter 设计：四层结构、门面与语法生成

本文说明跨版本代码的四层组织结构与 `:minecraft` 三目录隔离布局、共享门面与薄基类清单、`HolderLookup.Provider` 基础、`//?` 语法与生成机制、构建期边界守卫，以及方案 A 永久地板边界。

## 四层结构

```text
纯领域层（api/common + core；纯 Java 17，0 //?，无 Minecraft/加载器依赖）
    ▲
    │
共享业务层（minecraft/src/main/java；两个版本都编译，目标 0 //?，只依赖版本中立 API）
    │
    ▼
共享薄基类与共享门面（minecraft/src/bridge/java；经 Stonecutter 处理并并入 sourceSets.main，集中承接 //?）
    │
    ▼
节点实现（minecraft/versions/<node>/src/main/java；只在一个加载器编译，严格 0 //?）
```

- **纯领域层**：`api/common` 与 `core` 中的公共协议、纯 Java 内容定义、规则与状态；不依赖 Minecraft 或加载器类型，严禁出现 `//?`，是跨版本稳定内核。
- **共享业务层**：位于 `minecraft/src/main/java` 的业务规则、内容定义、engine 逻辑，以及共享的 `client`/`mixin`/`event`/`network`/`compat` 包；两个版本都编译，长期目标为 0 `//?`；不 import 节点类；新增公开签名不出现加载器类型（`GTBlocks`/`GTItems` 是已知例外）。
- **共享薄基类与共享门面**：专用共享源根为 `minecraft/src/bridge/java`，经 Stonecutter 生成后并入 `:minecraft` 的 `sourceSets.main` 编译单元（不设独立 `bridgeTest`，共享测试统一留在 `minecraft/src/test`）。**共享门面**提供静态/视图 API，内部用 `//?` 吸收小差异或转接节点实现，同名方法必须同义且有调用点；**共享薄基类**承接 Java `@Override` 签名差异与抽象父类强约束，不携带业务字段或状态。
- **节点实现**：位于 `minecraft/versions/<node>/src`，只在一个加载器编译，严禁出现 `//?`；承载加载器专属的注册、生命周期、capability、事件、网络、客户端入口、Mixin、KubeJS 接入与节点专属旧存档迁移。

`:minecraft` 内部按三目录隔离模型组织源码：`minecraft/src/main/java`（业务）、`minecraft/src/bridge/java`（门面/薄基类）与 `minecraft/versions/<node>/src/main/java`（版本分离节点实现）。调用方向为：共享业务层 → 共享薄基类与共享门面 → 节点实现；共享业务层与节点实现按需调用纯领域层。节点实现可以调用共享业务层，但不得把加载器类型泄漏回共享层；节点之间保持隔离。

**当前落位说明**：25 个纯共享门面（`Mc`、`LoaderHooks`、`ModelValues`、`BlockCapabilities`、`NbtCompat`、`StackCompat`、`StackData`、`HandlerNbt`、`BlockEntityData`、`BlockStateData`、`RegistryContext`、`EnchantmentCompat`、`WrittenBookCompat`、`LootCompat`、`MobEffectCompat`、`FluidCompat`、`ToolDamage`、`DeferredRegistry`、`CraftingGridView`、`RecipeLookupCompat`、`VertexCompat`、`BakedQuadCompat`、`ClientFluidVisuals`、`BakedModelMap`、`ClientPackFacade`）与全部 14 个纯共享薄基类（`GTBlockEntity`、`GTBlock`、`GTDirectionalBlock`、`GTHorizontalDirectionalBlock`、`GTItem`、`GTBlockItem`、`GTSavedData`、`BuiltInPackResources`、`GTCustomCraftingRecipe`、`GTShapedCraftingRecipe`、`GTShapelessCraftingRecipe`、`GTContainerScreen`、`GTBakedModel`、`GTBakedModelWrapper`）已迁入 `minecraft/src/bridge/java`（保持原 `gregtech.*` 包路径）；`EventRegistrar`（混含业务事件装配）、`GTToolHelper`/`ToolInteractions`、其余混合/内容目录门面、0 `//?` 共享接口（`BlockRightClickContext`、`ContentRegistrar`、`ClientRegistrar` 等）以及剩余待收敛 `//?` 分支暂留在 `minecraft/src/main/java`，按后续阶段继续拆分与收口。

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
| `EventRegistrar` / `BlockRightClickContext` | `platform` | `src/main` | 集中注册模组与游戏事件总线监听器（混含业务事件装配）及 0 `//?` 版本中立右键方块事件上下文 | `@EventBusSubscriber` / `IEventBus`、Forge ↔ NeoForge 事件类型与取消/结果语义 |
| `BlockCapabilities` | `engine.capability` | `src/bridge` | 消费侧方块与实体能力查询门面（`itemHandler` / `entityItemHandler` / `fluidHandler` / `energyStorage`） | `ForgeCapabilities` + `LazyOptional` ↔ `Capabilities.*Handler.BLOCK`/`ENTITY` |
| `ToolDamage` | `engine.tool` | `src/bridge` | 物品耐久消耗与损毁事件通知门面（`slot` / `hurtAndBreak` / `broadcastBreak`） | 1.20.1 `broadcastBreakEvent` 回调 ↔ 1.21.1 `EquipmentSlot` 重载与 `onEquippedItemBroken` |
| `GTToolHelper` / `ToolInteractions` | `engine.tool` | `src/main` | 工具谓词、耐久、属性组件同步（`syncToolAttributes`）、采集规则与工具旋转/连接交互 | NBT 与数据组件、电动工具类型、1.21.1 `useItemOn` 映射（能力失效通知已统一走 `Mc.invalidateCapabilities`） |
| `StackCompat` / `StackData` / `NbtCompat` / `HandlerNbt` / `BlockEntityData` / `BlockStateData` | `engine.stack` | `src/bridge` | 物品/流体身份比较、`transmuteCopy`、流体 handler、自定义数据、方块实体/方块状态载荷、栈/方块实体/`ItemStackHandler` NBT 编解码与 `NbtCompat#computeSavedData` | 数据组件（`CUSTOM_DATA`/`BLOCK_ENTITY_DATA`/`BLOCK_STATE`）、流体能力、`HolderLookup.Provider` 签名、序列化形状与 `DimensionDataStorage#computeIfAbsent` ↔ `SavedData.Factory` |
| `RegistryContext` / `EnchantmentCompat` / `WrittenBookCompat` / `LootCompat` | `engine.stack` | `src/bridge` | 无 level 注册表上下文（`current` / `currentActive`）、动态附魔读写/重绑定/攻击钩子、成书数据与战利品表/条目数据写入（`applyStackData`） | `EffectiveSide`/`ServerLifecycleHooks`、动态附魔与 `Holder`、`WRITTEN_BOOK_CONTENT`、`LootDataManager` ↔ `ReloadableServerRegistries`、`SetNbtFunction` ↔ `SetComponentsFunction` |
| `MobEffectCompat` | `engine.effect` | `src/bridge` | 药水效果解析、奶桶净化与药水颜色查询（`potionColor`） | `MobEffect` ↔ `Holder<MobEffect>`、`PotionUtils` ↔ `PotionContents`、`curePotionEffects` ↔ `EffectCures.MILK` |
| `FluidCompat` | `engine.fluid` | `src/bridge` | 流体栈复制/替换/比对、元数据键（`dataKey`）、水瓶/桶流体与音效及宽化缓冲编解码 | `FluidStack` 组件/NBT、`PotionUtils` ↔ `PotionContents`、桶属性与 `FriendlyByteBuf` 宽化 |
| `DeferredRegistry` | `content.registry` | `src/bridge` | 加载器中立的延迟注册 `Entry` 封装 | `RegistryObject` ↔ `DeferredHolder` |
| `ContentRegistrar` / `SpecialOreBlocks` | `content.registry` | `src/main` | 0 `//?` 物品/方块/BE 注册视图与特殊矿石集合查询 | 注册 API、`GTSpecialOreBlocks` ↔ `GTIconSetBlocks` |
| `GTEngines` / `GTBasicMachines` / `GTBurningBoxes` / `GTSmeltery` / `GTHoppers` / `GTManualStations` / `GTFluidPipes` / `GTTanks` / `GTFluids` / `GTFluidItems` / `GTMenuTypes` | `content.registry` | `src/main` | 机器、流体、展示物品与菜单的共享目录（单一注册路径） | 注册归属、holder 类型与 `BuiltInRegistries` 统一查找 |
| `CraftingGridView` / `RecipeLookupCompat` | `content.recipe` | `src/bridge` | 合成网格视图与配方表查询门面 | `CraftingContainer` ↔ `CraftingInput`、`RecipeHolder` |
| `CraftingRecipeCompat` / `GeneratedCraftingSink` / `RuntimeRecipeBatch` / `RuntimeRecipeLifecycle` | `content.recipe` | `src/main` | 序列化器包装、自定义成分判定（`isCustomIngredient`）、去重替换、生成配方汇（含 `plainShaped`）与统一运行时配方批处理编排 | `ShapedRecipePattern`、`isCustom()` ↔ `!isVanilla()`、Codec/`StreamCodec` 与 1.20.1 `List<Recipe<?>>` ↔ 1.21.1 `List<RecipeHolder<?>>` |
| `JadeCompatIds` | `compat.jade` | `src/main` | 包私有的 3 个 Jade 内置提供器 `ResourceLocation` 常量容器（`UNIVERSAL_ITEM_STORAGE` / `UNIVERSAL_FLUID_STORAGE` / `CORE_OBJECT_NAME`；Jade 栈 NBT 走 `NbtCompat`） | `snownee.jade.api.Identifiers`（Jade 11）↔ `snownee.jade.api.JadeIds`（Jade 15） |
| `VertexCompat` / `BakedQuadCompat` / `ClientFluidVisuals` / `BakedModelMap` / `ClientPackFacade` | `client` | `src/bridge` | 顶点发射、`ModelPart` 染色、`BakedQuad` 烘焙/换贴图、流体静态贴图/染色查询、模型 map/missing 哨兵与 geometry loader key 适配 | `VertexConsumer` 改名、`QuadBakingVertexConsumer`、`IClientFluidTypeExtensions`、`ModelResourceLocation` 与 loader key |
| `ClientRegistrar` / `ClientRegistration` / `ClientEvents` / `ClientModelEvents` | `client` | `src/main` | 0 `//?` 阶段化客户端注册接口、按领域聚合分发、客户端事件统一转发与附加模型事件注册 | 颜色(ARGB)/渲染器/界面/事件注册与 `Dist.CLIENT` 隔离 |

## 共享薄基类

共享薄基类用于吸收 Java `@Override` 签名、构造参数与 1.21.1 抽象 `MapCodec` stub 差异，严禁塞入业务字段或持久化状态。下表 14 个纯共享薄基类均已位于 `minecraft/src/bridge/java`（保持原 `gregtech.*` 包路径）：

| 薄基类 | 所在包 | 统一钩子与职责 | 吸收的差异 |
| --- | --- | --- | --- |
| `GTBlockEntity` | `content.blockentity` | `saveData` / `loadData` / `writeUpdateTag` / `readUpdateTag` / `handleDataPacket` / `buildModelData` 及声明式能力托管（`get{Item,Fluid,Energy}Capability`、`resolve{Item,Fluid,Energy}Capability`、`invalidateBlockCapabilities` / `invalidateBlockCapability`） | `saveAdditional` / `load`(`loadAdditional`) / `getUpdateTag` / `handleUpdateTag` / `onDataPacket` 的 `HolderLookup.Provider` 签名、`getModelData` 差异，以及 1.20.1 `final getCapability`/`invalidateCaps`/`reviveCaps`（7 槽 `LazyOptional` 缓存）↔ 1.21.1 `NeoContent.capabilities` 经 `GTBlockEntities.allTypes()` 统一注册块能力 |
| `GTSavedData` | `engine.stack` | 世界 `SavedData` 薄基类，通过抽象 `saveData(CompoundTag, @Nullable HolderLookup.Provider)` 统一持久化写出 | `SavedData#save(CompoundTag)` ↔ `SavedData#save(CompoundTag, HolderLookup.Provider)`（加载入口 `SavedData.Factory` 在 `NbtCompat#computeSavedData`） |
| `GTBlock` / `GTDirectionalBlock` / `GTHorizontalDirectionalBlock` | `content.block` | `useBlock` / `appendTooltip` / `onPlayerWillDestroy` / `onGetCloneItemStack` / `onGetExpDrop` 与统一 `MapCodec` stub | `use` ↔ `useItemOn`/`useWithoutItem`、`appendHoverText`、`playerWillDestroy`、`getCloneItemStack`、`getExpDrop` 与 1.21.1 抽象 `codec()` |
| `GTItem` / `GTBlockItem` | `content.item` | `appendTooltip`、`onGetUseDuration`、`GTBlockItem#customItemRenderer` 与 `GTBlockItem#onVerifyComponentsAfterLoad` | `appendHoverText`、`getUseDuration`、1.20.1 `initializeClient` 自定义渲染器与 1.21.1 `verifyComponentsAfterLoad` 物品组件校验 |
| `GTCustomCraftingRecipe` / `GTShapedCraftingRecipe` / `GTShapelessCraftingRecipe` | `content.recipe` | `onMatches` / `onAssemble` / `onGetRemainingItems` 及跨版本构造/工厂适配 | 构造器 `id`、`ShapedRecipePattern`、`CraftingContainer` ↔ `CraftingInput`、`RegistryAccess` ↔ `HolderLookup.Provider` |
| `BuiltInPackResources` | `engine.resource` | 虚拟内置资源包/数据包薄基类、`descriptor(String)` 与 `createPack` 工厂 | `AbstractPackResources` 构造器与 `Pack.readMetaAndCreate`（`PackLocationInfo` / `PackSelectionConfig`） |
| `GTContainerScreen` | `client.gui` | 统一 1.20.1 背景绘制与 `onMouseScrolled` / `forwardMouseScrolled` 滚轮适配 | `renderBackground` 调用时机与 `mouseScrolled` 3 参 ↔ 4 参 |
| `GTBakedModel` / `GTBakedModelWrapper` | `client` | `quads` / `renderTypes` / `particleIcon` / `ambientOcclusionOverride` / `modelData` 统一钩子 | `IDynamicBakedModel` / `BakedModelWrapper` 的 `ModelData`、`ChunkRenderTypeSet` 与 `TriState` AO 签名 |

### 方块实体声明式能力托管

所有共享 `GTBlockEntity` 子类通过基类声明式暴露物品、流体与能量块能力，不再在共享业务类编写 `ForgeCapabilities` / `LazyOptional` / `invalidateCaps` / `reviveCaps` 样板，也不再在 NeoForge 节点维护逐家族方块实体能力注册类：

- **声明钩子**：子类按需覆写受保护钩子 `getItemCapability(@Nullable Direction)`、`getFluidCapability(@Nullable Direction)`、`getEnergyCapability(@Nullable Direction)`（默认返回 `null` 表示不支持）。
- **1.20.1 Forge 托管**：`GTBlockEntity` 以 `public final` 固化 `getCapability`、`invalidateCaps` 与 `reviveCaps`，内部使用 7 槽（6 个方向 + `null` 无向）惰性缓存并管理 `LazyOptional` 生命周期；子类禁止覆写这三个加载器方法。覆盖板侧向拦截由 `ComponentCoverCapabilitiesMixin` 统一以 `@Mixin(GTBlockEntity.class)`（`require = 1`）挂接，不再维护逐类 Mixin 目标列表。
- **1.21.1 NeoForge 统一注册**：`NeoContent.capabilities` 遍历 `GTBlockEntities.allTypes()` 为全部已注册 `BlockEntityType` 统一绑定 `Capabilities.ItemHandler.BLOCK`、`Capabilities.FluidHandler.BLOCK` 与 `Capabilities.EnergyStorage.BLOCK`，并通过 `resolveItemCapability` / `resolveFluidCapability` / `resolveEnergyCapability`（在 `isRemoved()` 后返回 `null`）分发；12 个旧的 NeoForge 方块实体能力注册类已删除，`FluidCapabilities` 仅保留 5 项物品流体能力（`registerItem`）注册。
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
| 主模组共享业务输入 | `minecraft/src/main/` | 是 | 业务源码、0 `//?` 共享接口、尚未拆分的混合门面与共享资源；Java 源码目标为 0 `//?`（保留待收敛存量） |
| 主模组共享门面与薄基类输入 | `minecraft/src/bridge/java/` | 是 | 已承接 25 个纯共享门面与 14 个纯共享薄基类，经 `stonecutterGenerateBridge` 生成后并入 `:minecraft` `sourceSets.main`；无独立 `bridgeTest` |
| 主模组共享测试输入 | `minecraft/src/test/` | 是 | 共享 JUnit 5 单元测试与 GameTest |
| 主模组节点输入 | `minecraft/versions/<node>/src/<sourceSet>/` | 否 | 仅在单一加载器编译，严格 0 `//?` |
| 游戏侧 API 共享输入 | `api/minecraft/src/main/` | 是 | 由 `:api-platform:<node>` 处理 |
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

- `stonecutterGenerate` / `stonecutterGenerate<SourceSet>`（含 `stonecutterGenerateBridge`）将处理结果输出到 `build/generated/stonecutter/<sourceSet>/{java,resources}`，使用增量同步（[incremental-stonecutter.gradle](../../../gradle/incremental-stonecutter.gradle)），仅重写变更文件并清理失效产物。`build/generated/stonecutter/bridge/java` 并入 `:minecraft` 的 `sourceSets.main.java` 一并编译，且禁用独立的 `bridge` 编译/打包任务，不产生重复类输出。**生成副本不是修复位置**，所有修改回到共享输入或节点输入。
- 根构建快捷入口（[stonecutter-native.gradle](../../../gradle/stonecutter-native.gradle)）：`./gradlew compileBothPlatforms` 编译双节点主源码，`./gradlew assembleBothPlatforms` 组装双节点发行包。GameTest 模板只维护一份 `minecraft/src/test/templates/*.nbt`，由 `processTestResources` 按节点映射到 `structures/` 或 `structure/`。
- Spotless 覆盖 `minecraft/src/main/java` 与 `minecraft/src/bridge/java`，统一排除 `**/generated/**` 及含 `//?` 的共享 Java 文件；删除文件内最后一个 `//?` 后该文件会进入 Spotless 范围，格式化 diff 变大属预期。
- **构建期边界守卫**（定义于 [architecture-checks.gradle](../../../gradle/architecture-checks.gradle)，注册为根工程任务并挂入 `./gradlew check`，不额外引入数值棘轮）：
  - `checkCorePurity`（同时挂入 `:core:check`）：扫描 `api/common/src/main/java` 与 `core/src/main/java`，存在任意 `net.minecraft.*` / `net.minecraftforge.*` / `net.neoforged.*` 导入或任意 `//?` 标记即失败。
  - `checkBridgeBoundaries`（同时挂入 `:minecraft:<node>:check`）：扫描版本节点源码（`minecraft/versions/*/src/main/java` 与 `minecraft/versions/*/src/test/java`）禁止出现 `//?` 标记；禁止存在 `minecraft/versions/*/src/bridge/**` 节点覆盖与 `minecraft/src/bridge/resources/**` 资源文件；并对 `minecraft/src/bridge/java` 执行重名路径、禁止测试类、禁止落入具体业务内容包（`content/blockentity/{machine,sensor,misc,inventory,energy,tool}` 及 `content/{nuclear,bumble,plant,food,hazard,damage,material,multiblock,machine,cover,transport,storage,energy,fluid}`）及禁止导入具体业务内容包（`gregtech.content.{blockentity.{machine,sensor,misc,inventory,energy,tool},nuclear,bumble,plant,food,hazard,damage,material,multiblock,machine,cover,transport,storage,energy,fluid,world}.*`）的确定性校验（无 Java 文件时正常通过）。

### vcsVersion 与 active

| 配置 | 位置 | 当前值 | 含义 |
| --- | --- | --- | --- |
| `vcsVersion` | [settings.gradle](../../../settings.gradle) | `1.20.1-forge` | 版本控制中保留的分支形态 |
| `stonecutter.active` | [minecraft/stonecutter.gradle](../../../minecraft/stonecutter.gradle)、[api/minecraft/stonecutter.gradle](../../../api/minecraft/stonecutter.gradle) | `1.20.1-forge` | 当前编译与生成的活动节点 |

日常开发保持两者均为 `1.20.1-forge`；确需临时切换活动节点时，提交前必须恢复为 `1.20.1-forge` 并确认无意外改写。

## 方案 A 永久地板

除可收敛的 `Actionable Backlog`（薄基类、直接去除、共享门面、随正文消除）外，以下四类加载器与第三方边界差异按**方案 A 永久地板**（`FLOOR_KEEP`）口径认账保留，不纳入常规清理队列：

1. **Capability 暴露与注册**：`ForgeCapabilities` ↔ `Capabilities`、`LazyOptional` ↔ `Optional`、`getCapability` / `invalidateCaps` / `reviveCaps` 及对应 import。跨方块查询已由 `BlockCapabilities` 收敛，方块实体能力暴露已由 `GTBlockEntity` 声明式托管（`minecraft/src/main` 中方块实体 `capability-api` 为 `0`）；当前 `src/main` 仅余 3 个非方块实体文件（`PortableFluidContainerItem`、`WoodenBucketItem`、`AdjacentCapabilityCache`），连同 `src/bridge` 中的 `BlockCapabilities` 与 `GTBlockEntity` 全仓共 `12` 块。
2. **纯 Loader 1:1 包名导入切换**：顶部 `import` 中 `net.minecraftforge.*` ↔ `net.neoforged.neoforge.*` 的 1:1 数据与能力接口替换（涵盖 `items.*`、`fluids.*`、`energy.{IEnergyStorage,EnergyStorage,*}` 及 `capabilities.*` / `LazyOptional`，不引入构建期源码文本替换）。
3. **第三方 Mod 联动**：`compat/` 下 Jade / JEI / EMI / KubeJS 跨版本接口适配（栈 NBT 序列化统一走 `NbtCompat`）。
4. **Mixin 目标签名差异**：`mixin/` 下因原版/加载器方法签名不同而保留的注入点分支。

全量闭环扫描、二维归因矩阵与 13 项硬违规检查由本地审计工具提供，详见 [Stonecutter 静态审计工具](../../../tools/stonecutter/README.md)。

## 相关页面

- [平台边界](../packages/platforms.md)
- [共享门面](../packages/platforms/facade.md)
- [Forge 实现](../packages/platforms/forge.md)
- [NeoForge 实现](../packages/platforms/neoforge.md)
- [Stonecutter 静态审计工具](../../../tools/stonecutter/README.md)
