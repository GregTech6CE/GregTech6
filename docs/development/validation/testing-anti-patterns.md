# 测试反例集与改写指南

本文汇总 `GregTech6CE` 开发与评审中反复出现的 **12 类低效、脆弱或假阳性测试反模式**，给出每类反例的症状识别、仓库实证案例、分级判定以及标准改写方案。

- 决定“测不测、放哪一层”：见 [分级测试准入指南](testing-tiers.md)。
- 掌握正面编写原则与自检清单：见 [测试风格与编写方法论](testing-methodology.md)。

---

## 速查总表

| # | 反例类别 | 典型信号 | 分级判定 | 核心改写方向 |
| -: | --- | --- | --- | --- |
| 1 | 历史删除墓碑断言 | 断言旧 ID / 旧字段 / 旧标签清单不存在 | **`Prohibited`**（保留未来全局负向契约豁免） | 删除墓碑，或改为通用非法输入拒绝 / 兼容迁移正反闭环 |
| 2 | 静态常量、数据表与文案复读 | 按下标回读常量数组、复制成员全集、子串匹配英文注释 | **`Prohibited`**（保留外部协议常量豁免） | 改为交叉完整性不变量或真实消费端行为断言 |
| 3 | 可变集合精确魔法数字计数锁 | `size() == 152`、`EXPECTED_VIRTUAL_MODELS = 5748` | **`Prohibited`**（保留固定物理规格豁免） | 改为结构不变量 + 代表样本；精确全集仅用于自控夹具 |
| 4 | 同义反复、公式复刻与无分支 Getter | 常量 getter 自比、抄生产公式、`fill` 自举输入、`record.isRecord()` | **`Prohibited`** | 独立指定输入与手算/独立预言机，仅测有分支或易错陷阱 |
| 5 | 弱断言、空集恒真与单边/终态盲区 | 空集 `allMatch`、开关全 `true`、只查终态不查中间回流、只查返回值不查余量 | **必须改写**（假阳性高危） | 拆分开关/边界值、补中间态与源槽余量、负断言配正对照 |
| 6 | 过度 Mockito 白盒耦合 | 连环 Mock、`mockStatic`、`CALLS_REAL_METHODS`、`verifyNoMoreInteractions`、`inOrder` | **严控 / 改写** | 下沉纯逻辑 + 内存 Recording Fake 做状态验证 |
| 7 | 引用指针 `==` 与私有回调耦合 | `first == slotList`、直调 `normalizedHeadless` / `beginStaging` | **必须改写** | 改为可观测状态/失效行为断言，经真实入口触发 |
| 8 | 错层 GameTest | 零世界/零 `RecipeManager` 逻辑塞进 `@GameTest`、展开笛卡尔积 | **降级至 L1 / 拆 Seam 瘦身** | 纯规则抽 Seam 下沉 JUnit，GameTest 只留 1~3 条接线冒烟 |
| 9 | 运行时性能炸弹 | `/reload`、百 tick 空等、全量注册表×合成/掷骰、反复建目录 | **`Prohibited`（L2 硬红线）** | 启动态探针、相位 Seam、共享只读快照与代表样本采样 |
| 10 | 测试诱发的生产代码污染 | 为 Mock 造 `PlacementWorld` 包装、扩 `public`、重复 `Bootstrap` 泄露 Mockito | **必须清理** | 包级 `*TestAccess` 桥接、唯一 JUnit 引导类、零 Mockito `testcompat` |
| 11 | 大杂烩用例与跨用例状态污染 | 单方法串 12 场景、一次 `replace` 改多字段、漏清世界/静态开关 | **必须拆分清理** | 一用例一失败域、单故障结构化修改、`try/finally` 复位 |
| 12 | 假阳性屏蔽、绕过入口与过度防御 | `if (isEmpty) continue`、`byKey()` 绕过竞争、为病态数据包堆防御 | **禁止 / 改写** | 统一验收标准、走真实入口、严守正常玩法 Threat Model |

---

## 一、12 类核心反例详解

### 反例 1：历史删除墓碑断言

#### 症状与危害
测试专门列举历史上已删除的旧手册、旧物品 ID、旧标签前缀、旧私有字段名，并逐一断言“它们不存在”。这类断言在重构当天可作为一次性核对脚本，但作为常驻测试既无法阻止开发者换个名字重新引入同类坏设计，又把历史幽灵永久锁死在测试代码里。

