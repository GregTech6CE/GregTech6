# NeoForge 实现（参考）

NeoForge 节点是当前参考实现，Forge 对齐此行为。

## 代码位置

- 节点源：`minecraft/versions/1.21.1-neoforge/src/main/java`
- 平台包：`gregtech.platform.neoforge.*`
- 节点包：`content`、`engine`、`mixin`、`compat.{jade,jei,emi,kubejs}`。纯 NeoForge 节点实现归入 `gregtech.platform.neoforge.*`；节点侧同名包只放共享引用异构实现、版本分离 Mixin 与第三方版本协议桥，共享业务仍在共享输入。

| 包/入口 | 职责 |
| --- | --- |
| `platform.neoforge` | `GregTechNeoForge` 生命周期入口，通过 `ModBus.of(modEventBus)` 启动 `GregTechBootstrap` |
| `platform.neoforge.fluid` | 物品流体能力注册（`FluidCapabilities`，在 `RegisterCapabilitiesEvent` 中为便携罐、药水瓶及实现共享薄基类 `createFluidHandler` 的 `WoodenBucketItem`、`CreativeFluidTankBlockItem`、`PortableFluidContainerItem` 绑定原生流体能力） |
| `platform.neoforge.registry` | `NeoContent` 实现 `PlatformBootstrap`（`bind()` 绑定 `PacketTransport` 与 `ConfigSpecBridge` 配置规格；`submit(ModBus)` 挂接附魔效果类型、`GTFluidComponents`、`MachinePayloads.register` 与经 `GTBlockEntities.allTypes()` 统一的 `GTBlockEntity` 块能力及 `FluidCapabilities` 注册）与 1.21.1 旧存档别名迁移（`RetiredStoneAliases`、`LegacyWaterAliases`、`LegacyWoodAliases`） |
| `platform.neoforge.enchantment` | `GTEnchantmentEffectTypes` 等附魔效果类型 |
| `platform.neoforge.recipe` | `NeoForgePotionBrewing`（1.21.1 酿造配方接入）与 1.21.1 `OriginalCraftingJson` 数据包输出 |
| `platform.neoforge.network` | `MachinePayloads` 注册 NeoForge `CustomPacketPayload` 与 `StreamCodec`，并通过 `MachinePayloads.transport()` 实现共享 `PacketTransport` SPI |
| `platform.neoforge.client` | `NeoForgeClientBootstrap`、`NeoForgeClientGameEvents`、`NeoForgePotionBrewingClient` 等客户端原生入口（接入 `ClientPackFacade` 等） |
| `platform.neoforge.tool` | `PoweredToolHarvestEvents`（电动/口袋工具挖掘事件适配） |
| `content` | 共享引用节点契约：`content.recipe.CraftingDatapackTarget`（将共享 `GeneratedCraftingSink` 桥接到 `OriginalCraftingJson`）、`content.recipe.CraftingFormPosition` 与 `content.registry.GTFluidComponents` |
| `engine.fluid` | 双节点 0-`//?` 同构 ABI 的 `FluidKey`（1.21.1 封装 `DataComponentPatch` 元数据，供共享 `FluidAmount` 复用） |
| `mixin` | NeoForge 专属与版本分离 Mixin（含储罐延后掉落、表单配方放置、气体浸没、Polymorph 适配与 `GTOptimizationMixinPlugin`，0 `//?`） |
| `compat.{jade,jei,emi,kubejs}` | 1.21.1 第三方模组薄协议桥（`JadeCompatIds`/`JadeBridge`、`JeiBridge`/`AdvancedCraftingTransferInfo`/`ToolCraftingDisplay`、`EmiBridge`/`EmiWidgetInputEvents` 及 KubeJS 2101 接入，0 `//?`） |

共享门面契约见[共享门面](facade.md)；表中是代表入口，完整包列表以源码为准。方块实体块能力统一由共享薄基类 `GTBlockEntity` 声明式托管并经 `NeoContent.capabilities` 批量绑定，节点侧不再保留逐家族方块实体能力注册类。工具判定与损耗统一走 `GTToolHelper`（经 `ToolDamage`/`ToolAttributeCompat`/`ShearableCompat`），节点侧不再保留转发层；共享输入不得直接引用节点类，按[跨版本指南](../../versions.md)的“核心要求”处理。

覆盖板的侧向能力过滤由共享薄基类 `GTBlockEntity#resolveItemCapability` / `resolveFluidCapability` 直接调用 `GTBlockEntity.SidedAccess` 完成（仅过滤宿主指定方向的物品与流体能力，无方向查询与能量能力原样返回），不再依赖 `BlockCapability` 全局 Mixin。若第三方模组绕过 `GTBlockEntity` 直接向已有 GT 方块注册独立 `RegisterCapabilitiesEvent` provider，其行为遵循 NeoForge 原生 provider 顺序。回退覆盖板由 `CoveredBlockEntity#loadAttachments` 恢复。

附属传感器由共享的 `gregtech.content.registry.AddonSensorRegistration` 排入机器家族的注册顺序。

## 设计准则

- 直接调用 NeoForge API：注册、capability、事件、数据组件、网络。
- 实现共享门面的契约；不把 NeoForge 类型放进共享门面的公开签名。
- 作为参考实现：行为、注册 ID、capability 方向、序列化格式以 NeoForge 为准。
- 不复制共享业务规则；需要规则时调用 core/共享 Minecraft 层。
- 节点专属行为需记录，便于 Forge 对齐。

## 验收

- 参考场景通过（GameTest 或等价验证）。
- 注册 ID、capability 方向、模拟/实际资源转移、序列化、生命周期时机、客户端/专用服务端隔离逐项检查。
- 共享门面契约以 NeoForge 行为作为基准；长期平台级取舍与差异记录到[跨平台决策与差异](../../../decisions/platform/README.md)。
- 发行产物、数据生成与版本资源路径按[组装检查](../../../development/validation/checks/assemble.md)与[资源指南](../../resources.md)检查；版本元数据与 Mixin 配置按节点检查。
- 只验证 NeoForge 时，明确写出 Forge 未覆盖。

## 自动化测试范围

- 共享 JUnit/GameTest 见[共享门面](facade.md#自动化测试范围)。
- [节点 GameTest](../../../../minecraft/versions/1.21.1-neoforge/src/test/java/gregtech/gametest) 覆盖物品组件、旧物品栈和方块迁移，以及结构布局同步。
- `CoverProviderTests` 验证 1.21.1 原生能力注册路径下管道封闭覆盖板能阻止已缓存的侧向物品与流体能力访问、无方向查询不受影响且已移除宿主返回空；还检查创造模式选取方块时，回退覆盖板留在世界存档中，不复制到物品上。
- `StructureLayoutSyncTests` 用 NeoForge 模拟连接统计服务端发出的布局包。玩家登录时发送一次，绑定标签时不发包，重载同步时再发送一次。该用例还检查形态裁决是必需通道，且登录、重载时都先于原版游戏阶段的配方和标签包发送。该测试不覆盖真实客户端收包或 Forge 的网络通道。
- 应覆盖：注册存在性、capability 方向、方块实体 tick、传输、序列化、客户端初始化隔离。
- 门槛：参考场景通过；新增平台能力补对应 GameTest 或说明无法自动化的原因。
