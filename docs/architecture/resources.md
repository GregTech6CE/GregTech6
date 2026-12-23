# 资源、生成内容与来源

先区分文件是否作为实际游戏输入，再判断其能否通过构建重新生成。

## 资源层次

| 路径 | 用途 |
| --- | --- |
| `core/src/main/resources/assets/gt6ce/` | 共享贴图、模型、声音、语言文件与 GuideME 引导手册 Markdown（`guides/gt6ce/guide/`，英文位于根目录，中文镜像位于 `_zh_cn/`） |
| `core/src/main/resources/data/` | 共享数据资源 |
| [`core/src/main/resources/gt6ce/materials/`](../../core/src/main/resources/gt6ce/materials) | 随包发布的内置材料与替代组，在模组构造期按生成清单读取一次，不是数据包、资源包或配置 |
| `minecraft/src/main/resources/` | 共享 Minecraft 资源输入，经 Stonecutter 处理 |
| `minecraft/versions/<node>/src/main/resources/` | 原生元数据、Mixin/插件声明、版本格式的数据与资源 |
| `core/src/main/resources/META-INF/licenses/` | 随模组分发的第三方许可与来源声明；项目许可由根目录文件在构建时注入 |

新增资源沿现有 namespace、命名和对应版本目录，检查语言键、模型引用、纹理引用与注册 ID。1.20.1 常见 `loot_tables`、`tags/items` 与 1.21.1 的 `loot_table`、`tags/item` 等路径不能混用；以目标节点现有文件及实际加载结果为准。

## 内置材料维护

内置材料来自原 GT6 MT/TD 导入和移植端的显式修正。材料 JSON 是直接维护的生产输入，不从兼容符号或运行时结果反向生成。字段及示例见[内置目录 v1](../decisions/material-system/builtin-catalog-json.md)。

- 调整材料参数只改对应文件，替代关系只改 `groups.json`。删除或更改既有材料身份须评估存档兼容性。
- 在仓库根目录运行 `./gradlew :core:test --tests "gregtech.content.material.catalog.*"`，一次完成清单生成、资源处理、声明校验和注册初始化检查。
- [`:core:generateMaterialIndex`](../../gradle/material-index.gradle) 在资源处理前按分类目录生成 `core/build/generated/material-index/gt6ce/materials/index.json`。增删、移动或重命名材料后无需手动更新或提交清单。`-PdirectCoreResources=true` 跳过资源复制时，类路径同时包含源码目录和清单生成目录。
- 发行前用[资源检查脚本](../../tools/resources/README.md)核对材料、替代组和生成清单。材料 JSON 不计入静态模型、方块状态预算。

## 两类生成内容

