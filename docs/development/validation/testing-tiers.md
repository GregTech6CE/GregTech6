# 测试分级与准入指南

本指南定义 GT6CE 的测试分层架构与准入红线，回答两类决策问题：**某项行为是否值得写成常驻测试**，以及**应当归入哪一层级执行**。

本指南是全仓测试分级与准入的单一权威；配套文档分工如下：

| 文档 | 职责边界 |
| --- | --- |
| [测试分级与准入指南](testing-tiers.md)（本文） | **纵轴（要不要测、归哪一层）**：默认受理边界、静态门禁、`Prohibited` 红线、L1/L2/L3 准入与跨版本策略 |
| [测试编写与评审方法论](testing-methodology.md) | **横轴（决定写之后怎么写好）**：独立预言机、薄 Seam 与 Fake、单故障结构化、评审自检清单 |
| [测试反例集与改写指南](testing-anti-patterns.md) | **正反对照库**：常见失效测试与低信噪比反例的识别与改写方案 |
| [验证与验收](README.md) | **路径路由流程**：如何用 `route.py` 计算受影响 package 与检查项、按三类口径汇报验证结果 |
| [checks/](checks/)（[`junit`](checks/junit.md) · [`gametest`](checks/gametest.md) · [`manual-ingame`](checks/manual-ingame.md) 等） | **载体操作手册**：各检查项的具体运行命令、目录约定、环境参数与执行注意事项 |
| [包职责索引](../../architecture/packages/README.md) | **领域验收清单**：各 package 的业务边界、`## 验收` 与 `## 自动化测试范围` |

---

## 一、默认受理边界（正常玩法与合法契约红线）

编写或评审常驻测试前，先确认目标场景位于项目默认受理边界之内（参见[设计方针](../../decisions/policies.md)）：

- **应当保护的对象**：
  1. 正常生存与创造游玩路径下的方块、机器、配方、流体、能源、物流与工具行为；
  2. 遵守公开文档与 SPI 约定的合法附属模组、合法数据包与 KubeJS 扩展；
  3. 明确处于兼容窗口内的旧存档与加载器升级迁移路径（见[版本与存档兼容](../../compatibility/README.md)）；
  4. 公开 API 与宿主边界的显式非法参数校验（fail-fast 拒绝语义）。
- **默认不受理的边界**：
  - 不为现实玩法中无自然触发路径的病态数据包、畸形魔改组合或违反公开契约的越权反射注入编写无限兜底分支与回归测试；
  - 遇到不可达的合成极端反例时，应优先明确前置契约与 fail-fast 边界，不因此要求扩张生产防御逻辑或追加脆弱测试。
- **一次性验收不入常驻测试树**：仅服务于单次迁移核对、版本全量比对或临时排障的脚本、快照与日志统一放入本机被忽略的 `work/<任务名>/`，不提交为常驻测试；若在核对中发现长期风险，仅提取可独立复现的最小行为案例入库。

---

## 二、测试分级总览

GT6CE 采用**“Layer 0 静态门禁底座 + `Prohibited` 零准入红线 + L1 / L2 / L3 三级执行层”**结构，其中 L1 `JUnit` 按依赖深度细分为 `L1a` / `L1b` / `L1c` 三个梯度：

