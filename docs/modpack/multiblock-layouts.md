# 多方块布局数据包

本页说明 `data/<namespace>/gt6ce_layouts/<machineType>.json` 的覆盖范围与字段规则。通过脚本生成布局见 [KubeJS 集成](kubejs.md)；Java 附属主控声明与多方块运行时边界见 [附属契约与边界](../addon/contracts.md#机器多方块与行为)。

返回 [整合包与脚本扩展](README.md)。

## 覆盖范围与重载

- 数据包路径为 `data/<namespace>/gt6ce_layouts/<machineType>.json`。
- 仅用于整体替换已有且可替换的附属或脚本机器布局；**不能覆盖 GT6CE 内置多方块布局**，也不注册新的主控方块。
- 替换是全量覆盖，省略的旧单元、约束或端口规则不会从原布局继承；省略 `constraints` 表示无约束，省略 `ports` 表示无附加端口限制。
- 重载后，服务端结构匹配缓存、部件归属与客户端 `ControllerStructureLayouts` 缓存（供 GuideME 3D 多方块指南轮询刷新）会同步失效并重建。

## 布局字段

| 字段 | 含义 |
| --- | --- |
| `cells` | 固定单元数组。每项含整数 `right` / `up` / `back`、`match` 与 `role`；主控位于原点，不能将原点声明为部件。 |
| `match` | 已注册部件名、方块 ID（`namespace:block`）、方块标签（`#namespace:tag`）、`air` 等匹配条件，或上述选择的数组。 |
| `role` | `StructureRole` 名称（如 `casing`、`item_input`、`fluid_output`、`item_fluid_io`，忽略大小写）；普通方块只能使用 `casing`。 |
| `design` | 可选部件外观编号（`0`–`255`），校验目标部件是否支持该编号；省略表示不改外观。 |
| `repeats` | 重复组数组：唯一 `key`、锚点 `up`、份数 `min`/`max`（`max: -1` 使用宿主安全上限）、可选 `step`（`1` 或 `-1`）与组内 `cells`（组内 `up` 相对锚点）。 |
| `constraints` | 按世界实际匹配结果执行的附加约束，见下节。 |
| `ports` | 挂在单个单元（含重复组单元）上的通道访问限制，见下节。 |

## 世界匹配约束（`constraints`）

支持两种约束对象：

- `{"type": "count", "match": "steel_wall", "min": 2, "max": 4}`：统计实际匹配的单元数（含重复层，不含主控；`max: -1` 表示无上限）。
- `{"type": "same_block", "role": "casing"}`：要求选中单元使用相同的方块注册身份（不要求朝向状态一致）。

`match` 与 `role` 均为可选选择器：同时省略选中全部声明单元，同时提供时取交集。未知字段、非法范围或无法选中任何声明单元的约束会在加载时报错。

## 端口规则（`ports`）

单元内可声明 `ports` 对象，允许的通道键为 `item_input`、`item_output`、`fluid_input`、`fluid_output`、`energy_input`、`energy_output`：

```json
"ports": {
  "item_input": {"faces": ["front"], "slots": [0], "filters": ["minecraft:iron_ingot"]},
  "fluid_output": {"faces": ["back"], "slots": [2], "filters": ["#minecraft:water"]}
}
```

每个通道支持以下字段：

- `faces`：相对主控的 `front` / `back` / `left` / `right` / `top` / `bottom` 数组。省略表示六面放行，空数组关闭该通道；受限时无方向能力请求不能绕过限制。
- `slots`：物品或流体聚合接口的零起始索引，省略或空数组表示不额外限制（流体槽为输入在前、输出在后）；越界或主控不支持精确槽位访问时报错。
- `filters`：物品/流体注册 ID 或 `#tag` 数组，数组内取并集，并与面、槽位、角色限制取交集；省略或空数组表示不过滤。

`ports` 只能在角色已有权限内进一步收紧，不能让纯壁板获得能源或物品接口，也不能把主控输入槽变为输出槽。能源通道不允许声明 `slots` 或 `filters`。未知字段、未知资源 ID 与角色不支持的通道均会报错。
