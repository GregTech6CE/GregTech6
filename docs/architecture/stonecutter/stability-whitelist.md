# 稳定契约白名单

本文列出共享业务层（`minecraft/src/main/java`）可直接依赖的稳定类型与接口，分为官方长期稳定面与本仓库维护的跨版本稳定契约两类。

## 一、官方长期稳定白名单

以下类型跨越多个大版本保持语义与结构稳定，在 `src/main` 中直接持有、传参和组合使用，不为它们制造平行包装类：

| 类别 | 稳定类型 | 使用边界 |
| --- | --- | --- |
| **JDK 与基础库** | JDK 17 标准库（`java.util.*`、`java.nio.*`、`java.time.*` 等）、Guava 不可变集合、FastUtil 原始集合、`Mth` | 遵循 **Java 17** 语法与标准库子集，不使用 Java 21+ 专属特性 |
| **空间、坐标与几何** | `BlockPos`、`BlockPos.MutableBlockPos`、`Direction`、`Direction.Axis`、`SectionPos`、`Vec3`、`Vec3i`、`AABB`、`RandomSource`、`ChunkPos` | 跨版本高度稳定；`ChunkPos` 类型本身稳定，26.1 将字段 `x`/`z` 改为方法 `x()`/`z()` |
| **方块状态模型** | `BlockState`、`StateDefinition`、`Property<T>`、`BooleanProperty`、`IntegerProperty`、`EnumProperty`、`DirectionProperty`、`BlockStateProperties` | 状态机与属性读写长期稳定；`BlockBehaviour` 回调覆写按薄基类与易碎清单约束 |
| **世界、实体与交互句柄** | `Level`、`ServerLevel`、`LevelAccessor`、`BlockGetter`、`Player`、`ServerPlayer`、`Entity`、`LivingEntity`、`InteractionHand`、`EquipmentSlot`、`Component`、`MutableComponent` | 句柄与常规世界读写稳定（26.1 局部方法如 `isClientSide()`、`getMinY()` 有改名）；不自行继承 `Level` 或反射其私有字段 |
| **游戏对象句柄** | `Block`、`BlockEntity`、`BlockEntityType`、`Item`、`ItemStack`、`Fluid`、`Container`、`SimpleContainer`、`WorldlyContainer`、`AbstractContainerMenu`、`Slot`、`Inventory` | `ItemStack` 仅作为**句柄与数量载体**稳定，内部 NBT/DataComponent、附魔、药水与耐久损毁经由自维护门面操作；新建自定义方块/物品/方块实体继承 `GT*` 薄基类 |
| **序列化与标识基石** | `CompoundTag`、`ListTag`、DFU `Codec` / `MapCodec` / `RecordCodecBuilder`、`NbtOps`、`TagKey<T>`、`ResourceKey<T>`、`Holder<T>` | 纯内存树结构与 `Codec` 模型稳定（1.21.5 起 `CompoundTag` 读取方法有改名与删减，BE 持久化入口走 `GTBlockEntity#saveData`/`loadData` 与 `NbtCompat`）；`ResourceKey#location()` 在 26.1 改名 `identifier()` |

对于当前维护节点之间完全一致且无语义陷阱的原版 API，保持直接调用，不提前引入额外包装层。

## 二、GT6CE 自维护稳定契约白名单

以下内核、契约、薄基类与门面对共享业务层承诺跨版本签名与语义稳定；升级版本或接入新加载器时，变化消化在 `src/bridge`（`gregtech.bridge.*`）或 `versions/<node>` 内部。

### A. 纯领域稳定内核（`api/common` + `core`）

`api/common/src/main/java` 与 `core/src/main/java` 不依赖 Minecraft 或加载器类型。材料定义、纯数据配方表、工艺/能量/热力学计算、多方块拓扑规则、工具参数与注册身份常量优先沉淀于此层。

### B. 版本中立传输与能力契约

