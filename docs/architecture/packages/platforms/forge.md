# Forge 实现（对齐 NeoForge）

Forge 节点对齐 NeoForge 参考实现，以 NeoForge 行为定义共享门面；保留偏差时须记录并验证。

## 代码位置

- 节点源：`minecraft/versions/1.20.1-forge/src/main/java`
- 平台包：`gregtech.platform.forge.*`
- 节点包：`bootstrap`、`content`、`engine`、`client`、`network`、`event`、`mixin`、`compat.{common,jade,jei,emi,kubejs}`。节点侧同名包只放加载器/三方版本协议桥与专属入口，共享业务仍在共享输入。

| 包/入口 | 职责 | 对应 NeoForge 入口 |
| --- | --- | --- |
| `GregTech.java` | Forge 模组入口，通过 `ModBus.of(context.getModEventBus())` 启动 `GregTechBootstrap` | `platform.neoforge.GregTechNeoForge` |
| `platform.forge.ForgeContent` | Forge 内容注册与平台绑定适配：`bind()` 绑定 `GTPackets`、`SpecialOreBlocks.bind(GTIconSetBlocks::all)` 与 `ConfigSpecBridge` 配置规格；`remainingBlocks()` 注册旧存档迁移 `OreBlockEntity.register`；`submit(ModBus)` 挂接节点注册与完成事件 | `platform.neoforge.registry.NeoContent` |
| `platform.forge.transport` | Forge 原生物品流体能力接入（`PortableTankCapabilities`、`PotionBottleCapabilities`） | `platform.neoforge.fluid`（`FluidCapabilities`） |
| `bootstrap` | Forge 生命周期与注册入口：`FluidBootstrap`（复用 `GTFlowingFluid` / `FluidTypeBridge`）与 `ToolBootstrap`（经 `GTCustomIngredient.registerAllForge` 注册自定义成分及配方序列化器） | `platform.neoforge.fluid.FluidRegistries`、`content.recipe.NeoRecipeSerializers` |
| `content` | 内容物化与节点补充，含 1.20.1 单节点旧存档迁移 `content.blockentity.OreBlockEntity`（由 `ForgeContent.remainingBlocks` 经 `OreBlockEntity.register` 注册）、`content.recipe.CraftingDatapackTarget`（1.20.1 占位实现，拒绝数据包 JSON 写出）与 `ForgePotionBrewing` | NeoForge 节点 `content`（`NeoRecipeSerializers`、`CraftingDatapackTarget`） |
| `engine` | 执行机制的节点补充：双节点 0-`//?` 同构 ABI 的 `engine.fluid.FluidKey`（1.20.1 封装 Forge NBT 标签，供共享 `FluidAmount` 复用）与 `engine.machine.crucible.CrucibleContentsNbt` | NeoForge 节点 `engine`（`engine.fluid.FluidKey`） |
| `client` | 客户端渲染、模型、事件（`ForgeClientBootstrap` 接入 `ClientPackFacade` 等） | NeoForge 节点 `client`（`NeoForgeClientBootstrap`） |
| `network` | `GTPackets` 注册 Forge `SimpleChannel`（`main` 与 `ore_generation`）并通过 `PacketTransport.bind(...)` 绑定共享同步包传输实现 | NeoForge 节点 `network`（`MachinePayloads`） |
| `event` | Forge 事件接入与单节点旧存档映射迁移（如 `MissingStoneMappings`） | `platform.neoforge.registry` 中的旧别名迁移与共享 `EventBusBridge` |
| `mixin` | Forge 专属与版本分离 Mixin（含覆盖板、表单配方放置、气体浸没、Polymorph 适配、`GTOptimizationMixinPlugin` 及 3 个 1.20.1 联机帧长/登录注册表上限保护 Mixin；若检测到 `packetfixer`/`xlpackets` 自动让位） | NeoForge 节点 `mixin` |
| `compat.{common,jade,jei,emi,kubejs}` | 1.20.1 第三方模组与兼容数据包薄协议桥（`CompatCommonBridge`、`JadeCompatIds`/`JadeBridge`、`JeiBridge`/`AdvancedCraftingTransferInfo`/`ToolCraftingDisplay`、`EmiBridge`/`EmiWidgetInputEvents` 及 KubeJS 2001 接入，0 `//?`） | NeoForge 节点 `compat.{common,jade,jei,emi,kubejs}` |

表中只表示职责对应，不表示文件一一对应。Forge 的原生实现还分布在节点其他包，见[平台边界](../platforms.md)。

## 设计准则

- 对齐 NeoForge 的共享门面契约、注册 ID、capability 方向、序列化格式和生命周期时机。
- 使用 Forge API 实现，不复制共享业务规则。
- 偏差必须写明原因、影响范围和验证方式；不能用 Forge 行为反向定义共享契约。
- 共享代码不能无条件使用只在 Java 21 可用的特性；Forge 节点使用 Java 17。

## 验收

- 与 NeoForge 相同场景通过（GameTest 或等价验证）；行为差异有记录、有对应验证。
- 注册 ID、capability 方向、模拟/实际资源转移、序列化、生命周期时机、客户端/专用服务端隔离逐项检查。
- 数据包路径按 1.20.1 检查，不能与 1.21.1 互拷。
- 发行产物、数据生成与版本资源路径按[组装检查](../../../development/validation/checks/assemble.md)与[资源指南](../../resources.md)检查；版本元数据与 Mixin 配置按节点检查。
- 只验证 Forge 时，明确写出 NeoForge 未覆盖。

## 自动化测试范围

- 共享 JUnit/GameTest 见[共享门面](facade.md#自动化测试范围)。
- 现有覆盖：共享 JUnit 5、共享 GameTest 与 addon API JUnit；节点专属测试为待补。
- 节点 GameTest：`minecraft/versions/1.20.1-forge/src/test` 当前无节点专属测试文件（目录未纳入版本控制）；仅在加载器 API 差异需要时补充。
- 应覆盖：与 NeoForge 参考场景相同；无法运行同一场景时，写明原因并补等价检查。
- 门槛：对齐场景通过；偏差有记录；新增平台能力补对应 GameTest 或说明无法自动化的原因。
