# 测试风格与编写方法论

本文定义 `GregTech6CE` 跨层级（L1 JUnit 与 L2 GameTest）的**通用测试编写原则、工程模式与审阅标准**。

- **职责分工（双轴正交）**：
  - **纵轴（测不测、放哪一层）**：见 [分级测试准入指南](testing-tiers.md)（决定某项行为归属 `Prohibited`、L0 静态门禁、L1 JUnit、L2 GameTest 还是 L3 人工验收）。
  - **横轴（确定要写之后，怎么写好）**：见**本文**（决定输入如何选取、断言如何成立、替身与接缝如何控制、跨版本卫生如何维护）。
  - **反面教材与改写范本**：见 [测试反例集与改写指南](testing-anti-patterns.md)。
  - **载体命令与执行约束**：见 [junit.md](checks/junit.md)、[gametest.md](checks/gametest.md)、[manual-ingame.md](checks/manual-ingame.md) 与 [验证总览](README.md)。

> **核心信条**：**常驻测试必须在约定的行为被破坏时稳定失败，在允许的重构与正常数据扩展发生时继续通过。**

---

## 一、八大编写原则

### 原则 1：变异杀伤力原则（Mutation-Killing First）

每一条常驻测试在提交前都必须通过两个基本拷问：

> **做错什么，它必须失败？允许改什么，它应该继续通过？**

#### 落地要求

1. **缺陷回归必过基线反证**：修复缺陷时新增的回归用例，若移回未修复基线或撤回本次修复逻辑，**必须能够失败**。如果旧版代码也能让该断言绿灯，则该测试无效。
2. **否定断言必配正对照**：断言“某输入被拒绝 / 某路径不存在”时，必须搭配同入口的正向对照输入，防止因拼写错误、路径写错或夹具本身不满足前置条件导致断言永真。
3. **分离容易混淆的输入**：
   - 多个布尔开关不得全部传入同一值（如四个参数全传 `true` 无法发现字段互换），应至少分别单独开启/关闭；
   - 集合校验不得只断言 `size()`，必须核对关键成员或完整集合语义；
   - 数值边界必须覆盖临界值本身及其两侧（例如要求为最小单位 `u = GTValues.U72` 的正整数倍时，覆盖 `0`、`u - 1`、`u`、`u + 1`、`2 * u`，不能用 `U9 = 8 * U72` 充当最小合法值）。
4. **区分同产物的多条路径**：当两条规则产出相同物品但耗时、消耗或来源不同时，不得只断言产物物品匹配，必须断言区分性的可观测字段（如配方时长、流体消耗或候选输入）。
5. **降级与容错同时验正反两面**：验证重载降级、异常回滚或部分过滤时，既要断言“错误/旧态已清除”，也必须断言“当代合法数据仍完好可用”（不能让全盘清空也通过）。
6. **时序敏感不变量在中间态断言**：防回流、防重入递归、防临时缓存脏写等行为，必须在故障可能发生的**当下时刻或回调内部**立即断言，不得等后续 tick 覆写回终态后再读结果。
7. **防空集恒真**：使用 `stream().allMatch(...)` 或 `for` 循环做逐项校验前，必须先断言集合非空（或达到预期最小规模）。

#### 仓库正面范例

- **最小高区分度输入**（`core/src/test/java/gregtech/engine/recipe/ParallelFitTest.java`）：2 个容量 64 的输出槽初始化为 `[空, 63A]`，投入 `1A` 与 `1B`。优先合并同类得 `[1B, 64A]`（成功），优先占空槽得 `[1A, 63A]`（`B` 放不下，失败）。仅两个槽位即可精准杀死分配顺序错误，且失败原因一目了然。
- **高 32 位截断探针**（`core/src/test/java/gregtech/content/worldgen/WorldgenRandomTest.java`）：固定坐标并选取低 32 位相同、高 32 位不同的两个种子 `1L << 48` 与 `2L << 48` 做不等断言，直接捕捉 64 位种子被误截为 `int` 的回归。
- **抗概率波动的区分度设计**（`minecraft/src/test/java/gregtech/gametest/BlockLootTests.java:85-93`）：单次爆炸衰减可能合法存活，用 `EXPLOSION_RADIUS = 128f` 连续掷 6 次，正常走战利品表几乎必然至少一次为空，而覆写 `getDrops` 绕过战利品表的错误实现 6/6 恒存，从而稳定区分真伪。

