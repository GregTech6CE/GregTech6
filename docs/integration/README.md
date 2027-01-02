# 跨模组兼容与联动

本目录维护 GT6CE 与其他模组之间的兼容边界、核心联动依赖下界、现行联动台账、外部模组材料归属白名单及单模组专项审计报告。

## 兼容分级与准入红线

1. **基础工具链与低成本避让（主模组承接）**：配方查看器、HUD、引导手册、脚本引擎等核心生态集成（原则上零 Mixin、仅依赖公开 API、声明 `optional` 与显式下界；极少数上游 API 缺失的展示层受控特例须经审批），以及低成本冲突避让（`@Pseudo` + `require = 0` 软修补、Mixin 加载插件避让、砍树行为避让）；全部 Mixin 准入红线与特例审批统一见[Mixin 准入与兼容规范](../architecture/mixin/README.md)与[白名单台账](../architecture/mixin/whitelist.md)。
2. **纯标签与零依赖互通（主模组仅保留非侵入边界）**：旧版 4 个 `CompatSpecs` 内容模组配方/删除模块与 `ModMaterialUnification` 已移除；主模组仅保留标准 `c:`/`forge:` 公共标签、别名映射、可选标签桥接（`Immersive Engineering` 防腐木、`Applied Energistics 2` 硅板单向导出、`Twilight Forest` 实体标签与纯字符串 ID 规则、`Dynamic Trees` 树枝标签避让）。
3. **新增外部内容模组红线（禁止进入主模组）**：除上述基础工具链与低成本冲突避让外，**不再向 GT6CE 主模组新增其他外部内容模组的玩法联动或专属材料**。后续外部内容模组的配方、机器与专属材料统一由外部附属（例如通用兼容附属或对应模组的专项附属）实现。
4. **停注既有跨模组材料须经 RFC**：对本体现存跨模组来源材料执行批量停注或移除前，必须通过 RFC 社区评审，并对照[外部模组材料归属与内化保留策略](material-ownership.md)防止误删已内化或仍在主链中的材料。

## 核心外部联动支持基准与最低版本下界

本节登记核心工具链、配方查看器与可选引导手册在 1.20.1 Forge 和 1.21.1 NeoForge 上的验证基准、最低支持版本区间及下界依据。对 `jei`、`emi`、`jade`、`guideme` 与 `kubejs`，两个平台的模组清单（`mods.toml` / `neoforge.mods.toml`）均显式声明 `optional` 最低版本下界，防止安装过低版本时在运行期触发缺失签名异常；`remi` 仅提供软兼容，不在清单中设置加载阻断。

