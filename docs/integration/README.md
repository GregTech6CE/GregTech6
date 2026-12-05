# 跨模组兼容与联动

本目录记录本模组与其他模组之间的兼容与联动结论，重点覆盖联动内容、联动材料、联动配方、交互与资源冲突及处理方案。

新增报告时复制[兼容报告模板](report-template.md)，以 `<modid>.md` 或 `<modid>-<topic>.md` 命名并在下方目录添加链接；同一联动主题持续更新原文档。结论表述与证据标准见[结果与证据](../development/validation/README.md#结果与证据)。

## 核心外部联动支持基准与最低版本下界

本节登记核心工具链与配方查看器在双平台的验证基准、最低支持版本区间及下界依据。对 `jei`、`emi`、`jade` 与 `kubejs`，双端模组清单（`mods.toml` / `neoforge.mods.toml`）显式声明 `optional` 最低版本下界，防止安装过低版本时在运行期触发缺失签名异常；`remi` 仅提供软兼容，不在清单中设置加载阻断。

| 联动模组（`modId`） | `1.20.1-forge` 基准（最低下界） | `1.21.1-neoforge` 基准（最低下界） | 清单声明方式 | 下界核定依据 |
| --- | --- | --- | --- | --- |
| **EMI**（`emi`） | `1.1.24`（`[1.1.0,)`） | `1.1.24`（`[1.1.13,)`） | `optional`，`ordering="NONE"`，`side="BOTH"` | 全部集成仅依赖 `dev.emi.emi.api.*` 公开契约；1.20.1 自 `1.1.0` 起引入 `EmiInitRegistry`（流体展示栈序列化）、`EmiRegistry#addEmiStackAfter` / `removeEmiStacks` 与 `EmiPatternCraftingRecipe` 等公开 API 签名；1.21.1 自首个 NeoForge 发布版 `1.1.13` 起即满足。 |
| **JEI**（`jei`） | `15.56.0.205`（`[15.33.0.174,)`） | `19.57.0.450`（`[19.16.0,)`） | `optional`，`ordering="NONE"`，`side="BOTH"` | 图鉴单页定位所需的 `IAdvancedRegistration#addTypedRecipeManagerPlugin`（`ISimpleRecipeManagerPlugin`）自 `15.17.0` / `19.16.0` 引入；分类去边框公开方法 `IRecipeCategory#needsRecipeBorder()` 自 `15.33.0.174`（`@since 15.32.1` 回迁）/ `19.5.3` 提供，不再为更早版本维护兼容 Mixin。 |
| **Jade**（`jade`） | `11.13.2`（`[11.0.3,)`） | `15.10.6`（`[15.1.6,)`） | `optional`，`ordering="NONE"`，`side="BOTH"` | 现有组件使用的 `JadeFluidObject`、`FluidView`、`BoxStyle#getNestedBox` 以及 `JadeOreHarvestToolMixin`（`require = 0`）注入的 `HarvestToolProvider#getTool` 自双端首个大版本发布（`11.0.3` / `15.1.6`）起即具备。 |
| **REMI**（`remi`） | `4.9.0`（`[4.6.7,)`） | `4.9.0`（`[4.0.0,)`） | 无清单阻断（软兼容） | 零编译依赖，仅由 `@Pseudo` `ReliableEmiNamespaceMixin`（`require = 0`）拦截 `StackGroupManager#registerMatch` 以阻止 `gt6ce` 物品并入 `minecraft`/`c` 折叠组；低于对应版本时静默降级不崩溃，但分组隔离不生效。 |
| **KubeJS**（`kubejs`） | `2001.6.5-build.26`（`[2001.6.5,)`） | `2101.7.2-build.379`（`[2101.7.2,)`） | `optional`，`ordering="AFTER"`，`side="BOTH"` | 双端节点插件分别绑定 Forge `DataPackEventJS`（`2001.6.5+`，配合 `rhino` 与 `architectury`）与 NeoForge `KubeDataGenerator` 及新版 `RecipeSchema` 签名（`2101.7.2+`，配合 `rhino`）；`AFTER` 确保启动脚本在注册事件前加载完成。 |

## 目录

- [兼容报告模板](report-template.md)：新增跨模组兼容或联动审计报告时从这里复制。