---

### 原则 2：真实入口与可观测行为（Real Entry Points & Observable Outcomes）

测试应沿玩家、附属模组、数据包或相邻设备真正使用的外部入口触发，并断言外部可观测结果，而非绕过入口直调内部辅助方法或锁死内部状态。

#### 落地要求

1. **竞争与路由走真实分发器**：涉及配方优先级、动态配方与数据包覆盖竞争时，必须经过 `RecipeManager.getRecipeFor(...)` 或真实工作台/机器取料，禁止用 `byKey()` 点名或手动将目标配方排在首位。
2. **解析边界走真实命令/编解码入口**：命令参数归一化与校验必须经真实 Brigadier 命令树验证；网络/数据包序列化必须经真实 `StreamCodec` / `RecipeSerializer` 往返后用代表性输入验证匹配与产物，禁止拿空原料、空产物往返充数。
3. **世界交互走玩家与方块生命周期**：工具耐久耗尽、双手回落、覆盖板拆装与爆炸掉落，优先通过 `player.gameMode.useItemOn(...)`、真实菜单（如 `FilterMenu`）或 `Block.getDrops` / `onBlockExploded` 触发，不直接调用内部 `normalizedHeadless()`、`beginStaging()` 等私有/半内部回调。
4. **断言外部状态而非内部实现细节**：禁止用 `==` 比较内部缓存返回的集合/对象引用指针；禁止对已无生产调用方的废弃辅助方法维持测试；客户端查看器（EMI/JEI/图鉴）应断言最终可见配方、卡片 ID 闭环聚焦与实际转移/合成结果，而非内部策略枚举值。

#### 仓库正面范例

- **真实生存交互闭环**（`minecraft/src/test/java/gregtech/gametest/PlungerInteractionTests.java:73-88`）：通过 `TestGameCompat.serverPlayer(..., GameType.SURVIVAL)` 持真实钢制皮搋子调用 `player.gameMode.useItemOn(...)`，同时断言交互消耗、工具精确耐久磨损 `tool.getDamageValue()`、以及 `GarbageData` 中的真实流体回收量。
- **真实菜单同步与存档往返**（`minecraft/src/test/java/gregtech/gametest/ItemFilterTests.java:63-118`）：用服务端 `FilterMenu` 配 `ContainerListener` 镜像到客户端视图，走真实 `menu.clicked(...)` 与 `menu.clickMenuButton(...)`，随后经 `NbtCompat.saveWithoutMetadata` / `loadBlockEntity` 验证清槽与重载后的黑白名单行为。
- **真实 `LevelTick` 多拍观测**（`minecraft/src/test/java/gregtech/gametest/FluidNetworkTests.java:61-86`）：通过 `helper.runAfterDelay(3/4/5/6, ...)` 依次验证休眠管网首拍按最窄带宽直达、中间管零滞留、次拍额度刷新、空闲首拍清零。

---

### 原则 3：独立预言机原则（Independent Oracle over Mirror）

**预期结果必须独立于被测实现推导出来**，严禁把生产代码里的公式、过滤表或分支逻辑复制到测试里做同义反复校验。

#### 落地要求

1. **三类合法独立真值源**：
   - **手算最小边界样本**：人眼可直接心算核对的固定小规模输入输出；
   - **独立数学模型 / 守恒不变量**：例如最大流-最小割定理、能量/物质守恒、对称性、单调性、无栈溢出极限规模；
   - **真实后端对照**：查看器、图鉴与展示层测试直接以真实后端 `matches` / `assemble` / `MachineRecipeMaps` 作为真值源，确认“所见即所得”。
