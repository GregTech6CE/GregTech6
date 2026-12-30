# 机器配方数据包

本页说明 `gt6ce:machine` 与 `gt6ce:machine_removal` 数据包配方的路径、应用顺序与字段规则。KubeJS 脚本简写见 [KubeJS 集成](kubejs.md)；Java 附属将自有 `RecipeType` 接入 overlay 的方式见 [附属契约与边界](../addon/contracts.md#互操作与查询)。

返回 [整合包与脚本扩展](README.md)。

## 路径与应用顺序

数据包文件放在目标版本对应的配方目录：1.20.1 Forge 为 `data/<namespace>/recipes/`，1.21.1 NeoForge 为单数 `data/<namespace>/recipe/`。

每次启动或重载按固定顺序执行：

1. 恢复基线静态配方；
2. 重建标签解析与生成行；
3. 应用全部 `gt6ce:machine_removal` 移除规则（仅匹配基线与生成行）；
4. 应用全部 `gt6ce:machine` 追加规则（面对移除后的最终静态集合）。

同一配方表中，显式 `priority` 较高的行优先匹配；优先级相同时保持发布顺序。

修改参与成分反推的工作台配方或机器配方后，重载会同步刷新对应物品的成分，规则见 [从当前配方反推成分](../decisions/material-system/item-composition.md#从当前配方反推成分)。

## 追加配方（`gt6ce:machine`）

下列 JSON 仅作字段结构示意，标签是否存在取决于目标平台与整合包环境：

```json
{
  "type": "gt6ce:machine",
  "map": "gt.recipe.crusher",
  "item_inputs":  [{"item": "minecraft:stone", "count": 1}],
  "fluid_inputs": [{"tag": "gt6ce:any_water", "amount": 1000}],
  "item_outputs": [{"tag": "forge:gravel", "count": 1, "chance": 10000}],
  "fluid_outputs":[{"fluid": "minecraft:water", "amount": 100}],
  "eu_per_tick": 16,
  "duration": 20,
  "special": 0,
  "priority": 5
}
```

字段约束：

- `map`：内部配方表名（如 `gt.recipe.crusher`），不是注册 ID；未知表名直接拒绝该行。追加配方至少需要一个输入和一个输出。
- `item_inputs` / `item_outputs`：每项必须且只能声明一种身份：
  - `item`：物品注册 ID（`namespace:path`）；
  - `tag`：标签 ID（不带 `#`）。输入标签匹配任意成员；输出标签在加载时按注册 ID 字典序取首个成员作为具体产出，空标签拒绝该行；
  - `material` + `form`：材料名与形态名（大小写不敏感），加载时解析为具体物品；追加时未知材料或不存在的形态会拒绝该行。
- 研磨机（`gt.recipe.shredder`）的具体物品输入只匹配该物品，不自动接受同形态的另一个物品。指定原件用 `item`，需要多个候选请显式声明 `tag`。`material` + `form` 仍先解析为该形态的首选物品。参见[回收准则](../decisions/material-system/recovery.md)。
- `fluid_inputs` / `fluid_outputs`：每项写 `fluid` 或 `tag` 二选一，不支持 `material` + `form`。流体输出标签同样取字典序首个成员。
- `count`：省略默认为 `1`；追加时物品输入与输出均须 `>= 1`。
- `chance`：省略默认为 `10000`（万分比）；追加时须 `>= 1`。
- `amount`：流体数量（mB）。追加时 `fluid_inputs` 必填（`0` 表示仅检查流体存在、不消耗），`fluid_outputs` 须 `>= 1`。
- `material_input`：整行的运行时材料单位规则，占用第一个输入槽，每行最多一条，与加载时解析单个物品的 `material` + `form` 是不同概念：
  `{"material":"Steel","units":"2U","forms":["ingot","block"],"rounding":"whole_outputs"}`。`units` 支持 `2U`、`1/2U` 等精确分数，`forms` 须显式列出，`rounding` 取 `whole_outputs` 或 `exact_ratio`。
- `priority`：仅用于追加，省略或 `0` 表示普通行。
- 校验规则：根对象中以 `_` 开头的键作为注释忽略；其他未知字段、重复身份或类型错误均会拒绝该行，且不影响同批次其他有效行。

## 移除配方（`gt6ce:machine_removal`）

```json
{
  "type": "gt6ce:machine_removal",
  "map": "gt.recipe.crusher",
  "item_inputs":  [{"item": "minecraft:stone"}],
  "item_outputs": [{"tag": "forge:gravel"}]
}
```

匹配规则：

- `clear: true` 删除目标配方表的全部静态行，不能与其他匹配条件同时出现。
- 未写 `clear` 时至少提供一个匹配条件；所有条件均须满足。槽位匹配采用集合分配而非顺序贪心，书写顺序不影响匹配结果。
- 局部候选占一个输入槽。具体物品或流体命中任一实际成员即可匹配该槽，标签条件则要求当前标签与候选有交集。同一槽不能满足两个条件。命中后移除整行，例如按红色花卉染液移除面板染色配方时，同一行的其他红色染液也会一起失效。
- 移除条件中省略 `count` 表示不限数量；省略 `chance` 或设为 `0` 表示不限概率；省略流体 `amount` 表示不限数量；`material` + `form` 若未知或无形态，记录诊断且不匹配。
- 移除文档不允许携带 `priority`。

## 读取导出结果与迁移旧输入组

`RecipeDump` 在代表栈旁记录槽位规则。单标签槽带 `tag`，局部候选槽带 `alternatives`，后者列出当前实际成员和用量。代表栈本身不保证可用。`alternatives` 仅供诊断，不能直接写入 `gt6ce:machine` 或移除文档。需要自定义一组输入时，在自己的命名空间定义标签，用 `tag` 引用。

以下 `gt6ce:` 路径已停止随内置数据包发布。继续为旧路径添加成员不会改变相应的内置配方。

- 物品组包括 `bath_materials/*`、`pulp_dusts/*`、`untreated_wood/*`、`wood_pellet_dusts/*`、`petrifiable_wood_slabs`、`stone_dust_blocks/aggregate`、`stone_dusts/*`、`silica_dusts`、`clay_dusts` 和 `small_clay_dusts`。原有的 `gt6ce:stone_dusts` 总标签仍保留。
- 流体组包括 `dyes/*`。按具体物品或流体移除原行后，可用自己的标签追加替代行。仍可扩展的水、油和原料分类见[资源标签分级与准入规范](../decisions/resource-tags.md#现有类别与边界)。
- 工作台原料组包括 `molds/forms/*` 及父标签 `molds`、`engines/*`、`long_distance/*` 和 `technology/piston_ingots`。要修改槽内候选，按原配方 ID 覆盖工作台配方，例如 `gt6ce:clay_molds/imprint_214_anyiron`。压印配方按材料族分行，修改双槽配方时要保持同族要求。
- `smeltable/*` 和 `extrudable/*` 已由材料单位配方的来源页取代。要改变可用原料，请修改对应的材料形态绑定或配方，仅向旧标签添加成员无效。

迁移按材料合并物态的旧标签时，原 `gt6ce:fluid` 和 `gt6ce:fluid/<材料>` 在物品、流体注册表中都已停用。流体槽请指定实际 ID，例如气态砹用 `gt6ce:astatine`，熔融砹用 `gt6ce:molten_astatine`。若确实需要两者互换，可在自己的数据包里定义流体标签。物品标签 `gt6ce:material/astatine` 还包括其他材料形态，仅适合按材料检索。

查询特殊工艺时使用具体的目标或试剂标签，例如 `gt6ce:special_process/aqua_regia_leaching/reagent`。标签成员由工艺规则导出。GT6CE 不再自动创建 `gt6ce:special_process`、`gt6ce:technology`、`gt6ce:ammunition` 或 `minecraft:mineable` 顶层标签。

GT6CE 向 `c:storage_blocks/<材料>` 和 `forge:storage_blocks/<材料>` 写入成员时，每种材料只选一种可逆储存形态。需要特定粉块的配方可选用 `gt6ce:block_dust/<材料>`。需要铁粉块或磁铁矿砂作为作物基底的附属，可在自己的方块标签中分别加入 `gt6ce:block_dust_iron`、`gt6ce:sand_magnetite`。