| 分级 | 核心定位 | 运行载体与典型耗时 | 命名与存放位置 | 门禁与 CI 策略 |
| --- | --- | --- | --- | --- |
| **Layer 0**<br>静态与打包制品门禁 | 架构边界、字节码依赖方向、格式化、**打包制品消费者 E2E**（如 `gt6ce-api.jar` 闭包、`verifyPackagedMixins`）与资源引用完整性 | Gradle 静态/打包任务与 Python 校验脚本（秒级） | `gradle/architecture-checks.gradle`、`:api:apiContracts`、`tools/resources/*`、`tools/validation/route.py` | **CI 与本地必跑**；能靠静态或打包门禁拦住的绝不下沉成运行时测试 |
| **`Prohibited`**<br>禁止准入 | 零信噪比、高误报率或锁死内部实现的变更检测器 | —（禁止合入） | 存量按模块随 PR 逐步清退或改写 | **评审一票否决** |
| **L1a `JUnit`**<br>纯 JVM 单元测试 | 零 Minecraft / 加载器依赖、直接面向源码编译输出的纯规则、算法、目录解析与构建工具单测（不依赖打包 JAR） | `:api:test`、`:core:test`、`:buildtools:test`、`:worldgen-tools:test`（Java 17，亚秒~数秒） | 各模块 `src/test` 单数 `*Test.java` | **CI 与本地必跑**；全仓逻辑验证首选落点 |
| **L1b `JUnit`**<br>`:minecraft` 零注册表薄 Seam 单测 | 含 Minecraft/第三方类型，但不触发 `Bootstrap` 的纯规则、编解码与薄 Seam 交互 | `:api-platform:<node>:test`、`:minecraft:<node>:test`（双节点，数秒） | `api/minecraft/src/test`、`minecraft/src/test` 非 `gametest` 包单数 `*Test.java` | **CI 与本地双节点必跑** |
| **L1c `JUnit`**<br>`:minecraft` 受控原版 `Bootstrap` 单测 | 仅需原版静态对象（`Items.*`/`Blocks.*`/`Fluids.*`/`ItemStack`/`CompoundTag`）的共享逻辑单测 | `:minecraft:<node>:test`（双节点，数秒；经唯一引导工具初始化原版 `Bootstrap`） | `minecraft/src/test` 非 `gametest` 包单数 `*Test.java` | **CI 与本地双节点必跑**；**严禁**依赖模组注册项、已绑定 `TagKey` 或 `HolderLookup.Provider` |
| **L2 `GameTest`**<br>运行时世界与加载器集成层 | 真实 `ServerLevel`、双平台 Capability、多方块拓扑、真实 `HolderLookup`/`DataComponents`、启动态 `RecipeManager` 与实体交互 | 双节点 `runGameTestServer`（本地串行，单轮双节点约 1.5 分钟，固定冷启动占 65%~70%） | `minecraft/src/test` 与 `minecraft/versions/<node>/src/test` 复数 `*Tests.java`（单命名空间 `gt6ce` + 单空模板 `test_empty`） | 不接入 CI（受 Runner 资源约束）；命中运行时路由时**合入前双节点本地必跑** |
| **L3 `Manual`**<br>游戏内人工终验 | 视觉渲染、客户端模组联动、操控手感、宏观世界生成、完整 `/reload` 与端侧隔离 | `runClient` / `runServer` 与默认打包发行 JAR（人工抽检，证据归档至 `work/<任务名>/`） | 不提交测试代码；验收步骤与脱敏结论记入 PR | 仅在涉及客户端可感知改动、完整 `/reload` 或端侧隔离风险时执行 |

---

## 三、自顶向下选型决策树（命中即止）

新增或调整测试时，严格按以下顺序自上而下判断，命中首个符合条件的层级即停止上移：

```mermaid
flowchart TD
    S["确定待验证行为（起始条件 / 入口 / 可观测结果）"] --> Q0{"属于默认受理边界且合入后仍需长期保护？"}
    Q0 -- "否（一次性核对或超出边界）" --> R0["不入库；一次性脚本与日志放 work/"]
    Q0 -- "是" --> Q1{"命中 Prohibited 四大禁令且不属于豁免边界？"}
    Q1 -- "是" --> R1["禁止编写；改测行为不变量或删除"]
    Q1 -- "否" --> Q2{"属于包依赖、签名闭包、格式、资源引用或打包完整性？"}
    Q2 -- "是" --> R2["归入 Layer 0 静态/构建门禁"]
    Q2 -- "否" --> Q3{"纯 Java 可表达，无需 MC/Loader 类型？"}
    Q3 -- "是" --> R3["归入 L1a（:core / :api / :buildtools / :worldgen-tools）"]
    Q3 -- "否" --> Q4{"含 MC 类型，但可经薄 Seam / Fake 且零 Bootstrap 验证？"}
    Q4 -- "是" --> R4["归入 L1b（:minecraft / :api-platform *Test.java）"]
    Q4 -- "否" --> Q5{"仅需原版静态对象，无需模组注册项、绑定 TagKey 或世界？"}
    Q5 -- "是" --> R5["归入 L1c（:minecraft *Test.java + 唯一原版 Bootstrap）"]
    Q5 -- "否" --> Q6{"命中 L2 五类白名单且满足运行时性能守则？"}
    Q6 -- "是" --> R6["归入 L2 GameTest（*Tests.java，1 接线冒烟 + N 规则留 L1）"]
    Q6 -- "否" --> R7["归入 L3 Manual（视觉 / 客户端联动 / 完整 /reload / 端侧隔离）"]
```