- **维护的生成输入**：`core/src/main/java/gregtech/content/{data,material,recipe}/generated/` 等内容表、正交机器模型表 `core/src/main/resources/assets/gt6ce/machine_models.tsv`（842 行、15 列，配合 `textures/block/machines/casing/` 与 `shared_overlay/` 归并贴图，机器目录贴图上限 950 张）、阶段 A 同构过渡表（`model_definitions.tsv` 4,214 行 strict 4 列扁平表配合 `ProceduralModels` 1,596 条共 5,810 个运行期模型；`blockstate_definitions.tsv` 1,228 行仅保留 6 种通用几何 `Kind`，配合 `FamilyBlockstateGenerators` 289 条与 `ProceduralModels` 390 条共 1,907 个运行期方块状态；另有 `VirtualAssetPackResources` / `SharedInventoryModelPack` 运行期为 145 个冶炼组件与 82 个占位漏斗生成石块方块状态占位、继承 `models/block/blocks/<id>` 的物品模型及兼容铁块父模型 `models/block/blocks/<id>.json`，并为 6 个既有六向漏斗生成共享六向方块状态与物品父模型；上述两张过渡表后续将在 [#419](https://github.com/GregTech6CE/GregTech6/issues/419) 阶段 C 彻底退役——可推导项迁入运行期虚拟包、历史异名特例回归标准静态 JSON，全程保持 0 `runData`）、`StackGroupCatalog`（111 条规则 `TAG` 分组由代码直接生成，配合单一用途同构薄表 `stack_groups_items.tsv` 304 行与 `stack_groups_regex.tsv` 45 行共 460 个分组延迟展开为 `stack_groups/material_forms/*.json`，源码树保留 320 个静态模型与 100 个静态方块状态共 420 份，静态 JSON 上限 450）以及动态调色合成表 `core/src/main/resources/assets/gt6ce/texture_palettes.tsv`（281 条 `tex` 映射 + 5 条 `mcmeta` 预设，由 `TexturePaletteTable` 两遍解析并与 `DynamicTextureSynthesis` 运行期从模板图按像素还原流体、瓶与罐头贴图，统一 `alpha == 0` 透明像素并由 `TexturePaletteAndBucketVisualTest` 逐条校验像素 CRC32）均参与生产编译、客户端模型烘焙或运行期资源合成，需要纳入版本控制；部分 Java 内容表文件头可能引用历史转换工具。
- **可再生构建输出**：`core/build/generated/material-index/`、各节点 `build/generated/stonecutter/`、`build/generated/recipe-resources/`、编译类、资源副本、JAR 与构建报告由 Gradle 生成，Git 忽略，不能手工维护。

`build/generated/recipe-resources/` 只出现在 1.21.1 NeoForge 节点：`tools/buildtools` 把 core 中按 1.20.1 形状维护的剩余静态配方（当前 546 条）与物品标签树转换为 `recipe/`、`tags/item/`，开发运行与发行 JAR 消费同一份结果。源数据、排除表与转换器纳入版本控制，生成树不纳入；输入、依赖、输出与运行命令见 [buildtools README](../../tools/buildtools/README.md)，生成树与源数据的对应关系由 `tools/recipes/audit_recipes.py --converted` 检查。强规则展开的配方家庭（如 `clay_molds`、`extruder_shapes`、`decorative_panels`、`bookshelves`、`scaffolds`、`chemical_batteries`、`engines`、`energy_nodes`、`long_distance`、`components`、`smeltery_survival` 等）则直接由 `RecipePublishing`（`gt6ce:generated_recipes`）在运行期按双平台格式发布并由单元测试与 GameTest 校验等价性。

例如部分配方表引用 `tools/transpile_gt6_chem.py`。当前工作树未包含这些工具，不能把这些命令写成可直接运行的流程。需要改表时先确认上游来源与转换方式；一次性导入/再生成脚本放本机被忽略的 `work/local-tools/`，不随仓库提交。生成器不在仓库时，确需修表应说明依据、局部变更及无法重新生成的限制。

## 数据生成与打包

Forge `runData` 的 `--output` 当前直接指向 `minecraft/versions/1.20.1-forge/src/main/resources/`，见 [Forge 配置](../../gradle/platform-forge.gradle)。它会写生产输入，不能把整个运行结果无审查提交，也不能当成仅读取的验证命令；运行后的审查与检查要求见 [content 包](packages/content.md)。运行工作目录 `run-data/` 本身仍被忽略。

[增量资源脚本](../../gradle/incremental-resources.gradle)负责资源同步，共享资源体积较大。它按源文件增量复制，删除的源文件同时从 `build/resources/main` 移除，并用 `build/tmp/resource-sync/` 下的清单裁决完整重建时需要清理的旧产物；空目录不会被复制或保留。不要为了排查而随意复制整个目录、改 ZIP64、取消重复项失败检查或每次清缓存。新增资源后先检查来源，再按 [content 包](packages/content.md) 的资源规则检查两节点 `processResources` 与发行 JAR。

复制过程同时经 [PNG 块过滤](../../gradle/png-chunk.gradle)处理贴图：只保留 `IHDR`、`PLTE`、`tRNS`、`IDAT`、`IEND`，逐字节复制块内容，不解码也不重编码 IDAT，因此解码后的像素与调色板数据与源文件完全一致，而编辑器写入的 `iCCP`、`pHYs`、`tIME`、`tEXt`、`gAMA`、`sRGB`、`cHRM` 等辅助元数据块不会进入产物。过滤只发生在构建输出，提交树中的原始贴图保持不变；`-PdirectCoreResources=true` 直接以源码目录作为资源输出并跳过 `processResources`，该优化下过滤不生效。检查方式见 [发行资源检查](../../tools/resources/README.md)。

资源路径与游戏内观察见 [content 包](packages/content.md)。只在明确用途下保留必要的精简示例或文档插图，原始截图留 `work/`。

## 许可与来源

项目代码统一采用 `LGPL-3.0-or-later`。仓库根 [COPYING.LESSER](../../COPYING.LESSER)、[COPYING](../../COPYING) 与 [NOTICE](../../NOTICE) 是唯一权威副本；发行模组 JAR 与 API SDK JAR 由 Gradle 以相同文件名注入 `META-INF/`。第三方声明继续放在 [META-INF/licenses](../../core/src/main/resources/META-INF/licenses)。导入或修改资产时保留适用声明与来源，不能因为主项目许可证就覆盖第三方资产条款。
