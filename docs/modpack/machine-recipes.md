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
- 移除条件中省略 `count` 表示不限数量；省略 `chance` 或设为 `0` 表示不限概率；省略流体 `amount` 表示不限数量；`material` + `form` 若未知或无形态，记录诊断且不匹配。
- 移除文档不允许携带 `priority`。
