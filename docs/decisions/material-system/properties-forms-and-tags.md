# 属性、形态与标签体系

本文界定材料内部物性与能力、定义期形态规则与真实游戏绑定之间的分层边界，并将长期混用的四类“标签”概念（分类 Tag、能力 Flag、替代组与 MC 资源 Tag）拆分为各自正交的模型与消费者。

## 稀疏规则、类型化属性与布尔闭包

- **固有物性与过程规则分离**：熔点、沸点、密度与化学式归属规范主定义，通过 `MaterialProperties` 中的强类型 `PropertyKey<T>` 对外暴露。燃料（`FuelRule`）、矿石加工（`OreProcessingRule`）、单跳加工目标（`MaterialTarget` 为粉碎、熔炼、压粉目标）与分解规则（`MaterialDecompositionRule`）则作为稀疏规则通过 `MaterialProcessKey<T>` 挂载在辅助定义上；缺失规则代表“不具备该能力”，借此区分“无能力”与“零灰烬”等零值能力。
- **多组件燃料一致性**：计算多组件物品燃料时，热值与灰烬从同一完整组件集合结算；同种灰烬合并，不同灰烬混杂或超出单槽上限时拒绝燃烧，不再任取首个组件代表整体。
- **扩展性与不可变契约**：`MaterialProcessRule<T>` 保持对附属自定义类型的值扩展性而不作高开销深拷贝，但协议规定调用方在提交注册后不得变更所传入的值对象；属性键注册出现同键异类型时立即失败。
- **顺序无关的布尔闭包**：`MaterialPropertyRules` 与 `MaterialRoleFlags` 对布尔标志位执行确定性收敛——例如气体隐含液体性质，离心或电解规则单向投影为 `DECOMPOSABLE` 兼容标记；相互冲突的标记（如同时存在 `FLAMMABLE` 与 `UNBURNABLE`）或缺失必要数值依赖的能力在 `READY` 前报错拒绝。

## 定义期形态规则与运行期绑定

系统将“设计规则允许生成什么形态”与“游戏中实际注册了什么对象”明确拆为两层：

