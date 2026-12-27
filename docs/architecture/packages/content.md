# content：定义、目录与游戏内容

core 的 content 描述“有什么”，Minecraft 的 content 将其变为游戏里的具体对象。前者可以包含声明性的规则计算；后者包含 BlockEntity 与游戏逻辑，按实际代码职责界定而非仅凭包名视为不可变数据。

## core：定义与内容表

入口为 [core/gregtech/content](../../../core/src/main/java/gregtech/content)。下表覆盖当前主要子包；运行状态和通用执行机制优先放 engine。

| 包 | 应当承担 | 代表入口/说明 |
| --- | --- | --- |
| `content` | 内容层总体职责说明 | `package-info.java` |
| `content.material` | 材料目录入口、物性规则和稳定符号门面 | `MaterialDefinitions`、`Materials`；读取符号不触发注册 |
| `content.material.catalog` | 解码[内置材料](../resources.md#内置材料维护)、展开替代组，提供特殊工艺和分解规则 | `BuiltinMaterialCatalog`、`MaterialDeclarationDecoder`、`SpecialProcessMaterialFacts`、`DecompositionMaterials` |
| `content.material.generated` | 既有 GT6 字段符号门面 | `ElementMaterials`、`CompoundMaterials`；引用规范目录中的已安装对象 |
| `content.data` | 原版参数、跨领域内容事实与标识表 | `FluidCatalog`、`MaterialGroups`；仅跨领域事实放这里 |
| `content.data.generated` | 尚留存的兼容查询门面和历史字段映射 | `MaterialForms`、`MaterialProcessingTargets`；内置材料事实见[规范目录](../../decisions/material-system/catalog-and-registration.md) |
| `content.recipe` | 具体配方行、合成目录与内容规则 | `AutoclaveRecipeRows`、`ClayMoldCatalog` |
| `content.recipe.generated` | 提取/转换后的原 GT6 配方数据 | `GTAlloyTable`、`GeneratedRecipeSink` |
| `content.machine` | 基础机器种类、材料、面与原版参数 | `BasicMachineCatalog`、`OriginalBasicMachineRules` |
| `content.multiblock` | 原版多方块控制器参数、布局相关定义与 GuideME 场景纯 Java 分层过滤与材料聚合 | `OriginalAdvancedControllerData`、`MultiblockSceneFilter` 等；不访问世界 |
| `content.energy` | 锅炉、轴、引擎、电池等具体设备参数 | `BoilerCatalog`、`AxleCatalog`、`ChemicalBatterySpec` |
| `content.fluid` | 流体目录与原版显示定义 | `FluidDefinitions`、`OriginalFluidDisplayRules` |
| `content.transport` | 物品管、漏斗、面板等种类和传输内容规则 | `ItemPipeCatalog`、`HopperCatalog` |
| `content.transport.fluid` | 流体管、物流储罐和木桶规格 | `FluidTransportDefinitions`、`LogisticsTankSpec` |
| `content.logistics` | 物流核心布局、覆盖板、过滤策略和长距定义 | `LogisticsCoreLayout`、`FilterPolicy` |
| `content.storage` | 容器种类、保险箱锁、垃圾与合成存储规则 | `ContainerStorageRules`、`SafeLockRules` |
| `content.block` | 普通方块的材料、构造、重量与行为定义 | `ConstructionRules`、`BlockMaterialWeights` |
| `content.block.stone` | 石材种类、变体、标志与重量 | `StoneType`、`StoneVariant` |
| `content.block.wood` | 木种定义 | `WoodSpecies` |
| `content.cover` | 覆盖板类型规则与几何定义 | `ComponentCoverRules`、`CoverPlateGeometry` |
| `content.tool` | 砧、工具、锻造、冲压的目录和规则 | `AnvilForgingCatalog`、`AutomaticToolRules` |
| `content.nuclear` | 燃料棒、冷却剂与核合成目录 | `ReactorRodCatalog`、`ReactorCoolantRules` |
| `content.hazard` | 材料危害与防护服内容参数 | `MaterialBlockHazards`、`HazmatSuitCatalog` |
| `content.worldgen` | 矿源目录、矿脉布局与纯岩体生成规则 | `OreSourceCatalog`、`OreVeinLayout`、`RockPocketLayout`，见[矿物与岩石生成](../worldgen.md)。 |
| `content.worldgen.center` | 原点世界、街道与生物群系定义 | `OriginWorld`、`SourceStreets` |
| `content.worldgen.dungeon` | 地牢布局规则 | `DungeonLayoutRules` |
| `content.plant` | 植物种类、生长、浆果与花卉目录 | `BerryBushCatalog`、`BushGrowthRules` |
| `content.bumble` | 蜜蜂种类、遗传、合成与槽位定义 | `GTBumbleSpecies`、`BumbleGenomeRules` |
| `content.food` | 食物/饮料数值、瓶装、罐头与医疗辐射清除行 | `FoodNutritionRows`、`FoodStatisticRows`、`BottleFillingRows` |
| `content.book` | 引导手册目录、合金指南展示规划、书架规则与材料附魔映射 | `GuideBookCatalog`、`AlloyGuidePlan`、`BookShelfRules`、`GTMaterialEnchants` |
| `content.loot` | 战利品、掉落与抽取规则 | `LootChestCatalog`、`MobDropRules` |
| `content.creative` | 创造栏页签与来源内容目录 | `CreativeTabCatalog`、`SourceCreativeCatalog` |
| `content.registry` | 既有内容目录/兼容门面 | `GTMultiItemsGen`、`GTStorageMetals`；原生注册在游戏层 |

## Minecraft：具体内容与注册

入口为 [minecraft/gregtech/content](../../../minecraft/src/main/java/gregtech/content)，两个版本节点还包含同包实现与补充。

| 包 | 应当承担 |
| --- | --- |
| `content.block` | 具体 Block、放置/形状/交互；子包 `energy`、`inventory`、`machine`、`misc`、`plant`、`sensor`、`stone`、`tool`、`wood` 按内容类型分组 |
| `content.blockentity` | 世界中有状态的实例、tick、持久化及游戏资源连接；子包 `energy`、`inventory`、`machine`、`misc`、`sensor`、`tool` |
| `content.item`、`content.item.behavior` | 具体物品（含共享流体展示物品 `FluidDisplayItem`）与组合行为，处理游戏栈和实际交互 |
| `content.entity` | 实际世界实体，如材料箭矢；实体注册沿既有注册入口，渲染留在客户端 |
| `content.registry` | 各内容族的原生注册表与共享目录，如 `GTItems`、`GTBlocks`、`GTBlockEntities`、`GTFluids`、`GTRecipeSerializers`、`GTSpecialOreBlocks`、`GTPlants`、`GTBlackSands`、`GTGrassSoils`、`GTPanels`、`GTRemainingIconBlocks`（NeoForge 节点另有 `GTFluidComponents`）；遵循生命周期，避免过早取值 |
| `content.recipe`、`content.recipe.generated` | 将定义行转成游戏配方、注入/重载与生成规格解析；如 `MachineRecipeBootstrap`、`GeneratedRecipeResolver` |
| `content.data`、`content.data.generated` | 内容数据的原生适配和既有兼容数据；新代码优先放明确领域 |
| `content.machine` | 基础机器定义在游戏侧的物化和调参，如 `BasicMachineDefinitions` |
| `content.multiblock` | `ControllerDeclarations` 绑定具体主控，`ControllerStructureLayouts` 从相同声明提供布局缓存与版本计数；布局与设备规格 |
| `content.material` | 原版物品成分、统一化与模组物品绑定的加载；共享 `MaterialItemCompositions` 汇集两平台纯物品/方块提交 |
| `content.energy` | 能源设备的具体游戏接入 |
| `content.transport`、`content.transport.fluid` | 管道定义物化、物品转移适配及流体 tick 阶段 |
| `content.cover`、`content.logistics` | 覆盖板宿主/交互/信号、`CoverStore` 共享存储与生命周期，及物流核心结构、路由接入 |
| `content.tool` | 工具和砧的游戏配方、工作输入、几何及交互适配 |
| `content.nuclear`、`content.hazard`、`content.damage` | 核网络、辐射、冷却、危险效果与游戏伤害类型 |
| `content.worldgen` | Feature、放置与原生生成注册；`center` 为原点设施与生成事件，`dungeon` 为具体地牢房间与内容 |
| `content.world` | 世界级持久数据，如 `GarbageData`；不是世界生成目录 |
| `content.plant`、`content.bumble` | 植物及蜜蜂的原生内容与世界交互 |
| `content.food`、`content.book`、`content.loot` | 游戏食物、书籍、战利品对象与注入/显示数据 |

`misc` 是既有内容分组，不是任何新业务的默认落点。新增内容先找明确领域；同类逻辑若可共享，应抽取/复用规则，而非在多个 BlockEntity 中复制。

配方机、燃料机、各类转换器、引擎、热机、专用主控和被动端口共用[组合式机器宿主](../../decisions/machine-system/runtime.md#当前试点)。`content.multiblock.MachineDefinition` 将规格注入或方块自带规格的创建路径收口，在构造完成后冻结。`MachineBlockEntity` 把原生加载与卸载转交宿主运行时；具体 BE 自行维护世界索引。普通组件直接构造为字段，需要访问宿主时传入 `context`。主动机器在 `tickServer` 里显式调用组件，被动机器不注册 ticker。新机不要为“带能源”“有结构”增加父类，按需实现 `WithMachineEnergy` 或装配 `StructureLink`。

燃料单机与涡轮通过 `FuelTanks` 共享罐视图；引擎与换热器按需使用 `ProcessTanks`，转换设备通过 `EnergyDeviceSlot` 选择行为。机器仍负责自己的工作顺序、旧存档键和跟踪数据；线网和管道不改用机器逐块调度。

`BasicMachineBlockEntity` 在构造器中装配库存、端口、自动输送、能源与控制，标准工作流直接构造 `new RecipeLine(context, ...)`；聚变堆直接管理自己的作业。菜单与加工共用槽罐，外部能力通过 `MachinePorts` 按世界面查询。大型配方机选择定点来源和结构出口，焦炉与蒸馏塔单独替换输出路线。结构绑定交给 `StructureLink`，主控仍决定额外开工条件、提前排液和停机行为。协议与掉落的显式选择见[主库内部组件](../../decisions/machine-system/runtime.md#主库内部组件)。

`MachineBlockEntity` 继承 `content.blockentity.CoveredBlockEntity`，由后者管理覆盖板生命周期，`ComponentCoverFallback.ownClass` 按类型识别，不按包名判断。继承默认 `getCover` 的宿主使用惰性分配的 `ComponentCoverStorage`；自带槽位的设备自行处理覆盖板访问。`CoverAdmission` 决定哪些面允许安装，例如高级工作台和充能工作台只允许底面与左右两侧。

## 从定义到可用内容

先检查 core 目录是否已有定义，再定位游戏注册及 bootstrap。材料可能涉及前缀、形态、流体、配方和渲染；机器可能涉及 Block、BlockEntity、注册、结构、GUI、同步和资源。只补一张表通常不足以完成内容接入。

涉及跨模组联动时的来源、单位转换与冲突处理提炼到 [integration](../../integration/README.md)；材料目录、形态、成分、回收与分解的系统设计见[材料系统设计](../../decisions/material-system/README.md)，偏离原 GT6 的有意差异登记到 [parity](../../decisions/parity/README.md)。不要因 `Original*` 名字而声称完整还原。生成表来源缺失时先记录局限，参见[生成物说明](../resources.md)。验收与自动化测试范围见下。

材料提示在高级模式下按实际物品状态说明耐久缩放、存储内容与不支持的容器；多材料物品没有主材料时仍可显示有效成分。旧 `bulkRecoveryAllowed` 字段为兼容镜像，不再作为状态依据。

### 浸泡槽的特殊处理

`SharedSpecialProcessRows` 统一生成声明式酸浸配方，包括金、铜、锡、锡石的八条王水配方；`generated/GTOreRecipes` 不再重复注册这八条静态行。该表的原始转换工具未随仓库保存，本次按冻结的 [`GOLDEN`](../../decisions/parity/README.md#上游参照基线) 基线中的 `Loader_Recipes_Ores` 与现存 typed target 局部收口，未重新生成整表。王水仍接收 1 份洁净矿或 9 份小份洁净矿，保留原有用量、流体产物和五个独立的 50% 副产物槽。

过硫酸钠／钾、汞和火石浸洗仍由 `SharedOreWashingRows` 根据洗矿事实生成；它们处理碎矿并产出洁净矿，酸浸处理洁净矿并产出离心矿，属于不同阶段。过硫酸盐保留四种投料组合、900/100 mB 水（经 `gt6ce:any_water` 流体标签收敛三水，试剂经 `gt6ce:bath_reagents/persulfate/{dust,dusttiny}` 物品标签收敛钠／钾盐；若附属另行注册 `Pyrotheum`／`Octine`，火石族同样经 `gt6ce:bath_reagents/firestone/{dust,dusttiny}` 收敛，产物与试剂组成员重叠时退回逐成员具体试剂行以保证精确抵消）和 144/16 tick 比例，不产生蒸汽。浸泡槽造纸接收[木材替代组](../../decisions/material-system/properties-forms-and-tags.md)的粉末，以及树皮和纸粉，流体输入统一为 `gt6ce:any_water`（125 mB）。石化木、钢叶和炙热钢叶不能用来造纸。

`SpecialProcessRecipeTests` 覆盖平台发布的附属流体绑定、不限形态的物品／流体试剂、缺失流体产物整行拒绝、王水完整产物与单一归属、过硫酸盐投料比例与试剂／水标签收敛、洗矿／造纸／切割机／烘干与蒸馏的水标签匹配及 IC2 冷却液的蒸馏水与未蒸馏水区分、43 种矿石的 86 条汞浴配方与汞相校验、钛／铁粉熔炼行，以及竹／橡胶木／处理木粉末的造纸输入。`MachineRecipeExecutionTests` 另以离心机实体流体能力覆盖 100,000 mB 水同位素标签进液扩容、启动与消耗回归。

### 配方候选与查看器

`RecipeInputTags` 声明[可供数据包扩展的公共标签](../../decisions/resource-tags.md)，由 `MaterialTagPack` 发布。`RecipeInputGroups` 只构造配方槽的候选。`privateItems` 同时引用材料形态的等价标签，`privateExactItems` 和 `privateFluids` 保留指定成员。

`ClayMoldRecipePack` 把已注册形态写入工作台原料槽，缺少必需形态时跳过该行。单槽压印保留按材料族划分的配方 ID，双槽压印要求同族原料。发动机、长距离传输设备和活塞也直接在工作台槽内声明候选。

EMI 用所有实际候选建立用途索引。按 `U` 查到配方后，输入槽继续轮播全部可选原料，方便查看替代品。坩埚的代表物别名只用于无分组的槽。JEI 将候选交给原生槽位，由查看器按查询焦点显示。

`MaterialUnitSources` 从已发布的液化炉、挤压机配方收集材料来源。JEI 和 EMI 共用来源列表，挤压机按模具区分可用原料，无需再发布 `smeltable/*` 或 `extrudable/*` 标签。

`BlockLootPack` 仅为使用镐、斧或锹的方块写入原版 `needs_*_tool` 等级。扳手和剪线钳等工具沿用 GT 采集规则。两个查看器插件均不拦截原版 `incorrect_for_*_tool` 页面。

`SpecialProcessRecipeTests` 还检查浸洗转换、木粒产量、木台阶石化、泡沫颜色与批量，以及面板染色候选和移除匹配。压印槽的实际合成由 `CraftingRecipeIssueSmokeTests` 检查。

## 验收

- 新内容按[源码分层](../README.md#第一层源码与依赖)检查依赖，跨版本输入按[跨版本指南](../versions.md)处理。
- 材料、配方、机器、能源、物流、流体、世界生成、工具与食物的单位、概率、注册 ID、序列化键、版本路径与兼容影响必须说明；配方 JSON、生成表与语言键是生产输入，不能统一忽略。
- 机器、多方块、能源、物流、流体与覆盖板的转移要验证失败路径、守恒、方向、区块卸载与重载；机器 tick 与交互还要在客户端与专用服务端分别确认。
- 资源改动按[资源指南](../resources.md)与[组装检查](../../development/validation/checks/assemble.md)核对版本路径、引用和发行包内容。
- 修改配方匹配或产出后，运行 JUnit 静态配方案例与对应节点的 GameTest 配方案例；修改机器、能源或流体行为后补对应 GameTest 或游戏内验证。

## 自动化测试范围

- JUnit
  - 配方 JSON 与 core 表的静态案例；配方行、成本、并行、输出空间与序列化 roundtrip。
  - 材料模型、成分、形态与前缀、统一化与重复 ID；材料相关配方匹配。
  - 能源类型转换、门控与存储状态；物流路由、批量存储与槽位布局。
  - 矿脉、纯岩体、地牢布局与原点世界的纯规则；矿脉模式持久化与旧数据迁移。
  - 砧配方成本、工具磨损、坩埚热量与物料比例、食物数值与瓶装返还、战利品概率。
  - 长流体存储、物性与管道安全；核燃料棒、冷却与辐射的纯计算。
- GameTest
  - 配方加载、合成匹配、tag 成员、`RecipeMap` 注册与机器配方执行。
  - 方块实体 tick、输入消耗、输出阻塞、能量不足与错误流体；多方块成形、失效与恢复。
  - `FluidToolAccessTests` 覆盖声明式燃料机旧档、超额保存、缓存视图、转向、卸载与恢复回调、同位替换，以及涡轮仅同步成型位。
  - `MachineRecipeExecutionTests` 检查配方机转向、卸载及同位替换后的缓存面权限；`RecipeProcessorJobStateTests` 检查普通槽、药水槽和带数据长量罐的完整重读。
  - `EnergyNodePortRulesTests`、`FluidToolAccessTests` 检查同类主副口、启动欠费恢复、尾气堵塞和发电扣账。`MachineRecipeExecutionTests` 用成型回调夹具检查焦炉续火、聚变充能等待、自动开关与部分交付读档，不替代完整结构和能量环实测。`RecipeProcessorJobStateTests` 还检查同 tick 换表和完整重读。
  - 线缆、管道、轴、电池、覆盖板与储罐的实际传输、断开与方向变化。
  - 材料物品/方块注册与统一化；矿脉或结构的注册存在性。
- 现有测试集
  - `MaterialCatalogIntegrityTest` 核对源码、生成清单和注册初始化；`BuiltinMaterialCatalogTest` 和 `MaterialDeclarationDecoderTest` 覆盖替代组展开与[字段约定](../../decisions/material-system/builtin-catalog-json.md)。
  - `MaterialRegistrationTest` 与 `MaterialCatalogTest` 提供材料目录、身份与规则校验，以及独立 JVM 内的附属 SPI 合并与冲突隔离回归；契约与不变量见[材料系统设计](../../decisions/material-system/README.md)。
  - core 静态 TSV 与 GameTest TSV 由对应 JUnit/GameTest 维护；用例覆盖物品管道路由与调度回归。
  - `core/src/test` 的材料目录、标签名翻译、熔融浇筑与配方引擎测试；`api/common` 的材料、机器、能源模型测试。
  - 机器 tick、多方块、能源网络、物流、世界生成完整流程等仍是待补范围。
