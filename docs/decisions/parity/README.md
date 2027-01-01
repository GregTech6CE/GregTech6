# 与原版的特性差异

本目录是 GT6CE 与原版 GT6（1.7.10）之间有意行为差异及注册项清理的权威台账。改动如果修改了原版 GT6 的实现逻辑，或停注、移除了原版 GT6 的物品、流体与材料，需按对应类别在本目录记录原始行为、当前差异及原因。

## 上游参照基线

精确基线值统一维护在下表，其他文档仅按术语引用本节，不重复硬编码提交号：

| 基线 | 值 | 更新日期 |
| --- | --- | --- |
| `UPSTREAM` | `https://github.com/GregTech6/gregtech6` | |
| `GOLDEN` | `3703e40308c8c030763fd6297dea8b210d2a77b1` | 2026-06-15 |
| `PARITY_TARGET` | `3703e40308c8c030763fd6297dea8b210d2a77b1` | 2026-06-15 |

- **`UPSTREAM`**：原版 GT6（1.7.10）上游仓库及其持续演进流。高于 `PARITY_TARGET` 的新版本按项审计、选择性跟进。
- **`GOLDEN`**：分叉冻结原点，专用于[Java 注释规范](../../development/comments.md)纯数据表逐行来源、[材料移除](material-removal.md)数值 ID 及历史转录锚点，**永久冻结、永不移动**。
- **`PARITY_TARGET`**：已审计上游对齐水位，作为现行行为与跨版本裁决基准；仅在对应上游差量全部移植或在本目录登记偏离后推进（当前与 `GOLDEN` 一致）。

## 差异分类索引

以下仅列已核对的当前差异和历史注册清理，每项一行，按类别拆分如下：