2. **数据演进解耦**：内置矿脉、材料、工具与配方目录属于持续演进的游戏内容。行为测试使用真实内置数据时，只验证**代表性样本的包含关系、排除关系与过滤规则**；确需精确断言完整结果集合时，必须在测试内构造**独立、可控的最小测试夹具**。
3. **不靠重抄公式验证计算**：如果测试侧和生产侧调用同一个 helper 或同一套公式构造期望值，生产侧出错时两边会一起变错，形成零杀伤力的自证测试。

#### 仓库正面范例

- **独立数学预言机**（`core/src/test/java/gregtech/engine/fluid/FluidNetworkFlowTest.java:995-1032`）：为验证最大流求解器 `FluidNetworkFlow` 在任意边向组合下的最优性，测试编写了与求解器完全独立的 4 节点 256 种割集穷举函数 `minCut(...)`（L1001），依据最大流-最小割定理独立核对实际 `drawn`；另以 `longLineDoesNotRequireAStackFramePerPipe()`（L1020-1032）构造 16,384 节直线管网验证迭代算法无递归栈溢出。
- **泛型纯领域剥离**（`core/src/test/java/gregtech/content/recipe/AutocraftingRulesTest.java:1-38`）：生产算法 `AutocraftingRules.optimize` 面向泛型 `T` 与相等谓词，测试直接用 `"seed"`、`"mold"`、`"tool"` 字符串和 `String::equals` 验证同材保留、无限工具与整除缩放，38 行零 MC 依赖。
- **共享只读快照与代表样本**（`minecraft/src/test/java/gregtech/compat/common/MaterialAtlasTestFixtures.java` 与 `ToolAssemblyCatalogTests.java`）：查看器测试共享按 `recipeRevision` 缓存的只读目录，每条已注册配方变体至少验证 1 次外加 6 种代表材料，既对照真实工作台合成又避免万行级暴力穷举。

---

### 原则 4：Classicalist 优先——纯函数、薄 Seam 与 Fake 优于 Mockito

GT6CE 遵循 **Humble Object（谦卑对象）+ Classicalist（状态验证）** 路线：把核心决策从 Minecraft/Loader 外壳中抽离为纯 Java 逻辑，在 L1 用真实域对象与轻量内存 Fake 验证状态结果；**Mockito 仅作极少数边界隔离工具，严禁滥用为白盒交互校验框架**。

#### 分级使用规则

| 手段 | 定位 | 允许场景 | 禁止 / 严控红线 |
| --- | --- | --- | --- |
| **纯 Java 域对象 / 纯函数** | **首选（L1a）** | `:api`、`:core`、`:buildtools`、`:worldgen-tools` 及 `:minecraft` 纯逻辑 Policy/Rules | 禁止为了省事而直接耦合 `Level`/`BlockEntity` |
| **薄 Seam 接口 + 轻量内存 Fake** | **推荐（L1b/L1c）** | 隔离相邻能力查找、回调记录、配方视图、外部适配器（如 46 行的 `RecordingRuntime`） | 禁止手写简化版原版引擎模拟器（如自写假 `TagLoader` 冒充真实标签循环加载语义——此类行为归 L2 GameTest） |
| **原版真实事件 / 测试子类** | **L2 首选** | 需要真实能力总线、掉落事件或注册表绑定时（如 `CoverProviderTests.TestBoiler`） | 严禁在 L2 GameTest 及 `gregtech.testcompat` 中导入任何 `org.mockito.*` 或 `org.junit.*` |
| **Mockito** | **受限保底（仅 L1）** | 仅限**最多 1 层**外部接口浅 Stub（如提供外部输入条件，或屏蔽无头环境下不可用的可选模组静态 UI 查询 `EmiApi`） | 1. 严禁连环 Mock（`Level -> Chunk -> BlockState -> BlockEntity`）；<br>2. 原则禁止新增 `mockStatic`、`CALLS_REAL_METHODS`（半 Mock 具体 `BlockEntity`）、`verifyNoMoreInteractions`、`inOrder`；<br>3. 客户端渲染/HUD（如叠加层、Jade Tooltip）优先抽离无 OpenGL 依赖的几何/DTO 数据结构做纯状态断言，不以 `mockStatic` 锁死底层调用次数；<br>4. 显式打桩所有参与分支判定的返回值，防 `boolean` 默认 `false` 短路。 |

