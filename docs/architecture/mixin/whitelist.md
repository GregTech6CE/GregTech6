# Mixin 存量排他注入、外部模组特例与避让台账

本台账配合[Mixin 准入、编写规范与兼容治理](README.md)执行“**只减不增**”棘轮治理，按当前源码基线（[#697](https://github.com/GregTech6CE/GregTech6/issues/697) 治理前）如实登记三类受控条目：

- **A 类（存量待清退）**：现有排他注入（`@Redirect`、`@ModifyConstant`）、违禁状态传递模式（跨 `@Inject` 的 `@Unique` 实例字段）及高风险语义注入，随 `#697` 逐项清理后删除。
- **B 类（外部模组 `@Pseudo` 特例）**：针对第三方模组类的软兼容与展示钩子，按硬护栏受控维持或等待上游 API 退场。
- **C 类（可选性能/底层优化避让）**：须在 `GTOptimizationMixinPlugin` 维护冲突模组避让清单的优化类 Mixin。

> [!NOTE]
> 当前基线事实统计：`@Overwrite` `0` 处、`@ModifyArgs` `0` 处、`LocalCapture` `0` 处；`@Redirect` 源码声明 **`14` 处**（共享 `4` 处、仅 `1.20.1-forge` `6` 处、仅 `1.21.1-neoforge` `4` 处，即 1.20.1 编译生效 `10` 处、1.21.1 编译生效 `8` 处）；`@ModifyConstant` **`3` 处**（均在 `1.20.1-forge`）；跨 `@Inject` `@Unique` 实例字段传值 **`1` 处**（双端共享）。

---

## 一、A 类：存量待清退台账（关联 `#697`）

### 1. `@Redirect` 清单（14 处源码声明）

| 序号 | 源码位置 | 平台与端范围 | 目标方法与拦截点 | 主要冲突生态 | 目标改造方案 |
| --- | --- | --- | --- | --- | --- |
| A-01 | `minecraft/src/main/java/gregtech/mixin/AbstractMinecartSpeedCapMixin.java` | 双端共享 | `AbstractMinecart#moveAlongTrack` → `PoweredRailBlock#isActivatorRail`（另含 `setCurrentCartSpeedCapOnRail` HEAD `cancel`） | Create、Railcraft、More Minecarts、Quark | `@WrapOperation`；同时收窄 `setCurrentCartSpeedCapOnRail`，不移除非 GT 场景下他模组矿车限速 |
| A-02 | `minecraft/src/main/java/gregtech/mixin/CrucibleCavityFallingBlockMixin.java` | 双端共享 | `FallingBlockEntity#tick` → `Level#setBlock` | Create、Quark、Supplementaries、Physics Mod、CarryOn | 迁移至 `@WrapOperation` |
| A-03 | `minecraft/src/main/java/gregtech/mixin/CrucibleCavityFireballMixin.java` | 双端共享 | `SmallFireball#onHitBlock` → `Level#isEmptyBlock` | Create、Quark、Supplementaries | 迁移至 `@WrapOperation` |
| A-04 | `minecraft/src/main/java/gregtech/mixin/MaterialArrowEnchantmentMixin.java` | 双端共享 | `AbstractArrow#onHitEntity` → `Entity#hurt` | Apotheosis、AttributesLib、Better Combat、TaCZ、Tetra、Iron's Spells、Ars Nouveau | 迁移至 `@WrapOperation` 或评估收归 `MaterialArrowEntity` 子类覆写 |
| A-05 | `minecraft/versions/1.20.1-forge/src/main/java/gregtech/mixin/AutoCollectDropMixin.java` | 1.20.1 Forge | `Block#dropResources` → `List#forEach` | Quark、Apotheosis、FTB Ultimine、Create、CoFH Core、Ars Nouveau | 迁移至 `@WrapOperation` 并防御不可变列表 |
| A-06 | `minecraft/versions/1.21.1-neoforge/src/main/java/gregtech/mixin/AutoCollectDropMixin.java` | 1.21.1 NeoForge | `CommonHooks#handleBlockDrops` → `BlockDropsEvent#getDrops` | Quark、Apotheosis、FTB Ultimine、Create、Silent Gear | **0-Mixin**：改写为原生 `BlockDropsEvent(LOWEST)` 事件监听器 |
| A-07 | `minecraft/versions/1.20.1-forge/src/main/java/gregtech/mixin/CreativeModeInventoryScreenMixin.java` | 1.20.1 Forge（Client） | `CreativeModeInventoryScreen#init` → `CreativeModeTabRegistry#getSortedCreativeModeTabs` | 创造栏整理/搜索类模组 | 迁移至 `@ModifyExpressionValue` |
| A-08 | `minecraft/versions/1.20.1-forge/src/main/java/gregtech/mixin/FormConversionGhostPlaceMixin.java` | 1.20.1 Forge（Client） | `RecipeBookComponent#setupGhostRecipe` → `placeRecipe` | EMI、JEI、REI、Polymorph、Crafting Tweaks、FastWorkbench、Quark | 迁移至 `@WrapOperation` |
| A-09 | `minecraft/versions/1.21.1-neoforge/src/main/java/gregtech/mixin/FormConversionGhostPlaceMixin.java` | 1.21.1 NeoForge（Client） | `RecipeBookComponent#setupGhostRecipe` → `placeRecipe` | 同上 | 迁移至 `@WrapOperation` |
| A-10 | `minecraft/versions/1.20.1-forge/src/main/java/gregtech/mixin/FormConversionServerPlaceMixin.java` | 1.20.1 Forge | `ServerPlaceRecipe#handleRecipeClicked` → `placeRecipe` | EMI、JEI、REI、Polymorph、Crafting Tweaks、FastWorkbench、Quark | 迁移至 `@WrapOperation` |
| A-11 | `minecraft/versions/1.21.1-neoforge/src/main/java/gregtech/mixin/FormConversionServerPlaceMixin.java` | 1.21.1 NeoForge | `ServerPlaceRecipe#handleRecipeClicked` → `placeRecipe` | 同上 | 迁移至 `@WrapOperation` |
| A-12 | `minecraft/versions/1.20.1-forge/src/main/java/gregtech/mixin/PacketFrameDecoderMixin.java` | 1.20.1 Forge（Client） | `Varint21FrameDecoder#decode` → `FriendlyByteBuf#readVarInt` | Krypton、Pluto、Connectivity、RandomPatches、XLPackets Reborn | 迁移至 `@WrapOperation` + 扩充避让列表 + `require = 0`（见 C-03） |
| A-13 | `minecraft/versions/1.20.1-forge/src/main/java/gregtech/mixin/PolymorphToolResultMixin.java` | 1.20.1 Forge | `AbstractRecipeData#getRecipe` → `Recipe#getResultItem`（`@Pseudo`, `require = 0`） | Polymorph 及其他 Polymorph 扩展 | 迁移至 `@WrapOperation(require = 0)` + 补 `polymorph` 插件门控 |
| A-14 | `minecraft/versions/1.21.1-neoforge/src/main/java/gregtech/mixin/PolymorphToolResultMixin.java` | 1.21.1 NeoForge | `AbstractRecipeData#getRecipe` → `Recipe#getResultItem`（`@Pseudo`, `require = 0`） | 同上 | 迁移至 `@WrapOperation(require = 0)` + 补 `polymorph` 插件门控 |

### 2. `@ModifyConstant` 与跨 `@Inject` `@Unique` 字段传值清单（4 处）

| 序号 | 源码位置 | 平台与端范围 | 目标类与现行模式 | 冲突与治理方向 |
| --- | --- | --- | --- | --- |
| A-15 | `minecraft/versions/1.20.1-forge/src/main/java/gregtech/mixin/LoginQueryPayloadMixin.java` | 1.20.1 Forge | `ClientboundCustomQueryPacket`（`@ModifyConstant`，`1048576`） | 迁移至 `@ModifyExpressionValue`（`Math.max(original, ...)` 不收窄外部更大上限）+ 补全网络模组避让 + `require = 0` |
| A-16 | `minecraft/versions/1.20.1-forge/src/main/java/gregtech/mixin/PacketFrameDecoderMixin.java` | 1.20.1 Forge（Client） | `Varint21FrameDecoder#decode`（`@ModifyConstant`，`intValue = 3`） | 同上；且避免截断 > 8 MiB 的合法大包 |
| A-17 | `minecraft/versions/1.20.1-forge/src/main/java/gregtech/mixin/PacketFrameEncoderMixin.java` | 1.20.1 Forge | `Varint21LengthFieldPrepender`（`@ModifyConstant`，`intValue = 3`） | 同上 |
| A-18 | `minecraft/src/main/java/gregtech/mixin/DungeonRedstoneInitializationMixin.java` | 双端共享 | `LevelChunk#postProcessGeneration`（通过 `@Unique List<BlockPos> gregtech$dungeonWires` 在 `HEAD` 与 `TAIL` 间传值） | 接入 MixinExtras 后迁移至 `@Share`，消除实例字段跨调用/重入污染，并核查区块边界邻居更新安全性 |

### 3. 存量高关注非排他注入（关联 `#697`）

下列条目虽非四禁令注入器，但属于全局语义拦截，同步纳入 `#697` 收敛观察：

- **`CraftingFormPositionMixin`（1.21.1 NeoForge）**：全局修改 1-原料 `CraftingInput#equals/hashCode`，需收窄至真正需要槽位区分的场景。
- **`WrenchDamageMixin`（1.20.1 Forge）**：对 `LivingEntity#hurt` 中 `ForgeHooks#onLivingAttack` 使用 `@ModifyVariable(require = 1)`，建议评估迁移至原生 `LivingHurtEvent`。
- **`VanillaOreConfigMixin`（双端共享）**：无维度过滤取消含原版矿/装饰石的整个 `OreFeature`，需改为按启用 GT 矿脉维度过滤且不连坐取消混合多目标矿脉。
- **`GasFluidRenderMixin`（双端共享，Client）**：注入 `LiquidBlockRenderer#tesselate`，在 Sodium / Embeddium 下被绕过，需补兼容方案。

---

## 二、B 类：第三方模组 `@Pseudo` Mixin 特例台账

| 序号 | Mixin 类 | 平台与端范围 | 目标模组与类 | 当前门控与护栏状态 | 退场条件 / 待补缺口 |
| --- | --- | --- | --- | --- | --- |
| B-01 | `EmiFocusHookMixin` | 双端共享（Client） | `emi`：`dev.emi.emi.api.EmiApi#pruneSources` / `pruneUses` | **已达标**：`@Pseudo`、`require = 0`、`remap = false`、`GTOptimizationMixinPlugin` 门控 `emi`、客户端配置开关 `compat.emi_focus_lookup`、异常限流降级；详见[动态配方查看器框架](../dynamic-recipe-viewers.md#5-emifocushookmixin-受控治理边界) | 上游 `emilyploszaj/emi#652` 提供公开动态焦点 SPI 后移除 |
| B-02 | `JadeOreHarvestToolMixin` | 双端共享（Client） | `jade`：`snownee.jade.addon.harvest.HarvestToolProvider#getTool` | `@Pseudo`、`@Inject(HEAD, require = 0, remap = false)`；**待补** `GTOptimizationMixinPlugin` 按 `jade` 门控 | 补齐 `jade` 插件门控；若上游提供公开矿石采集工具覆写钩子则移除 |
| B-03 | `ReliableEmiNamespaceMixin` | 双端共享（Client） | `remi`：`com.evandev.remi.feature.stackgroup.StackGroupManager#registerMatch` | `@Pseudo`、`@Inject(HEAD, require = 0, remap = false)`；**待补** `GTOptimizationMixinPlugin` 按 `remi` 门控，且须消除反射失败直接抛 `IllegalStateException`（关联 `#697`） | 补齐门控与一次性告警降级；若 REMI 提供公开命名空间隔离 API 或数据配置则移除 |
| B-04 | `PolymorphToolResultMixin` | 双节点各 1 份 | `polymorph`：`com.illusivesoulworks.polymorph.common.capability.AbstractRecipeData` | `@Pseudo`、`require = 0`、`remap = false`；**待改** `@Redirect` → `@WrapOperation` 并补 `polymorph` 插件门控（同 A-13 / A-14） | 若 Polymorph 原生改由实际合成输入计算工具预览产物则移除 |
| B-05 | `PolymorphFormConversionCacheMixin` | 1.21.1 NeoForge | `polymorph`：`com.illusivesoulworks.polymorph.common.capability.RecipeCache` | 类级 `@Pseudo` + `@Mixin(..., remap = false)`，`@Inject` 当前声明 `require = 0`（未显式写 `remap = false`），辅助方法 `uncached(...)` 缺 `@Unique` 与 `gregtech$` 前缀；**待补** `polymorph` 插件门控、显式 `remap = false` 与辅助方法命名隔离 | 若 1.21.1 形态转换不再依赖 `CraftingInput` 槽位扩展或 Polymorph 适配动态缓存则移除 |

---

## 三、C 类：可选性能与底层优化避让台账

| 序号 | Mixin 类 | 平台与端范围 | 优化职责 | 当前避让模组（`GTOptimizationMixinPlugin`）与 `require` 状态 | 待补齐事项（关联 `#697`） |
| --- | --- | --- | --- | --- | --- |
| C-01 | `GTStateTransitionsMixin` | 双端共享 | 方块状态邻接表内存优化 | 已避让 `ferritecore`；当前 `@Inject` 显式标注 `require = 1` | 将 `require = 1` 降至 `require = 0` 以符合可选优化规范，后续保持观察 |
| C-02 | `SuffixArrayMixin` | 双端共享（Client） | `SuffixArray#generate` 排序加速（HEAD `cancel`） | **无避让（缺口）**；当前沿用 `defaultRequire: 1` | 纳入 `GTOptimizationMixinPlugin`，避让 `jecharacters`、`modernfix` 等搜索树模组，补配置开关并显式标注 `require = 0` |
| C-03 | `LoginQueryPayloadMixin` / `PacketFrameDecoderMixin`（Client） / `PacketFrameEncoderMixin` | 1.20.1 Forge | 放宽 1.20.1 联机登录载荷与帧长上限 | 已避让 `packetfixer`、`xlpackets`；当前沿用 `defaultRequire: 1` | 扩充避让列表（如 `krypton`、`pluto`、`connectivity`、`randompatches`、`xlpacketsreborn`），迁移为非排他注入 + `require = 0` + 配置开关 |
| C-04 | `RecipeBookSearchMixin` | 1.20.1 Forge（Client） | `FullTextSearchTree` 配方书搜索优化（`@ModifyArg`, `require = 0`） | 无避让；已标注 `require = 0` | 确认与 `jecharacters` / `modernfix` 共存行为，必要时纳入避让表 |