---

## 四、各级详细准入规则、禁区与豁免边界

### 4.1 Layer 0：静态与构建门禁

凡可通过编译期分析、字节码依赖扫描、格式检查或资源打包脚本确定性拦截的问题，必须留在 Layer 0，不得降格为运行时测试或人工肉眼检查：

- **编译与类型边界**：`compileBothPlatforms`、`checkCorePurity`（保障 `:core` 零 Minecraft 依赖）、`checkBridgeBoundaries`（约束 `minecraft/src/bridge` 门面与 `versions/` 零 `//?`）、`checkMaterialIndexes`（`jdeps` 校验材料形态与成分索引依赖方向），详见 [`compile.md`](checks/compile.md)。
- **打包制品消费者契约（轻量 E2E）与依赖方向**：与直接面向源码编译输出的纯单元测试（L1a）严格区分，面向最终构建产出的打包 JAR（不暴露内部类目录或宿主实现）验证外部消费者边界——例如 `:api:apiContracts` 对打包后的 `gt6ce-api.jar` 执行公共签名闭包检查（禁止暴露 `gregtech.api.internal`）、JDK 17 `jdeps` 包依赖校验与未绑定宿主冷启动诊断（详见 [`api-contracts.md`](checks/api-contracts.md)），以及发行 JAR 的 `verifyPackagedMixins`、`check_packaged_resources.py` 与 `check_png_metadata.py --strict`（详见 [`assemble.md`](checks/assemble.md)）。
- **格式与打包产物**：Spotless（[`format.md`](checks/format.md)）与 `assembleBothPlatforms`。
- **验证路由与文档闭合**：`python tools/validation/route.py check`。

### 4.2 `Prohibited`：禁止编写的四类测试与精确豁免边界

以下四类测试信噪比极低，重构或正常扩充内容时频繁误报却拦不住真实缺陷，**严禁新增**，触及存量时随模块 PR 清理或改写（具体反例与改写范例见[测试反例集与改写指南](testing-anti-patterns.md)）：

| 禁止类别 | 严禁写法（应拒绝 / 清退） | 精确豁免边界（应当保留） |
| --- | --- | --- |
| **1. 历史删除墓碑断言** | 删除某个类、私有字段、旧物品、旧手册或历史私有标签后，专门保留断言“该 ID/字段/前缀不存在”。编译器与 Git 历史本身已保证删除生效。 | **面向未来新增数据的全局负向契约**必须保留：例如“所有气态/液态单质不得派生粉末与碎料形态”、“发行包不得包含测试类、NBT 模板或 Mockito 依赖”。判定准则：**锁历史已删条目禁止，锁未来新增数据防误配保留**。 |
| **2. 静态常量、数据表与文案字面量复读** | 逐项抄写静态目录表字段（如单个工具 14 项属性、燃料表字面值、材料组完整成员全等集合）或对英文配置注释/提示文本做子串匹配。 | **规则转换、归一化与边界钳制**必须保留：例如 `SurfaceIndicatorSettings` 在 `MaxMarkers = 0` 时将 `MinMarkers = 1` 钳制归零、GT6 相对面编号掩码约定（有外部兼容含义）、单位换算与异常输入拒绝。 |
| **3. 可变集合精确魔法数字计数锁** | 对持续演进的目录（材料、配方、矿脉、虚拟模型/方块状态行数、机器贴图、可用金属材料数）硬编码全局 `size() == N`。合法新增一条内容就会引发无关报红，且漏掉一项又多补一项无关项时仍假绿。 | 改用**结构不变量**（集合非空、键唯一、所有引用目标可解析、注册目录与衍生配方一对一闭合）。唯一允许精确数字断言的场景是**固定数学或规格常量**（如 3×3 合成网格 9 槽、6 个方块朝向、一次操作的固定产出槽数、配置协议上限）。 |
| **4. 代码复刻、同义反复与白盒实现锁** | 复制生产公式/分支表来算期望值；测 Java `record` 语言关键字或无分支 getter 往返；断言内部缓存对象指针 `==` 同一性；用 `mockStatic` + `CALLS_REAL_METHODS` + `verifyNoMoreInteractions` / `inOrder` 锁死内部私有方法调用顺序。 | 改用**独立预言机**（手算边界样例、守恒定律或独立参考算法）断言公开可观测结果；仅当类自定义重写了非平凡 `equals`/`hashCode`（如含数组字段）或公开契约明确规定顺序/去重语义时才断言对应行为。 |

