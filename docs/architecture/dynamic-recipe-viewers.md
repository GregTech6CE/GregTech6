# 动态配方查看器框架（EMI / JEI 统一展示架构）

本文档说明 GT6CE 在 EMI 与 JEI 之间统一展示动态工作台配方及非工作台焦点查询的四层架构、中立契约、转移与 AE2 样板编码规则、`EmiFocusHookMixin` 受控治理边界，以及新增动态配方家族的接入清单与已接入家族一览。

按需阅读：[背景与设计动机](#1-背景与设计动机) · [四层架构与高版本演进](#2-四层架构与高版本演进) · [核心中立契约](#3-核心中立契约) · [EMI 与 JEI 薄适配层](#4-emi-与-jei-薄适配层) · [EmiFocusHookMixin 治理边界](#5-emifocushookmixin-受控治理边界) · [新增配方家族接入清单](#6-新增动态配方家族接入清单) · [已接入的动态配方家族](#7-已接入的动态配方家族)。

---

## 1. 背景与设计动机

为控制启动/重载耗时、内存占用与数据包同步体积，GT6CE 将组合爆炸型工作台合成（以及部分机器/图鉴视图）拆分为**前后端分离架构**：服务端使用少量 `CustomRecipe`（`isSpecial() == true`）或规则化 `CraftingRecipe` 做权威匹配，客户端在 EMI / JEI 中按需展示配方。

统一动态配方查看器框架解决两类核心问题：

1. **保持 EMI 与 JEI 体验及架构一致**
   - 所有工作台动态配方双端统一并入原版 `CRAFTING` 分类，按焦点懒生成精确单解页面，支持工作台 `+` 填格与 AE2/RS 合成样板编码，避免 EMI 在重载期全量静态展开组合爆炸配方。
2. **避免动态配方各自重复造轮子**
   - 统一确定性多槽同步轮播（基于系统墙上时钟 1 秒步长）、9 格几何对齐与 2×2/3×3 `canFit`、余料边界检查、瞬态原版 `getBackingRecipe()`、以及双端语义比较键（`ViewerSubtypeSpecs`）。

### 组合爆炸型配方为何不做 EMI 静态全量展开与 BoM

手工工具头、一体式工具、电动工具、裸导线多分区合/拆等组合爆炸家族不存在自动配方树（BoM）计算的实际价值。因此框架确立明确边界：

- 组合爆炸型配方默认 `allowBomTree == false`（`supportsRecipeTree() == false`），**不在 EMI 重载期全量静态展开**，仅静态注册极少量紧凑轮播摘要作为降级兜底；
- 仅对确有自动树计算价值的高频基础转换（如 `FormConversion`）保留按家族可选的静态 BoM 支持；
- 所有动态工作台家族在 EMI 与 JEI 双端均归属原版 `CRAFTING` 分类，不额外拆分独立组装分类。

---

## 2. 四层架构与高版本演进

```text
层 1：权威后端（content/recipe & engine/recipe）
  ├─ CustomRecipe / GTCustomCraftingRecipe / GTToolPatternRecipe / RecipeMap
  └─ 服务端唯一配方匹配与产物真相来源
        │
        ▼
层 2：零查看器依赖中立层（minecraft/src/main/java/gregtech/compat/dynamic/）
  ├─ 公共底座（compat.dynamic）：DynamicLookupRegistry · DynamicViewerFamilies · DynamicCategoryLookup
  │                             FocusQuery · CycleSpec · ViewerCycleClock · ViewerSubtypeSpecs
  ├─ 工作台子域（compat.dynamic.crafting）：
  │    ├─ DynamicCraftingFamily · CraftingDisplaySpec · GridShape · SlotSpec · RemainderSpec
  │    ├─ TransferPolicy · SyntheticRecipeFactory
  │    └─ families/*CraftingFamily（双端共享，零重复逻辑）
  └─ 机器子域（compat.dynamic.machine）：
       ├─ DynamicMachineFamily · MachineDisplaySpec
       └─ families/*MachineFamily（与 crafting 子域严格互不依赖）
        │
        ├───────────────────────────────┐
        ▼                               ▼
层 3a：EMI 薄适配（compat.emi）    层 3b：JEI 薄适配（compat.jei）
  ├─ EmiFocusHookMixin（唯一受控）   ├─ UnifiedDynamicJeiPlugin（工作台 + 机器统一入口）
  ├─ EmiFocusHook · Bridge          ├─ JeiCraftingLookup · JeiMachineLookup
  ├─ UnifiedCraftingEmiRecipe       ├─ UnifiedCraftingJeiExtension · DynamicSummaryJeiRecipe
  ├─ UnifiedMachineEmiRecipe        └─ ToolCraftingDisplay / JeiBridge（双节点薄桥）
  ├─ MachineEmiFocusLookup
  ├─ DynamicFillTransferHandler
  └─ EmiSlots（统一轮播/缩放槽工厂）
        │
        ▼
层 4：1.21.2+ / 26.x 演进面（RecipeDisplay / SlotDisplay）
```

### 各层硬纪律

- **层 1（权威后端）**：查看器层永不决定服务端真实配方是否存在；余料计算经 `RemainderSpec` 委托实时后端配方，不硬编码耐久扣减。各家族在隐藏原生样本、注册静态摘要与响应动态查询前均校验 `RecipeManager` 中目标 ID 对应的配方是否仍存在且为预期的 GT 原生配方类型，确保配置禁用或数据包同 ID 替换生效。
- **层 2（中立层，[`compat/dynamic`](../../minecraft/src/main/java/gregtech/compat/dynamic)）**：严禁引入任何 `dev.emi.*`、`mezz.jei.*`、`compat.{emi,jei}.*`、`gregtech.client.*`、`net.minecraft.client.*` 或 `GuiGraphics` 渲染类型；保持 Java 17 兼容与 `0 //?`；所有资源 ID 经 `Mc.id(...)` 构造，物品语义身份经 `StackData` / `StackCompat` 提取。**包级纪律**：`compat.dynamic.crafting.**` 与 `compat.dynamic.machine.**` 两个兄弟子域严格互不依赖，共享原语上提至 `compat.dynamic` 根包；`api`/`engine`/`content` 禁止反向依赖 `compat.dynamic.**`，`compat.dynamic.**` 也不得反向依赖 `compat.common.MaterialAtlas`（图鉴单向消费动态家族预览接口）。
- **层 3（薄适配层）**：仅负责将 `CraftingDisplaySpec`、`FocusQuery` 与 `ViewerSubtypeSpecs` 翻译为目标查看器控件与回调；节点差异收口在 `minecraft/versions/<node>/src/main/java/gregtech/compat/{emi,jei}/`（如 `EmiBridge`、`JeiBridge`、`ToolCraftingDisplay`），`src/bridge` 永不引入查看器依赖。
- **层 4（面向 `1.21.2–26.x` 防断裂演进）**：
  - `1.21.2+` 服务端将配方与客户端展示拆分为 `RecipeDisplay` / `SlotDisplay`（如 `ShapedCraftingRecipeDisplay`、`ShapelessCraftingRecipeDisplay`），与 `CraftingDisplaySpec`（`GridShape` + `SlotSpec` + `output`）结构同构；升版时仅需新增薄翻译器，业务家族零改动。
  - `26.1+` 的 `ResourceLocation` → `Identifier`、`GuiGraphics` → `GuiGraphicsExtractor` 与耐久严格夹紧 `[0, maxDamage]` 变更均被 `Mc.id(...)`、薄适配层与 `ViewerSubtypeSpecs` 隔离，详见[易碎 API 与高版本演进清单](stonecutter/fragile-apis.md)。

---

## 3. 核心中立契约

### 3.1 `DynamicCraftingFamily`、`DynamicMachineFamily` 与通用焦点总线

每个动态工作台配方家族实现 `compat.dynamic.crafting.DynamicCraftingFamily`：

- **`staticEmiSpecs(manager, registries)`**：在 EMI 重载期传入有效 `HolderLookup.Provider` 注册极少量 `DISPLAY_ONLY` 紧凑轮播摘要，兼作关闭 `compat.emi_focus_lookup` 时的降级兜底；对确需保留 EMI BoM 配方树的家族（如 `FormConversionCraftingFamily`），可预注册完整确定性规格并声明 `staticSpecsAreComplete() == true`，使 EMI 在运行期焦点查询时跳过该家族以保持静态 BoM 对象引用与资源包按 ID 过滤，同时 JEI 仍按焦点懒查询 `lookup`；
- **`lookup(query, manager, registries)`**：由 EMI 与 JEI 共享的按焦点懒查询入口（透传活跃 `HolderLookup.Provider`），命中具体材料/产物时返回精确 `FULL_CRAFTING_AND_PATTERN` 规格，经 `LookupResult.exact(...)` 替换同家族静态摘要；
- **`hidesNativeRecipe(id, manager)` / `hidesNativeRecipeInJei(id, manager)`**：仅当 `id` 属于本家族托管且 `manager` 中该 ID 仍为预期 GT 原生配方类时返回 `true`，防止隐藏被数据包同 ID 替换的自定义配方；当原生配方在 JEI 已有专用分类扩展（如 `ToolCraftingDisplay` 处理定位 `ToolShapelessRecipe`）时，家族可覆写 `hidesNativeRecipeInJei` 保留 JEI 原生项，避免 1.21.1 `RecipeHolder` 同 ID 隐藏冲突；
- **`stateVersion()` 与 `invalidateCache()`**：前者向 `DynamicLookupRegistry#lookupStateVersion()` 暴露外部运行期规则版本号（如 `FormConversionRules.filterRevision()`），使查看器热缓存即时感知动态过滤变更；后者由 EMI/JEI 重载入口经 `DynamicLookupRegistry#invalidateCaches()` 统一调用（同步清理 `CraftingTools`、`HandMaterialRules` 与 `OriginalHandCraftingRules` 缓存并递增 `cacheEpoch`），避免客户端 `/reload` 同实例 `RecipeManager#replaceRecipes` 造成缓存陈旧。

每个动态机器配方家族实现 `compat.dynamic.machine.DynamicMachineFamily`（针对 GT6CE 自有 `RecipeMap`，无原版 `RecipeManager` 与工作台网格约束）：

- **`familyId()` 与 `recipeMap()`**：声明唯一家族 ID 与归属的 GT6CE `RecipeMap`；
- **`viewerTemplates()` 与 `representativeRecipes()`**：前者返回由有序变体构成的 `MachineDisplaySpec` 聚合轮播模板（EMI 静态注册为 `UnifiedMachineEmiRecipe` 作为无钩子降级兜底与资源包屏蔽锚点），后者提供 JEI 无焦点浏览时的紧凑代表行（默认取各模板首项）；
- **`lookup(FocusQuery)`**：双端共享的按焦点（物品或流体 `INPUT`/`OUTPUT`）懒解析入口，直接返回引擎层精确 `Recipe`（可复用 `MachineFamilySupport` 的多候选窄化与签名去重）；EMI 经 `MachineEmiFocusLookup` 将本家族存活模板替换为 `MachineEmiRecipe(..., allowRecipeTree = false)`，JEI 经 `JeiMachineLookup` 按 `RecipeMap` 懒返回；
- **`recipeId(Recipe, int)` 与 `previewFor(...)`**：前者生成带前导 `/` 的确定性合成 ID（为未来可选 EMI BoM 按 ID 解析预留结构化标识），后者为后续迁入动态系统的主干加工机预留 `MaterialAtlas` 按需工序预览钩子。

**通用焦点总线与非工作台扩展**：`DynamicLookupRegistry.global()` 同时管理工作台家族（`registerFamily` / `lookupCrafting`）、机器家族（`registerMachineFamily` / `machineFamiliesFor`）与按配方类型静态强类型的非工作台焦点处理器（`DynamicCategoryLookup<R>`，通过 `registerCategoryLookup` / `applyCategoryLookups(..., Class<R>, ...)` 按 `priority()` 升序执行，同优先级按注册顺序）。`MaterialAtlas`、`VesselCrafting` 与 `MachineEmiFocusLookup` 均复用同一条焦点总线，不新增第二套查看器钩子。

**资源包过滤器与动态 ID 边界**：动态查询只对已通过 EMI 资源包过滤器存活下来的类别/家族模板做细化或重排（`AtlasEmiFocusLookup` 仅重排当前结果中的存活矿石页；`MachineEmiFocusLookup` 以**家族级存活开关**运行——只要当前结果中仍存在本家族任意存活 `UnifiedMachineEmiRecipe` 模板即展开该家族匹配结果，保证整个家族被屏蔽时不补回，不承诺同一家族内单条静态模板被部分屏蔽后的局部过滤；声明了 `requiredStaticSummaryId` 的工作台家族如 `WireSizeCraftingFamily` 则按对应静态摘要 ID 精确门控）。若整合包屏蔽了整个类别或整个家族的聚合模板，动态查询绝不补回；对于集合内的单条动态配方 ID，与导线动态配方保持同一边界——**不支持单条动态 ID 独立过滤或禁用**，魔改如需精细控制应全量屏蔽对应家族模板/类别并自行托管，框架不反射或耦合 EMI 内部非 API 过滤列表。

### 3.2 `TransferPolicy`、`CraftingDisplaySpec` 不变量与 AE2 瞬态配方契约

`TransferPolicy` 控制工作台 `+` 填充、EMI 配方树（BoM）与 AE2/RS 样板编码行为：

| 策略 | 适用场景 | `SyntheticRecipeFactory` | 工作台 `+` 填格 | AE2 合成样板 | BoM 树 |
| --- | --- | --- | :---: | :---: | :---: |
| `FULL_CRAFTING_AND_PATTERN` | 确定性单解精确配方 | `create(spec)` 返回瞬态原版 `ShapedRecipe` / `ShapelessRecipe` | 原版 3×3 / 2×2 / 高级工作台 / AE2 终端全支持 | 支持 | 仅当 `allowBomTree && exposeInOutputIndex` |
| `DISPLAY_ONLY` | 聚合轮播/摘要兜底页 | `create(spec)` 返回 `null`；EMI 经 `createDisplayOnlyMarker(id)` 提供不可适配 3×3 标记配方阻断第三方转移 | 禁止（EMI 处理器与 JEI `DynamicCraftingTransferGuard` / `PlayerCraftingTransferGuard` 均拦截） | 禁止（阻断 AE2 误降级为处理样板） | 禁止 |

**`CraftingDisplaySpec` 构造期与运行期硬不变量**：

1. `Shaped` 规格的 `inputs` 恒为长度 9 的行主序槽位；`Shapeless` 规格的 `inputs` 长度恒等于 `shape.slotCount()`。
2. `FULL_CRAFTING_AND_PATTERN` 严禁包含 `SlotSpec.Cycled`（构造期直接抛异常阻断）。
3. `effectiveSupportsRecipeTree()` 恒为 `allowBomTree && transferPolicy == FULL_CRAFTING_AND_PATTERN && exposeInOutputIndex`；任何 `DISPLAY_ONLY` 或不暴露输出索引的规格永不进入 BoM。
4. `UnifiedCraftingEmiRecipe` 仅在 `supportsRecipeTree() && !getOutputs().isEmpty()` 时对输出槽附加 `.recipeContext(this)`，杜绝「查看物品配方树」热键把非 BoM 或轮播摘要页推入 `BoM.setGoal`；动态结果页的 `getOutputs()` 仅暴露单一代表产物，不把多候选索引表当作实际产物。

**AE2 瞬态 `SyntheticRecipeFactory` 契约**：

- 后端 `CustomRecipe#getIngredients()` 为空列表，不能直接作为 EMI `getBackingRecipe()` 返回（例如引导手册也须提供含书与小石子的瞬态 `ShapelessRecipe`），否则 AE2 会编出空九格样板或误降级为处理样板。
- 对 `DISPLAY_ONLY` 轮播页，EMI `getBackingRecipe()` 返回 `SyntheticRecipeFactory.createDisplayOnlyMarker(id)`（`canCraftInDimensions(3, 3) == false`），使 AE2 样板编码终端与合成终端在转移入口直接拒绝，而非回落到处理样板编码。
  - **AE2 上游已知提示限制**：AE2（19.2.18）的 `EmiUseCraftingRecipeHandler` / `EmiEncodePatternHandler` 对所有 `CRAFTING` 配方均渲染禁用态 `+` 按钮，且其 `AbstractRecipeHandler$Result$Error` 未重写 `getTooltip`，导致拒绝转移后悬停在禁用 `+` 上时回落显示 EMI 默认文案（“材料不足，无法填充配方”）。按钮本身处于禁用状态、无法转移或误编样板，属 AE2 上游缺陷。
- `SyntheticRecipeFactory` 经 `RecipeLookupCompat.shaped` / `shapeless` 为确定性规格构造携带真实 `Ingredient` 与精确输出 `ItemStack` 的瞬态原版配方：`SlotSpec.Tag` 保留为 `Ingredient.of(tag)`（维持标签展示与 AE2 模糊匹配），`GridShape.Shaped#forceFullGrid` 保留完整 3×3 矩阵不做紧凑裁剪（防止位置敏感配方偏移回 `(0, 0)`）。
- AE2 合成终端遇到客户端瞬态 ID 时会自动清空未知 `recipeId` 并按 `templateItems` 填格，实际合成仍由服务端 `RecipeManager` 命中真实后端动态配方。
  - **AE2 0 EU 电动工具上游已知限制**：样板编码终端直接执行瞬态配方的 `CraftingToolIngredient#test`，可准确过滤 0 EU 电动工具；但在合成终端点击 `+` 时，因客户端瞬态 ID 不在服务端 `RecipeManager` 中，AE2 服务端 `FillCraftingGridFromRecipePacket` 在 `recipeId == null` 分支会将 `templateItems` 降级为普通 `Ingredient.of(ItemStack)` 并以 `FuzzyMode.IGNORE_ALL` 检索库存，当 ME 网络同时存有同款有电与 0 EU 电动工具时可能拉入 0 EU 变体。此外，AE2（19.2.18）自动合成 CPU 在允许替代取料（`CraftingCpuHelper#extractPatternInputs`）时按物品维度缓存替代判定，对同一张已解码样板存在与库存顺序相关的 0 EU 取料行为（旧静态配方同现）。以上均属 AE2 上游共性限制，不引入 AE2 内部类 Mixin 干预。

**标签与候选去重边界**：固定材料槽优先消费单一 [GT 标签](../decisions/resource-tags.md)，由标签加载器合并重复来源。数据包增删成员后，匹配和展示都应反映当前标签；不拦截全局 `Ingredient#getItems()`，也不根据预览列表把 `SlotSpec.Tag` 改写成物品枚举。

- 直接暴露 `recipe.getIngredients()` 的工作台配方在生成每格原料时去重。火把燃料先解析统一化别名，擀面杖木杆保留原版木棍优先；不同格子的独立用量不合并。
- `SlotSpec` 的独立候选、标签预览和轮播检索列表，以及 JEI / EMI 机器槽展开首选物和别名后的候选，按物品、完整 NBT/组件与数量去空、保留首次出现顺序。瞬态工作台原料按每格 1 件归一化后再去重。
- 联动帧不能按单列去重：同一输入可能对应不同输出。`CycleSpec` 保留每一帧，角标和可接受列表只统计不同候选。

### 3.3 `GridShape`、`CycleSpec` 与 `ViewerSubtypeSpecs`

- **`GridShape`（几何与 9 格对齐单一真源）**：
  - `GridShape.Shaped(width, height, forceFullGrid)` 与 `GridShape.Shapeless(slotCount)` 统一提供 `canFit(width, height)`、`emptyNineGrid` 及 `toNineGrid` 映射，消除手工补空与 2×2/3×3 判定分叉。
- **`CycleSpec` 与 `ViewerCycleClock`（确定性多槽同步轮播）**：
  - `ViewerCycleClock` 为 EMI 与 JEI 统一提供 1 秒墙上时钟步长及防溢出的 `Math.floorDiv`/`Math.floorMod` 索引与分组轮询计算，消除各处散落的时间取模逻辑。
  - `CycleSpec.CorrelatedFrames(frames)` 将所有联动输入槽与输出槽绑定到同一组有序 `Frame(inputs, output)` 序列，`CycleSpec.FixedCount(frameCount)` 供非工作台视图（如电弧焊机聚合页）复用于帧对齐；两者均通过 `ViewerCycleClock.seededIndexFor` 做确定性步进，彻底消灭伪随机 RNG 漂移与槽位失步。
- **`ViewerSubtypeSpecs`（双端 Comparison / Subtype 单一真源）**：
  - 统一向 `GregTechEMIPlugin`（`Comparison.compareData`）与 `GregTechJEIPlugin`（`ISubtypeRegistration`）注册语义身份键，严禁使用裸 `Comparison.compareNbt()`：

| 物品家族 | 语义键口径 | 解决的问题 |
| --- | --- | --- |
| `GTToolItem` | 常量 `""`（按物品本身比较，忽略材料与耐久） | 保证任意材质与磨损状态的手工工具均可匹配工作台催化剂槽位；具体材料的 `R`/`U` 焦点查询直接读取 `ItemStack` 的 `GT.ToolStats` |
| `ElectricToolItem` | `ElectricToolModularCatalog.viewerSubtype`（区分 `"empty"` / `"headed_unpowered"` / `"headed_powered"`，忽略工具头材质与具体电量数值） | 允许任意材质的有电电动工具匹配工作台工具槽，同时阻止 `+` 将 0 EU 不可用电动工具误填入工作台；`R`/`U` 查询 0 EU 有头工具时经 `ElectricToolModularCatalog.chargedLookupStack` 按满电口径检索来源与用途 |
| `PortableFluidContainerItem` / `WoodenBucketItem` | `fluidId/amount/metadataKey`（`vesselSubtype`） | 精准区分不同流体与装量容器 |
| `CreativeFluidTankBlockItem` | `CreativeFluidTankData.subtype`（`"empty"` 或 `fluidId/metadataKey`） | 区分空创造无限流体储罐与预填流体变体 |
| `OreBlock` | `OreBlock.viewerSubtype`（宿主岩身份） | 区分不同宿主岩矿石变体 |
| `UsbRecipeDisplayBinding` | 数据棒绑定键 | 区分已扫描配方数据棒 |
| `CannedFoodItem` | 常量 `""` | 避免风味附加数据拆碎配方查询 |

---

## 4. EMI 与 JEI 薄适配层

### 4.1 EMI 薄适配（`gregtech.compat.emi`）

- **`EmiFocusHook`**：保存 Mixin 安装状态（`markHookInstalled()` / `isHookInstalled()`）与配置门控（`isEnabled()` = `hookInstalled && GregTechConfig.emiFocusLookup()`），**零 `dev.emi.*` import**，保证 Mixin 插件记录状态时不提前加载 EMI 类。
- **`EmiDynamicLookupBridge`**：承接 `EmiFocusHookMixin` 的 `onLookupOutputs`（`R`）与 `onLookupInputs`（`U`）。转换 `FocusQuery` 时优先识别流体键（防止作弊态 `CreativeFluidEmiStack` 误走物品分支），随后调用 `DynamicLookupRegistry#lookupCrafting` 仅在成功构造出新行后替换同 `familyId` 的静态摘要页（单家族构造抛异常时保留原静态摘要），再顺序执行 `applyCategoryLookups(..., EmiRecipe.class, ...)`，并记录本次 `onLookupOutputs` 产出的结果实例供 `AtlasEmiRecipe#focusInResults` 按引用精准定位。所有单家族及桥接层异常均被捕获并按错误键限流告警（上限 128 条），失败时原样回退当前列表。
- **`UnifiedCraftingEmiRecipe`、`UnifiedMachineEmiRecipe`、`MachineEmiFocusLookup` 与 `EmiSlots`**：`UnifiedCraftingEmiRecipe` 继承 `EmiBridge.BackingCraftingRecipe`，固定归属 `VanillaEmiRecipeCategories.CRAFTING`；委托 `GridShape#canFit`；经 `EmiCraftingRemainders` 按显式索引越界检查写入余料；`FULL_CRAFTING_AND_PATTERN` 经 `SyntheticRecipeFactory.create(spec)` 提供真实 `resolveBacking()`，`DISPLAY_ONLY` 返回 `createDisplayOnlyMarker(id)` 阻断 AE2 等第三方转移器回落为处理样板。机器侧通过 `UnifiedMachineEmiRecipe` 为每个 `DynamicMachineFamily` 注册聚合轮播摘要并通过 `MachineEmiFocusLookup` 统一按家族替换存活模板为 `MachineEmiRecipe(..., allowRecipeTree = false)`，无需在 `GregTechEMIPlugin` 为单个机器编写硬编码分支。所有 EMI 多候选、分组容器、材料单位与联动轮播槽位统一经 `EmiSlots`（底层复用 `BaseEmiSlotWidget` / `CyclingIngredientSlotWidget` / `SyncedCycleSlotWidget`）创建：统一由 `ViewerCycleClock` 驱动、仅在去重后候选数大于 1 时显示角标与输入端可接受列表、对外暴露当前显示帧的 `EmiStack` 以支持完整 `A`/`R`/`U` 交互，并共用同一套缩放拟合逻辑（`MachineEmiRecipe` 与 `UnifiedMachineEmiRecipe` 不再维护各自重复的缩放槽实现）。
- **`DynamicFillTransferHandler` 与 `AdvancedCraftingEmiHandler`**：为所有可填格但关闭 `supportsRecipeTree()` 的 `UnifiedCraftingEmiRecipe` 统一注册 `MenuType.CRAFTING`、2×2 `InventoryMenu`（按 9 槽对齐有序配方）与 GT `AdvancedCraftingMenu` 的 `+` 填格支持，而无需开启 `supportsRecipeTree()`。

#### EMI BoM 配方树、`recipeContext` 与收藏列表边界

- **为何动态配方即便有唯一 ID 也不得进入 BoM 配方树**：
  - EMI 的 `RecipeDefaults#bake` 在重载时通过 `EmiRecipeManager#getRecipe(ResourceLocation)` 仅检索启动/重载阶段经 `registry.addRecipe(...)` 静态注册的配方表，没有“按 ID 动态回调解析”的公开 SPI；
  - `BoM#isDefaultRecipe` 使用对象引用相等（`==`），且配方树子树展开直接查 `EmiRecipeManager#getRecipesByOutput` 而不经过 `EmiApi#pruneSources`；
  - 因此，所有按焦点即时构造的动态行（如 `UnifiedCraftingEmiRecipe` 动态精确页、`MachineEmiFocusLookup` 展开的 `MachineEmiRecipe`）必须返回 `supportsRecipeTree() == false`。若未来某类配方规模可控且确有 BoM 需求，应改走静态注册，而非 Mixin `EmiRecipeManager` 内部索引。
- **`supportsRecipeTree() == false` 必须同步省略 `.recipeContext(this)`**：
  - EMI 的「查看物品配方树」热键（`EmiScreenManager#stackInteraction`）仅检查输出槽的 `getRecipeContext() != null`，**不会**校验 `supportsRecipeTree()`；若关闭了 `supportsRecipeTree()` 仍调用 `.recipeContext(this)`，热键仍会把该配方塞进 `BoM.setGoal(this)`（对摘要/多输出或空输出配方会触发错误除数或空树崩溃）。
- **对 EMI 收藏列表（Favorites）的影响**：
  - **普通物品收藏完全不受影响**：在物品栏、背包或配方输出槽按 `A` 均可正常将物品加入左侧收藏栏（`EmiFavorite(stack, null)`），重载与重启后完好保留；
  - 仅**绑定具体配方 ID 的配方书签**（`EmiFavorite(stack, recipe)`）依赖输出槽 `.recipeContext(this)`；而 `EmiFavorites` 反序列化时同样经 `EmiRecipeManager#getRecipe(id)` 回查，动态配方即便强行绑定也会在重载后退化为普通物品收藏。省略 `.recipeContext(this)` 后，对输出槽按 `A` 直接保存为稳定的普通物品收藏，行为前后一致。

### 4.2 JEI 薄适配（`gregtech.compat.jei`）

- **`UnifiedDynamicJeiPlugin`、`JeiCraftingLookup` 与 `JeiMachineLookup`**：经双节点 `JeiBridge.registerCraftingLookup` 注册单一 `JeiCraftingLookup` 到 `RecipeTypes.CRAFTING`，代理所有 `DynamicCraftingFamily`，并按 `RecipeMap` 自动为每个拥有 `DynamicMachineFamily` 的机器分类注册 `JeiMachineLookup`（单入口收敛，不按机器拆分独立插件）；两者均按 `(role, ingredient, ..., lookupStateVersion)` 缓存最近一次查询结果（`lookupStateVersion` 汇总 `cacheEpoch` 与全部工作台/机器家族 `stateVersion()`，确保 `FormConversionRules.addFilter` 等运行期规则变更立即失效热缓存），避免 JEI 连续调用 `isHandled*` 与 `getRecipesFor*` 时重复展开。工作台确定性规格（`FULL_CRAFTING_AND_PATTERN`）直接经 `SyntheticRecipeFactory.create(spec)` 实体化为原版 `ShapedRecipe`/`ShapelessRecipe`，零扩展即获原生 `+` 填格与 AE2/RS 样板编码；`DISPLAY_ONLY` 与带轮播规格包装为 `DynamicSummaryJeiRecipe`；机器侧直接返回引擎层 `Recipe` 复用 `RecipeMapCategory`。
- **`DynamicSummaryJeiRecipe`**：纯客户端 `GTCustomCraftingRecipe` 空壳，`onMatches` 与 `canCraftInDimensions` 恒为 `false`、`onAssemble` 恒返回空栈，并由 `UnifiedDynamicJeiPlugin` 的 `DynamicCraftingTransferGuard`（原版 `CraftingMenu` 与 GT `AdvancedCraftingMenu`）及 `PlayerCraftingTransferGuard`（玩家 2×2 `InventoryMenu`）拦截 `+` 转移，杜绝空转移报错。
- **`UnifiedCraftingJeiExtension`**：由双节点 `ToolCraftingDisplay` 注册到 `DynamicSummaryJeiRecipe`。按 JEI 15 / JEI 19 `CraftingGridHelper` 规则精确对齐全部有序/无序网格坐标（含单槽无序居中与 3×2 有序下移）；对 `DISPLAY_ONLY` 或带 `CycleSpec` 的规格将真实输入/输出槽置空以阻断误转移，同时通过 `createDisplayOverrides()` 为非联动 `SlotSpec.Tag` / `SlotSpec.Candidates` 保留完整候选集以呈现 JEI 原生标签提示、候选角标与 Shift 暂停，并按 `CycleTicker` 单调步进驱动 `CycleSpec` 联动帧以避免帧抖动与 Shift 松手跳帧。
- **隐藏样本与双装退让**：在 `GregTechJEIPlugin#onRuntimeAvailable` 中经 `JeiBridge.hideCraftingRecipes` 隐藏 `hidesNativeRecipeInJei(id, manager) == true` 的原生代表样本（对 JEI 已有原生 `ToolCraftingDisplay` 扩展的定位 `ToolShapelessRecipe` 如 `minecraft:white_dye` 不隐藏、不重复生成，避免 1.21.1 `RecipeHolder` 同 ID 去重与隐藏冲突）；在 `registerRecipes` 时统一调用 `DynamicLookupRegistry.global().invalidateCaches()`；检测到 `emi` 已加载时跳过 JEI 侧动态插件注册，避免 JEMI 桥接重复显示。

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
3. **条件加载与状态置位**：在双节点 `GTMixinConfigPlugin#shouldApplyMixin` 中仅当 `LoadingModList` 存在 `emi` 模组时启用，并在 `postApply` 调用 `EmiFocusHook.markHookInstalled()`；未装 EMI 时零类加载触碰。
4. **客户端逃生开关**：受 `GregTechConfig` 的客户端配置项 `compat.emi_focus_lookup`（默认 `true`）门控，关闭后立刻原样返回。
5. **异常隔离**：`DynamicLookupRegistry` 与 `EmiDynamicLookupBridge` 逐处理器捕获异常并限流告警，单家族异常绝不影响查看器打开。
6. **静默降级路径**：当未装 EMI、钩子未命中、配置关闭或回调异常时，EMI 自动回退至各家族 `staticEmiSpecs` 注册的摘要轮播页与基础静态优先级，保证不崩溃、不出现空页。

> [!IMPORTANT]
> **严格审批红线**：除 `EmiFocusHookMixin` 这一唯一展示层焦点钩子外，**未经专项 PR 明确论证与评审，严禁新增任何其他 EMI/JEI 钩子、Mixin 或内部实现类反射**。配套验收口径见[运行时架构与接入边界](packages/runtime.md#客户端与可选集成)与[易碎 API 清单](stonecutter/fragile-apis.md#三mixin-脆弱域账本)。

---

## 6. 新增动态配方家族接入清单

新增动态工作台配方家族时，按以下清单接入中立层契约，无需复制任何 EMI/JEI 展示样板代码：

1. **选定策略**
   - 确认是否属于组合爆炸型配方：默认关闭 `allowBomTree`，精确页用 `FULL_CRAFTING_AND_PATTERN`，摘要页用 `DISPLAY_ONLY`；
   - 若为拆解/规则转换且不应污染输出 `R` 页，按需关闭 `exposeInOutputIndex`。
2. **在中立层实现 `DynamicCraftingFamily` 或 `DynamicMachineFamily`**
   - 工作台家族置于 `minecraft/src/main/java/gregtech/compat/dynamic/crafting/families/`，机器家族置于 `minecraft/src/main/java/gregtech/compat/dynamic/machine/families/`，保持零 `dev.emi.*` / `mezz.jei.*` / `client.*` 导入、零 `//?` 与 Java 17 兼容，且工作台与机器子域严禁互相依赖；
   - 指定稳定唯一的 `familyId()`，在 `hidesNativeRecipe(id, manager)` 中校验 `manager` 内对应配方仍为预期原生类型，并按需实现 `invalidateCache()`；
   - 实现紧凑的 `staticEmiSpecs(manager)`：摘要页通过 `SlotSpec.Cycled#indexStacks` 与 `CraftingDisplaySpec#indexOutputs` 覆盖可浏览物品，确保关闭 `compat.emi_focus_lookup` 后仍可正常查到摘要页；
   - 实现 `lookup(FocusQuery, RecipeManager)`：同时处理 `Role.OUTPUT` 与 `Role.INPUT`；优先基于目录实际输入候选建反向索引，具体材料输入（含原版统一形态如金粒、铁粒、铁锭等）返回精确可合成规格，高频共享输入（如木棍、染料、燧石多材料配方、工具催化剂等）按配方组返回紧凑聚合摘要页，既避免展开成百上千条结果，又确保 JEI 无静态摘要时两侧原料 `U` 均可完整反查。
3. **构造规范的 `CraftingDisplaySpec` 或 `MachineDisplaySpec`**
   - 工作台侧：
     - 使用 `GridShape.toNineGrid` / `GridShape.emptyNineGrid` 构造有序 9 格输入；位置敏感配方设置 `forceFullGrid = true`；
     - `HandMaterial` 与 `OriginalHandCrafting` 的普通标签槽直接以 `Ingredient.of(tag)` 构建瞬态配方，预览抽样不影响转移、编码或实际匹配。`TagWithExtras` 展示完整并集，不能冒充纯标签。成员有耐久不等于该槽是工具；只有需要实栈角色等无法表达的约束才限制转移；
     - 标签槽优先使用 `SlotSpec.Tag`，避免手工展开全部候选物品破坏标签语义与 AE2 模糊匹配；
     - 联动轮播统一使用 `CycleSpec.CorrelatedFrames`；
     - 涉及工具损耗或容器返还时，绑定真实后端配方的 `RemainderSpec.ofBacking(recipe)` 并仅在真实返还槽位设置 `returnsRemainder = true`。
   - 机器侧：每个 `MachineDisplaySpec` 模板内的全部变体须保持与首项一致的非空物品/流体槽位布局（仅替换槽位载荷与能耗/时长参数），以便 `UnifiedMachineEmiRecipe` 精确对齐缩放槽位与动态表头。
4. **注册与子类型核对**
   - 在 [`DynamicViewerFamilies.ensureRegistered()`](../../minecraft/src/main/java/gregtech/compat/dynamic/DynamicViewerFamilies.java) 中将工作台或机器家族幂等注册到 `DynamicLookupRegistry.global()`（EMI 与 JEI 插件每次重载前均会调用）；其他非工作台分类实现 `DynamicCategoryLookup`，由对应查看器插件在注册分类时通过 `registerCategoryLookup` 挂入；
   - 若涉及带耐久、电量、流体或自定义状态数据的物品，在 `ViewerSubtypeSpecs` 补充语义键，不单独修改 EMI/JEI 插件的比较列表。
5. **测试与四组合客户端验收**
   - 补齐中立层单元测试：覆盖精确命中、`SyntheticRecipeFactory.create(spec)` 非空且 `getIngredients()` 非空、`allowBomTree` 守卫、摘要页紧凑性与 `CycleSpec` 同步；
   - 顺序跑通双平台 JUnit 与 GameTest，以及四组合客户端人工验收：**无查看器**、**仅 EMI（含 `compat.emi_focus_lookup = true/false` 对照与 AE2 样板编码实测）**、**仅 JEI（含 `DISPLAY_ONLY` 防误填）**、**EMI + JEI 双装退让**。

---

## 7. 已接入的动态配方家族

### 7.1 动态工作台家族（`DynamicCraftingFamily`）

| 配方家族 | 实现类 | 展示、转移与 BoM 策略 |
| --- | --- | --- |
| 手工工具头、一体式工具与 `head + handle` 组装 | `ManualToolCraftingFamily` | 双端归属原版 `CRAFTING`；EMI 仅预注册紧凑轮播摘要，按焦点返回精确单解页（支持 `+` 与 AE2 样板编码），`allowBomTree = false` |
| 电动工具模块化与 3×3 直装 | `ElectricToolCraftingFamily` | 按具体材料工具或工具头返回精确单解页（支持 `+` 与 AE2 样板编码），按无材质部件返回 `CycleSpec` 联动轮播摘要，`allowBomTree = false` |
| 裸导线合/拆（`WireMerge` / `WireSplit`） | `WireSizeCraftingFamily` | EMI 最多预注册 2 条紧凑摘要；确定性单解（如 `2x = 1x + 1x`、单源拆分、`>1x -> N × 1x` 拆分及唯一合并样本）支持 `+` 与 AE2 样板编码，多方案/多规格展示为 `DISPLAY_ONLY` 同步轮播，`allowBomTree = false` |
| 材料形态转换（`FormConversion`） | `FormConversionCraftingFamily` | 声明 `staticSpecsAreComplete() == true`：EMI 预注册完整确定性规格并保留 `allowBomTree = true` 静态配方树与单条 ID 资源包过滤；JEI 按焦点懒查并实体化为原版 3×3 / 无序配方 |
| 材料手工零件与工具加工（`HandMaterial`） | `HandMaterialCraftingFamily` | 替代约 5,400 条静态 `hand_material/*` 数据包配方；EMI 仅按模板预注册约 40 条紧凑 `DISPLAY_ONLY` 同步轮播摘要，双端按具体材料 `R`/`U` 返回精确 `FULL_CRAFTING_AND_PATTERN` 规格（保留单一消费者标签与实时后端工具余料），按共享工具/组件 `U` 返回锁定所查工具的紧凑摘要并绑定 `requiredStaticSummaryId` 尊重 EMI 模板过滤，`allowBomTree = false` |
| 原版风格材料手工加工（`OriginalHandCrafting`） | `OriginalHandCraftingFamily` | 按模板注册约 36 条特殊 `ShapedRecipe`（`gt6ce:original_hand_crafting/*`，`isSpecial() == true`，随网络同步携带服务端 `toolheadrecipe.disabled_materials`）替代 `OriginalHandCraftingRows` 中约 5,150 条逐材料运行时静态配方（粗工具头精修、4 档机器外壳、金属杆、圆锯片、电动工具头、金属仓储方块、1x 裸导线与材料铁砧）；零 Mixin 原生向 AE2 暴露每槽工具族、共享标签与跨模组多别名替代候选，并回填 `MaterialAtlas` 预览；EMI 按活跃模板预注册紧凑 `DISPLAY_ONLY` 同步轮播摘要，双端按具体材料 `R`/`U` 返回精确 `FULL_CRAFTING_AND_PATTERN` 规格，按共享工具/钢系/通用组件 `U` 经真实工具槽校验模式后返回锁定焦点工具材质的紧凑摘要并绑定 `requiredStaticSummaryId`，`allowBomTree = false` |
| 装液木桶查空桶合成（`WoodenBucketLookup`） | `WoodenBucketLookupCraftingFamily` | 双端对装液木桶 `R` 暂沿用对应箍的精确空木桶合成页（因未为 9 箍 × 13 种非空装液内容展开独立灌装机机器配方；保留工具余料、`+` 填格与 AE2 空桶样板，禁用 BoM），EMI 静态兜底为 1 条紧凑摘要 |
| 可选手工工具合并修复（`GTToolRepair`） | `ToolRepairCraftingFamily` | 服务端 `ConfiguredRecipeRules` 按 `recipes.allow_tool_merging` 控制 `gt6ce:tools/repair` 是否加载并同步到 `RecipeManager`，前端仅以同步后的 `RecipeManager` 为激活依据；保留真实输入物品（含口袋工具展开态）并直接复用 `GTToolRepairRecipe.mergePair` 产出与 R/U 相关性判定（`DISPLAY_ONLY`，禁用 `+` 与 BoM） |

### 7.2 动态机器家族（`DynamicMachineFamily`）

| 机器家族 | 实现类 | 展示与焦点策略 |
| --- | --- | --- |
| 电弧焊机（`ArcWelder`） | `ArcWelderMachineFamily` | EMI 经 `UnifiedMachineEmiRecipe` 静态注册约 52 条 `(工艺模板, 保护气)` 锁步轮播摘要，当本家族至少一条摘要未被资源包屏蔽时，由 `MachineEmiFocusLookup` 按具体待焊物品、产物、编程电路或保护气替换为精确 `MachineEmiRecipe`（家族级开关，`supportsRecipeTree() == false`）；JEI 经 `JeiMachineLookup` 无焦点展示紧凑代表行、按焦点懒返回精确行 |

### 7.3 其他非工作台焦点处理器（`DynamicCategoryLookup`）

| 视图类别 | 实现类 | 焦点增强行为 |
| --- | --- | --- |
| 有限流体容器工作台配方（`VesselCrafting`） | `VesselEmiFocusLookup` | 仅对当前结果中存活的 `VesselCraftingEmiRecipe`，在按具体装液容器查询用途（`U`）时将匹配的 `VesselEmiIngredient` 槽位锁定为所查容器（保留余料、工作台 `+` 填格与 AE2 样板编码，`supportsRecipeTree() == false`） |
| 矿物图鉴 / 处理路线（`MaterialAtlas`） | `AtlasEmiFocusLookup` | 保留宿主岩矿石静态索引以支持热关闭配置与资源包过滤；EMI 按焦点将本矿石页面置顶，图鉴工具预览点击精准定位当前结果列表的原配方实例 |
| 动态机器通用替换（`machine:*`） | `MachineEmiFocusLookup` | 按注册的 `DynamicMachineFamily` 自动安装，按家族级存活开关工作：当当前结果中仍存在本家族任意存活 `UnifiedMachineEmiRecipe` 模板时，将其替换为本家族聚焦解析出的精确 `MachineEmiRecipe`（`supportsRecipeTree() == false`）；若整族模板均被屏蔽则不补回 |
