# Stonecutter 构建与架构守卫

## 预处理拓扑与构建入口

- `minecraft/src/main`（Java 与资源）与 `api/minecraft/src/{main,test}` 均不经 Stonecutter 预处理：[minecraft/build.gradle](../../../minecraft/build.gradle) 禁用 `main` 源集的 `stonecutterPrepare`、`stonecutterGenerate` 与 `stonecutterMerge`，将 `parent/src/main/java` 与 `parent/src/main/resources` 直接挂入 `sourceSets.main`，`compileJava` 仅依赖 `stonecutterGenerateBridge`，`processResources` 不再依赖 Stonecutter；NeoForge 节点在 [platform-neoforge.gradle](../../../gradle/platform-neoforge.gradle) 的 `processResources` 中通过 `CompositeModelLoaderFilter` 将 `assets/gt6ce/models/**/*.json` 中的 `forge:composite` 改写为 `neoforge:composite`；[api/minecraft/build.gradle](../../../api/minecraft/build.gradle) 由 `:api-platform:<node>` 直接编译 `api/minecraft/src/{main,test}`。
- `stonecutterGenerateBridge` 处理 `minecraft/src/bridge/java` 并并入 `sourceSets.main.java`；`stonecutterGenerateTest` 处理 `minecraft/src/test`。生成任务由 [incremental-stonecutter.gradle](../../../gradle/incremental-stonecutter.gradle) 增量同步，修改须始终落在源输入而非生成副本。
- 双平台统一使用 `net.neoforged.moddev`（1.20.1 使用 `legacyforge` 插件）。1.20.1 打包须保持 `MANIFEST.MF` 声明 `MixinConfigs`、两阶段 ZIP64 `distributionJar` 不混淆 `:core`/`:api`，并通过 `:minecraft:1.20.1-forge:verifyPackagedMixins` 校验 refmap/SRG 完整性。
- 快捷任务（[stonecutter-native.gradle](../../../gradle/stonecutter-native.gradle)）：`./gradlew compileBothPlatforms`、`./gradlew assembleBothPlatforms`。GameTest 模板维护于 `minecraft/src/test/templates/*.nbt`，由 `processTestResources` 按节点映射为 `structures/` 或 `structure/`。
- Spotless 覆盖 `:core`、`:buildtools`、`:worldgen-tools`、`:minecraft`（含测试）及双节点源码（排除生成目录与含 `//?` 文件；本地默认按 `origin/master` 增量检查，CI 执行全量检查）；运行 `tools/comments/check_comment_refs.py` 时，该脚本会一并检查 `//?` 非活动分支中的注释行。

## 构建期架构守卫

确定性边界规则定义于 [architecture-checks.gradle](../../../gradle/architecture-checks.gradle) 并接入 `./gradlew check`：

- **`checkCorePurity`**（挂入 `:core:check` 与根 `:check`）：校验 `api/common/src/main/java` 与 `core/src/main/java` 零 `net.minecraft.*` / `net.minecraftforge.*` / `net.neoforged.*` 导入（`[FORBIDDEN_IMPORT]`）与零 `//?` 标记（`[STONECUTTER_MARKER]`）。
- **`checkBridgeBoundaries`**（挂入 `:minecraft:<node>:check` 与根 `:check`）：
  - `minecraft/src/main/java`：禁止 `//?`（`[MAIN_STONECUTTER_MARKER]`）、禁止与节点重名路径（`[MAIN_DUPLICATE_NODE_PATH]`）、禁止引用 `gregtech.platform.{forge,neoforge}`（`[SHARED_PLATFORM_REF]`）。
  - `minecraft/src/main/resources`：禁止 `//?`（`[MAIN_RESOURCE_STONECUTTER_MARKER]`）、禁止原始 `neoforge:composite`（`[MAIN_RESOURCE_NON_CANONICAL_LOADER]`）、禁止与节点 `src/main/resources` 重名路径（`[MAIN_RESOURCE_DUPLICATE_NODE_PATH]`）。
  - `minecraft/versions/*/src/{main,test}/java`：禁止 `//?`（`[VERSION_NODE_STONECUTTER_MARKER]`）、禁止定义 `src/bridge/`（`[VERSION_NODE_BRIDGE_OVERRIDE]`）。
  - `minecraft/src/bridge/java`：禁止资源目录（`[BRIDGE_FORBIDDEN_RESOURCES]`）、禁止与 `src/main` 或节点重名（`[BRIDGE_DUPLICATE_PATH]`）、禁止测试类（`[BRIDGE_FORBIDDEN_TEST]`）、禁止落入或导入业务包与 `gregtech/compat/`（`[BRIDGE_FORBIDDEN_PACKAGE]`、`[BRIDGE_FORBIDDEN_IMPORT]`）、禁止引用 `gregtech.platform.{forge,neoforge}`（`[SHARED_PLATFORM_REF]`）。
  - `api/minecraft/src/{main,test}/java`：禁止 `//?`（`[API_MINECRAFT_STONECUTTER_MARKER]`）、禁止 `net.minecraftforge.*` / `net.neoforged.*` 导入（`[API_MINECRAFT_FORBIDDEN_LOADER_IMPORT]`）、禁止引用 `gregtech.platform.{forge,neoforge}`（`[SHARED_PLATFORM_REF]`）。
