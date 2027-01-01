# Stonecutter 架构与选型

## 四层结构与源码根目录边界

```text
纯领域层（api/common + core；Java 17，0 //?，无 Minecraft/加载器依赖）
    ▲
共享业务层（minecraft/src/main/java；Java 17，0 //?，不经 Stonecutter 预处理）
    ▼
共享门面与薄基类（minecraft/src/bridge/java，统一位于 gregtech.bridge.*；经 Stonecutter 处理，唯一生产侧 //? 根）
    ▼
节点实现（minecraft/versions/<node>/src/main/java；单加载器原生编译，0 //?）
```

在 `:minecraft` 的同一个 `sourceSets.main` 编译单元内按源码根目录与包命名空间双层隔离：共享业务代码位于 `minecraft/src/main/java` 的 `gregtech.<领域>`，共享门面、薄基类与受限根类桥接 Mixin 统一收口于 `minecraft/src/bridge/java` 的独立包树 `gregtech.bridge.<子域>`（对应独立 Mixin 配置 `gregtech-bridge.mixins.json`），两节点专属实现位于 `minecraft/versions/<node>/src/main/java`。调用方向为 `共享业务层 → 共享门面/薄基类 → 节点实现`；两节点之间严格隔离。

| 源码根目录 | Stonecutter | `//?` | 业务逻辑 | 职责与边界 |
| --- | :---: | :---: | :---: | --- |
| `api/common/src/main/java`<br>`core/src/main/java` | 否 | 禁 | 允许 | 纯 Java 17 领域内核，零 Minecraft/加载器导入 |
| `minecraft/src/main/java` | 否 | 禁 | 允许 | 玩法、机器、渲染、事件编排、第三方业务数据与通用 Mixin；禁止声明 `gregtech.bridge.*` |
| `minecraft/src/bridge/java` | 是 | 允许 | 禁 | 统一归入 `gregtech.bridge.*` 的版本中立门面、适配器、纯签名薄基类与受限根类桥接 Mixin（`gregtech.bridge.mixin` + `gregtech-bridge.mixins.json`）；禁止放置非 `gregtech.bridge.*` 类或导入具体业务/`compat` 包 |
| `minecraft/versions/<node>/src/main/java` | 否 | 禁 | 禁 | 加载器入口、异构同名同接口实现（如 `FluidKey`）、版本分离 Mixin、`compat/` 协议桥与单节点旧存档迁移；禁止声明 `gregtech.bridge.*` |
| `api/minecraft/src/{main,test}/java` | 否 | 禁 | 禁 | 外部附属公开平台 SDK 与测试，零加载器导入与全限定引用，由 `:api-platform:<node>` 直接编译 |
| `minecraft/src/main/resources/` | 否 | 禁 | — | 共享资源直接进入 `processResources`；复合模型以 `forge:composite` 维护，NeoForge 构建期自动改写为 `neoforge:composite` |
| `minecraft/src/test/` | 是 | 允许 | — | 共享 JUnit 5 与 GameTest（含 `gregtech.bridge.*` 白盒/契约测试）；优先复用 `gregtech.bridge.*` 与测试门面 `gregtech.testcompat.*`（仅测辅助不进入生产 `src/bridge`），`//?` 保留给 `@GameTestHolder` 导入及加载器原生契约/一致性测试；单平台测试放 `versions/<node>/src/test/java`（`0 //?`） |

## 判断准则

- 两版本都需要且无平台/版本差异 → **共享业务层**（`minecraft/src/main/java`）。
- 两版本都需要，差异仅在局部 API 签名、数据格式或 `@Override` 形态 → **共享门面或薄基类**（`minecraft/src/bridge/java`）。
- 两版本都需要，但整类强绑定加载器/第三方大版本 API、底层机制异构或分支显著膨胀 → **节点同名同接口实现**（`minecraft/versions/<node>/src/main/java`）。
- 仅单一版本需要（含单节点旧存档迁移或单端兼容修复）→ **对应节点实现**。
- 共享代码需要 import 节点类 → **收进共享门面或绑定 SPI**。
- 节点类仅转发共享代码或属于重复副本 → **归并到共享层并删除旧节点路径**。