| 领域 | 稳定类型 | 源根 | 契约范围 |
| --- | --- | --- | --- |
| **能量** | `GTEnergyStorage` | `src/main` | 能量读写契约；边界由 `EnergyAdapters` 双向适配 |
| **物品与槽位** | `GTItemHandler`、`GTItemHandlerModifiable`、`GTItemStackHandler`、`GTItemHandlers`、`GTItemSlot` | `src/main` | 物品容器、模拟插入/提取与菜单槽位契约；边界由 `ItemHandlerAdapters`/`ItemHandlerCompat` 适配 |
| **流体** | `FluidKey`、`FluidAmount`、`GTFluidHandler`、`GTFluidHandlerItem`、`GTFluidTank`、`FluidTankGT` | `FluidKey` 在 `versions/<node>`；其余在 `src/main` | 不可变流体身份（安全作 `Map` 键）、流体量值对象与流体处理器契约；边界由 `FluidAdapters`/`FluidCompat` 适配 |
| **能力查询与失效** | `BlockCapabilities`、`AdjacentCapabilityCache`、`Mc.invalidateCapabilities` | `src/bridge`（`gregtech.bridge.{capability,platform}`） | 方块/实体能力查询、六向邻接缓存与失效通知，仅返回上述 `GT*` 契约 |

### C. 薄基类与根类能力接口

位于 `minecraft/src/bridge/java` 的 `gregtech.bridge.*` 子包，向 `src/main` 暴露稳定的受保护钩子与能力接口：

| 类别 | 稳定类型 | `bridge.*` 子包 | 核心稳定钩子 / 契约 |
| --- | --- | --- | --- |
| **根类能力接口** | `TooltipItem`、`TooltipBlock`、`InteractableBlock` | `bridge.{item,block}` | `appendTooltip`（方块行先于方块物品行）、`useBlock` |
| **方块实体与存档** | `GTBlockEntity`、`GTSavedData` | `bridge.{blockentity,stack}` | `saveData`、`loadData`、`loadDataAndAttachments`、`saveAttachments`、`loadAttachments`、`removeItemAttachments`、`writeUpdateTag`、`readUpdateTag`、`handleDataPacket`、`buildModelData`、声明式 `get{Item,Fluid,Energy}Capability`、`invalidateBlockCapabilities`；统一 `SavedData` 持久化 |
| **方块实体侧向访问** | `GTBlockEntity.SidedAccess` | `bridge.blockentity` | `filtersSide` 判定方向，`filterItems`、`filterFluids` 分别过滤已解析的 `GTItemHandler`、`GTFluidHandler`；不处理无方向查询和能量能力 |
| **方块** | `GTBlock`、`GTDirectionalBlock`、`GTHorizontalDirectionalBlock`、`GTBaseRailBlock`、`GTBushBlock`、`GTFallingBlock`、`GTLiquidBlock`、`GTSaplingBlock`、`GTTransparentBlock` | `bridge.block` | `onGetCloneItemStack`、`onGetExpDrop`、`PlantSustain`、`onPlayerWillDestroy`、`onIsPathfindable` 与统一构造签名 |
| **物品与实体** | `GTItem`、`GTBlockItem`、`GTArmorItem`、`GTArrowItem`、`GTTieredItem`、`GTAbstractArrow` | `bridge.{item,entity}` | `onGetUseDuration`、`createFluidHandler`、`mainhandCombatStats`、`allowsEnchanting`、`onCanBeDepleted`、`customItemRenderer`、`onVerifyComponentsAfterLoad` 与统一构造签名 |
| **配方与流体** | `GTCustomCraftingRecipe`、`GTShapedCraftingRecipe`、`GTShapelessCraftingRecipe`、`GTCustomIngredient`、`GTFlowingFluid`、`GTFluidHandlerItemStack` | `bridge.{recipe,registry,fluid}` | 合成网格匹配/装配/剩余物品、自定义成分、流动流体与物品栈流体容器 |
| **客户端与资源** | `GTContainerScreen`、`GTBakedModel`、`GTBakedModelWrapper`、`BuiltInPackResources` | `bridge.{client,resource}` | `renderBackground`、`onMouseScrolled`、基于 `ModelValues` 的动态烘焙模型与虚拟内置资源包 |