- **目录声明**。内置材料通过 [JSON](builtin-catalog-json.md) 的 `forms` 数组声明生成资格。粉末、锭、零件等复用形态组，铁轨使用 `RAILS`，四种机器外壳使用独立的 `MACHINE_CASINGS`。形态组和精确前缀均使用固定名称，目录构造时拒绝拼写或大小写错误。
- **精确前缀与迁移**。`round`、`toolHeadArrow`、`toolHeadHammer`、`plateGem` 和部分 `lens` 暂以精确前缀声明保留迁移前的注册集合。资格相同的前缀留待形态和矿石链审查时合并。当前 `LENSES` 同时参与原版车床的宝石板转环判定，精确的 `lens` 只开放透镜物品。合并前需同时核对物品和车床配方。 [#469](https://github.com/GregTech6CE/GregTech6/issues/469) · [#470](https://github.com/GregTech6CE/GregTech6/issues/470)
- **矿石与世界生成**。内置材料用 `ORES` 同时开放常规矿石、小矿石、原矿储存块和加工形态。`MaterialInfoRegistry.hasOreInput` 复用 `oreRaw` 的生成条件，副产物表不授予选矿资格。只需要小石块的非矿石材单独声明 `rockGt`。底层仍支持只开放加工形态的 `ORE_PROCESSING` 和单独开放储存块的 `blockRaw`，内置目录不使用这两项例外。实际矿脉由矿源目录及世界生成声明配置。详见[多余形态清理](../parity/illusion.md)。
- **加工属性**。鱼肉和兽肉的生、熟、腐烂形态都具有 `MEAT`、`FOOD` 和 `MORTAR`，允许研磨。可烧制的生肉粉按 `FOOD` 进入烟熏炉。树皮每 U 燃烧 100 tick，产出 1/9 U 灰烬，干树皮按半 U 计。燃料时间和灰烬量取自同一条 `FuelRule`。
- **木材替代组**。`AnyWood` 合并 `AnyUntreatedWood` 与 `AnyTreatedWood` 的直接成员，供切割机和木螺栓配方展开。`AnyWoodOrPlastic` 在此基础上纳入塑料组和石化木。浸泡槽造纸和木杆、木板块的燃料下限对内置材料使用 `AnyWood`，对附属材料继续接受 `WOOD`。内置组缺失时查询直接报错。
- **钢叶、炙热钢叶与树皮**。两种钢叶保留 `MAGICAL` 和金属合金属性，均不声明 `WOOD`，以保持硬锤、手钻和金属手搓配方资格，避免替代工具木柄、木瓶子箱螺栓或木擀面杖原料。炙热钢叶工具沿用烈焰棒柄。树皮单独声明燃料与造纸用途，也不声明 `WOOD`。钢叶、炙热钢叶、树皮的动态粉碎工作量系数分别为 1024、1280、256，实际耗时还取决于投入量。
- **流体相态**。`GASES` 和 `LIQUID` 至多声明一个常态相，`MOLTEN` 独立声明熔融形态。共享流体目录归并专用流体与旧字段别名，定义期规则和原生绑定使用该目录的相态。
- **热回收**。`MOLTEN` 决定是否提供熔融形态，`THERMAL_MOLTEN` 和 `THERMAL_LIQUID` 决定熔炉或熔化器能否把已注册流体作为回收输出。形态与工艺是独立的长期契约，熔融流体可供铸造等用途，热回收使用显式单位绑定或单独的工艺资格。本次迁移沿用既有配方准入，调整熔融流体保留范围时再核对相应的回收输出。 [#369](https://github.com/GregTech6CE/GregTech6/issues/369)
- **定义期形态规则（`MaterialFormRule` / `Material.formRules()`）**：
  - 在材料初始化 `READY` 后即可查询，统一反映 item、block、fluid 形态的允许规则、默认材料量及请求来源（标准表单、特定请求、`polymer`/`wire` 请求或强制规则）。
  - 引用未知加工目标形态在 `READY` 前失败；`Material.forms()` 与 `Material.hasForm(form)` 仅查询物品前缀。
- **运行期实际绑定（`MaterialFormBinding` / `MaterialFormBindings`）**：
  - `MaterialFormContent` 在平台注册完原生对象并完成外部 Tag 裁决后，发布各材料在游戏中实际可用的物品、方块与流体实例绑定（有类型的物品、方块前缀来自 `ItemMaterialForms.forms(item)`，而非成分裁决结果）。
  - 同一绑定出现 `MaterialFormKind` 冲突时拒绝发布；配方生成等消费者以实际绑定为准，不对着仅存在于定义规则中但未实际注册的前缀生成悬空配方。

## 物品形态与物理成分分离

采用 [#589 方案 C](https://github.com/GregTech6CE/GregTech6/issues/589)。`ItemMaterialForms` 回答“它能当什么部件”，[成分账本](item-composition.md)回答“它实际含有什么”。两者不从对方的运行时结果推导身份。公共材料目录和附属 SPI 保持原契约，不在此处引入可变部件存档格式。

- **身份与别名**：所有形态查询共用 `FormIdentity`。`identities(stack)` 按主形态、别名顺序返回完整身份，含物品或方块前缀（若有）、主材料、命名角色和矿石宿主 ID。`FormIdentity.Key` 只投影前缀名与主材料名，适用于转换规则和反查，不足以证明部件等价。玻璃板同时提供 `plate` 和 `plateGem`；电线与信号线按尺寸、绝缘状态区分 `wireGtNN` / `cableGtNN`，不因此共享电气行为。
- **静态注册**：原生 `MaterialFormItem` 的形态由 `ItemMaterialForms.freeze()` 统一登记，`MaterialItemCompositions` 遍历这些物品时只提交重量。原版物品不从外部标签反推身份。例如，`vanilla_compositions.json` 用 `prefix` 将海晶砂粒、海晶碎片分别声明为 `gem/Prismarine`、`dust/Prismarine` 输入别名，不改变 GT 宝石和粉末的默认输出。
- **矿石宿主**：按栈上母岩状态选择工艺键，保留原生普通矿或小矿的方块前缀。已知母岩材料放入 `host`；即使砾石和泥都没有对应材料，`hostId` 仍区分它们，不能只比 `oreDust` 键。`processingPrefix(item)` 仅投影加工规则所用前缀，原版石底矿的形态键不授予 GT 矿石的加工倍率。
- **固定部件**：工具头、箭、子弹的主材料用量和固定副材料由 `MaterialPrefix` 声明。钢钻头的主材料与底座虽同为钢，形态仍保留 `base`，只有物理账本合并重量。空弹药可有箭杆或弹壳、发射药；不能因此把它们认作主材料。
- **消费口径**：完整身份保留显式 `Empty` 和受损物品。装配、通化机和形态转换用 `forms(stack)` / `matches` 或物品前缀投影 `itemForm(stack)`，默认排除空材料与受损栈。只接受 GT 原生实现的装弹、覆盖板等用 `nativeItemForm(stack)` 或 `nativeBlockForm`，不把统一化或标签别名当成有原生行为的对象。需要纯材料替换、单位换算或统一化时才用 `MaterialEquivalence.pureForms` / `pureBlockForm` 联查两套事实。
- **来源与重载**：显式声明优先于原版统一化，二者在 `freeze()` 后固定。相同来源的矛盾声明报错；有意的多形态在同一声明中列出。生成资源包通过 `registeredIdentities`、`registeredForms` 和反查 `registeredItems` 只读取静态身份，不把上次重载吸纳的外部物品再导出。`ItemFormTags` 只接受受支持的限定标签，拼写别名去重，不能以标签认证固定复合部件。外部碎岩与单股裸线可声明配方身份，但不凭此自动增加回收材料。若仍有多个候选，拒绝该物品的标签形态并通过 `conflicts(item)` 和日志保留诊断。
- **配方标签**：已注册前缀都可查询，但只有允许导入的子集能从标签声明新身份。`gt6ce:<前缀>/<材料>` 和 `gt6ce:crafting_inputs/<等价组>/<材料>` 展开后按当前代有效身份过滤；`dust/clay` 是明示的特殊组，只接纳黏土族整份粉，不把各成员的主材料改成 Clay。错贴铁杆标签的原版木棍仍只能作木棍；外部物品同时声明铁杆和铁锭时，两者都不能用。过滤不改写原标签，普通 `c:` / `forge:` 输入、集合标签及联合输入中的显式物品分支仍按其自身规则匹配。

## 四类标签与替代组的正交边界

| 类别 | 权威模型与来源 | 允许用途 | 显式禁止的行为 |
| --- | --- | --- | --- |
| **描述性分类 Tag** | `DataKey` 与 `Material.tags()`（内置分类源自目录；附属可声明带自身命名空间的分类与包含关系） | UI 展示、筛选、附属按分类检索；包含环与未知引用在 `READY` 前失败 | 赋予物品生成、回收、燃料或分解等机械能力（“金属分类”不自动生成锭或熔融能力） |
| **行为能力 Flag** | `MaterialProperty` 布尔标志集合（经确定性闭包收敛） | 表达可锻造、酸性、易燃等加工或物理性质 | 作为形态声明的回退入口，或绕过 `MaterialDecompositionRule` 开放分解配方 |
| **材料替代组** | `MaterialGroupKey` / `MaterialGroup`（来自 [groups.json](../../../core/src/main/resources/gt6ce/materials/groups.json) 与 `AddonMaterialContributor` 组声明） | 承接 `Any*` 等等价组匹配（如工具头与特定工艺槽位中的材料替代） | 通过 `setRegistration` 将组成员合并为同一真实材料；组本身不可拥有独立物性与 ID；组嵌套禁止环路 |
| **原生资源 Tag** | `MaterialEquivalence` 集中维护常见前缀的拼写别名（如 `aluminium`/`aluminum`）与资源 Tag 映射 | 从静态形态导出资源 Tag；重载时独立裁决外部形态，只有具备已知重量规则的候选才提交给成分裁决 | 反写材料目录生成规则、凭多 Tag 猜测材料份量，或在重载时创建/删除原生物品 |

## 配方输入与公共标签

哪些候选留在配方槽内、哪些分类可以发布到数据包，以及公共标签的成员边界和查看器展示方式，见[资源标签分级与准入规范](../resource-tags.md)。
