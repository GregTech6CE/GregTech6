# Stonecutter 跨版本维护

GT6CE 在同一仓库内维护 `1.20.1-forge` 与 `1.21.1-neoforge` 两个平台节点，通过 Stonecutter 处理共享输入中的条件编译。本目录收敛为两份活文档，分别承担裁决方针与四层架构/写法规范；本地静态审计脚本的扫描口径与用法维护在工具目录 [`tools/stonecutter/README.md`](../../../tools/stonecutter/README.md)。

## 定位与阅读路径

| 文档 | 定位 | 适用场景 |
| --- | --- | --- |
| [跨版本维护总览与裁决原则](README.md) | 入口、跨版本裁决顺序、统一目标与保留 `//?` 门槛 | 判断版本分叉该以哪一侧为准、能否保留 `//?` 或节点实现 |
| [四层结构、门面与语法生成](design.md) | 四层归属与 `:minecraft` 三目录隔离、共享门面与薄基类清单、`GTBlockEntity` 能力托管、`Provider` 基础、`//?` 语法、增量生成、边界守卫与方案 A 永久地板 | 新增或迁移跨版本代码、编写 `//?` 分支、核对 `vcsVersion`/`active` |
| [Stonecutter 静态审计工具](../../../tools/stonecutter/README.md) | 二维归因矩阵、源根分层统计、14 项硬违规与确定性反模式清单、本地运行与单元测试命令（工具文档） | 改动前/后对共享源码做闭环与反模式审计 |

## 跨版本裁决原则

当共享输入与两个节点（`1.20.1-forge`、`1.21.1-neoforge`）出现分叉（`//?` 分支、节点包装类、重复注册、同名异义实现或初始化顺序差异）时，按以下权威顺序裁决：

1. [`docs/decisions/parity/`](../../decisions/parity/README.md) 中已审阅的 parity 声明；
2. 原版 GT6 [`PARITY_TARGET`](../../decisions/parity/README.md#上游参照基线) 实现；
3. `1.21.1-neoforge` 实现（当前主要 playtest 参考与实现基线）；
4. `1.20.1-forge` 实现（编译与测试门禁，不单独作为行为基准，按上报修复）。

仓库早期经历 1.7.10 → 1.20 → 1.21 迁移，未经 parity 文档、原版 GT6 或下述例外条款背书的遗留分叉默认按待清理处理。

## 统一目标与保留 `//?` 的四条门槛

- **单一共享路径**：每个内容家族只保留一条共享注册/访问路径，不跨节点维护第二套目录或运行时注入链路。
- **三目录隔离与落点**：`:minecraft` 内按共享业务（`minecraft/src/main/java`，`1,449` 个 Java 文件已达成严格 0 `//?` 并物理脱离 Stonecutter 预处理，由 `minecraft/build.gradle` 直接挂入 `sourceSets.main.java`，`compileJava` 仅依赖 `stonecutterGenerateBridge` 而不依赖 `stonecutterGenerate`；仅 `minecraft/src/main/resources` 仍经 Stonecutter 处理 `forge:composite` ↔ `neoforge:composite` JSON 替换，`minecraft/src/test` 仍走 `stonecutterGenerateTest`）、共享门面/薄基类/能力接口与根类桥接 Mixin（`minecraft/src/bridge/java`，集中承接 `//?`）与版本节点（`minecraft/versions/<node>/src/`，严禁 `//?`）隔离；纯领域层（`api/common`、`core`）同样严禁 `//?`。41 个共享门面与桥接适配器、28 个共享薄基类、3 个 0-`//?` 能力接口（`TooltipItem`、`TooltipBlock`、`InteractableBlock`）与 4 个单一职责根类桥接 Mixin（`ItemHooksMixin`、`BlockItemHooksMixin`、`BlockHooksMixin`、`BlockBehaviourHooksMixin`），共 76 个文件已落位在 `minecraft/src/bridge/java`（保持原 `gregtech.*` 包路径）：高频跨父类横切钩子（`appendTooltip`、`useBlock`）由根类 Mixin 单点分发，低频或特定子类钩子保留在薄基类以维持编译期 `@Override` 检查；能量、物品与流体传输已在业务层隔离为版本中立接口与值类型（`GTEnergyStorage`、`GTItemHandler`/`GTItemHandlerModifiable`/`GTItemStackHandler`/`GTItemHandlers`/`GTItemSlot`、`FluidAmount`/`GTFluidHandler`/`GTFluidHandlerItem`/`GTFluidTank`/`FluidTankGT`，配合双节点 0-`//?` 同构 ABI 的 `FluidKey` 及 `src/bridge` 侧 `EnergyAdapters`/`ItemHandlerAdapters`/`FluidAdapters`/`FluidCompat`/`AddonPlatformAdapter`/`AddonRecipeMap`/`GTFluidHandlerItemStack`），`GTBlockEntity` 声明式能力托管与 `GTItem`/`GTBlockItem#createFluidHandler` 统一面向版本中立接口，`SmeltingCrucibleBlock#getDrops` 在双端统一无条件返回 `List.of(new ItemStack(this))`（与同族熔炼/机器方块一致）；含版本差异的共享 Mixin 与第三方兼容协议桥（`compat/{common,jade,jei,emi,kubejs}`）均已按版本节点隔离（0 `//?`），`src/bridge` 永久禁入 `gregtech/compat/`。构建期任务 `checkBridgeBoundaries`（`[MAIN_STONECUTTER_MARKER]`、`[MAIN_DUPLICATE_NODE_PATH]`）与审计脚本 `SHARED_MAIN_SC` 共同守卫 `minecraft/src/main/java` 保持 0 `//?`；`api/minecraft/src` 保留公开 `FluidStack` 签名不变（`24` 个文件，待清理为 `0`，仅余 `3` 处顶层导入地板）。
- **删除旧节点路径**：迁移到共享路径后必须删除 `1.20.1-forge` / `1.21.1-neoforge` 的旧节点实现，不只改调用点。
- **禁止过渡包装**：不为保留历史分叉新增纯转发层、静态谓词或节点包装类。
- **最小 `//?` 门槛**：仅当同时满足以下四条时，才允许在共享源码中保留最小 `//?` 分支：
  1. 差异来自加载器或 Minecraft 版本的平台 API 运行时行为（类型/签名、注册表、能力、网络、事件生命周期）；
  2. 无法通过现有共享门面或薄基类低成本吸收（若吸收需要新增跨版本谓词、静态列表或纯转发层，则保留最小分支）；
  3. 已排除自身注册顺序、初始化顺序、缓存、包装层或重复注册引入的伪差异；
  4. 分支语义清晰、结构完整、两侧等价，且通过双平台编译与验证。

**节点专属旧存档迁移例外**：仅对单一版本旧存档有意义的迁移类（如 Forge 侧 `MissingStoneMappings`、`OreBlockEntity`，NeoForge 侧 `RetiredStoneAliases`、`LegacyWaterAliases`、`LegacyWoodAliases`）留在对应节点目录并注明迁移范围，不强行搬入共享输入。

## 行为差异与代码差异的边界

- **行为差异**（相对于原版 GT6 的玩法、规则、数值或交互变更）：权威记录在 [`docs/decisions/parity/`](../../decisions/parity/README.md)，不在本目录重复维护。
- **代码结构与写法差异**（四层归属、门面契约、薄基类与 `//?` 语法）：权威记录在本目录两份文档及[平台边界](../packages/platforms.md)；本地静态审计工具的规则与命令见 [`tools/stonecutter/README.md`](../../../tools/stonecutter/README.md)。