#### 仓库真实 / 典型反例
- `core/src/test/java/gregtech/content/book/GuideBookCatalogTest.java:52-55, 68-75`：硬编码历史已删旧手册名（`Manual_Punch_Cards` 等）与旧物品 ID（`gt6ce:book_black`、`gt6ce:dusty_material_dictionary`）断言不存在或被书架拒绝。
- `core/src/test/java/gregtech/content/recipe/FamilyRowTablesTest.java:90-93`：`naturalGasResolvesThroughTheSupplementalAliasTable` 仅断言旧表 `OriginalFuelRecipeRows.ROWS` 不含 `"NaturalGas"`，即使补充表完全漏掉 `gas_natural_gas` 依然通过。
- `core/src/test/java/gregtech/engine/resource/VirtualResourcesIntegrityTest.java:117-122`：在已测通用非法类型 `UNKNOWN_KIND` 后，又专门为历史移除的 `WOOD_SLAB`、`BUSH_STAGES` 写删除断言。
- `minecraft/src/test/java/gregtech/content/data/MachineAndHandRecipeCleanupTests.java:151-164`、`RecipeInputSourceTests.java:40-44`、`MaterialTagConvergenceTests.java:74-78`、`ElectricToolModularTests.java:123`：逐个断言历史旧协议前缀、旧私有标签组或旧静态配方计数为 0。
- `MaterialRegistrationTest` 曾用反射枚举 `GTMaterial` 字段断言 18 个历史旧字段名不存在：换个字段名重存同样漏检，而合法新增同名静态常量反被误杀。

#### 分级判定
- **`Prohibited`**（直接删除或按下方改写）。
- **精确豁免边界**：以下两类**不属于**墓碑断言，应予保留：
  1. **面向未来新增数据的全局负向契约**：如“液/气态单质不得派生粉末与碎料”“发行 JAR 不得包含测试类与 Mockito”；
  2. **仍处于兼容窗口的旧存档迁移闭环**：如 `LegacyWoodTests` 同时验证旧 ID 不重复注册、旧档 NBT 仍可读出、回写时转为新规范 ID。

#### 正例改写方案
```java
// 反例：只纪念旧表删除了 NaturalGas，补充表漏配依然绿灯
assertTrue(OriginalFuelRecipeRows.ROWS.stream().noneMatch(r -> "NaturalGas".equals(r.input())));

// 正例：从流体目录取正式注册名，直接断言补充燃料表命中预期用途
var uses = OriginalSupplementalFuelRows.usesFor(FluidCatalog.NATURAL_GAS.id());
assertEquals(Set.of("burn", "gas"), uses);
```
书架拒绝测试改为传入任意普通非指南书物品（如 `Items.BOOK` / `Items.IRON_INGOT`）验证通用准入规则，而非罗列历史已删物品 ID。

---

### 反例 2：静态常量、数据表与配置文案字面量复读

#### 症状与危害
测试把生产代码里的静态数组、材料组成员清单、单个工具规格字段甚至英文配置注释原文逐字抄到测试里回读。只要数值平衡微调、材料增补或注释润色，测试立刻大面积报红，却对真实逻辑回归毫无防护力。

#### 仓库真实 / 典型反例
- `core/src/test/java/gregtech/content/recipe/FamilyRowTablesTest.java:25-106, 227-247`：按数组下标逐项回读高压釜、粉碎机、焊接机、聚合模具静态行常量（唯一高价值断言是 L156 的 `gcd(inputCount, outputCount) == 1`）。
- `core/src/test/java/gregtech/content/material/MaterialGroupsTest.java:45-106`：把 16 个材料组的全部成员抄成 `Set.of(...)` 做精确全等比较。
- `core/src/test/java/gregtech/content/material/FuelParityTest.java:28-72`：5 个方法逐字回读 20 种静态燃料材料的 `burnTime` / `ash` / `flammable` 字面值（而同文件 L74-121 的 `MaterialFuelRules` 块燃料换算算法则是高价值行为测试）。
- `core/src/test/java/gregtech/content/tool/ElectricToolCatalogTest.java:61-77, 108-129`：单方法回读 HV 凿岩机静态目录项的 14 个字面字段。
- `minecraft/src/test/java/gregtech/engine/energy/MachineEnvironmentalConfigAndChecksTest.java:56-85`：对配置注释英文描述做 6 处子串匹配（`"Original GT6"`、`"disabled by default"`、`"4.0F"` 等）。
- `minecraft/src/test/java/gregtech/content/recipe/SpecialProcessRecipeTests.java:188-193`：硬编码回读王水声明表流体数组常量。

#### 分级判定
- **`Prohibited`**。
- **精确豁免边界**：具有**外部协议/存档/位掩码契约**的常量（例如 `MachineFace` 相对面编号决定持久化位掩码，左右互换会破坏旧档兼容）允许精确锁定。

#### 正例改写方案
- 删去纯字段复读与英文注释子串断言；
- 对目录/数据表类测试，改为验证**跨表结构不变量**（如“所有染料声明引用的材料均已注册且具备 `dust` 形态”“所有形态转换规则满足 `gcd == 1`”“配置项默认关闭时业务入口不触发危害判定”）。

