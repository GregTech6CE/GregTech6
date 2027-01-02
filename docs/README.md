# GT6CE 文档

本目录存放项目的开发指南、架构说明、跨模组兼容结论、长期决策与扩展文档。按当前任务选择对应入口即可，无需顺序通读。

## 目录索引

| 主题 | 入口 | 说明 |
| --- | --- | --- |
| 开发流程与规范 | [开发指南](development/README.md) | 环境搭建、文件归属、Java 注释、本地化翻译（[翻译指南](development/localization-guide.md)）、GUI 制作与验证验收 |
| 源码架构与跨版本 | [架构总览](architecture/README.md) | 源码分层、包职责边界、资源与 Stonecutter 跨版本维护 |
| 跨模组兼容与联动 | [兼容与联动](integration/README.md) | 联动内容、配方协调与冲突审计结论 |
| 版本与存档兼容 | [版本与存档兼容](compatibility/README.md) | GT6CE 自身存档/跨版本与加载器兼容边界及向后兼容垫片台账 |
| 长期设计决策 | [长期决策](decisions/README.md) | 设计方针、科技演进路线、材料系统设计、跨平台边界与原版特性差异 |
| 整合包与脚本扩展 | [整合包指南](modpack/README.md) | 机器配方数据包、多方块布局 JSON 与 KubeJS 集成 |
| Java 附属开发 | [附属指南](addon/README.md) | 公共 API、SDK 构建、SPI 生命周期、跨类契约与迁移记录 |
| 项目路线与协作 | [整体路线图](roadmap/README.md) | 各阶段版本主题、里程碑边界、否决提案与远期构想池 |
| 更新日志 | [更新日志](changelog/README.md) | `v1.0` 系列中英更新记录与版本索引 |

## 文档维护

- **归属与链接**：新增文档放在对应专题目录下并从该目录的 `README.md` 链接；文件开头简明说明用途，必要时给出阅读顺序。
- **单一权威**：每条规则只在其所属专题维护，其他文档直接链接引用。包文档聚焦职责、入口、边界与验收，代码细节以源码为准。
- **跨版本维护文档**：Stonecutter 跨版本规范、构建守卫、稳定契约白名单与易碎 API 清单统一维护在 [Stonecutter 跨版本维护](architecture/stonecutter/README.md)。
- **Mixin 治理文档**：Mixin 准入原则、MixinExtras 使用规范、外部模组特例、冲突避让与存量清退白名单统一维护在 [Mixin 准入与兼容规范](architecture/mixin/README.md)。
- **事实核对**：使用相对路径链接现存文件，命令注明执行目录与当前 Gradle 配置一致；明确区分已实现行为、约定、规划与未验证范围。
- **交付验证**：文档变更后使用 `python tools/validation/route.py check` 检查路由与链接一致性；修改忽略规则时同步核对临时产物与正式输入文件的状态。
