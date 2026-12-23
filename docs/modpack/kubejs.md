# KubeJS 集成

本页说明 GT6CE 向 KubeJS 暴露的扩展子集、脚本入口与跨平台边界。数据包通用字段语义见 [机器配方数据包](machine-recipes.md) 与 [多方块布局数据包](multiblock-layouts.md)。

返回 [整合包与脚本扩展](README.md)。

## 当前暴露的脚本入口

Forge 1.20.1 与 NeoForge 1.21.1 节点各自通过 `kubejs.plugins.txt` 注册原生插件，当前覆盖以下入口：

| 入口 | 用途 | 生效阶段 |
| --- | --- | --- |
| `GT6CEStartupEvents.machines` | 声明 `RecipeTable`、`RecipeMachine`、`FuelGenerator`、`LayoutPart`、`StructureLayout` 及机器绑定 | 脚本启动期 |
| `gt6ce:machine` typed recipe schema | 按数据包同字段名追加机器配方 | 配方重载 |
| `GT6CE.removeMachine(event, spec)` / `GT6CE.clearMap(event, map)` | 删除匹配机器配方或清空整张配方表 | 配方重载 |
| `GT6CE.layout(event, machineType, spec)` | 生成并提交 `gt6ce_layouts` 布局 JSON | 数据生成 / 重载 |

## 配方脚本简写

`gt6ce:machine` 的 typed recipe schema 沿用 [机器配方数据包](machine-recipes.md) 的字段名与规则，物品条目额外支持以下脚本写法：

- 字符串：`"minecraft:stone"`、`"#forge:plates/steel"`；
- 对象：`{item, tag, material, form, count}`（身份三选一，输出可带 `chance`）；
- 目标平台的原生物品栈或输出对象。

## 布局与多方块声明

- 启动期声明多方块主控时，使用 `event.addMachine(controller.withStructure(layout))` 显式绑定结构（旧 `addLayout()` 已移除）。
- 数据生成阶段既可调用 `GT6CE.layout(event, machineType, spec)`（共用数据包解析器，支持 `constraints` 与单元 `ports`），也可通过平台数据生成事件直接产出 JSON（Forge 为 `DataPackEventJS`，NeoForge 为 `KubeDataGenerator`）。
- 机器注册属于启动期，不能在配方或数据生成事件中注册新主控。

## 能力边界与开发运行

- KubeJS 当前只覆盖上述声明与数据子集。材料声明、世界生成、传感器或管道 SPI 使用 [Java 附属 API](../addon/README.md)。自定义机器逻辑、库存和界面由附属自行实现，KubeJS 和 Java 附属 API 均不提供通用机器行为回调。
- 两个节点的 KubeJS 插件、事件对象与序列化实现不同，不能将另一 Minecraft 版本的脚本语法直接照搬运行，必须使用匹配目标加载器的 KubeJS 版本。
- 仓库内使用 `-PkubejsRuntime=true` 启动带原生 KubeJS 依赖的开发实例，运行命令见 [游戏内验收](../development/validation/checks/manual-ingame.md#运行命令)；编写脚本前以目标节点的 `gregtech.compat.kubejs` 实现为准，纯 JSON 解析测试不能替代游戏内脚本加载验收。
