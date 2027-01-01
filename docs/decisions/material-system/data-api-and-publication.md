# 公共数据 API 与多代发布契约

本文定义向外部附属与内部展示模块提供材料信息的公共只读契约，以及进程静态定义与平台多代重载之间保持一致的版本发布机制。本文描述当前已经实现的契约与发布边界。

## 契约设计边界

- **稳定键与模型隔离**：公共查询全部基于不可变键（`MaterialKey`、`DataKey`、`FormKey`、`MaterialGroupKey`）和只读材料对象及目录，不把内部可变模型 `GTMaterial`、游戏物品栈 `ItemStack` 或 `RecipeMap` 暴露为协议字段。
- **明确失败语义**：对于宿主服务未绑定、材料系统未就绪、旧版本宿主不支持或查询未知键等场景，公开接口须明确抛出异常或区分状态，禁止统统返回空集掩盖故障。

### 加工规则的发布边界

宿主先解析形态与产物别名，合并附属声明，检查跨材料的工艺键冲突及工艺引用。内部的 `MaterialProcessRules` 对每份规则集检查值类型和基数并冻结集合，任何已声明的键都必须有规则，单值键只能有一条。目录发布时检查形态是否存在，`Material` 直接复用宿主已冻结的规则集。附属从目录取得材料，不需要构造快照。

### 自定义加工值的只读边界

针对 [#499](https://github.com/GregTech6CE/GregTech6/issues/499)，目录冻结与值对象的不可变性分开处理。元数据限定为已知不可变类型，特殊工艺使用封闭值类型并复制集合。自定义 `MaterialProcessRule<T>` 允许附属定义任意类型，宿主无法仅凭类型令牌安全复制嵌套对象，因此保留原引用。提供方须在提交前做好防御性复制，读写双方均须遵守[只读约定](../../addon/contracts.md#材料与世界生成)。若要由宿主强制保证自定义值不可变，仍需另行设计复制或冻结契约。

## 已实现的公共查询

附属接入手册与 SDK 构建细节详见 [Java 附属开发指南](../../addon/README.md) 与 [材料与世界生成契约](../../addon/contracts.md#材料与世界生成)。已交付能力划分如下：

| 公共视图与入口 | 生效时机 | 核心职责与约束 |
| --- | --- | --- |
| **`MaterialCatalog` / `Material`**<br>（`GregTechMaterials.catalog()`） | 进程静态 `READY` 后发布，由 `revision()` 标定版本 | 提供已安装规范材料（不含替代组）及强类型 `MaterialMetadata`、`PropertyKey<T>`（熔点、沸点、密度、化学式等）、只读分类与单个材料的加工规则；禁止把配方来源列表、世界生成或 UI 数据堆砌在材料对象上 |
| **`Material.tags()` / `MaterialGroup`** | 同 `MaterialCatalog` | 提供带命名空间隔离的分类 Tag 包含查询，以及取代 `Any*` 传统符号的材料替代组 `MaterialGroupKey` 成员与嵌套查询 |
| **`Material.formRules()`** | 定义期规则（`READY` 后可读） | 按 `FormKey` 与 `MaterialFormKind`（`ITEM`、`BLOCK`、`FLUID`）暴露定义期形态规则 `MaterialFormRule`、默认材料单位与显式请求来源（`MaterialRegistrar.registerForm`） |
| **`MaterialFormBindings`** | 平台注册及外部 Tag 裁决之后发布，随 Tag 重载同步刷新 | 通过 `MaterialFormBinding` 返回各材料在游戏中实际注册且经认证的物品、方块与流体绑定（包含原版铁块等统一化别名、原版玻璃板唯一的本征绑定 `plate/Glass`（`plateGem/Glass` 仅是定向输入别名）和当前代通过形态仲裁的外部物品前缀；没有对应类型前缀的内部工艺键不冒充公共规则） |
| **`AddonMaterialContributor` & `MaterialRegistrar`** | 材料声明期，在首个 `link()` 前关闭 | 附属声明自有命名空间的元数据、分类/组与过程规则（如 1.8 `MaterialProcessKeys.DECOMPOSITION`）；宿主通过 `MaterialProcessRule<T>` 保留自定义规则对象的扩展能力，自定义值按引用共享，提供方和读取方都必须遵守[只读范围](../../addon/contracts.md#材料与世界生成) |
| **特殊工艺（API 1.9）** | 定义期注册，`READY` 后查询 | `SpecialProcessMethod` 关联 target／reagent 规则，`MaterialCatalog.specialProcesses()` 提供只读方法查询；具体机器行由宿主按已发布形态生成 |

特殊工艺冻结时将产物材料和形态别名解析为规范键，保留候选形态的原有顺序，以便运行期按已发布绑定依次查找。

## 跨代一致性印记（`MaterialPublication.Stamp`）

由于材料目录定义在进程内一次定稿，而 Tag 成分、形态绑定与机器配方随世界或数据包重载多代替换，`MaterialPublication` 维护原子发布的版本戳 `Stamp(revision, materialRevision, compositionRevision, recipeRevision)`：

1. **进程定义提交**：`GTMaterialRegistry.init()` 到达 `READY` 时调用 `materialDefinitionsPublished(materialRevision)` 唯一一次写定基础材料版本，不允许二次改写。
2. **平台代次提交**：每次启动装配或热重载在全部 Tag 候选裁决、有效成分构建、`MaterialFormContent` 绑定刷新以及回收/分解配方重建均成功后，先生成 `candidatePlatformGeneration(compositionRevision, recipeRevision)` 候选，再在服务端运行时配方发布完成（客户端为炉配方桥应用完成）后调用 `commit(candidate)`。
3. **可读代次不同于最后成功代次**：`MaterialPublication.current()` 只标记上次完整成功。重载失败也会发布新的可读版本，使用本次有效标签及机器安全基线；按材料事实缓存的消费者使用 `ItemMaterialForms.revision()` / `ItemMaterialRegistry.compositionRevision()`。数据包形态裁决与材料索引、目录共用一份快照。加载裁决只生成不可变输入；构建线程使用新输入，同步发包只读已发布裁决。临时配方表准备失败不会提前切换裁决，降级时则发布与本次有效标签对应的裁决。配方管理器和机器表仍依赖服务端同步发布边界。