统一纪律：每个内容家族只保留一条共享注册与访问路径；收敛到共享层时同步删除旧实现；不新增纯转发过渡包装；MC、加载器与 Jade/JEI/EMI/KubeJS 同等作为外部兼容目标处理（无特权胶水区）；仅在存在真实运行时 API 差异且双侧语义等价时才在 `src/bridge` 写最小 `//?` 分支。

## 两个正交选型维度

### 接入形态（按优先级依次退守）

1. **静态/视图门面或自有值对象 + 适配器（组合优先）**：不需要成为原版子类时，优先使用静态门面（如 `Mc`、`NbtCompat`、`StackData`）或自有契约 + 边界适配器（如 `FluidAmount`、`GTFluidHandler`、`GTItemHandler`、`GTEnergyStorage`）。
2. **薄基类（继承，仅吸收签名）**：必须继承原版基类时，在 `src/bridge` 提供仅翻译 `@Override` 签名、构造参数与 `codec()` 的薄基类，不携带业务字段或持久化状态。
   - 不跨 Java 单继承树造万能基类（避免破坏 `ArrowItem` / `ArmorItem` / `BlockItem` 等原版子类层次）。
   - 构造器差异、父类切换、加载器扩展方法（`canSustainPlant`、`getCloneItemStack`、`getExpDrop`）与生命周期钩子留在薄基类，以保留编译期 `@Override` 校验。
3. **无状态根类桥接 Mixin（严格受限）**：仅用于“高频横跨多条原版继承树、跨大版本签名持续演进、且加载器事件无法无损替代”的原版根类钩子。
   - 限定为 `gregtech.bridge.{item,block}` 中的 3 个能力接口与 `gregtech.bridge.mixin` 中的 4 个单一职责 Mixin（独立注册于 `gregtech-bridge.mixins.json`）：`TooltipItem`（`ItemHooksMixin`、`BlockItemHooksMixin`）、`TooltipBlock`（`BlockHooksMixin`）、`InteractableBlock`（`BlockBehaviourHooksMixin`）。
   - 不以 `ItemTooltipEvent` 替代 `TooltipItem`/`TooltipBlock`：事件追加行位于附魔、属性与 `F3+H` 调试信息之后且绕开 `HideFlags`/`TooltipDisplay` 过滤，不符合 GT6 主体 tooltip 排版。
   - 禁止向低频或单继承树钩子扩张根类 Mixin（`onGetUseDuration`、`onPlayerWillDestroy`、`onIsPathfindable` 等留在薄基类）；原版中间子类若覆写方法且不调 `super`（如 `BlockItem#appendHoverText`、`LiquidBlock#isPathfindable`），根类 Mixin 会引发漏调或顺序错乱。

### 组织方式（`src/bridge` 单文件 vs `versions/<node>` 双文件）

- **单文件 `//?`（`src/bridge`）**：主体逻辑共享、仅局部签名/构造差异的门面、薄基类与小体量适配器。
- **双文件原生实现（`versions/<node>`，`0 //?`）**：加载器入口、第三方兼容协议桥（`compat/`）、版本分离 Mixin、异构值对象（`FluidKey`）、单节点旧存档迁移，以及分支密集且两侧实现高度独立的桥接类。

## 共享门面

