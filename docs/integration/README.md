# 跨模组兼容与联动

本目录记录本模组与其他模组之间的兼容与联动结论，重点覆盖联动内容、联动材料、联动配方、交互与资源冲突及处理方案。

新增报告时复制[兼容报告模板](report-template.md)，以 `<modid>.md` 或 `<modid>-<topic>.md` 命名并在下方目录添加链接；同一联动主题持续更新原文档。结论表述与证据标准见[结果与证据](../development/validation/README.md#结果与证据)。

## 核心外部联动支持基准与最低版本下界

本节登记核心工具链、配方查看器与可选引导手册在 1.20.1 Forge 和 1.21.1 NeoForge 上的验证基准、最低支持版本区间及下界依据。对 `jei`、`emi`、`jade`、`guideme` 与 `kubejs`，两个平台的模组清单（`mods.toml` / `neoforge.mods.toml`）均显式声明 `optional` 最低版本下界，防止安装过低版本时在运行期触发缺失签名异常；`remi` 仅提供软兼容，不在清单中设置加载阻断。

| 联动模组（`modId`） | `1.20.1-forge` 基准（最低下界） | `1.21.1-neoforge` 基准（最低下界） | 清单声明方式 | 下界核定依据 |
| --- | --- | --- | --- | --- |
| **EMI**（`emi`） | `1.1.24`（`[1.1.0,)`） | `1.1.24`（`[1.1.13,)`） | `optional`，`ordering="NONE"`，`side="BOTH"` | 全部集成仅依赖 `dev.emi.emi.api.*` 公开契约；1.20.1 自 `1.1.0` 起引入 `EmiInitRegistry`（流体展示栈序列化）、`EmiRegistry#addEmiStackAfter` / `removeEmiStacks` 与 `EmiPatternCraftingRecipe` 等公开 API 签名；1.21.1 自首个 NeoForge 发布版 `1.1.13` 起即满足。 |
| **JEI**（`jei`） | `15.59.0.212`（`[15.59.0,)`） | `19.57.0.450`（`[19.54.0,)`） | `optional`，`ordering="NONE"`，`side="BOTH"` | 侧边栏单槽多物品轮播催化剂所需的公开方法 `IRecipeCatalystRegistration#addRecipeCatalyst(RecipeType, Consumer<IIngredientAcceptor>)` 自 `15.59.0` / `19.54.0` 引入（同时覆盖早期 `ISimpleRecipeManagerPlugin` 与 `IRecipeCategory#needsRecipeBorder()` 下界）。 |
| **Jade**（`jade`） | `11.13.2`（`[11.0.3,)`） | `15.10.6`（`[15.1.6,)`） | `optional`，`ordering="NONE"`，`side="BOTH"` | 现有组件使用的 `JadeFluidObject`、`FluidView`、`BoxStyle#getNestedBox` 以及 `JadeOreHarvestToolMixin`（`require = 0`）注入的 `HarvestToolProvider#getTool` 自双端首个大版本发布（`11.0.3` / `15.1.6`）起即具备。 |
| **REMI**（`remi`） | `4.9.0`（`[4.6.7,)`） | `4.9.0`（`[4.0.0,)`） | 无清单阻断（软兼容） | 零编译依赖，仅由 `@Pseudo` `ReliableEmiNamespaceMixin`（`require = 0`）拦截 `StackGroupManager#registerMatch` 以阻止 `gt6ce` 物品并入 `minecraft`/`c` 折叠组；低于对应版本时静默降级不崩溃，但分组隔离不生效。 |
| **GuideME**（`guideme`） | `20.1.15`（`[20.1.15,)`） | `21.1.22`（`[21.1.22,)`） | `optional`，`ordering="NONE"`，`side="BOTH"` | 严格可选且不打入 Jar-in-Jar；编译期从 Maven Central 仅依赖 `org.appliedenergistics:guideme:<ver>:api`（1.20.1 Forge 不经过 `fg.deobf`），零 Mixin、零内部类反射，经 `GuideMeBridge` 与 `LoaderHooks.isModLoaded("guideme")` 隔离；1.20.1 Forge 下界对齐 `20.1.15`，1.21.1 NeoForge 下界对齐编译与验证基准 `21.1.22`（GuideME 自 `21.1.20` 起引入 `SceneMeshCache` 渲染缓存）；开发环境与 Jade 一样在 `runtimeOnly` 中无条件加载 Modrinth Maven 运行期 JAR，不打包进发行 JAR（清单仍为 `optional`）。因 GuideME 会注册物品与命令类型（1.21.1 NeoForge 另注册数据组件与必需网络载荷），**联机时只要安装，客户端与服务端必须同时安装**。 |
| **KubeJS**（`kubejs`） | `2001.6.5-build.26`（`[2001.6.5,)`） | `2101.7.2-build.379`（`[2101.7.2,)`） | `optional`，`ordering="AFTER"`，`side="BOTH"` | 双端节点插件分别绑定 Forge `DataPackEventJS`（`2001.6.5+`，配合 `rhino` 与 `architectury`）与 NeoForge `KubeDataGenerator` 及新版 `RecipeSchema` 签名（`2101.7.2+`，配合 `rhino`）；`AFTER` 确保启动脚本在注册事件前加载完成。 |

## 目录

- [兼容报告模板](report-template.md)：新增跨模组兼容或联动审计报告时从这里复制。
