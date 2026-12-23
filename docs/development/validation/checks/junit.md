# junit：JUnit 单元测试

## 验证方式

JUnit 5 测试覆盖不依赖 Minecraft 运行时的规则与静态数据：公共 API 契约消费者、配方 JSON 与目录表、材料与成分、能源与流体计算。它证明“纯规则在 JVM 内成立”，不证明游戏内加载、注册或世界行为。

| 模块 | 测试位置 | 负责 |
| --- | --- | --- |
| `:api` | `api/common/src/test` | 公共契约、能源、机器、材料、多方块、附属声明 |
| `:api-platform` | `api/minecraft/src/test` | 含游戏类型的 API 契约与平台适配 |
| `:core` | `core/src/test` | 配方表、材料事实、流体与配方引擎等平台无关逻辑 |
| `:minecraft` | `minecraft/src/test`（`*Test.java`） | 含 MC / Jade 等平台类型的纯规则与 Mockito 单元测试（双节点 `1.20.1-forge` / `1.21.1-neoforge`） |
| `:buildtools` | `tools/buildtools/src/test` | 1.21.1 配方与标签转换（构建输入，不随模组发布） |
| `:worldgen-tools` | `tools/worldgen/src/test` | 世界生成离线采样、存档扫描与对比工具（不随模组发布） |

core 测试不得引入 Minecraft、Forge、NeoForge 类型。API 测试优先使用打包后的 API JAR，不借用 main 或 core 输出。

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
- `:minecraft:<node>:test` 运行 `minecraft/src/test` 下的 JUnit 5 + Mockito 单元测试（仅包含 `*Test.class`，排除 `gregtech/gametest/**`）；单元测试类不得标注 `@GameTestHolder`、`@EventBusSubscriber`、`@Mod` 或登记到 `META-INF/services/*`，并应避免触发需 `Bootstrap` 的静态注册表（如 `BlockState`、`ItemStack`、`Block`、`Item`），优先通过 `:core` 规则、值对象与接口 Seam + Mockito 验证。
- 需要真实 Minecraft 服务器、世界、能力或注册表的运行时行为仍归 [gametest](gametest.md)（`*Tests.java`，通过 `runGameTestServer` 运行），且 GameTest 类与测试 SPI 夹具不得引入 `org.junit.*` 或 `org.mockito.*`。
- core JUnit 随 `:core:check` 执行。`MaterialCatalogIntegrityTest` 用 `gt6ce.materialRoot` 指定的源码目录核对类路径中的生成清单，检查严格 JSON 语法、未知字段、规范引用和注册表 `READY` 状态。反例只在临时目录中写入。使用 IDE 单独运行时，须将[生成清单](../../../architecture/resources.md#内置材料维护)所在的资源根加入类路径。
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