---

### 反例 3：可变集合精确魔法数字计数锁

#### 症状与危害
用精确数字锁死会随内容开发自然增长的材料数、模型数、矿脉数、配方数。合法新增一个矿脉、工具或材料，生产逻辑完全正确，常驻测试却率先崩溃；反之，少一条合法配方同时多一条错误配方，总数不变反而漏检。

#### 仓库真实 / 典型反例
- `core/src/test/java/gregtech/engine/resource/VirtualResourcesIntegrityTest.java:48-63`：单文件硬编码 **16 个精确魔法数字**（`EXPECTED_VIRTUAL_MODELS = 5748`、`EXPECTED_MODEL_TSV_ROWS = 4155`、`EXPECTED_VIRTUAL_BLOCKSTATES = 1852` 等）。
- `core/src/test/java/gregtech/engine/machine/MachineModelIntegrityTest.java:43, 50, 73, 154`：锁死 `TABLE_ROWS = 846`、`MAX_MACHINE_PNGS = 999`、`assertEquals(13, checked)`。
- `minecraft/src/test/java/gregtech/gametest/ElectricToolModularTests.java:138-140`：锁死 `assembly.validMaterials().size() == 152`。
- `core/src/test/java/gregtech/content/book/GuideBookCatalogTest.java:28`（`16`）、`ElectricToolCatalogTest.java:22, 126`（`15` / 每档 `5` 电池）、`OreHostStoneParityTest.java:119-120`（`7` / `4`）、`RecipeInputSourceTests.java:47`（`length == 9`）。
- 历史经典反例（`GeneratedRecipeRulesTest`）：锁死黏土模具配方总数为 `422` 并查路径唯一。变异实验中把锭模具回收原料错改成空模具，总数仍为 `422`、路径仍唯一，测试完全漏检；以及 `WorldgenConfigAndBedrockTest` 硬编码 `Set.of("galena", "galena_sphalerite")`，主干合法新增含方铅矿伴生的 `ruby_silver` 矿脉后测试直接失败。

#### 分级判定
- **`Prohibited`**。
- **精确豁免边界**：固定物理或协议规格允许精确计数（如工作台 3×3 的 9 槽、方块 6 个朝向、单次操作的精确产出数、单脉指示岩上限 `<= 3`）。

#### 正例改写方案
```java
// 反例：锁死内置矿脉完整集合，合法新增 ruby_silver 即误红
assertEquals(Set.of("galena", "galena_sphalerite"), WorldgenProspecting.targetVeinIds(galena));

// 正例：内置数据验语义包含与过滤；精确全集断言用独立自控夹具
var veins = WorldgenProspecting.targetVeinIds(galena);
assertTrue(veins.containsAll(Set.of("galena", "galena_sphalerite")));
assertFalse(veins.contains("coal"));
```
黏土模具回收不再锁死总数 `422`，而是从 `ClayMoldCatalog` 取得全部注册模具，逐一核对回收配方存在、唯一、输入匹配对应模具且产物为 5 个黏土球。

---

### 反例 4：同义反复、生产公式复刻与无分支 Getter 往返

#### 症状与危害
测试把生产常量/公式抄一遍和自己比、用生产代码产出反向填充自己的输入、或验证 Java 语言本身保证的语法特性，生产逻辑错时测试随之“同步变错”，永远无法捕获真实缺陷。

#### 仓库真实 / 典型反例
- `minecraft/src/test/java/gregtech/compat/common/dynamic/families/ElectricToolRecipeFamilyTest.java:17-20` 与 `ManualToolRecipeFamilyTest.java:17-20`：`assertEquals(FAMILY_ID, family.familyId())` 无分支常量 getter 自比。
- `api/common/src/test/java/gregtech/api/contracts/ValueObjectContractTest.java:42-50`：循环对 12 个 `record` 断言 `type.isRecord()`（而同文件 L53-77 检查非 record 值对象字段覆盖度则是有效契约测试）。
- `CraftingRecipeIssueSmokeTests` 的 `fill` 辅助逻辑：从当前已注册配方读取原料填入工作台再验证它能匹配自身。若维护者误把碳化钽铪带盖喷嘴所需的钨喷嘴改错，填入的原料跟着一起变，测试照样绿灯。
- 用单一元素列表 `List.of(method)` 验证排序/保序（正序、逆序、按 ID 排序全都通过）；用同源集合 `addAll()` 派生后再 `containsAll()` 自证。
- **正面豁免辨析**：`GTToolPatternValueEqualityTest` 虽测试 `record` 相等性，但验证的是含 `String[]` 数组字段的 `record` 是否正确覆写值语义 `equals`/`hashCode`（Java 默认 `record` 对数组做引用比较），属于高价值防坑单测，不应误删。

