# Stonecutter 跨版本维护

GT6CE 在同一仓库维护 `1.20.1-forge` 与 `1.21.1-neoforge` 两个平台节点。业务源码（`minecraft/src/main/java`）不经 Stonecutter 预处理并保持 `0 //?`，跨版本差异收口在 `minecraft/src/bridge/java`（统一包树 `gregtech.bridge.*`）与 `minecraft/versions/<node>/src/`；共享测试（`minecraft/src/test`）允许使用 `//?`，但优先复用 `gregtech.bridge.*` 与测试门面 `gregtech.testcompat.*`。

| 文档 | 内容 |
| --- | --- |
| [架构与选型](design.md) | 四层结构、源码根目录边界、判断准则、正交选型维度与方块实体声明式能力托管 |
| [稳定契约白名单](stability-whitelist.md) | 可直接依赖的官方稳定类型，以及本仓库维护的跨版本稳定内核、契约、薄基类、门面与附属 SDK |
| [易碎 API 清单](fragile-apis.md) | 已隔离的跨版本易碎面与静默陷阱、面向 `1.21.2–26.x` 的潜在易碎面、Mixin 脆弱域与扩版拆分观察对象 |
| [构建与架构守卫](guards.md) | Stonecutter 预处理拓扑、构建入口与 Gradle 架构守卫规则 |
| [预处理语法与活动节点](syntax.md) | `//?` 条件编译写法规范以及 `vcsVersion` / `stonecutter.active` 约定 |

包级入口与节点验收见 [平台边界](../packages/platforms.md)；相对原版 GT6 的行为差异归档在 [parity 决策](../../decisions/parity/README.md)。

## 跨版本裁决原则

当共享输入与两个节点出现行为或实现分叉时，按以下顺序裁决：

1. [`docs/decisions/parity/`](../../decisions/parity/README.md) 中已审阅的 parity 声明；
2. 原版 GT6 [`PARITY_TARGET`](../../decisions/parity/README.md#上游参照基线) 实现；
3. `1.21.1-neoforge` 实现（主要 playtest 参考与现代 API 设计基线）；
4. `1.20.1-forge` 实现（编译与测试门禁，不单独作为行为基准，按上报修复）。

**单节点旧存档迁移例外**：仅对单一版本旧存档有意义的迁移类（Forge 侧 `MissingStoneMappings`、`MissingWaterMappings`、`MissingWoodMappings`、`OreBlockEntity`；NeoForge 侧 `RetiredStoneAliases`、`LegacyWaterAliases`、`LegacyWoodAliases`）留在对应节点目录并注明迁移范围。