### 4.3 L1 `JUnit`：主力自动测试层（L1a / L1b / L1c 三梯度守则）

L1 是承接全仓 80% 以上规则、状态转移与契约验证的主力层，随 CI 与本地 `:test` 在秒级完成双平台验证。编写时严格遵守三梯度优先级与四条工程边界：

1. **优先下沉 L1a（纯 JVM 模块）**：凡是不依赖 Minecraft 类型的计算、坐标/随机规则、状态机、配方规划、流体/能源算法与目录解码，一律放入 `:core`、`:api`、`:buildtools` 或 `:worldgen-tools` 的 `*Test.java`。
2. **次选 L1b（`:minecraft` 零注册表薄 Seam）**：需要接触 `Direction`、`BlockPos`、`Component`、`ChunkAccess` 或第三方插件接口（如 Jade/EMI/JEI 回调）的逻辑，放入 `:minecraft` 非 `gametest` 包的 `*Test.java`。
   - **薄 Seam 与轻量 Fake 优先于 Mockito**：遵循 *Humble Object* 原则，将复杂决策拆为包级可见无状态函数或窄接口，优先手写内存 Fake（如记录型实现）做状态断言；
   - **Mockito 严控红线**：仅允许对最外层游戏或第三方回调接口做**最多 1 层浅 Mock**；**严禁**连环 Mock `Level -> Chunk -> BlockState -> BlockEntity` 调用链，严禁新增对具体 `BlockEntity` 的 `CALLS_REAL_METHODS` 半 Mock 或 `verifyNoMoreInteractions` / `inOrder` 调用序锁，客户端渲染与 HUD 展示优先抽无头值对象（DTO）Seam 而非 `mockStatic`。
3. **受控使用 L1c（原版 `Bootstrap` 单测）**：
   - 在 `:minecraft` JUnit 中，当测试确实需要原版静态对象（`Items.*`、`Blocks.*`、`Fluids.*`、非空 `ItemStack`、`CompoundTag`、`RegistryAccess.EMPTY`）而无需完整服务端时，允许**且仅允许**通过仓库唯一的 JUnit 引导工具类调用原版 `Bootstrap.bootStrap()`；
   - 严禁在业务测试包内各自复制 `Bootstrap` 引导代码、严禁通过反射强改 `Bootstrap` 静态标志或解冻/修改全局注册表（如 `GameData.unfreezeData()`）、严禁在 `src/test` 中创建同名 `net.minecraft.*` 遮蔽类、严禁将 Mockito 导入混入供 GameTest 共用的 `testcompat` 工具类；
   - 局部需要材料对象时优先直接构造最小 `GTMaterial` 桩，不在 `:minecraft` 单测中初始化全局材料或流体目录。
4. **必须上移 L2 `GameTest` 的四条硬触发条件**（普通 JUnit JVM 不运行 ModLoader 注册事件，满足任一条即不得强留 L1）：
   - 依赖 GT6CE 模组注册对象（`GTBlocks`、`GTItems`、`GTBlockEntities`、`GTFluids`、`DeferredRegister`）；
   - 依赖数据包加载后的已绑定 `TagKey` 成员查询（`.is(tag)`）；
   - 依赖真实 `RecipeManager` 竞争查询、`TagLoader` 解析或加载器事件总线生命周期；
   - 依赖真实服务端 `HolderLookup.Provider`（尤其是 1.21.1 `DataComponents` 与方块实体完整落盘重载）。

### 4.4 L2 `GameTest`：运行时集成层白名单与性能硬守则

GameTest 的核心成本在于**双节点本地串行冷启动、加载器与注册表冻结固定税，以及脱离日常 CI**。因此 L2 采取**白名单准入制**——未命中以下五类之一的需求，一律退回 L1（必要时先抽取薄 Seam）：

#### 五类准入白名单