#### 分级判定
- **`Prohibited`**（无分支 getter/语言特性直接删除；公式复刻与自举输入必须改写为独立输入与独立真值源）。

#### 正例改写方案
- 针对指定原料的配方回归，在测试中**独立摆入规定原料**（如钨喷嘴）经工作台匹配验证产物，并反测替换错误原料时拒绝匹配；
- 验证顺序保留时至少使用 **2 个以上非字典序元素**（如逆序注册 `"second_addon"`、`"first_addon"` 再断言真实执行序列）。

---

### 反例 5：弱断言、空集恒真与单边/终态盲区

#### 症状与危害
测试看似覆盖了完整场景，但断言条件过于宽松、输入缺乏区分度或观察时机滞后，导致核心逻辑彻底失效时断言仍能静默通过。

#### 仓库真实 / 典型反例
- **空集 `allMatch` 恒真**（`SurfaceIndicatorPlannerTest` 变异实证）：当花朵概率 100% 时故意让规划器返回空列表，`list.stream().allMatch(...)` 恒返回 `true`。
- **同值布尔开关掩盖字段互换**（`RecipeTableTest` 变异实证）：四个布尔开关全传 `true`，在构造器里互换 `bucketIn` 和 `bucketOut` 后整对象比较仍全部相等。
- **只数数量不验成员**（`BehaviorMachineTest` 变异实证）：只断言默认受电面数量为 `5`，把 `BACK` 错换成 `FRONT` 照样通过。
- **偏离边界值**（`MaterialCompositionTest` 变异实证）：规则要求最小合法量为 `U72`，测试用 `U9`（`8 × U72`）作合法样例，把下限改成 `amount <= U72` 拒绝最小合法量后原测试照样绿灯。
- **只验阶段不验副作用**（`GregTechAddonsTest` 变异实证）：注册两个空回调只查终态 `READY`，分发循环对每个附属误执行两次仍通过。
- **终态掩盖中间回流**（`TankAutoOutputTests` 推演）：源桶 → 接收桶 → 源桶连续三步推进后只读终态，即便第二步接收桶把氢气全部逆流推回源桶，第三步又推回去导致终态完全一样。
- **只验返回值不验源槽扣减**（`FluidToolAccessTests` 推演）：正式抽取返回 200 后未检查源槽从 600 减到 400 就直接手动清空槽位，底层误用 `SIMULATE` 完全暴露不出。
- **同产物未区分路径 / 单边降级断言**（`RecoveryRecipePublisherTests` 两条配方产物相同未断言耗时区别；`MaterialReloadTests` 降级仅断言旧别名消失，全盘丢弃外部标签仍能通过；`FilterCoverTests` 递归检测在外层覆写还原后才断言，移回未修复 `master` 仍通过）。

#### 分级判定
- **必须改写**（属于高危假阳性测试，PR 评审直接要求补齐断言与区分输入）。

#### 正例改写方案
```java
// 1. 布尔开关互斥测试，捕获字段互换
for (boolean in : new boolean[] {true, false}) {
    var table = builder().bucketIn(in).bucketOut(!in).build();
    assertEquals(in, table.bucketIn());
    assertEquals(!in, table.bucketOut());
}

// 2. 空集前置断言 + 非空遍历
assertFalse(markers.isEmpty(), "expected generated markers");
assertTrue(markers.stream().allMatch(Marker::prefersFlower));

// 3. 过程每拍观察 + 返回值与源槽余量双检
assertEquals(200, drain.drain(200, SIMULATE).amount());
assertEquals(600, sourceTank.getAmount());
assertEquals(200, drain.drain(200, EXECUTE).amount());
assertEquals(400, sourceTank.getAmount());
```

---

### 反例 6：过度 Mockito 白盒耦合

#### 症状与危害
大量使用 `mockStatic`、`CALLS_REAL_METHODS`（绕过构造器半 Mock 具体 `BlockEntity`）、`verify(..., times(n))`、`verifyNoMoreInteractions` 与 `inOrder` 锁死内部调用路径和求值次序。一旦生产代码做等价性能优化或改变字段读取顺序，测试立刻破碎；同时未打桩的 `boolean` 默认返回 `false` 极易短路旧逻辑造成假绿。

