# 内置材料目录与启动期 JSON

**状态：接受。** 每种材料用一份 JSON 声明，无需再为 JVM 的单方法字节码上限拆分 Java 表。材料决定要注册哪些物品、方块和流体，因此模组在静态注册前读取一次。数据包不能覆盖材料，`/reload` 也不会重新读取。安装、排序和冻结见[目录声明与生命周期安装](catalog-and-registration.md)。

## 资源布局

[材料目录](../../../core/src/main/resources/gt6ce/materials)下的 `elements/`、`compounds/`、`ores/`、`stones/`、`woods/`、`special/` 只放直接子文件，文件名匹配 `[a-z][a-z0-9_]*[.]json`。**路径只用于查找，材料身份由 `name` 和 `id` 决定。** 更改或删除已有身份须评估存档兼容性。

[构建生成的清单](../../architecture/resources.md#内置材料维护) `index.json` 包含整数 `version: 1` 和非空数组 `materials`，按 ASCII 升序列出不重复的相对路径，分隔符为 `/`。替代组单独从 [groups.json](../../../core/src/main/resources/gt6ce/materials/groups.json) 读取，不列入清单。

## JSON v1：材料

示例：[铁的原子、工具和矿石参数](../../../core/src/main/resources/gt6ce/materials/elements/iron.json)、[树皮的组成和燃料残留](../../../core/src/main/resources/gt6ce/materials/compounds/bark.json)。字段和枚举区分大小写，不允许重复键。只有 `texture` 可为 `null`。整数不接受字符串、小数或指数写法；浮点数须非负、有限，不接受 `-0.0`。

| 必填字段 | 约定 |
| --- | --- |
| `id`、`name`、`localName` | ID 为整数 1–9999，规范名匹配 `[A-Za-z][A-Za-z0-9_]*`。本地名单独填写，如 Iron 的 `Fe`。 |
| `color`、`texture` | 颜色为 `#RRGGBB`；纹理为 [modeled()](../../../api/common/src/main/java/gregtech/api/material/MaterialTextureSet.java) 中的枚举名或显式 `null`，后者不同于 `DULL` 或 `NONE`。 |
| `physical` | `meltingPointKelvin`、`boilingPointKelvin` 为非负整数（K），`density` 为 float。可选的 `atomicProperties` 默认 `GT6_DEFAULT`；指定时须填齐 `protons`、`electrons`、`neutrons`、`additionalMass` 四个 long，仅最后一项可为负。 |
| `properties`、`forms` | 无重复的字符串数组，可为空。不要填写分解派生属性 `CENTRIFUGE`、`ELECTROLYSER`、`DECOMPOSABLE`。`forms` 区分[形态组与精确前缀](properties-forms-and-tags.md#定义期形态规则与运行期绑定)，如 `LENSES` 与 `lens`。 |

| 可选字段 | 约定 |
| --- | --- |
| `displayName`、`aliases`、`source` | 展示名不可为空白，默认取规范名。别名按规范名格式填写，有序且不重复，默认空数组。来源默认空，指定时须填齐 `id` 和 `name`，不按 Minecraft 资源 ID 校验。 |
| `alpha`、`chemicalFormula` | 透明度 0–255，默认 255；化学式默认空串，保留 Unicode。 |
| `processingFlags`、`classifications` | 无重复的字符串数组，默认空。前者填 `MaterialProcessingFlag` 枚举名，后者只接受 `wood_family`，不授予形态。 |
| `tools` | 须填齐 `types`、`speed`、`durability`、`quality`（int、float、long、int），均非负。省略时使用 Builder 的无工具配置。 |
| `composition` | `divider` 为正 long；`parts` 为有序非空数组，每项含 `material` 和正 long `amount`。保留原始数值，不约分，也不要求总量等于 `divider × U`。 |
| `processes` | 只声明下列工艺。特殊工艺和分解规则由 Java 附加。 |

### 工艺与用量

组成、工艺目标、残留和副产物都引用内置材料的规范名，可前向引用，不接受别名。用量以 GT 原始单位计，1 U = 648648000。工艺目标包含 `material` 和非负 long `amount`。

- `smelting`、`crushing`、`pulverizing` 省略时目标为自身 1 U，**显式 0 不等于省略**。
- `solidifying`、`bending`、`compressing`、`cutting`、`forging`、`smashing`、`working` 省略时不添加对应规则。
- `fuel` 必填 `burnTime`（非负 long，tick/U），可选残留目标 `residue`。燃烧时间为 0 时必须有残留目标。
- `oreProcessing` 的有序数组 `byproducts` 默认空；整数 `oreMultiplier` 和 `processingMultiplier` 范围为 1–127，默认均为 1。可只指定倍率。

## JSON v1：替代组

组名匹配 `[A-Za-z][A-Za-z0-9_/]*`，如 `AnyCoal/Carbon`。组固定使用 ID -1、空纹理和 `HIDDEN`。

- 普通组直接写成员数组，如 `"AnyAshes": ["Ashes", "DarkAshes"]`。按顺序列出材料规范名或组名，数组可为空，成员不可重复或成环。
- 对象形式必填 `members`，可选 `displayName` 和 `membersFrom`。展示名默认取组名，同时用作本地名。
- `membersFrom` 依次复制其他组的直接成员，再追加自身 `members`，不创建嵌套关系。例如 `AnyWood` 复用 `AnyUntreatedWood` 和 `AnyTreatedWood` 的成员。来源组不得重复，也不得声明 `membersFrom`。

## 校验边界

[解码器](../../../core/src/main/java/gregtech/content/material/catalog/MaterialDeclarationDecoder.java)检查字段结构、类型和范围，属性冲突与形态合法性由 [Builder 和材料规则](../../../core/src/main/java/gregtech/engine/material/MaterialDefinition.java)判断。加载失败时保留原始原因，并附上文件路径和可用的材料名。

[材料目录 JUnit](../../development/validation/checks/junit.md#运行命令)对照源码核对清单及顺序，检查严格 JSON 语法和规范引用，并验证注册进入 `READY`。[未知字段检查](../../../core/src/test/java/gregtech/content/material/catalog/CatalogFieldAudit.java)只在测试中运行：解码成功后，未按键读取的固定字段会被报告为未知字段。
