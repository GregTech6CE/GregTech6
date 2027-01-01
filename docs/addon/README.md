# Java 附属开发指南

本目录面向 Java 附属开发者，区分公共 API、平台 SDK 和直接依赖主模组的开发方式。仅需通过数据包、KubeJS 或资源包进行魔改时，见 [整合包与脚本扩展](../modpack/README.md)；主库内部 API 模块划分与验收见 [API 包职责](../architecture/packages/api.md)。

> **稳定性声明**：GT6CE 公共 API 尚未定型，`public` 不等价于长期二进制、源码或数据兼容承诺。单个类的方法签名、构造约束与异常语义以源码及 `-javadoc.jar` 为唯一事实源；本目录只维护 SDK 构建、生命周期、跨类契约与迁移记录。

导航：[机器接入选择](#机器接入选择) · [SDK 构建与依赖](#sdk-构建与依赖) · [身份、生命周期与 SPI](#身份生命周期与-spi) · [契约与边界](contracts.md) · [版本与迁移](migration.md)。

## 机器接入选择

| 需求 | 接入方式 | 实例与状态归谁 |
| --- | --- | --- |
| 标准加工、燃料发电、多方块变体 | [提交声明](contracts.md#机器与多方块)：公共库的 `AddonMachineContributor`；对机器已接收的输入，可用平台 SDK 的 `AddonRecipes` 补充动态匹配 | GT 注册和运行，复用内置盖板、菜单与结构预览；附属不写方块实体 |
| 独立玩法、跨模组桥接，或必须继承别的基类 | [只接协议](contracts.md#互操作与查询)：按需实现能源、热、控制、信号、传感器或管道接口 | 附属自行注册，维护 tick、库存、储罐、持久化、同步与加载器能力 |
| 需要 GT 宿主的重型特机 | [直接复用主库](contracts.md#直接复用主库)：用目标节点的[主模组开发包](#主模组开发包)继承 `MachineBlockEntity` | 附属持有真实组件并安排工作顺序，随主模组升级重新编译 |

## SDK 构建与依赖

公共 API 与游戏侧 API 作为独立 Gradle 子项目直接随本仓库维护：

- `api/common`（Gradle 项目 `:api`）：Java 17，运行时仅依赖 JDK，不含 Minecraft 或 Stonecutter 依赖。
- `api/minecraft`（Gradle 项目 `:api-platform:<node>`）：含 Minecraft 公共类型（无加载器导入与 `//?`），不经 Stonecutter 预处理，直接分别面向 Forge 1.20.1（Java 17）与 NeoForge 1.21.1（Java 21）编译，不依赖 `core` 或主模组实现。

在仓库根目录按目标平台构建（Windows 使用 `.\gradlew.bat`）：

```bash
./gradlew :api:check :api:assemble
./gradlew :minecraft:1.20.1-forge:addonSdk
./gradlew :minecraft:1.21.1-neoforge:addonSdk
```

| 产物坐标（版本号见 [api/common/build.gradle](../../api/common/build.gradle)） | 内容与输出位置 |
| --- | --- |
| `gregtech:gt6ce-api` | 公共协议、模型、声明与宿主服务接口；`api/common/build/libs/` |
| `gregtech:gt6ce-addon-sdk-1.20.1-forge` | Forge 1.20.1 游戏侧 API（Java 17，Mojang 映射）；对应节点 `build/addon-sdk/` |
| `gregtech:gt6ce-addon-sdk-1.21.1-neoforge` | NeoForge 1.21.1 游戏侧 API（Java 21）；对应节点 `build/addon-sdk/` |

以上为构建配置坐标，不表示已发布到公共 Maven 仓库。`addonSdk` 会同时产出公共库与目标平台 SDK 的 binary、sources 与 javadoc JAR（原始输出位于 `api/minecraft/versions/<node>/build/libs/`）；可使用 `:api:generatePomFileForApiPublication` 与 `:api-platform:<node>:generatePomFileForAddonApiPublication` 检查 POM 元数据。

消费约束：

- 附属通过 Maven 消费时必须声明为 `compileOnly`；本地文件引入时须同时提供公共 API JAR 与目标平台 SDK JAR。
- 运行时由 GT6CE 主模组携带唯一一份 API 类，附属严禁 shadow / 重打包 API 类，也不能将 SDK JAR 放进 `mods/`。
- 两平台 SDK 不能互换；版本约束通过加载器依赖范围与配套 SDK 固定，不在运行时按版本号分支。

## 主模组开发包

[直接复用主库](contracts.md#直接复用主库)的附属需要与目标 MC、加载器和开发映射匹配的开发包。在仓库根目录按目标平台运行：

```bash
./gradlew :minecraft:1.20.1-forge:addonDevJar
./gradlew :minecraft:1.21.1-neoforge:addonDevJar
```

将对应的 `minecraft/versions/<node>/build/addon-dev/*-dev.jar` 复制到附属工程，例如：

```groovy
dependencies {
    compileOnly files('libs/gt6ce-dev.jar')
}
```

[开发包](../../gradle/addon-sdk.gradle)包含主库、core 和两层 API 的开发映射类，无需再添加 API 或 SDK JAR。它不含资源和模组注册元数据，不能放进 `mods/` 或打入附属。运行时安装匹配版本的 GT6CE 主模组，升级后重新编译附属。

## 身份、生命周期与 SPI

### 显式注册（`GregTechAddon`）

附属须在模组构造阶段调用 [GregTechAddons](../../api/common/src/main/java/gregtech/api/addon/GregTechAddons.java)`.register(...)` 注册 [GregTechAddon](../../api/common/src/main/java/gregtech/api/addon/GregTechAddon.java)（不是 `ServiceLoader` SPI）。`id()` 必须返回附属自身的 mod ID（不可使用 `gt6ce`、`gregtech6`、`minecraft`）。

- 生命周期为**单次**且不可重置：重复 ID、配方就绪后的迟注册、以及重复或外部调用宿主专用的 `dispatchRecipesReady` 均会直接失败。
- 回调异常会将生命周期置为 `FAILED`，已执行的其他附属不会回滚。
- `onRecipesReady` 在并行 common setup 的工作线程上执行。此时材料与物品已链接，可以查询目录或补充机器配方。修改非线程安全的原版状态时，请在附属自己的 `FMLCommonSetupEvent` 监听器中使用 `enqueueWork`。早期纯数据声明走下表 SPI。
- 回调可以查询 common setup 已登记的内置配方。原版蛋、GT 蛋、黏液球和黏胶的四条内置离心配方要到 `FMLLoadCompleteEvent.enqueueWork` 才登记。服务端数据包配方也在回调后应用。
- 附属先登记的配方可能使冲突的后续配方无法加入。多条可用配方在同一匹配组内共存时，机器优先选择显式优先级较高的配方，平手时先登记的优先。
- 回调返回后，GT 仍会检查机器输出的独占性、解析结构方块并校验多方块。这些检查失败仍会中止启动。

### `ServiceLoader` 扩展点

下列 7 个 SPI 通过附属 JAR 的 `META-INF/services/<全限定接口名>` 声明，实现类须返回匹配的 `addonId()`：

| SPI | 所在层 | 作用与收集时机 |
| --- | --- | --- |
| [AddonMaterialContributor](../../api/common/src/main/java/gregtech/api/addon/material/AddonMaterialContributor.java) | `:api` | 材料开放期提交材料、前缀、元数据和加工规则；`link()` 在内置材料链接后执行 |
| [AddonCrucibleContributor](../../api/common/src/main/java/gregtech/api/addon/recipe/AddonCrucibleContributor.java) | `:api` | 材料开放期收集坩埚反应与移除声明，链接后解析 |
| [AddonWorldgenContributor](../../api/common/src/main/java/gregtech/api/addon/worldgen/AddonWorldgenContributor.java) | `:api` | 材料开放期收集矿脉、小矿和基岩矿，链接后解析 |
| [AddonMachineContributor](../../api/common/src/main/java/gregtech/api/addon/machine/AddonMachineContributor.java) | `:api` | 材料就绪后、机器注册前提交配方表、配方机、燃料发电机、绑定的多方块布局、结构部件和管道声明 |
| [MachineTuningContributor](../../api/common/src/main/java/gregtech/api/addon/machine/MachineTuningContributor.java) | `:api` | 内置机器规格冻结前提交内置机器变体的显式参数覆盖 |
| [AddonFormContributor](../../api/minecraft/src/main/java/gregtech/api/addon/platform/AddonFormContributor.java) | SDK | 物品注册后、形态冻结前为已有物品[声明静态或动态身份](contracts.md#物品形态绑定) |
| [AddonSensorContributor](../../api/minecraft/src/main/java/gregtech/api/addon/platform/AddonSensorContributor.java) | SDK | 方块注册前声明自定义传感器种类 |

SPI provider 声明文件必须留在宿主或附属中，不可打进公共 API JAR。不得将客户端类型泄漏到公共 API 或服务端路径。

原行为机附属请先阅读[迁移说明](migration.md#1190-机器扩展迁移)。

## 参考实现与验证入口

主仓不维护独立的完整附属样例工程。以下用例分别验证声明、结构和公开控制契约，不能替代附属自身的注册与运行测试。

- 形态绑定与栈态查询见 [AddonFormBindingTests.java](../../minecraft/src/test/java/gregtech/gametest/AddonFormBindingTests.java)。
- 声明和布局见 [StructureApiTestAddon.java](../../minecraft/src/test/java/gregtech/gametest/StructureApiTestAddon.java)，按面提供机器控制的示例见 [MachineConsumerTest](../../api/minecraft/src/test/java/gregtech/api/contracts/MachineConsumerTest.java)。
- 附属开发与升级时，重点核对：SDK 平台与 Java 版本匹配、`META-INF/services/` 可加载且无重复、专用服务端不加载客户端类型、以及数据包重载与区块卸载下的行为一致性。
- 主库内修改 API 或 SDK 后的检查命令见 [API 契约检查](../development/validation/checks/api-contracts.md) 与 [验证与验收](../development/validation/README.md)。