#### 仓库真实 / 典型反例
- `minecraft/src/test/java/gregtech/compat/common/WorldgenInfoAliasesTest.java:76-275`：Mock 值对象 `GTMaterial` 与 `AliasSink`，累计 **59 次 `verify(sink)` + 8 次 `verifyNoMoreInteractions(sink)`**。
- `minecraft/src/test/java/gregtech/engine/machine/runtime/MachineAutoIOTest.java:89-1309`：累计 **60 次 `verify` + 21 次 `mockStatic` + 4 次 `verifyNoMoreInteractions`**，重构内部静态能力缓存即成片失效。
- `minecraft/src/test/java/gregtech/content/blockentity/machine/StructureOutputSettlementTest.java:90-250`：累计 **23 次 `mockStatic` + 3 次 `CALLS_REAL_METHODS` + `inOrder(sink, context)`**，L91-92 用 `mock(OriginalLargeBoilerControllerBlockEntity.class, CALLS_REAL_METHODS)` 跳过构造器极度脆弱。
- `minecraft/src/test/java/gregtech/engine/energy/MachineEnvironmentalConfigAndChecksTest.java:142-167`：**30 次 `verify` + 4 次 `verifyNoMoreInteractions`** 锁死短路读取顺序（如先读 `isClientSide` 再读 `gameTime`）。
- 客户端/HUD 边界白盒锁：`ToolFaceOverlayTest.java:33-51` 用 `mockStatic(VertexCompat.class)` 锁死 `times(cells * 8)`；`FluidVesselJadeProviderTest.java:26-59` Mock 具体 `FluidPipeBlockEntity` + `mockStatic(JadeText.class)` + `verifyNoMoreInteractions(tooltip)`。
- 默认值假阳性陷阱：`energyTransferDoesNotInvokeEnvironmentalChecksOrRejectPackets` 曾因未给 Mockito 打桩 `isEnergyAcceptingFrom()`（默认 `false`），导致旧版环境检查前置条件同样短路而假通过。

#### 分级判定
- **新增严禁 / 存量分批重构**（见 [testing-methodology.md](testing-methodology.md) 原则 4 分级红线）。

#### 正例改写方案
- `WorldgenInfoAliasesTest`：用 15 行内存 `RecordingAliasSink` 实现 `AliasSink` 接口，局部构造 `GTMaterial`，直接断言最终收集到的别名映射表，彻底清零 59 处 `verify`；
- `MachineAutoIOTest` / `StructureOutputSettlementTest`：在核心协调器提供轻量包级查找接口（或函数式参数 Seam）+ 内存 `RecordingRuntime` Fake，用状态断言替代 `mockStatic` 与 `inOrder`；
- 客户端叠加层与 Jade Tooltip：将几何选面线段计算 / 展示行 DTO 抽为纯函数，在 L1 直接断言产出数据，真实绘制效果归 L3 人工确认。

---

### 反例 7：对象引用指针相等 `==` 与私有回调耦合

#### 症状与危害
测试用 `==` 检查缓存是否返回同一对象实例，或直接调用内部方法、私有状态回调来“演戏”，既把内存实现细节错误地上升为外部契约，又绕过了真实调用链路上的权限、上下文与生命周期问题。

#### 仓库真实 / 典型反例
- `minecraft/src/test/java/gregtech/content/recipe/ViewerPreparationCacheTests.java:33-41, 146-172` 与 `RecipeInputSourceTests.java:81`：使用 `sIng == bIng`、`first == slotList`、`page.members() == row.materialInputDisplay(0).alternatives()` 断言内部对象指针同一性。
- 绕过真实入口直调内部回调：
  - 断头测试直调 `normalizedHeadless()` 而不经过耐久耗尽与工作台合成；
  - 覆盖板掉落测试手动开启暂存、手动触发 tick 结束而不走真实拆块与爆炸；
  - 多方块交互测试仅直调主手 `MultiblockMenus.use` 漏掉 `gameMode.useItemOn` 双手回落；
  - `ItemPipeRoutingTests` 直调 `onChunkUnloaded()` 只能证明该回调本身会失效缓存，不能宣称覆盖了真实区块卸载触发。

#### 分级判定
- **必须改写**（缓存复用指标归一次性性能基准，常驻测试只验可见行为与正确失效；入口绕过须改为真实入口调用）。

#### 正例改写方案
- 缓存测试改为验证**行为语义**：① 返回集合不可被外部修改污染（或修改副本不影响后续读取）；② 配方/材料代次变更后，再次查询立即反映新结果；③ 性能敏感路径在批量操作后断言昂贵构造器/全表扫描的调用计数为 `O(1)` 而非 `O(N)`。

---

### 反例 8：错层 GameTest（零世界逻辑进真服 / 展开笛卡尔积）

#### 症状与危害
把完全不需要 `ServerLevel`、实体、Tick 或真实能力总线的纯逻辑、静态表校验或数十种入参组合塞进 `@GameTest`，直接背负双平台冷启动（~40–60 秒）与本地串行队列成本，且游离于 CI 之外无法获得快速反馈。