#### 仓库正面范例

- **内存记录型 Fake**（`minecraft/src/test/java/gregtech/engine/machine/runtime/RecordingRuntime.java`）：46 行纯内存 Fake 记录运行时标记与同步请求，直接读取字段做状态断言，摆脱 `verify` 交互耦合。
- **真实能力总线子类（零 Mockito）**（`minecraft/versions/1.21.1-neoforge/src/test/java/gregtech/gametest/CoverProviderTests.java:46-70`）：通过 `@EventBusSubscriber` 注册测试子类 `TestBoiler` 走真实 `RegisterCapabilitiesEvent`，端到端验证 `SidedAccess` 门控与旧外部 handler 差异。
- **极简局部构造（零 Mockito、无全局注册表）**（`minecraft/src/test/java/gregtech/content/recipe/ExternalStorageBlocksTest.java:26-47`）：使用受控原版 `Bootstrap` 创建原版 `CraftingRecipe`，材料直接 `new GTMaterial(1, "Quartz", ...)` 局部构造，表单查询由 Lambda 传入。

---

### 原则 5：零生产代码污染纪律（No Test-Induced Damage）

生产代码的封装边界与抽象层次应由业务需求决定，**不得为了迎合测试工具（尤其是 Mockito）扭曲生产设计**。

#### 落地要求

1. **禁止测试专用抽象层**：不得仅为在 JUnit 中 Mock 世界访问而新建 `PlacementWorld<P>` 一类仅包装现有 MC API 的生产接口或匿名适配层。
2. **禁止为测试无故放宽可见性**：不得将 `private` 内部方法改为 `public` 或添加仅服务单测的 `Predicate` 构造重载。若确实需要访问包内状态，遵循以下优先级：
   - ① 优先通过公开契约或最终产出验证；
   - ② 将测试类放在同包下使用包级可见性；
   - ③ 跨包 GameTest 确需读取物理内部状态时，在 `src/test` 目标包下放置极薄的包级桥接类（如 13 行的 `minecraft/src/test/java/gregtech/content/blockentity/machine/TankTestAccess.java`）。
3. **严格管控 `*ForTesting` 全局静态钩子**：
   - 不鼓励把 `*ForTesting` 静态开关当作常规解耦手段（会引入并发污染与隐式全局状态）；
   - 仅当压缩数百 tick 生产周期（如 `MachineEnvironmentalChecks.overrideCheckPhaseForTesting`）或跳过极少数与当前单测无关的全局配置路径时，经评审确认后方可保留，且**所有调用点必须在 `try/finally` 或 `@AfterEach` 中复位为 `null`**。

---

### 原则 6：单故障结构化测试、最小构造与行为命名

好测试在失败时应像精准的故障指示灯——**一眼看出坏了哪条规则，无需单步调试半小时**。

#### 落地要求

1. **一用例一失败域**：每个测试方法只覆盖一个清晰的行为主题，禁止把多轮评审中无关的回归全部串联塞进单个 `*ReviewRegressions` 方法。
2. **行为命题式命名**：方法名采用清晰英文陈述句描述承诺的不变量（不加 `test` 前缀），例如：
   - `onlyNewSolidFeedLosesMassInAHotVessel`（`CrucibleProcessTest.java:22`）
   - `aColdFeedCannotUndoAPendingMelt`（`CrucibleProcessTest.java:46`）
   - `steamPressureNeverChangesTheLargeBoilerServiceOrder`（`PlungerInteractionTests.java:91`）
   - `stackedDrumsInheritOnlyOneTank`（`BlockLootModifierTests.java:50`）