1. **跨加载器 Capability 接线与生命周期**：Forge `LazyOptional` 与 NeoForge `BlockCapabilityCache` 的真实暴露、侧面/覆盖板过滤、守恒、拆机或卸载失效刷新，以及管道/线缆/漏斗跨方块调度。
2. **真实 `ServerLevel` 方块状态机与多方块拓扑**：结构扫描成型、重复层匹配、同标签替换失效、邻格更新、外观设计号同步与跨 tick 生产阻塞恢复。
3. **真实 `HolderLookup.Provider` / `RegistryAccess` 持久化与迁移**：方块实体 NBT、1.21.1 `DataComponents` 编解码、空栈边界、掉落物载荷继承与兼容期旧存档读取。
4. **启动态 `RecipeManager` / 数据包探针与已绑定 `TagKey` 集成**：运行时 R 级合成网格 `matches`/`assemble`、配方竞争仲裁、启动态标签绑定与模组生命周期注册窗口（**不包含运行时 `/reload`**）。
5. **原版物理、实体与玩家交互钩子**：真实 `BlockItem` 视线放置朝向、流体交互、工具挖掘/掉落/爆炸事件（含 NeoForge Global Loot Modifiers）与服务端容器菜单交互。

#### L2 运行时性能与确定性硬守则

所有新增与保留的 GameTest 必须严格遵守以下七条硬红线（执行参数见 [`checks/gametest.md`](checks/gametest.md)）：

1. **严禁触发 `/reload` 或全量配方覆盖重建**：禁止在 GameTest 中调用 `server.reloadResources` 或反复触发全量 `MachineRecipeOverlay` / `RecipePublication` 重建。多分支标签/覆盖仲裁用启动态独立测试探针物品一次性覆盖；事务回滚与降级基线保护抽薄 Seam 落入 L1 JUnit；完整 `/reload` 闭环归入 L3 `Manual`。
2. **严禁生成常规主世界**：双平台 `runGameTestServer` 统一运行于每轮清空 `world/` 的洁净超平坦世界，并关闭随机刻、生物生成、火焰蔓延与天气循环。
3. **严禁跨数百 tick 空等生产节拍**：禁止在用例中盲等数百 tick 的周期触发点（如 600-tick 环境灾害检查或超百 tick 等待）；周期性节拍应通过受控测试相位 Seam 在数 tick 内完成触发，并严格使用 `try / finally` 复位全局开关；合理设置 `timeoutTicks`（避免无 tick 逻辑配置 `600` 等过大超时）。
4. **严禁重复构造全量目录或万行级暴力穷举**：禁止在多个 GameTest 中重复调用 `ToolAssemblyCatalog.build()`、`new MaterialAtlas(...)` 或对万级查看器行/全注册表方块逐项执行合成与多次爆炸掷骰。单/少量材料测试使用过滤构造或按 `recipeRevision` 共享只读快照（`MaterialAtlasTestFixtures`）；全量目录合法性归 L1 JUnit，L2 仅验证代表样本（覆盖每条已注册配方路径 + 典型接受/拒绝材料）与真实运行时集成路径。
5. **“1 条接线冒烟 + N 条 JUnit 分支”**：多条件组合矩阵已在 L1 `*Test.java` 穷举后，L2 `*Tests.java` 仅保留 1–2 条世界内端到端接线验证（例如漏斗自动进出料与 tick 续筛），禁止在 GameTest 中重复展开分支笛卡尔积。
6. **单命名空间 + 单空模板**：保持唯一命名空间 `gt6ce` 与唯一规范模板 `minecraft/src/test/templates/test_empty.nbt`（代码化 `setBlock` 搭建场景），不按 Issue 新建测试类、命名空间或二进制 `.nbt` 结构模板；定向合成回归优先扩充 `crafting-issue-cases.tsv`。
7. **跨层依赖物理隔离**：GameTest 类（`*Tests.java`）与 `META-INF/services/*` 测试 SPI 夹具严禁引入 `org.junit.*` 或 `org.mockito.*`；JUnit 单元测试（`*Test.java`）严禁携带 `@GameTestHolder`、`@EventBusSubscriber`、`@Mod` 或登记至测试 SPI。

### 4.5 L3 `Manual`：游戏内人工终验与豁免边界

L3 只承接自动化测试无法可靠证明的四类场景，不用人工点击替代本可自动化的规则检查（操作规程与实例目录见 [`checks/manual-ingame.md`](checks/manual-ingame.md)）：