#### 仓库真实 / 典型反例
- `minecraft/src/test/java/gregtech/content/recipe/SpecialProcessRecipeTests.java`：15 方法 / 738 行全部零世界、零 `RecipeManager`、零 NBT，是当前 `material_baseline`（4s 头号热点）最大单类；但因直接依赖 `GTItems`/`GTBlocks` 与已绑定 `TagKey`，不能盲目照搬进原版 `Bootstrap` JUnit，必须先抽解析 Seam。
- `minecraft/src/test/java/gregtech/gametest/ResourceFilterPackTests.java`：6 方法 / 820 行零 `helper.getLevel()`，前 5 条全在内存构造 `MultiPackResourceManager`（可直接下沉 L1c JUnit）；仅 L140-143 查询了 GT 模组注册方块 `gt6ce:bottle_crate_steel`（须抽 `frameTexture` Seam 或留 1 条薄 GameTest）。
- `minecraft/src/test/java/gregtech/engine/recipe/RecipeLookupTableTests.java`（8m/408L）与 `RecipeInputAllocationTests.java:32-69`（前 2m）：仅用隔离临时 `RecipeMap` + 原版 `Items.IRON_INGOT`/`Fluids.WATER`，零世界依赖。
- `minecraft/versions/1.21.1-neoforge/src/test/java/gregtech/gametest/StructureLayoutSyncTests.java:32-62`：`legacyClientPayloadVersionsAreRejected` 全程仅调用纯函数 `NetworkComponentNegotiator.negotiate(...)`。
- `minecraft/src/test/java/gregtech/gametest/CraftingRecipeIssueSmokeTests.java:52`：`tableCoversEveryRuntimeIssue` 仅校验静态 TSV 表与代码常量，却挂在 `timeoutTicks = 600` 的 GameTest 中。
- `minecraft/src/test/java/gregtech/gametest/RecipeMapRegistrationTests.java:142-167`：在 30 方法 / 1,102 行的 GameTest 中夹带纯 `:api-platform` 入参校验（`addonChoicesRejectEmptyIdentitiesAndMissingTagIds`）。

#### 分级判定
- **下放至 L1 JUnit 或按“1 条接线冒烟 + N 条 JUnit 分支”拆 Seam 瘦身**。
- **关键前提**：涉及 GT 模组注册项（`GTBlocks`/`GTItems`）、已绑定 `TagKey` 或 1.21.1 `HolderLookup.Provider` 的部分，**不可**靠原版 `Bootstrap.bootStrap()` 硬搬，须抽离 Seam 注入查找器，或保留 1~3 条极薄的 GameTest 冒烟。

#### 正例改写方案
1. 将纯校验与纯内存解析方法直接移入对应 `*Test.java`（如 `RecipeInputAllocationTest`、`ResourceFilterPackTest`、`RecipeLookupTableTest`、`CraftingIssueStaticTest`）；
2. 对依赖模组注册表的规则生成器（如 `SharedSpecialProcessRows.build`），抽出物品/流体解析接口 Seam 在 L1 测完全部规则分支，GameTest 仅保留 2~3 条针对已发布注册表与绑定标签的薄冒烟。

---

### 反例 9：运行时性能炸弹（GameTest 硬红线违例）

#### 症状与危害
在 GameTest 中执行整服 `/reload`、生成常规主世界、跨百 tick 空等生产节拍、反复构造全量目录或万行级暴力穷举，会成倍拖垮双平台本地串行队列，甚至掩盖真正的功能超时。

#### 仓库真实 / 典型反例
- **已治理的典型教训**：原 `MaterialReloadTests` / `MaterialTagConvergenceTests` 在 GameTest 内循环调用 `server.reloadResources(packs).join()`（`timeoutTicks = 6000`）；原 `MachineEnvironmentalHazardTests` 跨 600 tick 空等 `gameTime % 600 == 5`；原 `ToolAssemblyCatalogTests` 遍历 10,000+ 查看器行逐条执行真实工作台合成。
- **当前剩余热点**：
  - `minecraft/src/test/java/gregtech/gametest/FluidToolAccessTests.java:71, 79`：硬等 **124 / 148 ticks** 拖慢整个 `defaultBatch`（2s）；
  - `minecraft/src/test/java/gregtech/gametest/HopperOutputTests.java:239` 与 `TransportSchedulingTests.java:451`：硬等 **110 ticks**；
  - `material_baseline`（双平台各 **4s**，占测试执行期 22%~28%）：10 个测试类集中扫描且 `ViewerPreparationCacheTests:135,142`、`ManualToolRecipeFamilyTests:160` 仍多次局部新建 `ToolAssemblyCatalog`；
  - `minecraft/src/test/java/gregtech/gametest/BlockLootTests.java:95-127`：遍历全量 `gt6ce` / `gt6ce_api_test` 方块并对每台机器做最多 6 次爆炸衰减掷骰（需严控扫描成本，避免随机器增长演变为新热点）；
  - `CraftingRecipeIssueSmokeTests` / `CraftingOutputComponentTests` 配置 `timeoutTicks = 600` 过宽，卡死时白等 30 秒。

