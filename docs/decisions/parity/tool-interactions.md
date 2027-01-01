# 工具交互行为

本页记录 CE 与原版 GT6 在工具交互上的行为差异。它们落在真实 `//?` 分支附近，但分支本身通常是平台 API 或类落点差异；折叠分支时不能改掉这里的行为。

| 内容 | 差异 | 原因 |
| --- | --- | --- |
| `isInteractionTool` | 保留 `isTool(stack)` 守卫：没有 `GT.ToolStats` 的手工工具堆叠不算交互工具；电动工具（含无头空机身与无电工具）保持工具身份识别以防右键机器误开 GUI，实际交互放行统一由 `GTToolHelper.matchesTool` 与 `ElectricToolItem.canInteract` 拦截（详见[电动工具模块化重构](electric-tool-modularization.md)）。原版按物品基础 `toolType()` 计算合成损耗，不按口袋工具当前模式。 | 防止空电动工具右键机器误弹 GUI，同时确保未组装或断头机身不会触发实际工具交互；见 `GTToolHelper.isInteractionTool`。 |
| plunger | 配方机每次最多 1000 mB，按输出罐、输入罐顺序处理一处；抽出后交给 `GarbageData`。 | 与原版 `Behavior_Plunger_Fluid` 一致，输出优先。与自动输出共用 `MachineTanks` 传输锁。 |
| igniter | 物品级点火已存在；`BasicMachineBlock.useRemainder` 对会消费点火器的宿主返回 `PASS`，避免 GUI 吞掉点火。 | 原版 `Behavior_FlintAndTinder` 在方块拒绝后执行；CE 的机器 GUI 不能抢先消费。 |
| 封面工具守卫 | 封面过滤器的工具判断用 `PanelCoverHost.consumesTool`，由宿主按实际工具动作决定；静态列表会漏 igniter/plunger、多 soldering_iron。 | 原版静态列表跨宿主近似；CE 改为宿主守卫，见 `UtilityCoverInteraction.use`。 |
| 胶带合卷 | 合并四卷旧胶带的剩余用量，结果最多一整卷。 | 成分随剩余用量缩放，合卷后的可回收材料受输入约束。见[物品成分解析](../material-system/item-composition.md#从当前配方反推成分)。 |
| 拆解覆盖板回收 | 拆除机器、管道或线缆（含红石线缆 `SignalWire` 上附着的原版红石火把、红石中继器等附加覆盖物）时，覆盖板与附加物均不随原版 NBT 打包进宿主方块物品，而是经由 `CoverDrops` / `ComponentCoverStorage` 拆分单独掉落并剥离面板运行态；使用扳手、活动扳手等可自动收集工具拆解时，覆盖板同样优先尝试插入玩家背包，满则溢出掉落。爆炸与机器自爆场景遵循**“与机器共存亡”原则**：外部爆炸（TNT、苦力怕、锅炉冲击波、GT 炸药等）或机器自身爆炸（带压锅炉拆爆/过压/过热自爆、机器过载自爆、坩埚爆炸物自爆等）破坏宿主时，若该次爆炸导致宿主方块本体掉落，其上附着的覆盖板一并拆落；若该次爆炸导致宿主方块消失无掉落，其上附着的覆盖板一并消失、不再单独弹出。 | 保持宿主物品干净、避免重复或非法跨宿主附板，同时保留原版扳手拆解自动入包的收集体验，并在爆炸破坏时与原版 GT6 覆盖板随机器本体同存同亡的直觉保持一致；见 `CoverDrops`、`CoverHostHooks` 与 `CoverHostBlock`。 |
| 流体容器与创造无限流体储罐 | 删除原版 `FluidDisplayItem`（`gt6ce:fluid_item_*` / `gt6ce:fluid_display`），改为单一方块/物品注册的创造无限流体储罐 `gt6ce:creative_fluid_tank`（目标流体存于 `BlockEntityData` 的 `gt.creative_fluid` 键），空罐与原版水、熔岩预填储罐三项紧邻归入 `fluid_containers`（流体容器）创造标签页与 EMI/JEI 侧边栏（不分组），不另设刷屏的创造流体标签页。放置态无限供液、免疫高温/腐蚀/气体/导电限制、支持六面覆盖板与扳手自动输出；已锁液态允许同类流体输入并直接吞掉（空罐与异类流体拒绝），并仅允许创造模式通过 GUI（支持 JEI/EMI 幽灵拖拽与清空）设定目标流体，不支持手持容器右键空储罐设定；手持预填态不潜行右键流体目标直接灌满且不消耗自身，潜行或点击非流体方块时放置为方块。EMI 收敛为单一纯公开 API 薄包装 `CreativeFluidEmiStack`（零 Mixin），仅托管 GT6CE 自有流体（侧边栏沿用 `real_fluids` 折叠组保留，作弊点击给予对应预填创造储罐，并完整保留 GT6 流体原生详情 Tooltip），原版与第三方流体保持 EMI 原生显示与给桶行为；纯 JEI 通过幽灵拖拽设定。容器交互口径统一收敛至 `FluidContainerInteraction`：GT6CE 自身容器（`gt6ce:*`）在创造与生存模式均按生存置换结算；原版桶与第三方容器（非 `gt6ce` 命名空间）在创造模式下灌液不消耗手中满容器，取液（填充容器）时保留手中空容器并按原版创造水桶口径将满容器交付背包（已有相同满容器时不重复堆入），生存模式行为不变。流体滤网盖板按固定 1000 mB 只读取样，物体滤网/吸取盖板与有限流体合成配方拒绝预填创造储罐。 | 统一放置态无限流体源与便携灌液体验，消除数百项临时展示物品注册与双 EMI 包装分裂，并使原版桶/第三方容器在创造模式下的灌液与取液手感均与原版水桶一致。 |
| 筛选覆盖板覆写与掉落 | 已贴附的 `item_filter`、`item_retriever_cover`、`fluid_filter` 与 6 种可筛选物流总线允许持不同的有效样品右键直接覆写，无须像原版 GT6 那样先用软锤清空。前两种覆盖板只认物品类型，忽略耐久和附加数据；持同种物品再次右键只消耗交互，不改写样品或切换模式。预填创造无限流体储罐只可用于流体筛选。软锤清空样品但保留黑白名单；三种独立覆盖板在 1×1 合成格中自重置时连同黑名单一起清空。撬棍拆下或破坏主机时，`CoverStackData.detached` 为三种独立覆盖板保留目标和 `gt.cover.inverted`，其中物品筛选与取回覆盖板移除旧 `gt.filter.wildcard`，只保存一件无附加数据的样品。物流总线不参与这项转换；非筛选覆盖板的 `gt.cover.inverted` 和总线的 `gt.logistics.value` 等面状态仍会剥离。物品栏通过 `gt6ce:cover_inverted` 显示黑名单样式；`retrieveritem` 的 `normal.png` 左上角为亮色，`inverted.png` 左上角为黑色。 | 保留工具交互优先和直接换料。与原版 `AbstractCoverDefault.getCoverItem` 不打包 `mVisuals`、拆下后回到白名单不同，拆下的覆盖板可带黑名单复用；旧覆盖板与配置相同的新覆盖板可堆叠。 |
| 覆盖板宿主准入与旧档存量清理 | 覆盖板宿主边界对齐原版 GT6：原版不继承 `TileEntityBase04Covers` / `TileEntityBase06Covers` 或 `allowCovers` 恒为 `false` 的方块（金属箱/战利品箱、化学电池、电池块、ZPM 模块、流体泉、地上石头、三明治、地牢传送门、矿堆、加工工具、模具、瓶箱等）不再承载覆盖板；木桶/塑料流体储罐（`TankSpec.TankType.WOOD_BARREL` / `PLASTIC_CANISTER`）仅允许装饰性覆盖板，金属大容量存储、物流大容量存储与物品木桶（`MassStorageBlockEntity`）允许全部覆盖板。例外：成型的大型坩埚控制器（`LargeCrucibleControllerBlockEntity`）继续保留底面覆盖板支持，详见[大型坩埚空腔与覆盖板边界](large-crucible.md)。移除历史 `recoveryOnly` 恢复通路：旧档中曾贴附在现已禁贴方块上的存量覆盖板加载时直接静默丢弃、不再迁移或拆落。 | 收敛 `CoveredBlockEntity` 与 `CoverHostBlock` 边界，消除中心静态黑名单漏禁、木/塑料桶与大容量存储限制挂反及历史特判包袱。 |

## 与 Stonecutter 分支的关系

- `PoweredToolItem` 接口已移入共享源码集，`ElectricToolItem` 两节点都实现它；`GTToolHelper` 的类型分支随之消失。机器采集判定（`canHarvest`/`harvestSpeed`）统一走 `ElectricWrenchHarvest` 的扳手目标表与品质/速度语义：电锯等非扳手工具不参与机器拆解，电动扳手速度按目录倍率（LV 2 / MV 3 / HV 4）乘头部材料速度。
- `IgnitableBlockHandler` 的 import 和 `hurtAndBreak` 分支是事件总线 API 差异。
- `UtilityCoverInteraction` 的 `level.registryAccess()` 分支是 provider 参数差异。

这些跨版本结构边界见 [Stonecutter 设计](../../architecture/stonecutter/design.md)；行为本身以本页为准。

相关链接：[issue #358](https://github.com/GregTech6CE/GregTech6/issues/358)