### D. 平台门面与装配 SPI

| 领域 | 稳定入口 | 源根与包 | 契约范围 |
| --- | --- | --- | --- |
| **平台与配置** | `Mc`、`LoaderHooks`、`ConfigSpecBridge`、`WorldgenCodecs` | `src/bridge`（`bridge.platform`） | 注册表/`Mc.id`/标签与战利品路径、世界与实体辅助、配置规格、模组状态/燃料时间、世界生成编解码器 |
| **事件与装配** | `EventBusBridge`、`ModBus`、`EventRegistrar`、`BlockRightClickContext` | `EventBusBridge`/`ModBus` 在 `bridge.platform`；其余在 `src/main` | 模组与游戏事件总线桥接及共享事件装配入口 |
| **内容注册** | `DeferredRegistry`、`ArmorMaterialBridge`、`FluidTypeBridge`、`PlantSustain`、`ContentRegistrar`、`SpecialOreBlocks` | 前 3 个在 `bridge.registry`、`PlantSustain` 在 `bridge.block`；后 2 个在 `src/main` | 加载器中立延迟注册与护甲材质/流体类型/植物承载判定；`GTBlocks`/`GTItems` 作为既有公开注册表保留 |
| **栈、NBT 与工具** | `StackCompat`、`StackData`、`NbtCompat`、`HandlerNbt`、`BlockEntityData`、`BlockStateData`、`RegistryContext`、`EnchantmentCompat`、`WrittenBookCompat`、`LootCompat`、`MobEffectCompat`、`ToolDamage`、`ShearableCompat`、`ToolAttributeCompat` | `src/bridge`（`bridge.{stack,effect,tool}`） | 物品/流体身份比对、NBT 与 `DataComponents` 读写、无 `Level` 注册表上下文、动态附魔、成书/战利品/药水、工具耐久与战斗属性 |
| **配方与网络** | `CraftingGridView`、`RecipeLookupCompat`、`CraftingRecipeCompat`、`GeneratedCraftingSink`、`RuntimeRecipeBatch`、`RuntimeRecipeLifecycle`、`PacketTransport` | 前 3 个在 `bridge.recipe`；后 4 个在 `src/main` | 合成网格、配方查询与序列化、运行时配方批处理、同步包线传输 SPI |
| **客户端** | `ModelValues`、`VertexCompat`、`BakedQuadCompat`、`ClientFluidVisuals`、`BakedModelMap`、`ClientPackFacade`、`ClientRegistrar`、`ClientRegistration`、`ClientEvents`、`ClientModelEvents` | `ModelValues` 在 `bridge.platform`，其余前 5 个在 `bridge.client`；后 4 个在 `src/main` | 服务端安全模型数据、顶点/面片/流体视觉与分阶段客户端注册 |

### E. 外部附属公共 SDK（`api/minecraft`）

面向外部 Java 附属模组的公开协议由独立版本治理（详见 [附属指南](../../addon/README.md)）：`gregtech.api.addon.platform.*`、`gregtech.api.platform.machine.MachineControl`、`gregtech.api.transport.{FluidPipeConnectable,ItemPipeConnectable}`。该层保持 `0 //?`、不含加载器导入、不经 Stonecutter 预处理，由 `:api-platform:<node>` 直接编译；流体查询与配方契约统一使用版本中立不可变值对象 `AddonFluidStack`，宿主边界转换位于 `src/main` 的 `AddonPlatformServices` 与 `AddonRecipeMap`。

## 三、维护规则

- **准入**：同时满足双端语义等价、公开签名不泄漏加载器或已分裂原版类型、存在真实共享业务调用方，方可纳入自维护白名单。
- **演进**：升级大版本时优先在 `src/bridge` 或 `versions/<node>` 内部吸收变化；确需调整白名单签名时，同步迁移全部调用方并更新本文。