#### 分级判定
- **`Prohibited`（L2 运行时硬红线，见 [testing-tiers.md](testing-tiers.md) 与 [checks/gametest.md](checks/gametest.md)）**。

#### 正例改写方案
- 禁止调用 `server.reloadResources`：多分支状态改用启动态隔离探针物品一次性覆盖（参考 `MaterialTagProbeFixture`），回滚/重建事务逻辑抽 Seam 在 L1 单张微型 `RecipeMap` 毫秒级覆盖，完整 `/reload` 归 L3 人工验收；
- 消除百 tick 空等：参考 `MachineEnvironmentalChecks.overrideCheckPhaseForTesting` 或调小测试输入/预置接近阈值状态，将等待压至数 tick 内；
- 全量目录与图鉴一律复用 `MaterialAtlasTestFixtures.sharedCatalog()` / `sharedReadOnlyAtlas(level)`，GameTest 只验“每条变体至少 1 次 + 代表材料样本”，全量规则合法性归 L1。

---

### 反例 10：测试诱发的生产代码污染与跨层依赖泄漏

#### 症状与危害
为了迁就单测工具而在生产层增加多余抽象、暴露本应私有的内部方法、复制重复的引导脚手架，甚至把测试框架依赖反向泄露进 GameTest 共享类，破坏模块与 Stonecutter 边界。

#### 仓库真实 / 典型反例
- **为 Mockito 造生产包装抽象**：曾出现 `PipeAutoConnections` 为支持 Mockito 而新增 `PlacementWorld<P>` 接口与匿名适配实现，重新包装世界访问，而核心连接规则并未变化。
- **为单测放宽生产可见性**：曾将 `MaterialTagPack.compatibleValues` 从 `private` 改为 `public`，或在 `WireTransferGuard` 新增仅服务模拟测试的 `Predicate` 构造入口。
- **重复 `Bootstrap` 引导与 Mockito 泄露进 GameTest**：历史上曾出现 `TestGameCompat` 与 `DynamicTestBootstrap` 复制相同 `Bootstrap.bootStrap()` 引导并在供 GameTest 共用的 `TestGameCompat` 中导入 `Mockito.mockStatic`，破坏跨层依赖隔离。
- **违背命名约定**：在纯 JUnit 模块或 `:minecraft` 单测中使用复数 `*Tests.java` 命名（若出现在 `minecraft/src/test` 会被 `:minecraft:<node>:test` 静默跳过，现已由 `checkTestHygiene` 静态拦截）。
- **生产全局静态开关的风险**：如 `GregTechConfig.overrideToolMergingForTesting(true)`，若遗漏 `try/finally` 复位或滥用扩散，会污染同 JVM 后续测试。

#### 分级判定
- **必须清理 / 禁止新增**。

#### 正例改写方案
- 跨包只读/写访问优先放在 `src/test` 同包的轻量 `*TestAccess` 桥接类（参照 `TankTestAccess.java`）；
- 原版 `Bootstrap.bootStrap()` 统一收口于唯一的 JUnit 专用引导工具 `gregtech.testjunit.VanillaTestBootstrap`，严禁复制引导或向 `gregtech.testcompat` 引入 Mockito；
- 全部 JUnit 单元测试类严格使用单数 `*Test.java` 命名。

---

### 反例 11：大杂烩用例、脆弱文本替换与跨用例状态污染

#### 症状与危害
把十几个互不相关的测试场景塞进一个方法或 3,000+ 行上帝类，或用粗糙的 `String.replace` 一次性改坏多处测试样本，导致任何单点失败都需要人工排查整段上下文；测试结束后不清理世界、实体或静态状态，引发按执行顺序偶发失败的 flaky 测试。

#### 仓库真实 / 典型反例
- **上帝测试类与串联方法**：`FilterCoverTests.java`（49 方法 / 3,386 行 / 7 处 `//?`）与 `FluidToolAccessTests.java`（34 方法 / 2,737 行）承担了过多无关联子系统职责；评审中多次出现单方法串 12 个场景或把多类独立回归合并成 `nonOreMaterialsKeepTheirIndependentProcessingRecipes`、`electricToolReviewRegressions`。
- **脆弱 JSON 文本替换**：`MaterialCatalogToolTest.java:198-220` 用 `String.replace` 一次性修改多处引用并依赖特定空格换行，且只断言第一条报错——调整校验顺序或格式化样本即可导致误报。
- **自写假引擎替代真实加载器**：`MaterialTagPackTest.resolveTag` 曾手写一套简化递归标签解析器（遇环直接返回空集、不区分必需/可选引用），与真实 `TagLoader` 语义不符，给出错误安全感。
- **跨平台环境假设缺失**：`MaterialCatalogToolTest.java:125-135` 曾无条件调用 `Files.createSymbolicLink`，在 Windows 普通权限环境下直接失败。

