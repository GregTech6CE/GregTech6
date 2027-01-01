# 电弧焊接器与三阶段焊接工艺演进

- 状态：已接受并实施。
- 日期、作者、关联任务：2026-12-23，GT6CE，[Issue #552](https://github.com/GregTech6CE/GregTech6/issues/552)。
- 替代/被替代关系：无（与 [砧自动化与自动锻造锤改进](parity/anvil-automation.md) 配套，共同组成 Issue #552 的三阶段焊接演进体系）。

## 背景与约束

原版 GT6 的金属连接工艺在青铜/铁时代只有手工或半自动的砧与自动锻造锤，到高阶段则直接跳到需要 LU 激光发射器供能的激光焊接器（`laserwelder`，对应配方表 `gt.recipe.welder`）。这导致：

1. LV–MV 早期电力时代缺少原生 EU 驱动的自动化焊接手段，多重板、机械外壳、管道和普通壁板要么依赖手工敲砧，要么提前引入结构复杂的激光供能链路。
2. 激光焊接器既承担精密零件（转子、致密壁板、高熔点难熔金属），又承担普通大批量板材和机械外壳焊接，在工业定位上缺少中段过渡。
3. 改动必须完整保留 `MachineRecipeMaps.Welder` 与 5 个等级的 `laserwelder` 及其现有 LU 能源机制与全部配方，不得删改激光焊接器既有功能。

## 备选与决定

按 Issue #552 确认的三阶段演进方案落地：

- **阶段 1（RU/KU）**：旋转动能引擎单侧满功率（单包上限不超 `outputRate`）与自动锻造锤跨半周蓄能及覆盖板控源接入，详情见 `RotationEngineDispatch`、`AutoHammerControl` 与 [砧自动化与自动锻造锤改进](parity/anvil-automation.md)。
- **阶段 2（RU/KU + 砧自动化）**：砧 6 面定向 I/O、独立输出缓存、自动锻造锤 4 档敲击模式与 3 档就绪条件，以及「活动传感器 (就绪)」红石控源，详情见 [砧自动化与自动锻造锤改进](parity/anvil-automation.md)。
- **阶段 3（EU 电弧焊接器 -> LU 激光焊接器）**：新增 LV–IV 共 5 个等级的 EU 驱动电弧焊接器（`arcwelder`，配方表 `gt.recipe.arcwelder`），形成 `RU/KU 锻造锤 + 砧 -> EU 电弧焊接器 -> LU 激光焊接器` 的递进工艺路线。

### 机器规格与配方定位

- **等级与外壳**：LV（镀锌钢）、MV（铝）、HV（不锈钢）、EV（铬）、IV（钛），基础注册 ID 为 `20601`–`20605`（基数 `20600` 加等级 `1`–`5`，见 `BasicMachineCatalog.sourceId("arcwelder", tier)`），使用 EU 能源与 `ELECTRIC` 外壳集合，并行倍率为 `1/2/4/8/16`（`doubling(1, false)`）；创造栏与 EMI 折叠组均严格按 `LV -> MV -> HV -> EV -> IV` 电压等级递增排序。
- **六面配置（`ARC_WELDER`）**：物品输入为顶面/左侧（自动输入为左侧），物品输出与自动输出为右侧，保护气流体输入为左侧/顶面（自动输入为顶面），EU 能源输入为背面。
- **合成配方**：采用 `"wWh" / "XMX" / "CPC"` 结构（电路按等级递增、电动马达按等级递增、流体管道按等级递增、4x 铜/退火铜导线、标准机械外壳、锤与扳手），随等级自然提升材料门槛。
- **双档保护气机制**：
  - **CO2 保护气（MAG 工艺，LV 起可用）**：覆盖铁、锻铁、钢、镀锌钢、铜、退火铜、青铜、黄铜、殷钢、铅、锡等常见早期与中段结构金属，消耗量为 `25 mB / 单位材料`。为保证 LV 阶段可直接获取 CO2，在 HU 干燥器（`MachineRecipeMaps.Drying`）补充方解石/石灰岩/大理石粉热分解配方：`5x #gt6ce:calcite_dusts -> 2x 生石灰粉 (Quicklime) + 3000 mB 二氧化碳`（`16 HU/t`，`400 tick`），与既有化学焙烧及酸解途径并存。
  - **惰性保护气标签 `#gt6ce:inert_shielding_gases`（`Argon` / `Helium`，MIG 工艺，HV 低温分馏后大规模供给）**：铝、不锈钢、铬、钛、钨钢等活泼或高合金金属必须使用惰性保护气；常见 CO2 兼容金属通入惰性保护气时还可获得更低的耗气量（`10 mB / 单位材料`）与 25% 提速。
- **配方边界与动态解析 + 确定性展示**：
  - 通用材料派生配方不再在启动时静态展开数千条静态行，而是由 `ArcWelderRecipes` 注册到 `MachineRecipeMaps.ArcWelder` 的 `dynamicRecipes`、`dynamicInputAdmission` 与 `dynamicFluidAdmission`，在运行时跨全部 9 个输入槽聚合物品和栈数据均相同的工件数量。改名工件按实际成分加工，不与普通工件混用；仅无额外数据且形态固定的工件按物品/编程电路/保护气缓存解析（支持 >64 跨格堆叠与 IV 16× 并行），同时直接复用 `ArcWeldingRules`、`WelderFamilyRecipeRows`、`MachineCasingRecipes`、`PipeRecipes` 与 `StructuralPartRecipes` 的单一规则源。
  - 电弧焊接器新增 `2x–5x` 普通金属板直接焊接为双倍/三倍/四倍/五倍多重板（配编程电路 2–5 与保护气），并覆盖全部 4 档机械外壳（`6x 板 + 2x 长杆 / 4x 杆`）、标准流体/物品管道、非致密壁板，以及 `WelderFamilyRecipeRows` 中的多联锭、`9x 锭 -> 实心块`、小型外壳改板、`4x/8x 螺栓 -> 杆/长杆` 与 `2x 杆 -> 长杆`。
  - **查看器确定性展示**：`MachineRecipeMaps.ArcWelder` 仅静态保留 13 条显式非致密壁板配方（8 种非通用壁板方块 × 对应保护气路线）；通过统一机器动态家族 `ArcWelderMachineFamily` 接入双端查看器：EMI 经 `UnifiedMachineEmiRecipe` 按 `(工艺模板, 保护气)` 注册约 52 条确定性聚合轮播条目（与显式壁板合计约 65 条 / 33 页）并索引全部可焊材料，按焦点经 `MachineEmiFocusLookup` 展开单条精确页；JEI 经 `UnifiedDynamicJeiPlugin` / `JeiMachineLookup` 在无焦点浏览时展示紧凑代表行、按焦点（物品/电路/保护气）按需返回任意可焊材料的准确电弧焊配方。
  - **严格保留给 LU 激光焊接器的领域**：转子（`rotor`）、致密壁板（`dense_*_wall`）、以及熔点 `>= 3000 K` 的超难熔金属（如钨 `Tungsten`、碳化钽铪 `Ta4HfC5`、艾德曼合金 `Adamantium` 等）。
  - 电弧焊接器基础耗电为 `32 EU/t`（LV），配合保护气消耗，在硬质结构金属板与机械外壳焊接上显著快于同级激光焊接器（激光焊接器仍保持 `16 LU/t` 无耗气、全覆盖精密/难熔配方的优势）。

## 影响、落地与验证

- **核心规则（`:core`）**：`ArcWeldingRules`、`MachineRecipeMapDefinitions.ArcWelder`、`BasicMachineFaces.ARC_WELDER`、`BasicMachineCatalog`、`BasicMachineCraftingRecipes.arcWelder`。
- **平台绑定（`:minecraft`）**：`MachineRecipeMaps.ArcWelder`、`RecipeMap#dynamicFluidAdmission`、`RecipeInputTags`（`inert_shielding_gases`）、`RecipeInputGroups.inertShieldingGases()`、`ArcWelderRecipes`、`ArcWelderMachineFamily`、`UnifiedMachineEmiRecipe`、`MachineEmiFocusLookup`、`JeiMachineLookup`、`OriginCreativeContents` 电压等级排序，以及 `MachineCasingRecipes` / `PipeRecipes` / `StructuralPartRecipes` 的只读数据源暴露。
- **资源与本地化**：新增 `arcwelder` 三态正面贴图（断电待机 `overlay/front.png`、通电空转 6 帧引弧微调动画 `overlay_running/front.png`、焊接火花 12 帧外飞动画 `overlay_active/front.png` 及对应 `.mcmeta`）、模型表 `machine_models.tsv` 与按电压等级排序的 EMI 折叠组 `stack_groups_items.tsv`，并在 `en_us.json` 与 `zh_cn.json` 中补齐机器名、配方表名、EMI 分组与流体标签名。
- **兼容影响**：未修改任何既有方块 ID、NBT 字段或 `MachineRecipeMaps.Welder` 配方；原有存档无需迁移。
- **验证方法**：`:core` JUnit 5 规则与资源完整性单测，以及在 1.20.1 Forge 和 1.21.1 NeoForge 上运行完整编译、单元测试与 `ArcWelderTests` 运行期 GameTest（含动态配方全类别匹配、IV 16x 并行、查看器精简条目数与创造栏电压等级顺序校验）。
