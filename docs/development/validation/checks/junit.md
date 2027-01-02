# junit：JUnit 单元测试

## 验证方式

JUnit 5 测试覆盖不依赖 Minecraft 运行时的规则与静态数据：公共 API 契约、配方 JSON 与目录表、材料与成分、能源与流体计算，以及 `:minecraft` 下的薄 Seam 与受控原版 `Bootstrap` 单测。具体分级边界（L1a / L1b / L1c）与编写方法论见[测试分级与准入指南](../testing-tiers.md)与[测试编写与评审方法论](../testing-methodology.md)；它证明规则在 JVM 内成立，不证明游戏内加载、模组注册或世界行为。

| 模块 | 测试位置 | 负责 |
| --- | --- | --- |
| `:api` | `api/common/src/test` | 公共契约、能源、机器、材料、多方块、附属声明（L1a，直接面向 `main.output`） |
| `:api-platform` | `api/minecraft/src/test` | 含游戏类型的 API 契约与平台适配 |
| `:core` | `core/src/test` | 配方表、材料事实、流体与配方引擎等平台无关逻辑 |
| `:minecraft` | `minecraft/src/test`（`*Test.java`） | 含 MC / Jade 等平台类型的薄 Seam（L1b）与受控原版 `Bootstrap`（L1c）单元测试（双节点 `1.20.1-forge` / `1.21.1-neoforge`） |
| `:buildtools` | `tools/buildtools/src/test` | 1.21.1 配方与标签转换（构建输入，不随模组发布） |
| `:worldgen-tools` | `tools/worldgen/src/test` | 世界生成离线采样、存档扫描与对比工具（不随模组发布） |

`:api` 与 `:core` 测试不得引入 Minecraft、Forge、NeoForge 类型。`:api:test`（L1a）直接针对 `sourceSets.main.output` 运行纯单元测试，不依赖打包 JAR；面向最终打包产物 `gt6ce-api.jar` 的外部消费者 E2E 校验位于独立源集 `api/common/src/contractTest`，由 [api-contracts](api-contracts.md)（`:api:apiContracts`）执行。

## 验证原理

### 配方静态案例表

`core/src/test/resources/gregtech/crafting-issue-static-cases.tsv`，5 列：

```text
issue  source  kind  target  expected
```

- `source`：`json`、`vanilla`、`form`、`mold`。
- `kind`：JSON 用 `shaped`/`shapeless`/`custom`；vanilla 用 `row`；form 用 `conversion`；mold 用 `form`。
- `target`：JSON 相对路径、vanilla row id、`input->output` 或 `prefix/family`。
- `expected`：分号分隔的 `key=value`，例如 `type=...;pattern=...;key:B=tag:...;result=...;count=...`。测试会拒绝未知键，并检查该 kind 的必需键。

新增案例只改表；不要在 Java 里散落逐条断言，也不要扫描整个配方目录。

## 注意事项

