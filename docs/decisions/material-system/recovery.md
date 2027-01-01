# 统一回收计划与配方发布仲裁

本文规范粉碎机（Shredder）、锻造砧（Anvil）、热回收（Smelter / Melter）与工业坩埚的共同回收准则，通过“有效成分与栈状态 → 纯回收计划 → 唯一拥有者仲裁发布”数据流，解决历史上多生产端并行写入、字符串硬编码排除与 64U 静默截断等问题。

## 输入归属由配方依据决定

沿用 [#374](https://github.com/GregTech6CE/GregTech6/pull/374) 的分工，先判断产出和成本是按**配方声明的形态**还是按**一件具体物品的成分**算出的。两者都要通过实际栈的回收准入，不能仅凭材料相同认定可用。

- **按形态声明的工艺**（例如砧上粉碎）：由配方指定形态、计量与附加条件，只有符合[无损替换条件](item-composition.md#先区分识别加工与替换)的别名才能代替原料。普通合成的别名不会因此变成某件物品的专属回收原料。
- **按原件计算的计划**（原版与配方反推回收、通用研磨、胶囊空壳、按成分计算的热回收）：`RecoveryInputProof` 绑定原物品和单件有效组分，不比较来源标签或名称。执行时由 `ItemMaterialRegistry.recoverableComposition` 重验内容物、容器和剩余物料。即使两个原件同形态、同重量、同产物，也不得共用彼此的耗时。空容器等工艺限制仍单独生效。
- **同一规则贯穿查找、展示与扣料**：普通行用同物品谓词，材料单位行将原件判定保留在每个来源上；查看器展开候选和已解析批次扣料都检查来源规则。将多种热回收原料折叠到一条单位规则只合并展示，不合并实际批量与成本。EMI、JEI 不为受限槽位自动增加统一化替代品。

筛粉漏斗压块使用 GT 原生方块。对原版 `blockDust` 映射中也有 GT 原生块的材料（红石、灵魂沙），`ShredderRecyclingRecipes` 另按 GT 原件的 9U 成分和静态加工成本发布回收行，不借用原版回收行，也不向全部粉块开放通用回收。

研磨机表通过 `RecipeMapSpec.physicalItemInputs()` 声明具体输入按原物品匹配，不在注册或匹配时把原料换成统一化物品。需要多个候选时显式声明组或标签。专用工艺先注册，再发布原版成分回退和形态回退；例如原版燧石已有专用研磨行，不再生成重复通用行，也不接收 GT 燧石宝石。

海晶碎片可在普通配方中充当粉末，但研磨时只有碎片本身能走该行，成品粉不能再磨成自己。原版海晶砂粒与 GT 海晶石宝石均产一份粉，分别耗时 4 t、32 t，改名前后不变。粉末是否应注册为原料，与注册后允许谁来消费，是两个独立问题。

## 纯回收计算与数量守恒

引擎层 `ItemRecoveryPlanner`（以及面向材料的封装 `MaterialRecoveryRules`）通过抽象接口 `ItemRecoveryPlanner.MaterialFacts` 接收粉化目标与可用粉尘形态权重表，在脱离 `ItemStack` 与 `RecipeMap` 的前提下生成纯计划：

- **成分不越权授权**：存在成分只说明物料组成，物品能否进入粉碎机、热熔或坩埚仍由各自工艺的前缀准入、多组件限制与栈实时状态决定。
- **重复形态请求**：附属重复请求已有材料形态不构成外部物品覆盖；源粉碎路线根据实际注册物品及有效成分判断外部变更。
- **大份量拆栈与单槽余量报告**：
  - `MaterialRecoveryRules.dustPlan()` 与 `OM.dustAll()` 按 64 堆叠上限将大份量材料拆分为完整的多组粉尘计划（例如 72U 材料拆为 `64 + 8` 两组合法栈），消除无声截断；
  - `dustSlotPlan()` 与 `OM.dust()` 为兼顾单输出槽旧调用保留单栈选择规则，但显式汇报无法纳入该栈的 `remainderUnits` 供调用方扣量或拒收；多输出场景（分解、零件余料、外部矿石链路等）统一消费完整列表。
- **明确拒绝原因与损坏动态重算**：`ShredderPlan` 通过 `ShredderRejection` 严格区分空组分、无效组分、缺失粉化目标（`MISSING_PULVERIZATION_TARGET`）、低于最小粒度的不可表达量（`UNREPRESENTABLE_AMOUNT`）、输出槽上限溢出（`OUTPUT_LIMIT`）及整数溢出（`OVERFLOW`）；面对部分损坏输入，动态路径读取经耐久缩放的剩余成分重建出力与耗时，`ShredderRecovery` 统一绑定所有粉末输出，缺少任一项或会产出原件时拒绝整行。可损物品的模板只做准入，执行行按剩余组分锁定扣料；已注册工艺优先，未命中时才尝试通用损坏回收。

## 形态准入与原矿分类收敛

- **共享准入目录**：`RecoveryFormCatalog` 集中维护粉碎机生成形态子集（`RecyclablePrefixes`）与热回收完整 `RECYCLABLE` 集合，同时负责脏矿排除与容器形态约束，替代各配方加载器私自复制名单的做法。
- **结构化原矿分类**：通用原版回收通过 `VanillaUnificationDefinitions.OreInputKind` 区分矿石块（ore）、粗金属物品（raw metal item）与粗金属块（raw metal block），取代旧基于路径前缀 `raw_` 的脆性字符串过滤。
- **统一热回收与流体单位入口**：`SharedThermalRecyclingRows` 与 `MaterialFluidUnits` 统一消费实时材料定义（`SMELTING` 目标、熔点、密度、`MaterialProcessingFlag.BLACKLISTED_SMELTER`）与已注册流体绑定，通过 `RecoveryRecipePublisher` 仲裁独立行，符合条件的熔融金属回收由 `MoltenMetalUnitRecipes` 按来源聚合；内置与附属材料沿同一通用热回收路径以标准单位换算产出流体。

## `RecoveryRecipePublisher` 与冲突/重载隔离

粉碎机、锻造砧与独立热回收行通过 `RecoveryRecipePublisher` 仲裁。参与仲裁的候选配方行携带显式 `Recipe.RecoveryOwnership`（标明配方族与作用域：`EXPLICIT` 显式专有行 vs `GENERIC` 通用回退行）：

| 冲突场景 | 仲裁动作（`Action`） | 设计目的 |
| --- | --- | --- |
| 索引桶内无等价条件碰撞 | `PUBLISH` | 正常入表 |
| 同家族同条件同输出 | `DUPLICATE` | 幂等去重，跳过后续重复行 |
| 已存在 `EXPLICIT`，新来 `GENERIC` | `EXPLICIT_OWNER` | 通用回退自动让位 |
| 已存在 `GENERIC`，新来 `EXPLICIT` | `REPLACE_GENERIC` | 移除旧通用回退并替换为专用行 |
| 同优先级同输入条件但**输出不同** | 抛出 `RecoveryConflictException` | 暴露多写者未决冲突 |

- **按输入索引桶查重**：带 `RecoveryInputProof` 状态守卫的行不能依赖普通 `RecipeMap#findCollision`，发布器直接查询 `RecipeMap.recipesByInputItem` 物品输入桶并比对真实执行条件与催化剂，避免全表扫描。
- **专用工艺优先于回收回退**：研磨机的成分行和单位回退均通过 `publishFallback` 在原物品桶内核对输入，不把耗时不同当作新输入，也不按统一化产物建立第二套归属索引。已有可用的静态拥有者时不发布重复展示行。
- **启动停机 vs 单行/整代隔离**：内置静态基础行的非重复冲突终止启动；外部 Tag、数据包或附属派生的候选调用 `publishIsolated()` 记录告警并仅跳过冲突行；若发布流程出现结构性异常则由 `MachineRecipeOverlay` 整代回滚。
- **动态 Tag 回收行生命期**：通用粉碎的显式启动行留在静态基线；来源为 `FORM_TAG` 的动态行交由 `rebuildTagRows()` / `clearTagRows()` 接入 `MachineRecipeOverlay` 生命周期，随外部 Tag 重载同步更新或撤回动态索引。