#### 分级判定
- **必须拆分与重构**。

#### 正例改写方案
- 按独立失败域拆分测试方法与超大测试类（如将 `FilterCoverTests` 按能力门控、拆落爆炸、旧档兼容拆类，同时将纯规则下沉至 `content.cover` L1 单测）；
- JSON/数据规则反例改用结构化对象修改（每次只破坏一个字段，参考 `MaterialDeclarationDecoderTest`）；
- 平台权限受限用例使用 `Assumptions.assumeTrue(...)` 诚实跳过；标签环路与加载语义交由真实 GameTest 验证，JUnit 只测标签生成结构；
- 所有世界/静态副作用统一放入 `try/finally` 清理。

---

### 反例 12：假阳性屏蔽、绕过入口与脱离 Threat Model 的过度防御

#### 症状与危害
测试通过静默跳过掩盖数据缺失、绕过真实调用链路只测孤立 helper、为了通过变更擅自改掉旧兼容夹具，或脱离正常游玩与合法扩展边界，为不存在的畸形数据包与违约输入编写大量防御代码及对应测试，持续抬高维护成本。

#### 仓库真实 / 典型反例
- **静默跳过放水**：`SpecialProcessRecipeTests.java:572-593` 在正向循环中写 `if (stack.isEmpty()) continue;`，即使目标木粉全部停止注册仍能通过；`CraftingMaterialFormsTest` 曾用 `try/catch (IllegalStateException)` 吞掉重复初始化异常。
- **绕过入口制造虚假绿灯**：
  - 单测直调 `normalizeVeinQuery()` 验证大小写不敏感，绕过了 `WorldgenLocate` 使用 `ResourceLocationArgument.id()` 在 Brigadier 阶段直接拒收大写的真实缺陷；
  - `WireDynamicCraftingTests` 用 `byKey()` 指定附属配方绕过 `RecipeManager.getRecipeFor()`，遗漏内置配方抢先匹配导致产出错误材料；
  - `AddonOreVeinsTest` 直接向内部校验传入 `Set.of(material)` 跳过公开附属 SPI，只能证明内部放行、却测不出实际矿石方块注册数为 0。
- **擅改旧夹具掩盖兼容破坏**：把 `MaterialAddonLifecycleProbe` 中原有 `Fe` 矿脉夹具改成 `Cu`，掩盖了旧附属启动直接崩溃的破坏性变更。
- **脱离 Threat Model 的过度防御**：为无实际调用方的 `null` 参数（如 `JackHammerMiningPolicy`）、无真实调用路径的储罐 `Long.MAX_VALUE` 溢出静默兜底、或“注册材料 A 粉不注册 A 板却人为给无关物品贴 A 板标签”这类病态数据包/魔改组合编写防御分支与常驻测试。

#### 分级判定
- **禁止 / 必须改写**（脱离 Threat Model 的病态输入防御测试直接归入 **`Prohibited`**）。

#### 正例改写方案
1. **移除静默放水**：正向案例对所有预期存在的物品/配方直接断言非空，与反向案例保持同一标准；
2. **保留原兼容夹具**：发生有意破坏性变更时，保留旧输入夹具并显式更新为新的预期行为（如断言清晰的失败异常或迁移结果），绝不偷换夹具粉饰通过；
3. **坚持合法边界与 Fail-Fast**：测试与防御聚焦于正常游玩、合法附属 SPI、合法数据包与兼容期旧存档；对明确违反调用契约或人为构造的病态输入保持 fail-fast，不额外编写防御兜底与常驻测试。

---

## 二、新测试 60 秒变异自检法

编写或评审任何一条新测试时，无需每次跑全量变异工具，只需在脑中或最小对照中走完以下三步：

1. **拆开混淆输入**：双开关只开一个；集合保持大小不变替换其中一个成员；边界点取 `{min-1, min, min+1}`。
2. **单点改坏目标逻辑**：假设把本次修复注释掉、让回调执行两次、把 `EXECUTE` 改成 `SIMULATE`、让接收桶在中间拍回流——逐行检查原断言是否**必定失败**且能直接指明坏点。
3. **做一次允许的演进**：假设明天新增一种合法材料、一条新矿脉、一套新机器模型或优化内部缓存结构——确认该测试**依然稳定通过**，不需要维护者跟着手工修改一串无关数字或 `verify` 次数。
