# 资源生成架构与准入边界

- 状态：接受。
- 日期、关联任务：2027-01-02；关联 [#383](https://github.com/GregTech6CE/GregTech6/issues/383)、[#400](https://github.com/GregTech6CE/GregTech6/issues/400)、[#418](https://github.com/GregTech6CE/GregTech6/pull/418)、[#419](https://github.com/GregTech6CE/GregTech6/issues/419)。
- 替代/被替代关系：无。

## 背景与约束

GT6CE 属于大规模参数化内容模组：数百种材料与上百种形态、多级机器、管道线缆、储物容器、石材与配方按维度组合，直接展开对应数万份资源与数据文件。早期沿用平铺静态 JSON（含构建期 `compactModelJson` 折叠）带来了三类长期成本：

1. **仓库与构建膨胀**：源码资源树曾超过 42,000 个小文件，Windows 下全量拷贝、多 worktree 切换与 IDE 索引开销显著。
2. **发行包 ZIP 目录税高昂**：大量数百字节的小 JSON 与目录条目在 JAR 中产生数 MiB 的 ZIP 结构头开销。
3. **双平台维护冲突**：仓库同时维护 Minecraft 1.20.1（Forge）与 1.21.1（NeoForge），两者的 `GatherDataEvent` / `DataProvider` 接口与资源路径存在版本差异，若在加载器进程内做 DataGen，会将规则拆分或耦合到平台侧，破坏 `core` 层的单事实来源。

同时，任何资源方案都不能破坏以下硬边界：

- **外部资源包与数据包优先**：运行期生成的资产与数据必须允许用户上层资源包/数据包按原路径正常覆盖或 `pack.mcmeta` `filter` 屏蔽。
- **双平台一致**：1.20.1 Forge 与 1.21.1 NeoForge 共享同一份 `core` 生成规则与视觉语义，不因平台分叉。
- **离线可验证**：生成结果的合法性、引用闭合与双加载器一致性必须在普通 JUnit（`:core:test`）与只读工具检查中完成，无需启动完整游戏客户端。

## 备选与决定

评估过三条路线：

| 路线 | 主要代价 | 结论 |
| --- | --- | --- |
| **A. Forge / NeoForge `runData` 落盘展开** | 需启动双端完整 MC/Loader 进程；落盘进 Git 会重新引入万级小文件与 diff 噪音，不进 Git 又会拖垮每次构建与多 worktree 切换；入 JAR 会丧失 ZIP 瘦身收益 | **拒绝** |
| **B. 私有异构大 TSV 全量拍扁** | 将多种不同结构的 JSON 塞进带 `Kind` 分支的私有表格，脱离 Java 注册事实源，破坏 IDE Schema、Blockbench 与材质包直读体验，并迫使外部审计脚本维护私有解析器 | **拒绝（仅允许过渡表逐步退役）** |
| **C. 声明式运行期虚拟包 + 标准静态 JSON + 轻量纯 Java 构建期工具（零 `runData`）** | 虚拟资产解压 JAR 后不可直接以静态 JSON 浏览，需靠稳定命名约定、`Pack.Position.BOTTOM` 与文档保障材质包覆写体验 | **接受** |

### 决定细则

#### 1. 明确零 `runData` 边界

- 仓库**不使用也不保留**依赖启动 Minecraft / Forge / NeoForge 进程的 `runData` DataGen 流程，不向 Git 提交成千上万份落盘生成的 JSON，也不在构建/CI 中拉起 `runData`。
- 这一限制**仅针对进程式 `runData` 展开**，不限制纯 Java、确定性、输出到被忽略的 `build/generated/` 或 `build/resources/` 目录的轻量构建期工具（例如 `:core:generateMaterialIndex`、`tools/buildtools` 将剩余静态配方与物品标签转换为 1.21.1 格式、`gradle/png-chunk.gradle` 构建期 PNG 无损块过滤、`processResources` 复合模型 loader 名称替换，以及未来按需引入的构建期静态图集打包）。

#### 2. 四类资源的准入边界

| 类别 | 准入条件 | 落点与示例 |
| --- | --- | --- |
| **运行期虚拟资源/数据包** | 存在可由 Java 推导的单一事实来源（SSOT），且为维度驱动家族或同构实例 `≥ 16`（对齐原版 16 色与 GT6CE 基础材质/木种/等级家族） | 规则留在零 MC 依赖的 `core`（如 `gregtech.engine.resource`、`RecipePublishing`、`BlockLootPack`、`MaterialNameResolver`）；薄桥接由 `minecraft/src/` 的 `VirtualAssetPackResources` / `SharedInventoryModelPack` 在 `Pack.Position.BOTTOM` 注入 |
| **标准静态 JSON** | 无可推导规律的手工资产：手工 3D 模型、剥离几何模板、`< 16` 的稀疏特例方块状态、路径与 ID 无规律对应的历史异名物品、手工配方与标签 | 直接维护在 `core/src/main/resources` 或共享/版本资源目录，开箱兼容 IDE、Blockbench 与外部材质包 |
| **单一用途同构算法参数表** | 原版 JSON 本身无法表达的运行期算法输入或手工策展列表，要求固定列语义、无异构分支、无空列 | 如 `texture_palettes.tsv`（运行期调色合成）、`machine_models.tsv`（正交机器壳体与面覆层查表）、`stack_groups_items.tsv` / `stack_groups_regex.tsv`（手工策展 REMI 分组） |
| **纯 Java 轻量构建期转换** | 跨版本格式适配、清单生成或无损字节处理，输出只进入 `build/`、不提交进 Git | `:core:generateMaterialIndex`、`tools/buildtools`、`gradle/png-chunk.gradle`、`processResources` |

#### 3. 过渡表退役原则与 SSOT 约束

- `model_definitions.tsv` 与 `blockstate_definitions.tsv` 仅作为 [#418](https://github.com/GregTech6CE/GregTech6/pull/418) 后的过渡同构表存在，最终按 [#419](https://github.com/GregTech6CE/GregTech6/issues/419) 阶段 C 分批退役：可由注册目录推导的家族迁回声明式代码生成，剩余无规律异名特例回归标准静态 JSON（随 `v1.1` 剥离移除的内容直接删除，不额外编写生成器）。
- 声明式家族生成器**必须直接读取业务注册目录或共享纯数据 Spec**，严禁在资源包内复制维护第二份镜像列表；若无法做到 SSOT，优先落为标准静态 JSON。

## 影响、落地与验证

- **受影响模块与配置**：
  - `core`：承担模型/方块状态/分组/调色/配方/战利品/多语言的纯规则生成与离线完整性单测（`VirtualResourcesIntegrityTest`、`TexturePaletteAndBucketVisualTest`、`MaterialNameResolverTest` 等）。
  - `minecraft/src`：承担双平台共享的内存包注册（`Pack.Position.BOTTOM`）与唯一平台差异收口（如 `VirtualAssetPackResources.COMPOSITE_LOADER`）。
  - `gradle/platform-forge.gradle` 与 `gradle/stonecutter-native.gradle`：移除无任何 `DataProvider` 的遗留 `data`（`runData`）空壳配置与根任务委托。
- **兼容性与外部资源包**：
  - 虚拟包始终以最低优先级注入，外部资源包按相同 `ResourceLocation` 提供覆盖文件即可生效；相关行为由 `ResourceFilterPackTests` 覆盖。
- **门禁与验证**：
  - `:core:test` 校验虚拟资源语法、引用闭合与双加载器输出一致；
  - `tools/recipes/audit_recipes.py --strict` 校验配方引用与虚拟/静态模型目录闭环；
  - `tools/resources/check_packaged_resources.py` 与 `tools/resources/check_png_metadata.py --source-tree --strict` / `--strict` 在 CI 中锁定静态模型/方块状态数量上限（默认 `450`）、无 `compactModelJson` 残留以及源码树与发行产物的零 PNG 元数据与 `.mcmeta` 完整性。
- **关联文档**：同步维护[资源、生成内容与来源](../architecture/resources.md)、[美术与贴图资产规范](../architecture/asset-standards.md)、[发行资源检查](../../tools/resources/README.md)与[开发上手](../development/getting-started.md)。