| 联动模组（`modId`） | `1.20.1-forge` 基准（最低下界） | `1.21.1-neoforge` 基准（最低下界） | 清单声明方式 | 下界核定依据 |
| --- | --- | --- | --- | --- |
| **EMI**（`emi`） | `1.1.24`（`[1.1.0,)`） | `1.1.24`（`[1.1.13,)`） | `optional`，`ordering="NONE"`，`side="BOTH"` | 全部集成仅依赖 `dev.emi.emi.api.*` 公开契约；1.20.1 自 `1.1.0` 起引入 `EmiInitRegistry`（流体展示栈序列化）、`EmiRegistry#addEmiStackAfter` / `removeEmiStacks` 与 `EmiPatternCraftingRecipe` 等公开 API 签名；1.21.1 自首个 NeoForge 发布版 `1.1.13` 起即满足。 |
| **JEI**（`jei`） | `15.59.0.212`（`[15.59.0,)`） | `19.57.0.450`（`[19.54.0,)`） | `optional`，`ordering="NONE"`，`side="BOTH"` | 侧边栏单槽多物品轮播催化剂所需的公开方法 `IRecipeCatalystRegistration#addRecipeCatalyst(RecipeType, Consumer<IIngredientAcceptor>)` 自 `15.59.0` / `19.54.0` 引入（同时覆盖早期 `ISimpleRecipeManagerPlugin` 与 `IRecipeCategory#needsRecipeBorder()` 下界）。 |
| **Jade**（`jade`） | `11.13.2`（`[11.0.3,)`） | `15.10.6`（`[15.1.6,)`） | `optional`，`ordering="NONE"`，`side="BOTH"` | 现有组件使用的 `JadeFluidObject`、`FluidView`、`BoxStyle#getNestedBox` 以及 `JadeOreHarvestToolMixin`（`require = 0`）注入的 `HarvestToolProvider#getTool` 自双端首个大版本发布（`11.0.3` / `15.1.6`）起即具备。 |
| **REMI**（`remi`） | `4.9.0`（`[4.6.7,)`） | `4.10.0`（`[4.0.0,)`） | 无清单阻断（纯资源包兼容） | 零编译依赖、零 Mixin、零内部反射；通过内置 `StackGroupCatalog` 虚拟资源包（`priority` `100`~`135`）声明 `gt6ce` 专属 `remi:group` 折叠组，自然优先于 REMI 默认 `priority = 0` 的 `minecraft`/`c` 分组，且完整保留整合包自定义折叠规则权限。 |
| **GuideME**（`guideme`） | `20.1.15`（`[20.1.15,)`） | `21.1.22`（`[21.1.22,)`） | `optional`，`ordering="NONE"`，`side="BOTH"` | 严格可选且不打入 Jar-in-Jar；编译期从 Maven Central 仅依赖 `org.appliedenergistics:guideme:<ver>:api`（1.20.1 Forge 不经过 `fg.deobf`），零 Mixin、零内部类反射，经 `GuideMeBridge` 与 `LoaderHooks.isModLoaded("guideme")` 隔离；1.20.1 Forge 下界对齐 `20.1.15`，1.21.1 NeoForge 下界对齐编译与验证基准 `21.1.22`（GuideME 自 `21.1.20` 起引入 `SceneMeshCache` 渲染缓存）；开发环境与 Jade 一样在 `runtimeOnly` 中无条件加载 Modrinth Maven 运行期 JAR，不打包进发行 JAR（清单仍为 `optional`）。因 GuideME 会注册物品与命令类型（1.21.1 NeoForge 另注册数据组件与必需网络载荷），**联机时只要安装，客户端与服务端必须同时安装**。 |
| **KubeJS**（`kubejs`） | `2001.6.5-build.26`（`[2001.6.5,)`） | `2101.7.2-build.379`（`[2101.7.2,)`） | `optional`，`ordering="AFTER"`，`side="BOTH"` | 双端节点插件分别绑定 Forge `DataPackEventJS`（`2001.6.5+`，配合 `rhino` 与 `architectury`）与 NeoForge `KubeDataGenerator` 及新版 `RecipeSchema` 签名（`2101.7.2+`，配合 `rhino`）；`AFTER` 确保启动脚本在注册事件前加载完成。 |

## 目录

- [现行运行期兼容与联动台账](runtime-compat.md)：登记当前源码中全部已落地的软兼容、Mixin 避让、纯标签互通与零依赖规则。
- [外部模组材料归属与内化保留策略](material-ownership.md)：区分现实/通用材料、GT6 深度内化保留白名单、待迁入附属或 RFC 复核材料及拟移除项。
- [1.7.10 历史兼容模组归类](legacy-mods.md)：原版 GT6 历史兼容模组的现代活跃度与处置分类（仅限附属 vs 停止兼容），区分“有玩法联动”与“仅放材料”。
- [兼容报告模板](report-template.md)：单模组专项审计报告模板。

## 单模组专项报告约定

绝大多数外部模组（软兼容、冲突避让、简单标签或历史归类）只需登记在上述专题文档中，**不为每个模组单独建档**。仅当某个已集成模组满足以下任一条件时，复制[兼容报告模板](report-template.md)在本目录新建 `<modid>.md`（或 `<modid>-<topic>.md`）并挂入本节索引：

- 存在多条配方重写、自定义机器桥接或需要沉淀排查过程的 Mixin/交互冲突；
- 需要长期记录 `1.20.1-forge` 与 `1.21.1-neoforge` 双端 API 差异、已知限制或复现步骤；
- 内容篇幅超出[现行运行期兼容与联动台账](runtime-compat.md)的简要条目范围。

建档后在 `runtime-compat.md` 对应小节直接链接该专项文档，正文不重复维护。当前暂无独立单模组专项报告。
