# 共享门面

共享门面是共享代码与节点实现之间的版本中立契约。

## 职责

共享门面是共享代码使用的版本中立 API，也是两个节点实现共同遵守的契约。共享代码通过门面使用加载器/版本能力，不直接 import 节点类；差异处理方式见[跨版本指南](../../versions.md)的“区分与归属”。

## 代码位置

共享门面与共享薄基类位于共享输入，不单独成层目录：

| 门面 | 所在包 | 职责 | 吸收的差异 |
| --- | --- | --- | --- |
| `Mc` / `LoaderHooks` | `platform` | 注册表查询、日志、模组加载与加载器事件钩子 | 注册表 API、日志 API、`ForgeEventFactory`/`ForgeHooks` ↔ `EventHooks` |
| `GTToolHelper` | `engine.tool` | 工具谓词、耐久、采集规则 | NBT 与数据组件、电动工具类型 |
| `StackCompat` / `StackData` / `NbtCompat` / `HandlerNbt` | `engine.stack` | 物品/流体身份比较、自定义数据与栈/`ItemStackHandler` NBT | 数据组件、流体能力、provider 签名与序列化形状 |
| `RegistryContext` / `EnchantmentCompat` | `engine.stack` | 无 level 注册表上下文解析与跨版本附魔查询/操作 | `EffectiveSide`/`ServerLifecycleHooks`、动态附魔注册表与 `DataComponents.ENCHANTMENTS` |
| `FluidCompat` | `engine.fluid` | 流体栈复制/比对、水瓶/桶流体与音效、缓冲编解码 | `FluidStack` 组件/NBT、`PotionUtils` ↔ `PotionContents`、桶属性与流编解码 |
| `ContentRegistrar` / `SpecialOreBlocks` | `content.registry` | 加载器中立注册视图与节点特殊矿石集合查询 | 注册 API、BE 注册表归属、`GTSpecialOreBlocks` ↔ `GTIconSetBlocks` |
| `GTEngines` / `GTBasicMachines` / `GTBurningBoxes` / `GTSmeltery` / `GTHoppers` | `content.registry` | 机器、燃烧箱、熔炉与 hopper 家族目录 | 注册归属、holder 类型 |
| `CraftingGridView` / `CraftingRecipeCompat` / `GeneratedCraftingSink` | `content.recipe` | 合成网格只读视图、配方序列化/去重与生成配方输出汇 | `CraftingContainer` ↔ `CraftingInput`、`RecipeHolder`、Codec/`StreamCodec` |
| `BakedModelMap` / `ClientModelEvents` / `ClientPackFacade` | `client` | 模型 map/事件注册与资源包/geometry loader 构造 | `ModelResourceLocation`、missing 哨兵、Pack 与 loader key |

表中是代表入口；完整判断标准见[Stonecutter 设计](../../stonecutter/design.md#判断准则)，完整门面与薄基类清单见[共享门面](../../stonecutter/design.md#共享门面)。`CoverStackData` 已收敛在 `StackData` / `NbtCompat` 之上，内部不再保留 `//?`。

共享 BE 类型通过 `ContentRegistrar.blockEntity` 排队；节点专属 BE 类型留在节点类。

`Mc` 是平台 shim；共享代码使用其 `logger()` 和物品/方块/流体注册表辅助方法。

`GTBlocks`/`GTItems` 是共享输入中的原生注册表，公开字段带加载器类型；共享代码可直接读取，新增代码优先通过 `ContentRegistrar`。

## 设计准则

- 新增门面与薄基类的公开签名只出现版本中立类型，不得向业务层泄漏 1.20.1 / 1.21.1 已分裂的类型（如 `RecipeHolder`、`CraftingInput`、`ItemInteractionResult`、`RegistryFriendlyByteBuf` 及加载器事件类型）；`GTBlocks`/`GTItems` 是已知例外。
- 同名方法在两个版本必须同义；语义不同就改名，或在调用点显式选择。
- 不写纯转发：门面方法必须做适配或有明确契约。
- 新增门面必须有调用点；没有调用点的门面不构成新代码的边界。
- 不维护第二套业务规则；需要核心规则时调用 core/共享 Minecraft 层。
- 需要外部可调用桥接时，使用 `api.addon.platform` 契约及 `engine.addon` 绑定，不扩张门面职责。

## 验收

- 契约测试覆盖版本中立行为。
- 双平台编译通过；新增门面的公开签名无加载器类型（`GTBlocks`/`GTItems` 例外）。
- 同名方法的输入/输出语义一致；调用点覆盖。
- 新增门面应补契约测试；没有测试覆盖时需说明原因。

## 自动化测试范围

- API 契约 JUnit：`api/minecraft/src/test`（`:api-platform`）。
- 共享规则 JUnit：`core/src/test`、`api/common/src/test`。
- 共享 GameTest：`minecraft/src/test`，通过 `runGameTestServer` 运行。
- 现有覆盖：`minecraft/src/test` 的 GameTest 与 `api/minecraft/src/test` 的 addon API JUnit；门面契约测试为待补。
- 应覆盖：版本中立行为、同名方法语义、输入/输出契约、序列化往返。
- 门槛：新增门面必须有契约测试；涉及注册/能力/数据组件的门面补对应节点 GameTest。
