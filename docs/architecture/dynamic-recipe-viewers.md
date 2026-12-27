# 动态配方查看器框架（EMI / JEI 统一展示架构）

本文档说明 GT6CE 在 EMI 与 JEI 之间统一展示动态工作台配方及非工作台焦点查询的四层架构、三档分级契约、转移与 AE2 样板编码规则、`EmiFocusHookMixin` 受控治理边界，以及新增动态配方家族的接入清单与迁移状态。

按需阅读：[背景与双重分裂问题](#1-背景与双重分裂问题) · [四层架构与高版本演进](#2-四层架构与高版本演进) · [三档分级与核心中立契约](#3-三档分级与核心中立契约) · [EMI 与 JEI 薄适配层](#4-emi-与-jei-薄适配层) · [EmiFocusHookMixin 治理边界](#5-emifocushookmixin-受控治理边界) · [新增配方家族接入清单](#6-新增动态配方家族接入清单) · [迁移状态与后续规划](#7-迁移状态与后续规划)。

---

## 1. 背景与双重分裂问题

为控制启动/重载耗时、内存占用与数据包同步体积，GT6CE 将组合爆炸型工作台合成（以及部分机器/图鉴视图）拆分为**前后端分离架构**：服务端使用少量 `CustomRecipe`（`isSpecial() == true`）或规则化 `CraftingRecipe` 做权威匹配，客户端在 EMI / JEI 中按需展示配方。

此前由于 EMI 原生缺少等价于 JEI `IRecipeManagerPlugin` 的查询焦点回调，各子系统在“零查看器 Mixin”约束下各自妥协，形成了**双重分裂**：

1. **EMI 与 JEI 体验及架构分裂**
   - **分类分裂**：手工工具头与一体式工具在 EMI 中曾部分并入原版 `minecraft:crafting`，而在 JEI 中长期留在独立 `gt6ce:tool_assembly` 分类，工作台页仅挂单条代表样本。
   - **交互分裂**：电动工具与电弧焊机在 JEI 查具体材料时可精确锁定单条配方并支持 `+` 填充及 AE2/RS 样板编码；在 EMI 中却只能看聚合轮播页、无法 `+` 填格或编码合成样板。
   - **索引策略分裂**：JEI 按焦点懒生成，而 EMI 被迫在重载期全量静态展开数千条工具头配方或全量宿主岩矿石变体，抵消了后端动态化的内存与加载收益。
2. **动态配方之间各自造轮子**
   - 多套互不兼容的轮播实现（伪随机 `GeneratedSlotWidget` 步调漂移、绝对时间截断、`WeakHashMap` 状态、漏绑电池槽的焦点联动）。
   - 转移与 AE2 编码口径不一（部分配方遗漏 `getBackingRecipe()`，部分拆分处理器仅覆盖 GT 高级工作台而遗漏原版工作台）。
   - 9 格补空、2×2/3×3 `canFit`、余料边界检查与 `Comparison` / `ISubtypeInterpreter` 在双端重复手写，且普通 `GTToolItem` 缺少忽略耐久损耗的比较规则。

### 组合爆炸型配方为何不做 EMI 静态全量展开与 BoM

手工工具头、一体式工具、电动工具以及后续迁移的 `HandMaterialCraftingRecipes` 等组合爆炸家族不存在自动配方树（BoM）计算的实际价值。因此框架确立明确边界：

- 组合爆炸型配方默认 `allowBomTree == false`（`supportsRecipeTree() == false`），**不在 EMI 重载期全量静态展开**，仅静态注册极少量紧凑轮播摘要作为降级兜底；
- 仅对确有自动树计算价值的高频基础转换（如 `FormConversion`）保留按家族可选的 `TIER_1_BOM_CORE` 静态 BoM 支持；
- 手工工具头、一体式工具与无序 `head + handle` 组装在 EMI 与 JEI 双端全部并入原版 `CRAFTING` 分类，退役独立 `gt6ce:tool_assembly` 分类及底部文字引导。

---

## 2. 四层架构与高版本演进

```text
层 1：权威后端（content/recipe & engine/recipe）
  ├─ CustomRecipe / GTCustomCraftingRecipe / GTToolPatternRecipe / RecipeMap
  └─ 服务端唯一配方匹配与产物真相来源
        │
        ▼
层 2：零查看器依赖中立层（minecraft/src/main/java/gregtech/compat/common/dynamic/）
  ├─ SPI 与调度：DynamicRecipeFamily · DynamicCategoryLookup · DynamicLookupRegistry · FocusQuery
  ├─ 展示与几何：CraftingDisplaySpec · GridShape · SlotSpec · CycleSpec · RemainderSpec
  ├─ 转移与身份：TransferPolicy · SyntheticRecipeFactory · ViewerSubtypeSpecs
  └─ 业务家族规则：compat.common.dynamic.families.*（双端共享，零重复逻辑）
        │
        ├───────────────────────────────┐
        ▼                               ▼
层 3a：EMI 薄适配（compat.emi）    层 3b：JEI 薄适配（compat.jei）
  ├─ EmiFocusHookMixin（唯一受控）   ├─ UnifiedDynamicJeiPlugin（单一工作台插件）
  ├─ EmiFocusHook · Bridge          ├─ UnifiedCraftingJeiExtension
  ├─ UnifiedCraftingEmiRecipe       ├─ DynamicSummaryJeiRecipe
  ├─ DynamicFillTransferHandler     └─ ToolCraftingDisplay / JeiBridge（双节点薄桥）
  └─ SyncedCycleSlotWidget
        │
        ▼
层 4：1.21.2+ / 26.x 演进面（RecipeDisplay / SlotDisplay）
```

### 各层硬纪律

- **层 1（权威后端）**：查看器层永不决定服务端真实配方是否存在；余料计算经 `RemainderSpec.BackingRecipe` 委托实时后端配方，不硬编码耐久扣减。
- **层 2（中立层，[`compat/common/dynamic`](../../minecraft/src/main/java/gregtech/compat/common/dynamic)）**：严禁引入任何 `dev.emi.*`、`mezz.jei.*` 或 `GuiGraphics` 渲染类型；保持 Java 17 兼容与 `0 //?`；所有资源 ID 经 `Mc.id(...)` 构造，物品语义身份经 `StackData` / `StackCompat` 提取。
- **层 3（薄适配层）**：仅负责将 `CraftingDisplaySpec`、`FocusQuery` 与 `ViewerSubtypeSpecs` 翻译为目标查看器控件与回调；节点差异收口在 `minecraft/versions/<node>/src/main/java/gregtech/compat/{emi,jei}/`（如 `EmiBridge`、`JeiBridge`、`ToolCraftingDisplay`），`src/bridge` 永不引入查看器依赖。
- **层 4（面向 `1.21.2–26.x` 防断裂演进）**：
  - `1.21.2+` 服务端将配方与客户端展示拆分为 `RecipeDisplay` / `SlotDisplay`（如 `ShapedCraftingRecipeDisplay`、`ShapelessCraftingRecipeDisplay`），与 `CraftingDisplaySpec`（`GridShape` + `SlotSpec` + `output`）结构同构；升版时仅需新增薄翻译器，业务家族零改动。
  - `26.1+` 的 `ResourceLocation` → `Identifier`、`GuiGraphics` → `GuiGraphicsExtractor` 与耐久严格夹紧 `[0, maxDamage]` 变更均被 `Mc.id(...)`、薄适配层与 `ViewerSubtypeSpecs` 隔离，详见[易碎 API 与高版本演进清单](stonecutter/fragile-apis.md)。

---

## 3. 三档分级与核心中立契约

### 3.1 `DynamicRecipeFamily.Tier` 三档分级

每个动态工作台配方家族实现 `DynamicRecipeFamily`，按组合规模与 BoM 价值归入以下三档之一：

| 分级 | 典型场景 | EMI 静态注册（`staticEmiSpecs`） | 焦点查询（`lookup`） | BoM 配方树 |
| --- | --- | --- | --- | --- |
| `TIER_1_BOM_CORE` | 高频基础形态转换 | 按需注册完整静态集合以支持 BoM | JEI 按焦点懒生成；EMI 可直接使用静态项或按焦点补充 | 可开启 |
| `TIER_2_FOCUS_EXACT` | 组合爆炸型确定性合成（手工工具、电动工具、材料手搓等） | 每模板仅注册极少量 `DISPLAY_ONLY` 轮播摘要作为降级兜底 | 命中具体材料/产物时返回精确 `FULL_CRAFTING_AND_PATTERN` 规格，经 `LookupResult.exact(...)` 替换同家族静态摘要 | 默认关闭 |
| `TIER_3_RULE_INTERACTIVE` | 规则或状态驱动配方（电线合拆、容器反查、修补等） | 每规则注册紧凑摘要/规则页 | 按焦点解析当前规格或状态视图 | 关闭 |

**通用焦点总线与非工作台扩展**：`DynamicLookupRegistry.global()` 同时管理工作台家族（`registerFamily` / `lookupCrafting`）与非工作台焦点处理器（`DynamicCategoryLookup`，通过 `registerCategoryLookup` / `applyCategoryLookups` 按 `priority()` 升序执行，同优先级按注册顺序）。`MaterialAtlas` 与 `ArcWelder` 等非工作台增强直接复用同一条焦点总线，不新增第二套查看器钩子。

### 3.2 `TransferPolicy`、`CraftingDisplaySpec` 不变量与 AE2 瞬态配方契约

`TransferPolicy` 控制工作台 `+` 填充、EMI 配方树（BoM）与 AE2/RS 样板编码行为：

| 策略 | 适用场景 | `SyntheticRecipeFactory` | 工作台 `+` 填格 | AE2 合成样板 | BoM 树 |
| --- | --- | --- | :---: | :---: | :---: |
| `FULL_CRAFTING_AND_PATTERN` | 确定性单解精确配方 | `create(spec)` 返回瞬态原版 `ShapedRecipe` / `ShapelessRecipe` | 原版 3×3 / 2×2 / 高级工作台 / AE2 终端全支持 | 支持 | 仅当 `allowBomTree && exposeInOutputIndex` |
| `FILL_ONLY_NO_BOM` | 仅需填格但禁入 BoM 与样板的单解配方（如多芯拆单芯） | `create(spec)` 返回 `null`；`createForTransfer(spec)` 返回瞬态原版配方 | EMI 经 `DynamicFillTransferHandler` + `AdvancedCraftingEmiHandler`；JEI 原生支持 | 禁止 | 禁止 |
| `DISPLAY_ONLY` | 聚合轮播/摘要兜底页 | 均返回 `null` | 禁止（JEI 真实槽置空防误填） | 禁止 | 禁止 |

**`CraftingDisplaySpec` 构造期与运行期硬不变量**：

1. `Shaped` 规格的 `inputs` 恒为长度 9 的行主序槽位；`Shapeless` 规格的 `inputs` 长度恒等于 `shape.slotCount()`。
2. `FULL_CRAFTING_AND_PATTERN` 严禁包含 `SlotSpec.Cycled`（构造期直接抛异常阻断）。
3. `effectiveSupportsRecipeTree()` 恒为 `allowBomTree && transferPolicy == FULL_CRAFTING_AND_PATTERN && exposeInOutputIndex`；任何 `DISPLAY_ONLY`、`FILL_ONLY_NO_BOM` 或不暴露输出索引的规格永不进入 BoM。
4. `exposeInOutputIndex == false` 时，`effectiveIndexOutputs()` 与 EMI `getOutputs()` 返回空列表，且 `UnifiedCraftingEmiRecipe` 不会对输出槽附加 `.recipeContext(this)`，杜绝空输出触发 `BoM.setGoal` 崩溃。

**AE2 瞬态 `SyntheticRecipeFactory` 契约**：

- 后端 `CustomRecipe#getIngredients()` 为空列表，不能直接作为 EMI `getBackingRecipe()` 返回，否则 AE2 会编出空样板或误降级为处理样板。
- `SyntheticRecipeFactory` 经 `RecipeLookupCompat.shaped` / `shapeless` 为确定性规格构造携带真实 `Ingredient` 与精确输出 `ItemStack` 的瞬态原版配方：`SlotSpec.Tag` 保留为 `Ingredient.of(tag)`（维持标签展示与 AE2 模糊匹配），`GridShape.Shaped#forceFullGrid` 保留完整 3×3 矩阵不做紧凑裁剪（防止位置敏感配方偏移回 `(0, 0)`）。
- AE2 合成终端遇到客户端瞬态 ID 时会自动清空未知 `recipeId` 并按 `templateItems` 填格，实际合成仍由服务端 `RecipeManager` 命中真实后端 `CustomRecipe`。

### 3.3 `GridShape`、`CycleSpec` 与 `ViewerSubtypeSpecs`

- **`GridShape`（几何与 9 格对齐单一真源）**：
  - `GridShape.Shaped(width, height, allowMirror, forceFullGrid)` 与 `GridShape.Shapeless(slotCount, force3x3)` 统一提供 `canFit(width, height)`、`effectiveWidth()`、`effectiveHeight()` 及 `toNineGrid` / `padToNineGrid` 映射，消除手工补空与 2×2/3×3 判定分叉。
- **`CycleSpec`（确定性多槽同步轮播）**：
  - `CycleSpec.CorrelatedFrames(mode, frames)` 将所有联动输入槽与输出槽绑定到同一组有序 `Frame(inputs, output)` 序列，支持 `Mode.SEQUENTIAL`（顺序步进）与 `Mode.ROTATING`（基于 `Integer.toUnsignedLong(recipeSeed)` 偏移的确定性步进）。
  - `frameIndex(recipeSeed, step)` 使用 `Math.floorMod` 避免负数种子与长运行溢出；EMI 与 JEI 均以系统墙上时钟（`System.currentTimeMillis() / 1000L`）1 秒步长驱动，彻底消灭伪随机 RNG 漂移与槽位失步。
- **`ViewerSubtypeSpecs`（双端 Comparison / Subtype 单一真源）**：
  - 统一向 `GregTechEMIPlugin`（`Comparison.compareData`）与 `GregTechJEIPlugin`（`ISubtypeRegistration`，区分 `Context.RECIPE` / `Context.INGREDIENT`）注册语义身份键，严禁使用裸 `Comparison.compareNbt()`：

| 物品家族 | 语义键口径 | 解决的问题 |
| --- | --- | --- |
| `GTToolItem` | 常量 `""`（按物品本身比较，忽略材料与耐久，同 `ElectricToolModularCatalog.viewerSubtype` 口径） | 保证任意材质与磨损状态的手工工具均可匹配工作台催化剂槽位；具体材料的 `R`/`U` 焦点查询直接读取 `ItemStack` 的 `GT.ToolStats` |
| `ElectricToolItem` | `ElectricToolModularCatalog.viewerSubtype`（空机身或工具头材料，忽略当前电量与磨损） | 避免耗电/磨损导致电动工具在合成与工具槽失配 |
| `PortableFluidContainerItem` / `WoodenBucketItem` | `fluidId/amount/metadataKey`（`vesselSubtype`） | 精准区分不同流体与装量容器 |
| `OreBlock` | `OreBlock.viewerSubtype`（宿主岩身份） | 区分不同宿主岩矿石变体 |
| `UsbRecipeDisplayBinding` | 数据棒绑定键 | 区分已扫描配方数据棒 |
| `CannedFoodItem` | 常量 `""` | 避免风味附加数据拆碎配方查询 |

> JEI 的流体展示物品（`GTFluidItems`）额外经 `ViewerSubtypeSpecs.fluidDisplaySubtype` 委托 `FluidDisplayBinding.subtype` 提供子类型键。

---

## 4. EMI 与 JEI 薄适配层

### 4.1 EMI 薄适配（`gregtech.compat.emi`）

- **`EmiFocusHook`**：保存 Mixin 安装状态（`markHookInstalled()` / `isHookInstalled()`）与配置门控（`isEnabled()` = `hookInstalled && GregTechConfig.emiFocusLookup()`），**零 `dev.emi.*` import**，保证 Mixin 插件记录状态时不提前加载 EMI 类。
- **`EmiDynamicLookupBridge`**：承接 `EmiFocusHookMixin` 的 `onLookupOutputs`（`R`）与 `onLookupInputs`（`U`）。转换 `FocusQuery` 时优先识别流体键（防止 `FluidDisplayEmiStack` 与作弊态 `NativeFluidEmiStack` 误走物品分支），随后调用 `DynamicLookupRegistry#lookupCrafting` 将命中的动态 `UnifiedCraftingEmiRecipe.dynamic(spec)` 替换同 `familyId` 的静态摘要页，再顺序执行 `applyCategoryLookups(..., ViewerKind.EMI, ...)`。所有单家族及桥接层异常均被捕获并按错误键限流告警（上限 128 条），失败时原样回退当前列表。
- **`UnifiedCraftingEmiRecipe`**：继承 `EmiBridge.BackingCraftingRecipe`，固定归属 `VanillaEmiRecipeCategories.CRAFTING`；委托 `GridShape#canFit`；经 `EmiCraftingRemainders` 按显式索引越界检查写入余料；轮播槽与输出槽使用基于 `SyncedCycleSlotWidget.WALL_CLOCK_SECONDS`（`System.currentTimeMillis() / 1000L`，与 EMI 内置 `ListEmiIngredient` 同相）的 `SyncedCycleSlotWidget`；仅对 `FULL_CRAFTING_AND_PATTERN` 经 `SyntheticRecipeFactory.create(spec)` 提供 `resolveBacking()`。
- **`DynamicFillTransferHandler` 与 `AdvancedCraftingEmiHandler`**：为所有可填格但关闭 `supportsRecipeTree()` 的 `UnifiedCraftingEmiRecipe`（含 `FILL_ONLY_NO_BOM` 与关闭 BoM 的 `FULL_CRAFTING_AND_PATTERN` 精确配方）统一注册 `MenuType.CRAFTING`、2×2 `InventoryMenu` 与 GT `AdvancedCraftingMenu` 的 `+` 填格支持，而无需开启 `supportsRecipeTree()`。

### 4.2 JEI 薄适配（`gregtech.compat.jei`）

- **`UnifiedDynamicJeiPlugin`**：经双节点 `JeiBridge.registerCraftingLookup` 注册单一 `JeiCraftingLookup` 到 `RecipeTypes.CRAFTING`，代理所有 `DynamicRecipeFamily`。确定性规格（`FULL_CRAFTING_AND_PATTERN` / `FILL_ONLY_NO_BOM`）直接经 `SyntheticRecipeFactory.createForTransfer(spec)` 实体化为原版 `ShapedRecipe`/`ShapelessRecipe`，零扩展即获原生 `+` 填格与 AE2/RS 样板编码；`DISPLAY_ONLY` 与带轮播规格包装为 `DynamicSummaryJeiRecipe`。
- **`DynamicSummaryJeiRecipe`**：纯客户端 `GTCustomCraftingRecipe` 空壳，`onMatches` 恒为 `false`、`onAssemble` 恒返回空栈，绝不干扰服务端真实合成。
- **`UnifiedCraftingJeiExtension`**：由双节点 `ToolCraftingDisplay` 注册到 `DynamicSummaryJeiRecipe`。严格遵循 `GridShape` 尺寸与无序布局；对 `DISPLAY_ONLY` 或带 `CycleSpec` 的规格将真实输入/输出槽置空，并经 `createDisplayOverrides()` 按系统墙上时钟 1 秒步长同步渲染所有联动槽与输出槽，从根源阻断原版工作台与 GT 高级工作台拉取占位符。
- **隐藏样本与双装退让**：在 `GregTechJEIPlugin#onRuntimeAvailable` 中经 `JeiBridge.hideCraftingRecipes` 隐藏 `hidesNativeRecipe(id) == true` 的原生代表样本（与 EMI `removeRecipes` 对称）；检测到 `emi` 已加载时跳过 JEI 侧动态插件注册，避免 JEMI 桥接重复显示。

---

## 5. `EmiFocusHookMixin` 受控治理边界

EMI 上游尚未提供等价于 JEI `IRecipeManagerPlugin` 的动态查询焦点回调（参见上游议题 `emilyploszaj/emi#652`）。参照社区通行实践（`StarT-Core`、`emi-discovery`、`Reliable-EMI`），GT6CE 在默认“仅调用查看器公开 API、禁止内部反射与后台热路径注入”的基线上，仅开放**唯一受控例外**——[`EmiFocusHookMixin.java`](../../minecraft/src/main/java/gregtech/mixin/EmiFocusHookMixin.java)。

### 为何仅注入 `EmiApi#pruneSources` / `pruneUses`

- 目标为公开类 `dev.emi.emi.api.EmiApi` 的 UI 查询后处理方法，仅在玩家按 `R` / `U` 打开配方界面时触发，**零后台开销**；
- 严禁触碰 `EmiRecipes$Manager`（会污染 BoM 持久化、Craftables 扫描，且与 `AE2-Is-All-You-Need` 等压缩索引模组的 `@Overwrite` 高冲突）；
- 严禁劫持原版 `CraftingMenu` 转移器或使用 `@Overwrite` / `@Redirect`。

### 六项强制护栏（缺一不可）

1. **伪目标与免重映射**：类标注 `@Pseudo` 与 `@Mixin(targets = "dev.emi.emi.api.EmiApi", remap = false)`。
2. **非侵入可选注入**：仅对 `pruneSources` 与 `pruneUses` 使用 `@Inject(at = @At("RETURN"), cancellable = true, require = 0, remap = false)`，方法签名变更时静默跳过。
3. **条件加载与状态置位**：在双节点 `GTOptimizationMixinPlugin#shouldApplyMixin` 中仅当 `LoadingModList` 存在 `emi` 模组时启用，并在 `postApply` 调用 `EmiFocusHook.markHookInstalled()`；未装 EMI 时零类加载触碰。
4. **客户端逃生开关**：受 `GregTechConfig` 的客户端配置项 `compat.emi_focus_lookup`（默认 `true`）门控，关闭后立刻原样返回。
5. **异常隔离**：`DynamicLookupRegistry` 与 `EmiDynamicLookupBridge` 逐处理器捕获异常并限流告警，单家族异常绝不影响查看器打开。
6. **静默降级路径**：当未装 EMI、钩子未命中、配置关闭或回调异常时，EMI 自动回退至各家族 `staticEmiSpecs` 注册的摘要轮播页与基础静态优先级，保证不崩溃、不出现空页。

> [!IMPORTANT]
> **严格审批红线**：除 `EmiFocusHookMixin` 这一唯一展示层焦点钩子外，**未经专项 PR 明确论证与评审，严禁新增任何其他 EMI/JEI 钩子、Mixin 或内部实现类反射**。配套验收口径见[运行时架构与接入边界](packages/runtime.md#客户端与可选集成)与[易碎 API 清单](stonecutter/fragile-apis.md#三mixin-脆弱域账本)。

---

## 6. 新增动态配方家族接入清单

后续将 `HandMaterialCraftingRecipes`、`ClayMold` 压印、v1.1 手持工具断头换头、带箍木桶收敛等大户迁入框架时，按以下清单接入，无需复制任何 EMI/JEI 展示样板代码：

1. **选定分级与转移策略**
   - 确认是否属于组合爆炸型配方：默认选用 `TIER_2_FOCUS_EXACT`（`allowBomTree = false`），精确页用 `FULL_CRAFTING_AND_PATTERN`，摘要页用 `DISPLAY_ONLY`；
   - 若为拆解/规则转换且不应污染输出 `R` 页或 BoM，使用 `FILL_ONLY_NO_BOM` 并按需关闭 `exposeInOutputIndex`。
2. **在中立层实现 `DynamicRecipeFamily`**
   - 置于 `minecraft/src/main/java/gregtech/compat/common/dynamic/families/`，保持零 `dev.emi.*` / `mezz.jei.*` 导入、零 `//?` 与 Java 17 兼容；
   - 指定稳定唯一的 `familyId()`，并在 `hidesNativeRecipe(id)` 中声明需从双端隐藏的原生代表配方 ID；
   - 实现紧凑的 `staticEmiSpecs(manager)`：摘要页通过 `SlotSpec.Cycled#indexStacks` 与 `CraftingDisplaySpec#indexOutputs` 覆盖可浏览物品，确保关闭 `compat.emi_focus_lookup` 后仍可正常查到摘要页；
   - 实现 `lookup(FocusQuery, RecipeManager)`：同时处理 `Role.OUTPUT` 与 `Role.INPUT`；对高频通用输入（如通用工具催化剂或木柄）注意避免展开成百上千条结果，必要时保留摘要页或返回 `LookupResult.EMPTY`。
3. **构造规范的 `CraftingDisplaySpec`**
   - 使用 `GridShape.toNineGrid` 构造有序 9 格输入；位置敏感配方设置 `forceFullGrid = true`；
   - 标签槽优先使用 `SlotSpec.Tag`，避免手工展开全部候选物品破坏标签语义与 AE2 模糊匹配；
   - 联动轮播统一使用 `CycleSpec.CorrelatedFrames`；
   - 涉及工具损耗或容器返还时，绑定真实后端配方的 `RemainderSpec.ofBacking(recipe)`（或精确 `RemainderSpec.custom(...)`）并仅在真实返还槽位设置 `returnsRemainder = true`。
4. **注册与子类型核对**
   - 在 [`DynamicViewerFamilies.ensureRegistered()`](../../minecraft/src/main/java/gregtech/compat/common/dynamic/DynamicViewerFamilies.java) 中将家族幂等注册到 `DynamicLookupRegistry.global()`（EMI 与 JEI 插件每次重载前均会调用）；非工作台分类实现 `DynamicCategoryLookup`，由对应查看器插件在注册分类时通过 `registerCategoryLookup` 挂入；
   - 若涉及带耐久、电量、流体或自定义状态数据的物品，在 `ViewerSubtypeSpecs` 补充语义键，不单独修改 EMI/JEI 插件的比较列表。
5. **测试与四组合客户端验收**
   - 补齐中立层单元测试：覆盖精确命中、`SyntheticRecipeFactory.create(spec)` 非空且 `getIngredients()` 非空、`allowBomTree` 守卫、摘要页紧凑性与 `CycleSpec` 同步；
   - 顺序跑通双平台 JUnit 与 GameTest，以及四组合客户端人工验收：**无查看器**、**仅 EMI（含 `compat.emi_focus_lookup = true/false` 对照与 AE2 样板编码实测）**、**仅 JEI（含 `DISPLAY_ONLY` 防误填）**、**EMI + JEI 双装退让**。

---

## 7. 迁移状态与后续规划

| 阶段 | 范围 / 配方家族 | 分级 / 入口 | 核心变化与状态 |
| --- | --- | --- | --- |
| **Phase 0（已完成）** | 中立层与双端基础框架 | `compat.common.dynamic` · `EmiFocusHookMixin` · `UnifiedCraftingEmiRecipe` · `DynamicFillTransferHandler` · `SyncedCycleSlotWidget` · `UnifiedDynamicJeiPlugin` · `UnifiedCraftingJeiExtension` · `DynamicSummaryJeiRecipe` | 落地完整四层骨架、`ViewerSubtypeSpecs` 单一真源（含 `GTToolItem` 忽略材料与耐久比较）、`GTToolRecipes.Pattern` 值语义与余料/backing 防护 |
| **Phase 1（已完成）** | 手工工具头、一体式工具与 `head + handle` 组装 | `TIER_2_FOCUS_EXACT`（`ManualToolRecipeFamily`） | 双端全部并入原版 `CRAFTING`、退役 `gt6ce:tool_assembly` 分类与底部提示文案；EMI 取消全量静态展开，按焦点返回精确页与 `+`/AE2 编码 |
| **Phase 1（已完成）** | 电动工具模块化与 3×3 直装 | `TIER_2_FOCUS_EXACT`（`ElectricToolRecipeFamily`） | EMI 查具体材料工具/工具头恢复精确页与 `+`/AE2 编码；双端统一 `CycleSpec` 联动轮播（同步工具头、电池槽与输出） |
| **Phase 1（已完成）** | 矿物图鉴 / 处理路线（`MaterialAtlas`） | 非工作台 `DynamicCategoryLookup` | EMI 按焦点将本矿石页面置顶，并按需懒匹配任意宿主岩矿石变体，取消重载期全量宿主岩状态展开；图鉴工具预览跳转经 `EmiDynamicLookupBridge` 按 ID 即时重建精确工作台页 |
| **Phase 1（已完成）** | 电弧焊机（`ArcWelder`） | 非工作台 `DynamicCategoryLookup` | EMI 查具体待焊物品、产物、编程电路或保护气时返回单条精确机器配方并替换聚合轮播页 |
| **Phase 2（规划）** | 存量工作台动态配方收口 | `TIER_1_BOM_CORE` / `TIER_3_RULE_INTERACTIVE` | 迁入 `WireMerge`/`WireSplit`、`FormConversion`、`WoodenBucketLookup` 与 `GTToolRepair`，退役各家族专用 EMI/JEI 轮播与局部转移护卫 |
| **Phase 3（规划）** | 大户动态化即插即用 | `TIER_2_FOCUS_EXACT` / `TIER_3_RULE_INTERACTIVE` | 接入 `HandMaterialCraftingRecipes`、`ClayMold` 家族压印、v1.1 手持工具断头保柄换头、带箍木桶收敛及按需的石材/建筑方块规则配方 |