门面公开签名只暴露版本中立类型，不得向业务层泄漏 `RecipeHolder`、`CraftingInput`、`ItemInteractionResult`、`RegistryFriendlyByteBuf` 或加载器事件/能力/流体类型（`GTBlocks`/`GTItems` 为既有例外）。完整稳定门面与薄基类目录见 [稳定契约白名单](stability-whitelist.md#二gt6ce-自维护稳定契约白名单)。

## 共享薄基类与根类能力桥接

`minecraft/src/bridge/java`（`gregtech.bridge.*`）中的薄基类与根类桥接 Mixin 仅提供稳定钩子与无状态分发，覆盖根类能力接口（`TooltipItem`、`TooltipBlock` 保持方块行先于方块物品行、`InteractableBlock`）以及方块、方块实体与存档、物品与实体、配方与流体、客户端与资源薄基类族（完整类目见白名单）。

## 方块实体声明式能力托管

- **声明钩子**：`GTBlockEntity` 子类按需覆写 `getItemCapability(@Nullable Direction)`（`GTItemHandler`）、`getFluidCapability(@Nullable Direction)`（`GTFluidHandler`）或 `getEnergyCapability(@Nullable Direction)`（`GTEnergyStorage`），默认返回 `null`；物品流体能力由 `GTItem#createFluidHandler` / `GTBlockItem#createFluidHandler`（`GTFluidHandlerItem`）声明。
- **双端托管机制**：1.20.1 由 `GTBlockEntity` 将 `getCapability`/`invalidateCaps`/`reviveCaps` 固化为 `public final` 并以 7 槽（6 向 + `null`）惰性缓存管理 `LazyOptional`；1.21.1 由 `NeoContent.capabilities` 遍历 `GTBlockEntities.allTypes()` 批量注册，经 `resolve{Item,Fluid,Energy}Capability`（`isRemoved()` 返回 `null`）分发。
- **侧向访问**：`CoveredBlockEntity` 实现 `GTBlockEntity.SidedAccess`，由 `filtersSide` 决定是否对该面的物品、流体能力调用 `filterItems`、`filterFluids`（无方向查询与能量能力原样返回）。Forge 在 `GTBlockEntity#getCapability` 内处理，NeoForge 在 `GTBlockEntity#resolveItemCapability` / `resolveFluidCapability` 内处理，双端均不依赖能力拦截 Mixin。
- **附件生命周期**：完整保存时，`GTBlockEntity` 在 `saveData` 后调用 `saveAttachments`。双端完整读取都经过 `loadDataAndAttachments`，默认依次执行 `loadData` 与 `loadAttachments`。机器将 `readMachine` 与 `loadAttachments` 放入同一次受保护的读档，完成后才重新发布端口；仅恢复宿主的 `loadData` 也受同一读档守卫约束。`CoveredBlockEntity` 负责回退覆盖板的持久化；仅同步宿主数据的 `saveEntityAdditional` 不写附件。NeoForge 将方块数据复制到物品时，由 `removeItemAttachments` 清除附件钩子写入的字段，保留宿主自身的数据。
- **运行时约束**：
  - 禁止在 `GTBlockEntity` 子类覆写的 `setBlockState` 中盲目全局失效能力（高频状态切换会击穿邻居缓存）；仅朝向或暴露面发生结构性变化时通知缓存。机器走 `refreshPortAccess()` 或 `PartContext.invalidatePorts()`，其他宿主可直接调用 `invalidateBlockCapabilities()` / `invalidateBlockCapability(side)`，外部统一调用 `Mc.invalidateCapabilities(level, pos)`。
  - 1.20.1 纯 JUnit（无 ModLauncher）触碰 `ForgeCapabilities.*` 会抛出 `CapabilityToken` 异常，单测应使用版本中立 `GT*` 接口。
  - `FluidCompat#writeFluid`/`readFluid` 声明 `FriendlyByteBuf`，1.21.1 运行时要求传入 `RegistryFriendlyByteBuf` 实例。
  - `GTItemStackHandler#getSlotLimit` 遵循平台原版堆叠上限（1.20.1 为 `64`，1.21.1 为 `99`）。
  - 节点兼容桥（`JeiBridge`/`EmiBridge`）与 `GTBlockItem#customItemRenderer` 访问 `Minecraft.getInstance()` 时必须隔离在独立 `private static final class Client` 嵌套类中，确保专用服务端安全。
