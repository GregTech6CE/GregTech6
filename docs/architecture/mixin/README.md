# Mixin 准入、编写规范与兼容治理

本目录是 GT6CE 全部 Mixin（含 `minecraft/src/main/java/gregtech/mixin`、`minecraft/src/bridge/java/gregtech/bridge/mixin`、`minecraft/versions/<node>/src/main/java/gregtech/mixin` 与 4 份 `*.mixins.json`）的**单一权威规范**，统一约定准入阶梯、外部模组特例边界、MixinExtras 使用规范、冲突避让机制与白名单清退流程。

按需阅读：[准入阶梯](#一准入阶梯0-mixin-优先) · [按目标域划分的准入原则](#二按目标域划分的准入原则) · [注入器红线与 MixinExtras 规范](#三注入器红线与-mixinextras-使用规范) · [命名优先级与插件门控](#四命名优先级require-与插件门控) · [白名单棘轮与验收](#五白名单棘轮与验收) · [存量与特例白名单台账](whitelist.md)。

---

## 一、准入阶梯（0-Mixin 优先）

向仓库引入任何新的 Mixin 前，必须自上而下依次论证更低侵入度的替代方案确实不可行：

1. **优先级 0 — 0-Mixin（首选）**：
   - 使用 Forge / NeoForge 原生事件（例如 1.21.1 的 `BlockDropsEvent`、`LivingDamageEvent`、`RegisterCapabilitiesEvent`）、能力/数据组件、标准标签、数据包条件（`ICondition`）、公开 API 或 GT6CE 自有子类覆写（如 `GTBlockEntity`、自定义 `Block` / `Item` / `Entity`）。
   - 凡仅影响 GT6CE 自身方块、物品、流体或实体的逻辑，原则上不得用全局 Mixin 拦截原版父类。
2. **优先级 1 — 非排他 Mixin（受控允许）**：
   - 仅当原版或加载器确无可用事件/钩子时，允许使用 **MixinExtras 非排他注入器**（`@ModifyExpressionValue`、`@ModifyReturnValue`、`@WrapWithCondition`、`@WrapOperation`、`@WrapMethod`）或非破坏式 `@Inject`（非无条件 `HEAD cancel`）。
3. **优先级 2 — 白名单例外（严格审批）**：
   - 任何排他注入器、针对外部模组类的 `@Pseudo` 注入或无条件 `HEAD cancel`，均不得直接新增；确属刚需且无替代方案的，须经专项 PR 论证并在[白名单台账](whitelist.md)登记理由、降级行为与退场条件。

---

## 二、按目标域划分的准入原则

### 1. 原版与加载器热点类

- **最小范围守卫**：注入体首行必须快速判断是否命中 GT6CE 对象或配置条件；未命中时零副作用原样返回或透传 `original.call(...)`。
- **不破坏通用契约**：严禁全局修改非 GT 对象的通用语义（例如修改全部物品的 `CraftingInput#equals/hashCode`、在 `setCurrentCartSpeedCapOnRail` 中全局绕过所有模组矿车的 `getMaxCartSpeedOnRail()` 限速、在 `BlockStateBase#getCollisionShape` 等高频只读查询里调用 `Level#getBlockEntity` 引发递归或区块加载）。
- **禁止无条件 `HEAD cancel`**：不得在无模组避让与配置开关的前提下，于原版共享方法 `HEAD` 无条件取消后续执行（否则会截断排在后面的其他模组注入）。

### 2. 核心生态查看器与工具（EMI / JEI / Jade / GuideME / KubeJS）

- **默认基线（对齐[设计方针](../../decisions/policies.md)与[跨模组兼容与联动](../../integration/README.md)）**：原则上**零 Mixin、零内部实现类反射、仅消费公开 API**，常规能力缺口优先通过提升双端清单中的最低支持版本下界或调整 GT6CE 自身数据结构解决。
- **受控例外硬条件（缺一不可，且须经专项 PR 评审）**：仅当上游公开 API 明确缺失且已核实无纯 API 替代路径时，允许极少量展示/只读层特例，并同时满足：
  1. 标注 `@Pseudo`、`@Mixin(targets = "...", remap = false)`；
  2. 全部注入显式声明 `require = 0, remap = false`，且禁止使用 `@Overwrite` / `@Redirect` / `@ModifyConstant` / `@ModifyArgs`；
  3. 在双节点 `GTOptimizationMixinPlugin#shouldApplyMixin` 中按目标 `modId` 条件门控，未安装目标模组时不触发任何类加载；
  4. 具备静默或限流告警降级路径（关键特例另配客户端/通用配置逃生开关），目标签名变更或反射异常绝不导致启动或重载崩溃；
  5. 登记至[白名单台账](whitelist.md)并记录上游追踪议题与退场条件。
- 当前唯一已批复的 EMI 焦点特例 `EmiFocusHookMixin` 的详细设计、六项护栏与边界约束见[动态配方查看器框架](../dynamic-recipe-viewers.md#5-emifocushookmixin-受控治理边界)，本文不重复维护；其余存量核心工具特例（如 `JadeOreHarvestToolMixin`）统一登记于[白名单台账 B 类](whitelist.md#二b-类第三方模组-pseudo-mixin-特例台账)。

### 3. 第三方软兼容模组（Polymorph / REMI 等）

- 仅允许低成本、零清单依赖的软修补，须遵守与上节相同的五项安全护栏：`@Pseudo`、`remap = false`、`require = 0`、`GTOptimizationMixinPlugin` 按 `modId` 门控、非排他注入。
- **反射/调用异常必须降级**：对第三方内部方法进行反射调用时，捕获 `ReflectiveOperationException` / `LinkageError` 后记录一次性限流告警并原样放行，**严禁向上抛出 `IllegalStateException` 等未捕获异常**导致配方/EMI 重载失败。
- 同步在[白名单台账](whitelist.md)与[现行运行期兼容与联动台账](../../integration/runtime-compat.md)登记。

### 4. 可选性能与底层优化类 Mixin

- 适用于 `GTStateTransitionsMixin`、`SuffixArrayMixin`、1.20.1 联机包长上限 Mixin 等面向性能或联机上限的改造。
- **让权给专用优化模组**：当整合包已安装同领域专用优化模组（如 `ferritecore`、`packetfixer`、`xlpackets`、`jecharacters`、`modernfix` 等）时，应在 `GTOptimizationMixinPlugin` 中自动退让，由专用模组接管；同时尽量提供独立配置开关供整合包按需关闭。
- **不主动收窄上限**：涉及协议/缓冲区上限放宽的 Mixin 不得强行覆盖其他模组设定的更大上限。

### 5. 跨版本桥接 Mixin（`bridge.mixin`）

- 位于 `minecraft/src/bridge/java/gregtech/bridge/mixin/` 与 `gregtech-bridge.mixins.json`，仅用于承接 Stonecutter 共享基类桥接钩子（如 `BlockBehaviourHooksMixin`、`BlockHooksMixin`、`BlockItemHooksMixin`、`ItemHooksMixin`）。
- 仅允许作用于 GT6CE 自有接口/基类派发，不得混入领域业务逻辑，同步遵守 [Stonecutter 跨版本维护](../stonecutter/README.md)。

---

## 三、注入器红线与 MixinExtras 使用规范

### 1. 四项禁令（禁止新增）

除非经专项评审并显式登记到[白名单台账](whitelist.md)，**禁止新增**：

- `@Overwrite`（破坏整个目标方法，与所有其他模组互斥）
- `@Redirect`（抹除原调用指令，两模组指向同一调用点必启动崩溃）
- `@ModifyConstant`（排他篡改常量指令，极易与优化/网络模组冲突）
- `@ModifyArgs`（排他参数重写）

同步禁止：
- `LocalCapture.CAPTURE_FAILHARD`（局部表被他模组增减变量即崩溃；改用 `@Local`）
- 在目标类添加 `@Unique` 实例字段用于在同方法两个 `@Inject` 间传值（多线程/递归重入污染；改用 `@Share`）

### 2. MixinExtras 场景选型与透传纪律

| 场景 | 首选注解 | 说明与纪律 |
| --- | --- | --- |
| 修改某次调用、字段读取或常量的**返回值** | `@ModifyExpressionValue` | 不删改原指令，可与任意数量模组叠加；优先替代单返回值 `@Redirect` 与 `@ModifyConstant` |
| 修改目标方法最终**返回值** | `@ModifyReturnValue` | 替代 `@Inject(RETURN)` + `cir.setReturnValue(...)` |
| 按条件**跳过**一次 `void` 调用或字段赋值 | `@WrapWithCondition` | 替代“条件拦截 `void` 调用”类 `@Redirect` |
| 修改参数、决定是否执行、修改返回值或包裹 `try-catch` | `@WrapOperation` | 形成洋葱调用链；**未命中 GT 条件时必须调用 `original.call(...)` 透传** |
| 整体包裹目标方法（含异常捕获/上下文切换） | `@WrapMethod` | 替代 `@Overwrite` 或 `HEAD` + `RETURN` 成对 `@Inject` |
| 读取局部变量 / 同方法跨注入点传值 | `@Local` / `@Share` | 替代 `LocalCapture` 与临时 `@Unique` 字段 |

### 3. 双端依赖与引导规范

> [!NOTE]
> 以下为 MixinExtras 接入后的双端统一依赖约定（规划态，随 [#697](https://github.com/GregTech6CE/GregTech6/issues/697) 推进落地；接入前存量排他注入统一冻结于[白名单台账](whitelist.md)）。

- **版本基线**：双端共享代码仅使用 **`0.5.3`** 已有稳定 API（`@WrapOperation`、`@ModifyExpressionValue`、`@ModifyReturnValue`、`@WrapWithCondition`、`@WrapMethod`、`@Local`、`@Share`），并在 `*.mixins.json` 声明：
  ```json
  "mixinextras": {
    "minVersion": "0.5.0"
  }
  ```
- **`1.21.1-neoforge`**：NeoForge 20.2.84+ 已原生内置 MixinExtras（`21.1` 为 `0.5.3+`），**不额外打入 Jar-in-Jar**。
- **`1.20.1-forge`（ModDevGradle `legacyforge`）**：编译与注解处理期引入 `io.github.llamalad7:mixinextras-common:0.5.3`，运行与发布期经标准 Jar-in-Jar 嵌入 `io.github.llamalad7:mixinextras-forge:0.5.3`（约增加 `0.62 MB`）并声明开放版本范围 `[0.5.3,)` 供 Forge 跨模组自动去重取高版本。由于 `gradle/platform-forge.gradle` 通过自定义的 `distributionJar` 任务合并 `reobfJar`、`:core` 与 `:api` 产出最终发行包，接入时须确保 `META-INF/jarjar/` 产物与元数据正确打入 `distributionJar` 并经 `verifyPackagedMixins` / 打包校验确认。
- **三项禁止**：
  1. **禁止手调 `MixinExtrasBootstrap.init()`**：`mixinextras-forge` 0.3+ 已由 ModLauncher 服务自动引导，手调旧引导方法可能引发重复初始化或类加载循环；
  2. **禁止 Shadow 打包**：必须走标准 Jar-in-Jar，避免与其他模组产生未重定位包冲突；
  3. **禁止跨加载器混用**：1.20.1 严禁引入 `mixinextras-neoforge`（会触发 `MixinExtras` split-package 启动崩溃）。

---

## 四、命名、优先级、`require` 与插件门控

1. **命名隔离**：
   - 新增或修改的 Mixin 注入方法与混入成员统一使用 `gregtech$` 前缀；非注入辅助方法与字段另标注 `@Unique`，避免与原版或其他模组重名碰撞（存量沿用 `gt6ce$` / `gt$` 前缀的历史成员按改动顺手收敛，新成员不再混用，无前缀辅助成员须补前缀与 `@Unique`）。
   - 纯访问器/调用器使用独立接口（`*Accessor` / `*Invoker`），不混入业务实现。
2. **优先级（`priority`）**：
   - 默认保持 `1000`；非必要不得设置极端优先级（如 `0`、`500`、`2000`）。
   - 确需调整优先级（让权给前置模组或后置兜底）时，必须在类 Javadoc 中写明协同的目标模组与原因。
3. **`require` 划界**：
   - **核心玩法必需的原版注入**：允许沿用 `defaultRequire: 1`（或显式 `require = 1`），保证 MC/加载器升级导致核心玩法失效时能在启动期尽早暴露，而非静默坏档。
   - **外部模组 `@Pseudo`、可选性能优化、软兼容补丁**：一律显式标注 `require = 0`，确保第三方模组升级改名或优化模组改写目标方法时静默降级、不崩溃。
4. **`GTOptimizationMixinPlugin` 门控纪律**：
   - 凡涉及可选第三方模组或存在已知冲突优化模组的 Mixin，必须在双节点 `GTOptimizationMixinPlugin#shouldApplyMixin` 中显式注册门控规则。
   - 插件内**仅允许读取 `LoadingModList`** 与纯字符串类名判断，严禁引用目标模组或 Minecraft 游戏类，防止触发提前类加载。

---

## 五、白名单棘轮与验收

### 1. 棘轮机制（只减不增）

- 所有存量排他注入、外部模组特例与优化避让均登记在[白名单台账](whitelist.md)。
- **存量清退**：每完成一项改造（例如移除 `@Redirect` 或迁移至 0-Mixin 事件），必须在同一 PR 中删除对应台账条目。
- **增量受控**：新增任何白名单条目须在 PR 说明中论证为何无法通过“0-Mixin”或“MixinExtras 非排他注入”实现。

### 2. 自动化门禁定位（规划中）

后续接入 MixinExtras 时，建议配套纯 JVM（L1a）字节码静态单测门禁（基于 ASM `ClassReader` 扫描 `*.mixins.json` 指向的编译产物）：

- **适合由门禁自动拦截（高可靠、低误报）**：未登记白名单的 `@Overwrite` / `@Redirect` / `@ModifyConstant` / `@ModifyArgs`、`LocalCapture.CAPTURE_FAILHARD`、未带 `gregtech$` / `@Unique` 的合并成员、外部 `@Pseudo` Mixin 漏写 `require = 0` 或未注册 `GTOptimizationMixinPlugin` 门控、以及白名单中已清理却未删除的过期条目。
- **仍须靠人工评审与双平台测试把关（门禁不可替代）**：语义层冲突（如只读回调内触发递归/区块加载、无条件 `HEAD cancel` 断掉他模组逻辑）、合理区分核心 `require = 1` 与可选 `require = 0`、以及目标方法运行期实际匹配与业务正确性。

### 3. 同步维护与验收清单

- 新增、修改或删除 Mixin 时，同步核对：
  1. 双节点 `*.mixins.json` 与 `GTOptimizationMixinPlugin` 是否一致；
  2. [白名单台账](whitelist.md)是否已同步增删；
  3. 涉及外部模组软兼容/冲突避让时，同步更新[现行运行期兼容与联动台账](../../integration/runtime-compat.md)；
  4. 涉及跨大版本原版易碎面时，同步更新[易碎 API 清单](../stonecutter/fragile-apis.md#三mixin-脆弱域账本)；
  5. 涉及客户端渲染/模型或可选集成时，同时核对未安装目标模组与安装目标模组两种启动路径，不能以单平台验证代替双平台结论。