3. **单故障结构化反例**：针对配置/JSON/声明规则的反例测试，应通过结构化字段修改每次只引入**一种预期错误**；禁止用粗糙的 `String.replace` 一次改坏多个引用，使测试脆弱地绑定到校验顺序或源文本的空格换行。仅在专门测试语法错误、重复键或原始编码时才操作原始文本。
4. **确定性枚举优于盲目随机抽样**：候选集合有限时直接遍历验证每项约束（如对组合列表逐项检查，另留一次随机入口验证），不要用固定种子重复抽样几百次去测同一条不变量；需要多组边界输入时优先使用 `@ParameterizedTest`（`@ValueSource` / `@CsvSource`）或紧凑 `for` 矩阵。
5. **诊断友好的失败消息**：GameTest 的 `helper.assertTrue(...)` 与批量断言必须在失败消息中明确写出违背的规则并附带实际观测值（如 `+ drops`、`+ modified`、`+ order`）。

---

### 原则 7：Fixture DRY、状态隔离与诚实前置假设

#### 落地要求

1. **公共测试基座 DRY**：跨版本 `Level` / `BlockEntity` 测试桩应集中复用、通过子类补充特定行为，禁止在多个测试中复制粘贴整套版本适配桩代码。
2. **严格隔离与收尾清理**：
   - 纯 JUnit 不应为取一个材料常量而启动全量 `GTMaterialRegistry.init()`（局部 `new GTMaterial(...)` 即可）；
   - GameTest 中创建的模拟玩家、修改的区块脏标记、注册的模拟网络连接、覆盖的全局配置/相位钩子，**必须在 `try/finally` 中恢复**（`player.discard()`、`chunk.setUnsaved(true)`、`players.remove(player)`、`channel.finishAndReleaseAll()`）。
3. **可选依赖与环境能力的诚实处理**：
   - 依赖平台权限的能力（如 Windows 普通权限创建符号链接）必须通过 JUnit `Assumptions` 条件跳过，而非无条件失败；
   - 依赖可选模组运行时的单测（如 EMI）使用 `@EnabledIf(...)` 配合静态内部类隔离字节码加载（如 `MachineIngredientResolverTest.WithEmi`）；
   - **严禁静默吞错或静默跳过**：禁止在正向校验循环中写 `if (stack.isEmpty()) continue;`，禁止 `catch (IllegalStateException ignored)` 掩盖脏初始化状态。
4. **诚实的验证口径披露**：PR 描述与评审反馈中必须明确说明：① 实际运行的层与平台（Forge 1.20.1 / NeoForge 1.21.1）；② 使用的是真实入口还是模拟夹具；③ 哪些结论来自源码核对而未实机运行；④ 尚未验证的图形客户端、联机或可选模组范围。

---

### 原则 8：Stonecutter 跨版本测试卫生与命名契约

1. **强制单复数命名与包隔离**：
   - JUnit 单元测试类一律以单数 `*Test.java` 命名（且不得放在 `gregtech.gametest` 包中）；`:core` 等纯 Java 模块同样遵守单数 `*Test.java` 约定。
   - GameTest 类一律以复数 `*Tests.java` 命名，带 `@GameTestHolder("gt6ce")` 与 `@PrefixGameTestTemplate(false)`，默认复用唯一空模板 `template = "test_empty"` 并归入语义明确的 `batch`。
   - **零跨层依赖**：GameTest 类、`gregtech.testcompat` 共享桥接类及测试 SPI 夹具严禁导入 `org.junit.*` 或 `org.mockito.*`；JUnit 专用的原版 `Bootstrap.bootStrap()` 引导必须收口在独立的 JUnit 工具类中，不得与 GameTest 共享工具类混写。
2. **双平台共享优先与 `versions/` 边界**：
   - 跨版本语义一致的测试必须放入共享 `minecraft/src/test`，确保 Forge 1.20.1（JDK 17）与 NeoForge 1.21.1（JDK 21）跑同一套断言；
   - 仅当测试单平台独有机制（如 NeoForge 1.21.1 Global Loot Modifiers、1.21.1 `DataComponents` 迁移、Payload 协议协商）时，放入 `minecraft/versions/<node>/src/test`，**不要在共享文件中用 `//? if >=1.21.1 /* ... */` 注释块混写整段平台专属 `@GameTest` 方法**（同时须在 PR 口径中登记另一平台的等效覆盖或人工验证项）。
