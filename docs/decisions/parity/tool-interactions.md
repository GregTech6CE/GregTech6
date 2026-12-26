# 工具交互行为

本页记录 CE 与原版 GT6 在工具交互上的行为差异。它们落在真实 `//?` 分支附近，但分支本身通常是平台 API 或类落点差异；折叠分支时不能改掉这里的行为。

| 内容 | 差异 | 原因 |
| --- | --- | --- |
| `isInteractionTool` | 保留 `isTool(stack)` 守卫：没有 `GT.ToolStats` 的手工工具堆叠不算交互工具；电动工具（含无头空机身与无电工具）保持工具身份识别以防右键机器误开 GUI，实际交互放行统一由 `GTToolHelper.matchesTool` 与 `ElectricToolItem.canInteract` 拦截（详见[电动工具模块化重构](electric-tool-modularization.md)）。原版按物品基础 `toolType()` 计算合成损耗，不按口袋工具当前模式。 | 防止空电动工具右键机器误弹 GUI，同时确保未组装或断头机身不会触发实际工具交互；见 `GTToolHelper.isInteractionTool`。 |
| plunger | 机器路径先抽输出罐；输出罐为空时才抽输入罐；每次最多 1000 mB。抽出的流体交给 `GarbageData` 丢弃。 | 原版 `Behavior_Plunger_Fluid` 的顺序；CE 把机器路径补进 `BasicMachineBlockEntity.useMachineTool`，见 `purgeTank`。 |
| igniter | 物品级点火已存在；`BasicMachineBlock.useRemainder` 对会消费点火器的宿主返回 `PASS`，避免 GUI 吞掉点火。 | 原版 `Behavior_FlintAndTinder` 在方块拒绝后执行；CE 的机器 GUI 不能抢先消费。 |
| 封面工具守卫 | 封面过滤器的工具判断用 `PanelCoverHost.consumesTool`，由宿主按实际工具动作决定；静态列表会漏 igniter/plunger、多 soldering_iron。 | 原版静态列表跨宿主近似；CE 改为宿主守卫，见 `UtilityCoverInteraction.use`。 |
| 胶带合卷 | 合并四卷旧胶带的剩余用量，结果最多一整卷。 | 成分随剩余用量缩放，合卷后的可回收材料受输入约束。见[物品成分解析](../material-system/item-composition.md#从当前配方反推成分)。 |
| 拆解覆盖板回收 | 拆除机器、管道或线缆（含红石线缆 `SignalWire` 上附着的原版红石火把、红石中继器等附加覆盖物）时，覆盖板与附加物均不随原版 NBT 打包进宿主方块物品，而是经由 `CoverDrops` / `ComponentCoverStorage` 拆分单独掉落并剥离面板运行态；使用扳手、活动扳手等可自动收集工具拆解时，覆盖板同样优先尝试插入玩家背包，满则溢出掉落。 | 保持宿主物品干净、避免重复或非法跨宿主附板，同时保留原版扳手拆解自动入包的收集体验；见 `CoverDrops.dropCover`、`CoverCollectDropMixin` 与 `ComponentCoverRemovalMixin`。 |
| 流体容器与展示物品 | 常规流体容器（`FluidContainerInteraction`、`CrucibleContainerInteraction`、`WoodenBucketItem`）在创造模式与生存模式按同一套存量消耗与置换规则处理；`FluidDisplayItemLike`（含通用载体 `gt6ce:fluid_display`，流体身份存于 `gt.display_fluid` 载荷）作为创造物品保留创造获取门槛（EMI 仅在作弊模式从原生流体代理提取 `gt6ce:fluid_display`，并在索引中隐藏 `gt6ce:fluid_display` 与 `fluid_item_lava` 以防重复），但一旦持有即允许在创造与生存模式灌入储罐、管道、机器、坩埚及 `fluid_funnel`/`cap_nozzle` 且不消耗自身；`tap`/`nozzle` 仍只抽不放，展示物品在任何模式下均禁止饮用。流体滤网盖板按固定 1000 mB 只读取样，物体滤网与吸取盖板拒绝展示物品。 | 常规容器两模式同语义避免创造凭空复制容器与流体；`FluidDisplayItemLike` 作为可由管理端统管回收的创造灌液工具，允许生存手持用于布设或测试产液，同时保留不可饮用与不进物体筛选的边界。 |
| 筛选覆盖板覆写与掉落 | 已贴附的 `item_filter`、`item_retriever_cover`、`fluid_filter` 与 6 种可筛选物流总线允许持不同的有效样品右键直接覆写，无须像原版 GT6 那样先用软锤清空。前两种覆盖板只认物品类型，忽略耐久和附加数据；持同种物品再次右键只消耗交互，不改写样品或切换模式。`FluidDisplayItemLike` 只可用于流体筛选。软锤清空样品但保留黑白名单；三种独立覆盖板在 1×1 合成格中自重置时连同黑名单一起清空。撬棍拆下或破坏主机时，`CoverStackData.detached` 为三种独立覆盖板保留目标和 `gt.cover.inverted`，其中物品筛选与取回覆盖板移除旧 `gt.filter.wildcard`，只保存一件无附加数据的样品。物流总线不参与这项转换；非筛选覆盖板的 `gt.cover.inverted` 和总线的 `gt.logistics.value` 等面状态仍会剥离。物品栏通过 `gt6ce:cover_inverted` 显示黑名单样式；`retrieveritem` 的 `normal.png` 左上角为亮色，`inverted.png` 左上角为黑色。 | 保留工具交互优先和直接换料。与原版 `AbstractCoverDefault.getCoverItem` 不打包 `mVisuals`、拆下后回到白名单不同，拆下的覆盖板可带黑名单复用；旧覆盖板与配置相同的新覆盖板可堆叠。 |

## 与 Stonecutter 分支的关系

- `PoweredToolItem` 接口已移入共享源码集，`ElectricToolItem` 两节点都实现它；`GTToolHelper` 的类型分支随之消失。机器采集判定（`canHarvest`/`harvestSpeed`）统一走 `ElectricWrenchHarvest` 的扳手目标表与品质/速度语义：电锯等非扳手工具不参与机器拆解，电动扳手速度按目录倍率（LV 2 / MV 3 / HV 4）乘头部材料速度。
- `IgnitableBlockHandler` 的 import 和 `hurtAndBreak` 分支是事件总线 API 差异。
- `UtilityCoverInteraction` 的 `level.registryAccess()` 分支是 provider 参数差异。

这些跨版本结构边界见 [Stonecutter 设计](../../architecture/stonecutter/design.md)；行为本身以本页为准。

相关链接：[issue #358](https://github.com/GregTech6CE/GregTech6/issues/358)