1. **视觉与界面表现**：方块/物品/流体模型与染色、多方块成型贴图与渲染层切换、GUI 缩放与文本排版、粒子与音效。
2. **客户端模组联动与交互**：EMI / JEI 配方页与轮播展示、快捷键反查（`R` / `U`）、工作台 `+` 填格/样板转移与 Jade 悬浮窗展开。
3. **玩家操控手感与宏观地貌观感**：连续右键/潜行/手持朝向体验、实机跑图下的岩层与地表指示岩分布观感。
4. **发行包完整性、完整 `/reload` 与端侧隔离**：
   - 使用默认打包产物（**禁用** `-PdirectCoreResources=true`）验证最终发行 JAR 加载；
   - 完整 `/reload` 数据包切换与远程客户端同步恢复链路（详见 [runtime 包人工验收](../../architecture/packages/runtime.md#材料与查看器人工验收)）；
   - 专用服务端 `runServer` 启动确认无 `net.minecraft.client` 类泄漏、可选模组安装与缺省两组冷启动；
   - 正常保存退出世界后核查本机实例 `logs/latest.log`，确认无归因于本次改动的新增 `ERROR`、异常堆栈或 Mixin 告警。

**豁免与单端主测基线**：
- **免测范围**：纯公共 API、纯内部重构、纯文档/构建脚本改动，以及无客户端可感知变化且已被 L1 / L2 锁定的纯服务端逻辑修复，免除客户端实机人工验收。
- **单端主测基线**：当改动不涉及 `minecraft/versions/<node>/` 平台专属实现、网络协议分叉或平台专属 Mixin 时，L3 默认以 **`1.21.1 NeoForge`** 作为主测基线完成单端验收（交付时如实注明 `1.20.1 Forge` 未做客户端手测）；涉及版本专属渲染、网络通道、Mixin 或跨加载器能力差异时，须双端对照。

---

## 五、跨版本（Stonecutter）与演进策略

1. **双平台对称性与版本专属边界**：
   - 1.20.1 Forge（JDK 17）与 1.21.1 NeoForge（JDK 21）共享 `minecraft/src/test`。凡跨版本语义一致的行为，均写入共享目录并在双节点通过 CI（L1）与本地双节点 `runGameTestServer`（L2）验收；
   - 仅加载器独有机制（如 NeoForge 1.21.1 的 `DataComponents`、Global Loot Modifiers、`BlockCapability` 提供器、旧存档 1.20.1→1.21.1 迁移）放入 `minecraft/versions/<node>/src/test`，并在 PR 验收说明中登记另一平台的等效覆盖策略或人工核查项；
   - 共享测试中应严格减少无谓的 `//?` 条件宏（含 `//?` 的源文件会被根工程 `:minecraft:spotlessCheck` 跳过，详见[测试编写与评审方法论](testing-methodology.md)的跨版本卫生规则）。
2. **为何不在共享源集引入 NeoForge `EphemeralTestServerProvider`**：
   - ModDevGradle 的 `unitTest {}` 扩展仅存在于 `NeoForgeExtension`，1.20.1 Forge 使用的 `LegacyForgeExtension` 及其父类均不提供该能力，`net.neoforged:testframework` 亦不支持 MinecraftForge 1.20.1；
   - 在共享 `:minecraft` 源集引入 NeoForge 单边测试服务器会撕裂双节点测试代码，且 `EphemeralTestServerProvider` 本质仍需启动完整 FML 与 `MinecraftServer`，无法节省冷启动开销。因此 GT6CE 坚持以 **L1a/L1b/L1c 跨平台 JUnit + 双节点对称 L2 `runGameTestServer`** 作为统一基座。
3. **面向高版本数据驱动 GameTest 的长期演进**：
   - 高版本 Minecraft（1.21.5+）与 NeoForge 已将 GameTest 全面转向数据驱动（`GameTestInstance` / `TestEnvironmentDefinition` JSON + `RegisterGameTestsEvent`）。保持 L2 精简、坚持代码化建场替代二进制 `.nbt` 结构模板、将 80% 以上业务规则沉淀在 L1，可直接最小化未来的版本升级迁移成本。

---

## 六、存量测试演进原则

- **渐进收敛，不混入无关重构**：不因某次小功能或缺陷修复而在同一 PR 中大范围搬迁无关测试文件。
- **触及即治理**：修改某一模块时，若顺路触及该模块内的 `Prohibited` 测试（墓碑断言、常量复读、精确计数锁、白盒调用序锁），应随该 PR 一并清退或改写为结构不变量；若触及零世界依赖的旧 `*Tests.java`，优先抽 Seam 下放至 `*Test.java` 并保留最小接线冒烟。
- **大类拆分**：当单个 GameTest 类承担多个无关领域的世界集成测试（超千行或混杂多种 batch）时，按业务领域拆分为职责单一的测试类，并优先将纯规则矩阵下沉至 L1。