- [世界生成](worldgen.md)：世界生成与矿物生成。
- [脚手架](scaffold.md)：立柱与平台的支撑判定、放置朝向、单格外观和升降操作。
- [物品移除](item-removal.md)：无用物品、重复条目及其替代处理。
- [材料移除](material-removal.md)：停注的材料及其来源模组。
- [流体移除](fluid-removal.md)：重复注册、闲置兼容流体、原版水替代项、无产出流体及随材料停注的生成流体。
- [原版优先](prefer-origin.md)：以原版 MC 物品、流体或方块替代 GT 自有实现。
- [幻觉物品](illusion.md)：重构期凭空产生、原 GT6 不存在的注册项及其清理。
- [流体管网：即时输送与管壁温度](fluid-distribution.md)：旧管存升级、零容量接入、排水覆盖板批次、材质熔断与余温休眠。
- [流体物理参数](fluid-physics.md)：GT 流体运动缩放与坠落伤害的移植决策，含高温液体的已知简化。
- [工具交互行为](tool-interactions.md)：交互工具判定、plunger 抽取顺序、igniter 的 `PASS`、封面工具守卫、拆解覆盖板进背包、流体容器的创造/生存语义、展示物品边界及筛选覆盖板直接覆写与掉落剥离。
- [电动工具模块化重构](electric-tool-modularization.md)：9 条静态空机身配方（6 专用机身 + LV/MV/HV 电动工具动力单元）、动态模块化换头/换电与动力单元互换、动态 3×3 一步直出、机身材质螺丝、断头保机身与原版工作台前后端分离展示。
- [大型坩埚空腔与覆盖板边界](large-crucible.md)：已成型大坩埚两层空腔的防打火与防外部置入、仅限外侧面与底层（含控制器）底面贴板及既有覆盖板时机边界。
- [药水系统移除](potion-removal.md)：移除整套药水系统的决策，含流体、配方表、饮用条目与下游联动；已执行，清理项并入[流体移除](fluid-removal.md)与[物品移除](item-removal.md)。
- [营养系统移除](nutrition-removal.md)：移除五项食物统计、其伤害类型与配置，保留辐射；停注 13 条闭环饮料流体与 `Tea_Ice`，保留瓶装物品。
- [硬币系统移除](coin-removal.md)：移除硬币前缀、物品、硬币堆与铸币模具、渲染、配置与地牢产出；地牢硬币堆位置改由锭堆承接，奖励有意加强。
- [喷漆系统移除](spray-paint-removal.md)：移除 34 个喷漆与去色喷漆物品、16 条装罐机染色喷漆配方、4 个喷漆 Mixin、方块/实体涂色行为与地牢气瓶涂装；该次改动保留了空喷罐及其他功能喷罐、染料体系、着色建筑方块、6 种 GT 草方块、画布、染色书籍（后于 [#446](https://github.com/GregTech6CE/GregTech6/issues/446) 移除，见下方条目）与管线工具断开规则，清理项并入[物品移除](item-removal.md)。
- [旧版书籍系统移除与 GuideME 引导手册迁移](book-and-guide-migration.md)：移除 28 个彩色成书与大书物品、4 个 `ColoredBook*` Mixin、`BookRecipePack` 与 `gt6ce:book_binding`、`dusty_material_dictionary`、`loot_chest_matdicts`、`printed_pages` / `many_printed_pages` 书籍打印链及 3 本不可达旧手册，同时移除 EMI/JEI 多方块 3D 预览；改由单一 `gt6ce:guide_book` 与可选 GuideME 集成承接，清理项并入[物品移除](item-removal.md)。
- [板条箱重构](crate-rework.md)：装饰板条箱、战利品板条箱与材料板条箱的三种身份划分，含走廊生成与 4,018 个材料板条箱的删除。
- [旋转动能引擎、自动锻造锤与铁砧自动化改造](anvil-automation.md)：旋转动能引擎单端 100% 转化（保留 GT6 `WASTE_ENERGY` 语义）、自动锻造锤螺丝刀/活动扳手模式与标准红石信号/开关覆盖板控源、金属砧 2 格输出缓冲与六面定向 I/O、漏斗抽取解禁及锻铁/退火铜自锻白名单补齐。
- [其他差异](#其他差异)：交互、配置、新增内容与注册身份调整等无法归类的条目。

## 链条与矿车轮前缀审计

对当前源码静态核对：`chain` 与 `minecartWheels` 仍在 `MaterialPrefix` 和 `MaterialItemDefinitions` 注册。链条由铁砧环件配方产出，矿车轮由环件和杆的手工配方产出；两者还出现在挤压输入、极化、通用化、热处理和回收相关前缀表中。对当前源码及数据包的名称检索没有找到使用矿车轮合成矿车的明确配方，故该用途仍待审计。因此本轮保留两项注册，不将其列为移除或幻觉物品。本结论只覆盖当前源码引用，尚未独立证明所有材料变体在游戏中可达。

## 其他差异

以下条目不属于上述类别，保留在本页。

| 内容 | 差异 | 原因 |
| --- | --- | --- |
| 多方块部件开窗 | 已成型结构中，归属唯一的有效部件右键可打开主方块已有 GUI，范围为点击部件中心 8 格；拆除或失效后关闭。原版不提供这一统一入口。 | 便于操作大型结构；主方块库存、权限、工具/覆盖板/流体交互保持原路径。 |
| 覆盖板放置 | 默认潜行右键；关闭 `covers.require_sneaking` 可恢复原版 GT6 的普通右键。 | 避免与机器右键交互冲突。 |
| 流体显示单位 | 默认用 mB/B 等单位；关闭 `display.fluid_in_mB` 改用 L/KL 等，存量不变。 | 统一现代模组的流体显示习惯。 |
| 量子存储器数字补零 | 客户端配置 `display.mass_storage_leading_zeroes` 默认关闭，与原版一样只显示实际位数；开启后数量补足六位，满仓仍显示 `100%`。 | 为 [#315](https://github.com/GregTech6CE/GregTech6/issues/315) 保留可选显示样式，不改变存量。 |
| 钼钙矿、钼铅矿分解 | 原版粉末离心分解改为电解机配方，使用模式 0 的选择器；分解成分和产量保持不变。矿石加工中的离心步骤不变。 | 按 [#318](https://github.com/GregTech6CE/GregTech6/issues/318) 将化合物分解归入电解。 |
| 储罐手动灌取 | 默认需要流体工具；关闭 `general.TanksRequireFluidTools` 才允许桶等容器直接右键灌取。 | 提供可选便捷交互，不影响管道自动化。 |
| 电锯自动收集 | 锯类工具（`SAW.canCollect=true`）破坏可采掘方块（如木壳机器）时掉落直接进背包，满则溢出；原版电锯 `canCollect=false` 不自动收集，仅扳手类收集。 | QoL：减少电锯伐木/拆木壳机器的拾取操作；有意保留的偏差。 |
| 电池盒直接插电池 | 持电池右键电池盒直接插入充电槽，空手右键开 GUI；原版右键只开 GUI，电池需在 GUI 槽放置。 | QoL：简化电池装填；有意保留的偏差。 |
| 幽匿材料 | 新增独立 `Sculk`，物性和工具属性参照 Blaze，但身份分开。 | 支持现代 MC 幽匿物品。 |
| 现代石材 | 补充 `Tuff`、`MudBrick`、`RedNetherBrick`、`Purpur` 材料。 | 支持现代 MC 石材加工。 |
| 工具合并修复 | 可开启 `recipes.allow_tool_merging`；同工具、同头柄材料合并修复，默认关闭。 | 提供可选的现代 MC 修复方式。 |
| 合成工具身份 | GT 的 `gt6ce:tool_shaped` 与工具配方只接受 GT 自制工具并按 GT 磨损规则结算；`forge:tools/*` 中的其他模组工具不再匹配 GT 合成配方，机器交互仍按原语义判断。 | 现代原版合成会直接消耗没有合成剩余物的外部工具，外部扳手等会被吞掉或变成免磨损工具。 |
| 尖刺身份 | 按材料与形态拆成 30 个注册 ID，不再靠物品附加状态区分。 | 适配现代注册、掉落和配方展示。 |
| 旁观者界面 | 旁观者可只读查看已接入的机器及储存界面，不能取放或操作。 | 适配现代 MC 旁观模式，方便检查。 |
| 染色材料身份 | 原版 GT6 的 `Black`…`White`（8250–8265）改名 `DyeBlack`…`DyeWhite`；移植期另建的 9500–9515 `Dye*` 重复材料停注。 | 同一颜色只保留一套身份，数值 ID 沿用原版染色材料。 |
| 作物与食品物品 | 删除 `barley`、`oats`、`rice`、`peanut`、`butter`、`salted_butter`、`tofu_bar`、`tofu_burger`、`vanilla_ice_cream`、`peanut_butter_ice_cream`、`pistachio_ice_cream`、`neapolitan_ice_cream`、`spumoni_vanilla_ice_cream` 食品条目。 | 对应作物材料停注，见[材料移除](material-removal.md)；本端未移植这些作物与食品加工。 |
| 瓶装流体物品 | 删除 `bottled_indigo_dye`、`peanut_butter`、`whale_oil`、`rice_water`、`rice_vinegar`、`spectral_dew`。 | 对应材料与流体停注，流体登记见[流体移除](fluid-removal.md)。 |
| 反应堆燃料棒 | 删除 `reactor_rod_9219`、`reactor_rod_9229`、`reactor_rod_9239`、`reactor_rod_9249` 与乏燃料 `reactor_rod_9319`、`reactor_rod_9329`、`reactor_rod_9339`、`reactor_rod_9349`（Cyanite、Yellorium、Blutonium、Ludicrite）。 | 对应材料停注，见[材料移除](material-removal.md)。 |
| 储物桶封存读取 | 贴胶布后统一不向 `IItemHandler`/AE 存储总线暴露内容，拆封后恢复；原版存在“先读后贴仍可见但不可提取、先贴后读不可见”的时序差异。 | 统一为贴胶布时读不到，避免“可见但不可提取”的终态；内容仍保存在方块内。 |
| 储物桶自动输出到空气 | 下方无容器且无碰撞时掉落一组物品；岩浆、火不特殊处理，抗火物品可在岩浆中存活。原版 `ST.put` 对岩浆、火和世界底部无效方块直接销毁。 | 保留现代物品实体的燃烧与拾取行为；铁轨因有碰撞形状实际不会掉落。 |
| 坩埚未拆包固态队列与取物规则 | 原版 GT6 会直接烧毁无成分杂物，且入锅的固态物品立即拆包进材料池（冷锅取出仅得废料），缓存槽仅支持空手承受炉温伤害取回。本端大小坩埚在容积上限内将可解析固态物品（含锭、块、矿石、零件与粉末）先压入锅内未拆包固态队列，立即计入容积、热容质量、混温与固态外观渲染；仅当组分达到自身熔点（含 HU 加热与热流体/材料混温）、触发气化/燃烧/酸蚀危害阈值或满足合金反应温度条件（至多 1 种固态参与，按需消费）时再按当前锅温拆入材料池；无成分杂物与超容余料留在单格外部缓存槽。顶面取物保持工具分工：钳子免受炉温伤害并消耗 1 次耐久整组取回缓存槽或队列顶（LIFO）原物，不刮废料；原版铲子与 GT 铲/铁锹/万用铲仅免烫伤批量刮取材料池已拆包固态废料，不触碰缓存槽与未拆包队列；徒手按缓存槽整组 → 队列顶逐件（1 个）原物 → 材料池废料的顺序取物并按炉温结算伤害（双手联合校验，避免空主手抢占副手工具）。 | 按 [#421](https://github.com/GregTech6CE/GregTech6/issues/421) 保留冷锅误投物品原物无损撤回、杂物取回与钳子/铲子职责分工，并按 [#651](https://github.com/GregTech6CE/GregTech6/issues/651) 修复冷锭滞留惰性缓存槽导致的空锅外观、空锅热容升温与逐锭卡顿熔化。详见[坩埚逻辑](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/SmeltingCrucibleBlockEntity.java)。 |
| 石墨碳产率 | 石墨的熔炼/坩埚转换与热回收按 1 单位石墨产出 1 单位碳计算；原版为 0.5 U（石墨:碳 = 2:1）。 | 石墨作为碳源效率过低，按 [#290](https://github.com/GregTech6CE/GregTech6/issues/290) 提高碳产率。 |
| 瓶装饮料饮用时长 | 瓶装饮料按 `max(32, 食物值 × 8)` tick 结算，最低 32 tick（1.6 秒）；原版 GT6 的 `MultiItemRandom.getMaxItemUseDuration` 为 `max(食物值 × 8, 16)`，最低 16 tick。汞瓶食物值为 0，因此本端 32 tick、原版 16 tick。 | 采用原版 MC 药水的 1.6 秒作为下限，避免误触消耗；见 [#334](https://github.com/GregTech6CE/GregTech6/issues/334)。 |
| 72U 及以上大份量物品粉尘回收 | 原版 GT6 `OM.dust` 按单栈 64 上限截断超出部分；本端保留 `OM.dust`（另附未表示余量报告）服务单输出槽兼容路径，对支持多输出的分解、零件余料与外部矿石路径改用 `OM.dustAll` / `MaterialRecoveryRules.dustPlan()`，按 64 上限拆分为多组合法堆叠（如 72U 附魔金苹果拆为 64 + 8 堆叠）。 | 修复大份量材料在回收与分解时的无声截断，保证材料数量守恒并兼顾既有单输出槽约束。 |
| 自动合成余料 | `AutocraftingRecipes` 使用匹配配方的 `getRemainingItems` 计算余料；装瓶、杂酚油木轴等配方自定义的容器返还进入自动合成。原版 GT6 按蓝图中各物品的 `getCraftingRemainingItem` 逐格返还。 | 避免自动合成吞掉有限流体容器及剩余流体；配方级余料是当前 GT 配方的权威定义。 |
| 通用水系配方的蒸馏水减量 | 凡普通水、矿泉水与蒸馏水仅在耗水量或时长存在小幅差异的通用水系配方（切割机冷却液、浸洗造纸等），统一通过 `gt6ce:any_water` 流体标签收敛为单条配方，取消原版 GT6 中蒸馏水的减量或加速优待（切割机统一为 4× 用量与时长，造纸统一 125 mB）。保留注入器 IC2 冷却液的 IC2 传统区分（蒸馏水 1 份青金石类粉；普通水与矿泉水通过 `gt6ce:undistilled_water` 合并为 2 份粉）；产物本身为蒸馏水的烘干/蒸馏配方同样使用 `gt6ce:undistilled_water`；原版仅限蒸馏水的配方保持不变。 | 消除水系加工的数千条纯重复配方，减少启动发布与 EMI/JEI 索引噪音，同时保留 IC2 冷却液的蒸馏水传统区分，见 [#471](https://github.com/GregTech6CE/GregTech6/issues/471)。 |
| 导线工作台动态拆合 | 工作台裸导线（未绝缘导线）合并与拆分由 2 条动态自定义配方（`gt6ce:wires/merge`、`gt6ce:wires/split`）统一管理：允许任意 2~9 根同家族裸导线合并（总规格 `<= 16x`），允许任意 `2x..16x` 裸导线在任意槽位确定拆分为等量 `1x` 裸导线，不再保留槽位模数多规格拆分与 1,769 条运行期注入的 `wire_sizes/*` 配方；`recipes.disabled` 同步收敛至动态配方 ID 粒度（不再保留按单材料/规格拆分的旧 `gt6ce:wire_sizes/*` ID）；本机制不再屏蔽外源导线配方，也不对同输入第三方配方做额外全表或缓存仲裁（整合包如需对纯裸导线定义冲突魔改，应自行禁用对应动态配方或借助 Polymorph 处理）；JEI 侧由统一 `UnifiedDynamicJeiPlugin.DynamicCraftingTransferGuard` 包装 GT 高级工作台（`AdvancedCraftingMenu`）与原版 `CraftingMenu` 的配方转移处理器以拦截 `DISPLAY_ONLY` 滚动动态页（`DynamicSummaryJeiRecipe`）的 `+`，同时对确定性合并/拆分（如 `2x = 1x + 1x`、`>1x -> N * 1x`）保留原生 `+` 与 AE2 样板编码；织布机（Loom）与拆箱机（Unboxinator）机器配方保持不变，工作台合拆线随 `NO_AUTO` 退役同步允许 GT 自动合成。 | 消除 1,769 条运行期注入 `wire_sizes/*` 配方开销，保持工作台合拆线 O(1) 判定与清晰的数据包边界，并由 EMI/JEI 滚动展示合并与拆分方案。 |
| 自动合成台移除 `NO_AUTO` 限制 | 彻底退役原版 GT6 的 `ICraftingRecipeGT.isAutocraftableByGT()`（`CR.NO_AUTO`）与配方 JSON `gregtech_autocraftable` 限制及 `AutocraftingRecipes` 中的 `disallowsPlainRecipe` 兜底拦截（加载期普通形态转换替换仍保持不变）：GT 自动合成台直接按 `RecipeManager.getRecipeFor()` 顺序匹配，不再拒绝形态转换（1ToY 含蓝图槽位位置选择、XToY）、裸导线动态合拆以及历史因 `CR.DEF_NCC` 误标的防护服与食物切片配方；蓝图仍按原有规则拒绝手工具（`GTToolItem` / `ElectricToolItem`），可使用无限机械臂工具头（`robot_arm_*_tip`）催化或一次性工具片（`single_use_*`）消耗；织布机、拆箱机与打包机等专用机器配方保留作为更高效路线。 | 现代 MC 1.21 已内置原版合成器（Crafter），叠加生态内自动合成模组，仅限制 GT 自家自动合成台已无实际约束力且徒增维护成本；见 [#516](https://github.com/GregTech6CE/GregTech6/issues/516)。 |
| 工作台 XToY 形态转换整数倍规则 | 从 `OriginalFormConversions.FIXED` 移除 14 条 `gcd(inputCount, outputCount) > 1` 的整数倍展开规则（`ingot`：`3→27`、`4→6`、`5→45`、`6→9`、`7→63`、`8→12`；`billet`：`2→12`、`4→24`、`5→30`、`6→4`、`7→42`、`8→48`、`9→6`；`dustSmall`：`8→2`），保留全部 46 条 `gcd == 1` 的不可约基础转换（含全部 `1→Y` 与 `2 锭↔3 胚料` 等不可约 `X→Y`）。原版 GT6 在 `Loader_Recipes_Handlers` 中以单实例动态匹配器 `AdvancedCraftingXToY` 注册上述整数倍且不在 NEI 展示。 | 静态按材料展开上述整数倍规则会产生数千条无实际查询与自动化价值的重复工作台配方及数万个槽位，拖慢同步与 EMI/JEI 索引；基础最简比例配合 Shift 点击与自动合成即可完整覆盖，见 [#229](https://github.com/GregTech6CE/GregTech6/issues/229)。 |
| 工作台材料形态转换动态化 | 将 `OriginalFormConversions.FIXED` 与标准/富矿转粗矿的工作台形态转换由约 1.63 万条运行期静态 `gt6ce:form_conversion/*` 配方收敛为单条动态自定义配方 `gt6ce:form_conversion`（`FormConversionCraftingRecipe`，`isSpecial() == true`），由共享规则目录 `FormConversionRules` 统一驱动后端 O(occupied) 匹配、`ShapelessRecipeTooltipIndex`、`MaterialAtlas` 与前端展示；不再按单材料/规则保留旧 `gt6ce:form_conversion/*` 静态配方 ID，改为支持总开关 `gt6ce:form_conversion` 与规则级过滤钩子 `FormConversionRules.addFilter(...)`；加载期剥离外源普通等价配方、槽位偏移选择（含 `minecraft:white_dye` 在 2+ 号格的优先级共存）与 `pipe_sizes/*` 流体管道拆包保持不变；JEI 通过 `UnifiedDynamicJeiPlugin` 按焦点懒构造标准 3×3 `ShapedRecipe`（多变体 `1ToY`）或 `ShapelessRecipe`（单变体 `1ToY` 与 `XToY`），EMI 通过 `FormConversionCraftingFamily`（`staticSpecsAreComplete() == true`）注册确定性 `UnifiedCraftingEmiRecipe`（保留 BoM 配方树、复用每形态 `SlotSpec` 并按需懒解析 `getBackingRecipe()`），均保留真实非空输入槽与原版/AE2/RS/高级工作台一键填充及合成样板编码。 | 从源头消除约 1.63 万条静态工作台配方及客户端配方书/搜索树/发包展平开销，同时保持确定性原版工作台展示与自动化完整兼容，见 [#229](https://github.com/GregTech6CE/GregTech6/issues/229)。 |
| 材料手工加工工作台配方动态化 | 将 `VanillaCraftingRecipePack` 原先序列化为约 5,400 条数据包 JSON 的 `gt6ce:hand_material/*` 配方（黏土成型、石块拼圆石、木锤头、转子、齿轮、螺栓/螺丝、细导线、小板、宝石板/杆/透镜、箭头与箭、矿车轮、万能铲/工程镐/宝石镐头、1x/2x 电缆与信号线等）收敛为单条动态自定义配方 `gt6ce:hand_material`（`HandMaterialCraftingRecipe`，`isSpecial() == true`），由共享规则目录 `HandMaterialRules` 统一驱动后端按锚点物品索引的 O(1) 匹配（维持 `allow_mirror = false` 与手动/电动工具损耗返还）与前端展示；不再保留按单材料拆分的旧 `gt6ce:hand_material/*` 静态配方 ID，总开关收敛为 `gt6ce:hand_material`；EMI/JEI 通过 `HandMaterialCraftingFamily` 接入统一动态查看器框架，EMI 静态仅注册约 40 条按模板聚合的 `DISPLAY_ONLY` 同步轮播摘要，双端按具体材料 `R`/`U` 返回保留单一消费者标签与工具余料的精确可填格/可编 AE2 合成样板页（禁用 BoM）。 | 消除约 5,400 条虚拟数据包 JSON 序列化/反序列化、网络同步与查看器静态索引开销，同时保持全部手工零件合成语义、工具损耗及 AE2/工作台填格体验一致，见 [#229](https://github.com/GregTech6CE/GregTech6/issues/229)。 |
| 模具多腔雕刻与同步浇铸 | 5×5 铸造模具支持同时雕刻多个由实心格正交隔断的独立型腔（允许对角顶点相接），按全部型腔耗量之和一次性同步浇铸并在冷却后同时产出对应物品；未匹配到命名外形的独立已凿格按格计入粒，无任何命名外形命中时仍按原版 GT6 规则整体退回粒。原版 GT6 仅对整张 25 位掩码执行单外形查表。 | 提升大宗小零件与组合件铸造吞吐并减少频繁换模操作，同时保持 549 种原有单外形与 25 位模具数据格式完全兼容，见 [#355](https://github.com/GregTech6CE/GregTech6/issues/355)。 |
| 机器环境危害默认关闭与周期判定 | 原版 GT6 的 `[machines]` 环境配置（`explode_by_fire`、`break_by_fire`、`explode_by_rain`、`break_by_rain`、`explode_by_water`、`break_by_water`、`explode_by_thunder`、`break_by_thunder`）共 8 项默认改为 `false`，保留原配置键供手动开启；开启后的逐面覆盖板防护与设备集合对齐原版，但两处实现细节有意简化：（1）以无状态世界相位 `level.getGameTime() % 600 == 5` 在各工作设备自身 `serverTick` 末尾同步结算，不再为所有能量方块实体常驻未持久化的逐实体 `mTimer` 与下一 tick 延迟引爆的 `mExplosionStrength` 字段；（2）`EU → EU` 的电池盒与电力变压器按 `EnergyDeviceBehavior.types()` 去重后的能源集合执行单轮掷点，不还原原版 `ArrayListNoNulls<>(F, mEnergyType, mEnergyTypeOut)` 因未去重导致的同周期双轮判定。 | 社区投票决定先默认关闭并对齐原版防护逻辑，避免玩家被迫在高空铺设防雨顶棚；无状态检查避免默认关闭时产生全服每 tick 字段写入开销，去重能源集合避免单能种设备承受无依据的双倍故障率；见 [#539](https://github.com/GregTech6CE/GregTech6/issues/539)。 |
| 锅炉与引擎 Tooltip 隐藏内部容量及蒸汽能量单位统一为 SU | 小型蒸汽锅炉、大型锅炉（`FunctionalBlockTooltips.appendBoilerStats`）与全部能量转换引擎（电力、通量、蒸汽、旋转、燃油，`EngineTooltips`）的物品 Tooltip 均不再展示内部能量/流体缓存容量行（`gt.lang.energy.capacity`），实际内部缓存与运行逻辑不变；其中电力、通量、旋转与燃油引擎与原版 GT6 一致，而小型锅炉、大型锅炉与蒸汽引擎有意偏离原版 `MultiTileEntityBoilerTank`、`MultiTileEntityLargeBoiler` 与 `MultiTileEntityEngineSteam` 的容量展示。同步将 `en_us.json` 的 `gt.td.short.energy.steam` 与 `zh_cn.json` 统一为 `SU`（原版 `TD.Energy.STEAM` 简写为 `Steam`），并将小型与大型锅炉的能量输出行改用 `gt.td.short.energy.steam`（显示 `SU/t`，转换说明行仍保留 `gt.td.long.energy.steam` 表示流体名称）。 | 内部缓存容量对物品栏对比锅炉与引擎核心参数（转换关系、效率、输入/输出速率）缺乏实用价值且增加 Tooltip 噪音；统一蒸汽能量单位为 `SU` 使大小锅炉与蒸汽引擎、大/小型蒸汽涡轮的能源展示口径一致；见 [#561](https://github.com/GregTech6CE/GregTech6/issues/561)。 |
| 下界岩与防火木材的 `FLAMMABLE` / `UNBURNABLE` 互斥裁决 | 原版 GT6 中 `Netherrack`、`Crimsonwood`、`Warpedwood` 与 `Rainbowood` 同时携带 `FLAMMABLE` 与 `UNBURNABLE`（`PrefixBlock.getFlammability` 以 `UNBURNABLE` 覆盖可燃性返回 0，而 `isFireSource` 将两者并存视为永燃火源）。本端 `MaterialPropertyRules` 显式禁止 `FLAMMABLE` 与 `UNBURNABLE` 并存，因此上述 4 种材料统一保留 `UNBURNABLE`、不声明 `FLAMMABLE`；三种木材仍保留各自的 `fuel` 燃烧时长规则，不再将永燃火源行为编码在 `MaterialProperty` 上。 | 维护 `MaterialPropertyRules` 的不可燃/可燃互斥契约，并保持与原版 `PrefixBlock.getFlammability`（不可燃优先）一致的防火箱、工具与坩埚行为；见 [#607](https://github.com/GregTech6CE/GregTech6/issues/607)。 |
| 板岩挖掘等级与宿主最低等级 | 板岩（`StoneType.SLATE`）方块、半砖及 `stone_slate` 矿石宿主的最低挖掘等级由原版 GT6 的 1 级降至 0 级，移除双平台静态 `needs_stone_tool` 标签中的板岩条目；板岩材料工具品质维持 0 级，硬度与抗爆倍率维持 0.5× / 0.75×，板岩宿主矿石最终挖掘等级仍随所含矿石自身品质上浮。 | 原版 GT6 因 1.7.10 缺少深板岩曾以板岩兼任深层岩层；现代 MC 已内置原版深板岩，板岩本身属于低硬度易劈理变质岩且工具品质为 0，降为 0 级可消除“0 级工具材料却需 1 级镐开采”的错位。 |