- 按修改范围运行对应模块，不要只跑一个空测试任务来证明覆盖。
- `:minecraft:<node>:test` 运行 `minecraft/src/test` 下的 JUnit 5 单元测试（仅包含 `*Test.class`，排除 `gregtech/gametest/**`）；单元测试类不得标注 `@GameTestHolder`、`@EventBusSubscriber`、`@Mod` 或登记到 `META-INF/services/*`。
- 原版 `Bootstrap` 分级红线：优先零 `Bootstrap`（L1a 纯 `:core` 或 L1b 薄 Seam + 轻量内存 Fake）；确需原版静态对象（`Items.*`/`Blocks.*`/`Fluids.*`/`ItemStack`/`CompoundTag`/`RegistryAccess.EMPTY`）时，仅允许通过唯一收口的 `gregtech.testjunit.VanillaTestBootstrap.ensureBootstrapped()` 触发原版 `Bootstrap.bootStrap()`（L1c），严禁复制引导代码、反射改写 `Bootstrap` 标志、解冻/修改全局注册表或同名遮蔽 `net.minecraft.*`；凡依赖 GT6CE 模组注册项（`GTBlocks`/`GTItems`/`GTBlockEntities`）、已绑定 `TagKey`、真实 `RecipeManager` 或 1.21.1 `HolderLookup.Provider` 的场景一律上移 [gametest](gametest.md)。
- 薄 Seam 与内存 Fake 优先于 Mockito：严禁连环 Mock `Level -> Chunk -> BlockState -> BlockEntity`，原则禁止新增 `mockStatic`、`CALLS_REAL_METHODS` 半 Mock、`verifyNoMoreInteractions` 与 `inOrder` 调用序锁；局部需要材料桩时优先直接构造最小 `GTMaterial`，不在 `:minecraft` 单测中触发全局材料或流体目录初始化。
- 严守 `Prohibited` 红线：禁止墓碑断言、静态表/文案复读、可变集合精确 `size()` 硬编码与公式复刻，豁免边界见[测试分级与准入指南](../testing-tiers.md)。
- 需要真实 Minecraft 服务器、世界、能力或注册表的运行时行为仍归 [gametest](gametest.md)（`*Tests.java`，通过 `runGameTestServer` 运行），且 GameTest 类、`gregtech.testcompat` 共享桥与测试 SPI 夹具不得引入 `org.junit.*` 或 `org.mockito.*`。
- core JUnit 随 `:core:check` 执行。从 IDE 直接运行 `MaterialCatalogIntegrityTest` 时，将[生成清单](../../../architecture/resources.md#内置材料维护)所在的资源根加入类路径，工作目录设为 `core/` 或用 `gt6ce.materialRoot` 指定材料源码目录。
- 配方根目录由 `core/build.gradle` 的 `gt6ce.recipeRoot` 系统属性提供；从 IDE 直接运行时回退到 `core/src/main/resources/data/gt6ce/recipes`。
- 材料、机器、虚拟资源目录与动态贴图资源完整性测试（`MaterialIconIntegrityTest`、`MachineModelIntegrityTest`、`VirtualResourcesIntegrityTest`、`TexturePaletteAndBucketVisualTest`）由 `core/build.gradle` 的 `gt6ce.coreAssets`、`gt6ce.minecraftAssets`、`gt6ce.forgeAssets`、`gt6ce.neoforgeAssets` 系统属性提供各模块资产目录。
- 不为通过而放宽断言、跳过测试或把测试改为空实现。

## 运行命令

```bash
./gradlew :api:test
./gradlew :core:test
./gradlew :buildtools:test
./gradlew :worldgen-tools:test
./gradlew :api-platform:1.20.1-forge:test
./gradlew :api-platform:1.21.1-neoforge:test
./gradlew :minecraft:1.20.1-forge:test
./gradlew :minecraft:1.21.1-neoforge:test

# 单个类或包
./gradlew :core:test --tests "gregtech.content.material.catalog.*"
./gradlew :core:test --tests "gregtech.engine.recipe.*"
./gradlew :api:test --tests "gregtech.api.material.GTMaterialTest"
./gradlew :minecraft:1.20.1-forge:test --tests "gregtech.content.block.*"
```

JUnit XML 在 `<module>/build/test-results/test/TEST-*.xml`，HTML 报告在 `<module>/build/reports/tests/test/`。

材料纯规则的常驻入口是 `MaterialRegistrationTest`、`ItemCompositionResolverTest`、`MaterialDecompositionPlannerTest` 和 `SpecialProcessLanguageTest`。一次性的基线快照和旧的 45 场景生命周期矩阵已移除；`MaterialAddonLifecycleProbe` 在独立 JVM 通过测试 SPI 覆盖共享材料合并、冲突隔离、未知产物、已有材料上的规则与外部产物。长期行为应落入可直接重复运行的定向测试。