3. **减少无谓 `//?` 宏以保护 Spotless 覆盖**：
   - 根 `:minecraft:spotlessCheck` 会跳过所有包含 `//?` 预处理指令的共享源文件。尽量把版本差异下沉到 `gregtech.testcompat` 或生产 `bridge` 门面，减少共享测试中散落的 `//?` 块（存量共享 GameTest 顶部的 `@GameTestHolder` 导包宏暂保持现状，留待高版本数据驱动 GameTest 迁移时统一收敛）。

---

## 二、作者自检 & PR 审阅 Checklist

### A. 通用准入与有效性自检（提交前必勾）

- [ ] 已对照 [testing-tiers.md](testing-tiers.md) 确认该行为属于合法 Threat Model（正常游玩、合法附属 SPI、合法数据包或兼容期旧档），未命中 `Prohibited` 红线。
- [ ] **变异拷问通过**：撤回本次修复或改坏承诺保护的那一行逻辑时，新增/修改的测试确实会失败；新增合法材料/矿脉/配方数据时，该测试不会误报红灯。
- [ ] 否定断言配有同入口正对照；多开关测试未全部传同值；集合 `allMatch` 前已断言非空。
- [ ] 测试预期来自独立真值源（手算边界、数学不变量或真实后端），未复制生产公式。
- [ ] 未为测试在生产代码新建无业务用途的抽象接口或把 `private` 扩为 `public`。
- [ ] 每个测试方法聚焦单一失败域，命名清晰表达不变量，断言失败消息包含实际值。

### B. L1 JUnit 专项自检

- [ ] 纯 Java 规则已优先下沉 `:core` / `:api` / `:buildtools` / `:worldgen-tools`，类名为单数 `*Test.java`。
- [ ] 未为取单个材料常量而拉起全量全局注册表；若需原版静态对象，仅通过唯一收口引导工具调用原版 `Bootstrap.bootStrap()`，未依赖 GT 模组注册项或已绑定 `TagKey`。
- [ ] 优先使用真实域对象或轻量内存 Fake 做状态验证；若使用 Mockito，未出现连环 Mock、新 `mockStatic`、`CALLS_REAL_METHODS`、`verifyNoMoreInteractions` 或 `inOrder`。
- [ ] 任何 `*ForTesting` 开关或静态状态覆盖均已在 `try/finally` 或 `@AfterEach` 中复位。

### C. L2 GameTest 专项自检

- [ ] 明确说得出“拿掉真实运行环境会漏掉什么错误”，未将可下沉 L1 的纯分支矩阵塞进 GameTest。
- [ ] 类名为复数 `*Tests.java`，零 `org.junit.*` / `org.mockito.*` 导入，使用 `template = "test_empty"` 与合理 `batch` / `timeoutTicks`。
- [ ] 严格遵守运行性能红线：零 `server.reloadResources`（`/reload`）、零百 tick 空等、零重复构建全量目录与万行级暴力穷举。
- [ ] 走真实入口（`RecipeManager.getRecipeFor`、`player.gameMode.useItemOn`、`Block.getDrops`、真实能力总线），并在关键中间态断言，模拟实体/区块脏标记/通道已在 `try/finally` 清理。
- [ ] 平台专属 `@GameTest` 方法放在对应 `minecraft/versions/<node>/src/test`，未在共享文件中以 `//?` 注释块混写。

### D. PR 审阅 30 秒快检

1. **看入口**：测试经过的是玩家/附属真实入口，还是 `byKey()` / 内部私有回调 / 假模拟器？
2. **看反例**：把修复代码注释掉，或换掉集合中一个成员、把执行改成模拟，原断言会红吗？
3. **看边界**：这项用例是在保护正常玩法与合法扩展，还是在为病态输入或历史已删 ID 堆砌噪音？
4. **看口径**：PR 描述是否诚实写明了已跑的平台、测试层级与未覆盖的客户端/联机项？
