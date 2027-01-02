# 架构：先选源码层，再选职责包

本项目有两个独立维度：**源码层决定能依赖哪些平台类型，Java 包决定承担什么职责**。`gregtech.content` 或 `gregtech.engine` 可能同时存在于 core、共享 Minecraft 和版本节点，包名相同不代表实现层相同。

## 第一层：源码与依赖

| 源码层 | 职责 | 允许的方向 |
| --- | --- | --- |
| `api/common` | Java 17 公共协议、模型、声明与宿主服务接口 | 运行时仅依赖 JDK；主库接为 `:api` |
| `core` | Java 17 纯 Java 内容定义、规则、状态与共享资源 | 依赖 api，与 Minecraft 及加载器解耦 |
| `api/minecraft` | 含 Minecraft 公共类型的公开协议（`0 //?`，无加载器导入） | `:api-platform:<node>` 依赖公共 API 及 Minecraft 平台类型，不经 Stonecutter 预处理，与 core、模组 main 解耦 |
| `minecraft/src` | 游戏对象、共享运行时与跨版本 Stonecutter 输入 | 可调用 core；版本差异由 Stonecutter/适配承接 |
| `minecraft/versions/1.20.1-forge/src` | Forge 1.20.1 原生入口与版本差异（Java 17） | 组合共享输入及 core，保持与 NeoForge 节点隔离 |
| `minecraft/versions/1.21.1-neoforge/src` | NeoForge 1.21.1 原生入口与版本差异（Java 21） | 组合共享输入及 core，保持与 Forge 节点隔离 |

模组 ID 与身份命名以 `GregTechIdentity` 和各节点加载器元数据为准；`gradle/`、`settings.gradle` 与 `build.gradle` 决定真实的源码集合、生成任务与打包流程。两个节点通过 Stonecutter 各自生成共享输入后再与节点源码编译，详情见[跨版本指南](versions.md)。

## 第二层：职责

| 包族 | 关键问题 | 不应承担 |
| --- | --- | --- |
| `api` | 外部可以声明或调用什么？ | 内部算法、具体注册表和客户端展示 |
| `content` | 游戏里有哪些材料、设备、配方和具体对象？ | 无关领域的通用执行框架 |
| `engine` | 规则如何执行、状态如何演进？ | 内容清单、加载器入口和 UI 装饰 |
| `bootstrap` | 在什么阶段、按什么顺序装配？ | 每 tick 的业务逻辑 |
| `bridge` / `platform` | 如何隔离跨版本差异并接到当前游戏/加载器 API？ | 第二份共享规则或内容目录 |
| `client` / `network` / `event` / `mixin` / `compat` | 如何展示、同步、接入事件与外部生态？ | 绕过服务端权威规则 |
| `util` | 哪些小工具确实跨领域通用？ | 暂时不知道放哪的业务代码 |

API 独立编译，不依赖实现；core 不依赖 Minecraft。content 定义与 engine 执行通过明确类型协作，二者仍有历史交叉引用，不能把整个仓库理解成严格无环的包依赖图。API 独立版本与迁移方式见 [API 版本与迁移](../addon/migration.md)。

## 第三层：按领域追踪

例如新增机器：公开扩展需求先考虑 API；参数和布局属于 content；耗能/进度/产出规则属于 engine；Block/BlockEntity 承载世界状态；bootstrap 与平台注册接入生命周期；network 同步；client 展示。并非每次改动都要新建所有层，先复用现有路径。

继续按任务查阅：

- [包职责索引](packages/README.md)：按领域包定位入口、边界与验收要求。
- [动态配方查看器框架](dynamic-recipe-viewers.md)：EMI/JEI 统一动态展示四层架构、三档契约、`EmiFocusHookMixin` 治理边界与家族接入清单。
- [矿物与岩石生成](worldgen.md)：世界生成管线、核心不变量、三端共享入口、服务端配置与快照同步。
- [资源与生成内容](resources.md)：区分生产资源、维护的生成表与可再生构建输出。
- [美术与贴图资产规范](asset-standards.md)：PNG 块约束、命名与 `.mcmeta` 校验、提交流程与 CI 门禁。
- [跨版本要求与入口](versions.md)：双平台节点的一致性要求与修改流程。
- [Stonecutter 跨版本维护](stonecutter/README.md)：裁决原则、隔离选型、构建守卫、稳定契约白名单与易碎 API 清单。
- [Mixin 准入与兼容规范](mixin/README.md)：0-Mixin 优先阶梯、外部模组特例护栏、MixinExtras 规范、冲突避让与[白名单台账](mixin/whitelist.md)。
