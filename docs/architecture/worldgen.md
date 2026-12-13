# 矿物与岩石生成

本文档说明 GT6CE 当前世界生成（主世界独立分层大矿脉、狭长层叠宿主岩带、纯 GT 岩带、散矿、钶钽矿区、基岩矿、流体泉与地表指示物）的架构分层、核心不变量、三端共享规则入口、网络快照同步、找矿勘探边界以及服务端配置项。后续算法改动与特性扩展必须遵守文内核心不变量。

按需阅读：[区块顺序与零邻区读取](#1-区块顺序无关性与零邻区读取不变量) · [确定性与三端共享入口](#2-无状态-worldgenrandom-确定性与三端强一致契约) · [Feature 管线与互斥](#3-feature-执行管线顺序与互斥协议) · [旧 Y 坐标映射](#4-旧-y-坐标映射与现代绝对高度语义) · [纯岩体与贫瘠矿边缘](#5-纯-gt-岩体与贫瘠矿边缘规则) · [大矿脉独立分层与地形贴合](#6-主世界下界与末地独立分层大矿脉与-veinterrain-贴合算法) · [基岩矿与配置优先级](#7-基岩矿推导深度平衡与配置优先级) · [地表指示物与渲染契约](#8-五路地面指示物生成源与-rockblock-状态渲染契约) · [矿石宿主解析](#9-矿石宿主解析与无方块实体存储) · [快照同步与找矿边界](#10-服务端快照同步查看器生命周期与两阶段找矿边界) · [服务器配置与 Datapack 数据](#服务器配置与-datapack-世界生成数据)。

---

## 1. 区块顺序无关性与零邻区读取不变量

世界生成结果不得依赖区块加载或装饰的先后顺序，禁止在核心矿物与岩石生成阶段跨区块读取邻区方块来反推地质结构。

1. **大矿脉按最大触达半径全覆盖、按固定声明顺序只写本区块**：
   - `GTOreVeinFeature` 对主世界、下界与末地统一经 `OreVeinLayout#stratifiedCentersInArea` 按固定尺寸档位顺序（`LARGE` → `MEDIUM` → `SMALL`）与固定矿脉声明顺序，按各档位精确外扩半径（上限 `OreVeinLayout.MAX_REACH = 120` 格）枚举中心，并在进入地形拟合前即以无状态 2D 水平几何（`OreVeinLayout#intersectsHorizontal`）完成精确旋转 OBB + 矿体包壳剔除；非原版自定义附属维度沿用 `RegionalPlan`。
   - 经 `VeinTerrain#fitStratified`（带弱引用拟合缓存）与 `touches(body, chunkPos)` 后，`placeBody` 将迭代范围裁剪至 `[max(chunkMin, body.minBlockX/Z), min(chunkMax, body.maxBlockX/Z)]`，复用 `StratumShape.ColumnScanner` 在列级收窄竖向区间并跨列复用噪声平面，只写入本区块内的矿石、宿主岩带与地表指示物。
   - 固定档位与声明顺序配合“永不覆写已有异种 `OreBlock` / `DenseOreBlock`”的写边界，确保 3D 重叠矿脉在任意区块生成顺序下完全一致。
   - 全部三档矿脉（`LARGE` / `MEDIUM` / `SMALL`）的地表指示石与浅层围岩石子均由 `VeinIndicatorPlanner`（实现共享接口 `SurfaceIndicatorPlanner<M>`）基于矿脉全局种子生成确定性落点，再经 `placeInChunk` / `placeHostPebblesInChunk` 裁剪到本区块，严禁按区块本地状态或生成顺序补放。
2. **纯 GT 岩带按最大触达半径只写本区块且永不覆写矿脉**：
   - `GTRockPocketFeature` 在 `gt_ore_veins` 之后运行，经 `RockPocketLayout#centersInArea` 按各 `Spec` 紧致触达半径与无状态 2D 水平旋转 OBB 预剔除（固定 `SPECS` 顺序）枚举中心，经 `VeinTerrain#fitRockPocket`（带弱引用拟合缓存）与 `StratumShape.ColumnScanner` 裁剪至当前区块，且只替换未被占用的 `Blocks.STONE` / `Blocks.DEEPSLATE`。
3. **基岩矿 3×3 邻区指示物确定性重放**：
   - `GTBedrockOreFeature#place` 遍历以当前区块为中心的 3×3 邻区：仅对本区块调用 `placeVein` 放置基岩矿体；对 3×3 内所有命中 `BedrockDepositLayout#hits` 的来源区块均调用 `BedrockIndicatorPlacement#place`。
   - `BedrockIndicatorPlacement` 使用独立于矿体随机流的种子 `BedrockDepositLayout#indicatorSeed(depositSeed)`，经 `BedrockIndicatorPlanner#placeInChunk(targetX, targetZ, ...)` 重放完整三环散落坐标与花朵偏好掷点，仅写入落在本区块内的指示花或粗矿石子，避免跨区块写方块。
   - 邻区来源在回放前会经 `WorldGenRegion` 的 3×3 读窗口检查 `(origin.getMinBlockX() + 8, minBuildHeight, origin.getMinBlockZ() + 8)` 是否满足 `OreBlock#isBedrockFloor`（基岩或已落放基岩矿均返回真，对生成顺序不变）。

---

## 2. 无状态 `WorldgenRandom` 确定性与三端强一致契约

### 无状态 `SplittableRandom` 派生约定

`gregtech.content.worldgen.WorldgenRandom` 基于标准 JDK `java.util.SplittableRandom` 统一承担关键地质与矿源掷点（零手写哈希与零十六进制魔数盐）：

- `domain(String tag)` / `WorldgenRandom.Domain` / `named(long seed, String name)`：通过可读领域标签（如 `"vein.phase"`、`"rock_pocket.cell"`、`"bedrock.indicators"`）经 `SplittableRandom` 派生不透明的 `Domain` 值对象（提供 `seed` 与 `rng` 派生方法，零手写位运算/异或混合），完整保留世界种子高位信息；
- `at(long seed, int x, int z)` / `at(long seed, int x, int y, int z)` / `atY(long columnSeed, int y)`：对 `(x, z)` 做无冲突 64 位打包后经 `SplittableRandom` 求值，纯坐标函数、无调用顺序依赖；竖向循环内可按列提升 `columnSeed = at(seed, x, z)` 后用 `atY(columnSeed, y)` 零开销派生各层位点种子（与 `at(seed, x, y, z)` 位级一致）；
- `step(long seed, int index)`：按层带、Y 坐标或索引派生独立子种子；
- `of(...)`：返回无取模偏差的 `SplittableRandom`（直接提供 `nextInt(bound)`、`nextLong(bound)`、`nextDouble()`、`nextBoolean()`）。

**约束**：大矿脉相位/排布/围岩选型/偏心偏移/体素/`spreadPool`/指示石、纯岩体排布/噪声/石子、散矿种子、钶钽区域种子、基岩矿命中与指示物种子、流体泉区块种子均必须通过 `WorldgenRandom` 派生，严禁用依赖调用顺序的 `context.random()` 或原始十六进制魔数替代关键结构掷点。

### 三端强一致契约与 `:core` 共享入口清单

世界生成 Feature（`GTOreVeinFeature`、`GTRockPocketFeature`、`GTSmallOreFeature`、`GTColtanFeature`、`GTBedrockOreFeature`）、游戏内找矿勘探（`WorldgenProspecting` / `WorldgenLocate`）与 `:worldgen-tools` 离线采样（`WorldgenSurvey` / `OreSurveyChunk` / `WorldgenSampler` / `OreWorldgenReport`）共同消费 `:core` 中同一套纯 Java 规则与矿源目录：

| 领域 | `:core` 共享类型与入口方法 | 游戏 Feature 消费方 | 找矿勘探消费方 | `:worldgen-tools` 消费方 |
| --- | --- | --- | --- | --- |
| 无状态种子与随机 | `WorldgenRandom#domain`、`Domain`、`named`、`at`、`atY`、`step`、`of`；`SpecialOreDeposits#coltanCenter`、`coltanFieldSeed`、`coltanCoreSeed`；`BedrockDepositLayout#dimensionSeed`、`depositSeed`、`indicatorSeed`、`hits` | `GTOreVeinFeature`、`GTRockPocketFeature`、`GTColtanFeature`、`GTBedrockOreFeature`、`GTFluidSpringsFeature` | `WorldgenProspecting` | `OreSurveyChunk`、`OreWorldgenReport` |
| 矿源总目录 | `OreSourceCatalog#current`、`veins`、`regionalPlans`、`smallOres`、`bedrockOres`、`sources`、`materialsWithSources` | `GTOreVeinFeature`、`GTSmallOreFeature`、`GTBedrockOreDimensions` | `WorldgenLocate`、`WorldgenProspecting` | `WorldgenSurvey`、`OreWorldgenReport` |
| 纯 GT 岩带与共享地质条带 | `StratumShape#Ribbon`、`HorizontalBounds`、`ColumnScanner`、`formForHostRock`；`RockPocketLayout#SPECS`、`centersInArea`、`intersectsHorizontal`、`fit`、`Body#intersectsArea`、`Body#contains`、`Body#surfacePebbles` | `GTRockPocketFeature`、`GTOreVeinFeature`、`VeinTerrain` | — | `WorldgenSampler`、`WorldgenSurvey`、`OreSurveyChunk`、`OreWorldgenReport` |
| 地表指示与石子规划 | `SurfaceIndicatorPlanner`（`BedrockIndicatorPlanner`、`VeinIndicatorPlanner`）；`VeinIndicatorPlanner#planHostPebbles`、`placeHostPebblesInChunk`；`SurfaceIndicatorSettings` | `GTOreVeinFeature`、`GTRockPocketFeature`、`BedrockIndicatorPlacement`、`GTRockPlacement` | — | `OreSurveyChunk`、`WorldgenSurvey` |
| 大矿脉分布、围岩与几何 | `OreVeinLayout#stratifiedCentersInArea`、`overworldCentersInArea`、`usesStratifiedLayout`、`stratifiedCenter`、`intersectsHorizontal`、`phase`、`chooseHostRock`、`regionCells`、`regionalPlans`、`RegionalPlan#centers`、`weightedCenter`、`selectVein`、`Center#fit`、`Center#body`、`Body#column`、`Body#containsIntrusion`、`Body#sampleLayer`、`Column#sample`、`Column#material`、`Shape#forVein`；`OreVeinSettings`；`GTOreVeins#spacingFromWeight`、`reserveHeights`、`reservePlacement`、`selectionWeight` | `GTOreVeinFeature`、`VeinTerrain` | `WorldgenProspecting` | `WorldgenSampler`、`WorldgenSurvey`、`OreSurveyChunk`、`OreWorldgenReport` |
| 高度换算与散矿 | `WorldgenHeights#overworldHeight`、`legacyHeight`；`OrePlacementSink`；`GTOreVeins.SmallOre#attempts`、`heights`、`scatter` | `GTSmallOreFeature`、`GTOreVeinFeature`、`GTBumbleHivesFeature`、`GTDungeonLayout` | `WorldgenProspecting` | `WorldgenSurvey`、`OreSurveyChunk` |
| 特殊矿点与基岩矿体 | `SpecialOreDeposits#scatterColtan`、`ColtanCenter`、`COLTAN_HEIGHTS`、`COLTAN_ROLLS`、`DUNGEON_ROLLS`；`BedrockDepositLayout#carve`、`chancePercent`；`GTBedrockOres#overworld`、`historicalMaterials` | `GTColtanFeature`、`GTBedrockOreFeature`、`GTDungeonChunkRoomMiningBedrock` | `WorldgenProspecting`、`GTDungeonGenerator` | `OreSurveyChunk` |
| 流体泉目录与刻坑 | `FluidSprings#ALL`、`byFluid`、`carveCrater`、`Spring#blockPath`、`rolls`、`positiveAmount` | `GTFluidSpringsFeature`、`GTFluidSprings`、`FluidSpringBlock`、`FluidSpringBlockEntity` | — | — |

> [!NOTE]
> `WorldgenSurvey` 面向无 Minecraft 世界的合成主世界连续岩柱（`Y = -63..surfaceY`），复用相同的 `OreVeinLayout`（独立分层中心、偏心围岩包壳、`spreadPool`、`Center#fit` 与 `reserveHeights`）、`RockPocketLayout`、`VeinIndicatorPlanner`、`BedrockIndicatorPlanner`、`SmallOre#scatter`、`SpecialOreDeposits#scatterColtan` 与 `BedrockDepositLayout#carve`，并输出 `surface-markers.csv` 与 `vein-hosts.csv`；但它不包含真实地形噪声起伏与洞穴/海洋削切，真实存档差异交由 `scanSave` 统计。

---

## 3. Feature 执行管线顺序与互斥协议

### 维度 Feature 管线顺序

Forge 1.20.1（`data/gt6ce/forge/biome_modifier/`）与 NeoForge 1.21.1（`data/gt6ce/neoforge/biome_modifier/`）保持完全一致的挂载步骤与 Feature 顺序：

| 维度 | 阶段（`step`） | Biome Modifier / Structure | 精确执行顺序 |
| --- | --- | --- | --- |
| **主世界**（`#minecraft:is_overworld`） | `underground_ores` | `gt_overworld_ores.json` | 1. `gt6ce:gt_ore_veins` → 2. `gt6ce:gt_rock_pockets` → 3. `gt6ce:gt_small_ores` → 4. `gt6ce:gt_coltan` → 5. `gt6ce:gt_bedrock_ores` |
| 主世界（原版矿石移除） | `underground_ores` | `remove_vanilla_overworld_ores.json` + Mixin | 移除原版 18 项主世界矿石 PlacedFeature；`VanillaOreConfigMixin` 与 `VanillaOreVeinMixin` 分别按配置拦截原版矿团/装饰石与 `OreVeinifier` 巨型矿脉 |
| 主世界 | `underground_decoration` | `gt_fluid_springs.json` | `gt6ce:gt_fluid_springs` |
| 主世界 | `vegetal_decoration` | `gt_rocks.json`（及地表植被/树木等） | `gt6ce:gt_rocks` |
| 主世界（结构） | `top_layer_modification` | `worldgen/structure/gt_dungeon.json` | `gt6ce:gt_dungeon`（在所有地下装饰之后写入，并避让 `stronghold`、`trial_chambers`、`ancient_city`） |
| **下界**（`#minecraft:is_nether`） | `underground_ores` | `gt_nether_ores.json`、`gt_nether_bedrock_ores.json` | 1. `gt6ce:gt_ore_veins` → 2. `gt6ce:gt_small_ores` → 3. `gt6ce:gt_nether_deposits`；另挂 `gt6ce:gt_bedrock_ores` |
| 下界 | `underground_decoration` | `gt_nether_scatter.json` | `gt6ce:gt_nether_scatter` |
| **末地**（`#minecraft:is_end`） | `underground_ores` | `gt_end_ores.json` | `gt6ce:gt_ore_veins` → `gt6ce:gt_small_ores` |

### 覆写边界与底板互斥协议

1. **大矿脉优先、纯岩体随后、散矿兜底**：
   - `gt_ore_veins` 率先写入大矿脉与偏心围岩包壳；
   - `gt_rock_pockets` 随后运行，**仅替换仍为原版 `Blocks.STONE` / `Blocks.DEEPSLATE` 的未占用岩石**（`GTRockPocketFeature#isPocketTarget`），绝不覆盖矿脉、矿脉围岩、原版装饰石、流体、基岩或方块实体；
   - `gt_small_ores` 与 `gt_coltan` 随后运行，可在原版岩石、矿脉围岩与纯 GT 岩体中自然承宿，跳过任何已有 `OreBlock` 与方块实体。
2. **大矿脉覆写边界（`GTOreVeinFeature#placeOre`）**：
   - 当目标位置已是 `DenseOreBlock`（如 `RockOreBlock`）时，仅在同材料时返回已落位，严禁覆写异种材料；当目标位置已是 `OreBlock` 时，**严禁覆写异种材料矿石或基岩矿（`OreBlock#isBedrockOre`）**，仅当同材料且已有方块为贫瘠矿（`ore.isSmall()`）而当前采样为标准矿（`!small`）时，允许就地升级为标准矿（或对应整块 `block_ore_*`）。
   - 主世界标准矿核采样（`!small`）若命中 GT6 原版 8 种整块岩矿材料（`SpecialOreDefinitions#overworldRockOreBlockId`：`Coal`、`Lignite`、`Salt`、`Sylvite`、`Bauxite`、`OilShale`、`Gypsum`、`MilkyQuartz`），通过 `GTOreBlockResolver#resolveOverworldRockOre` 直接写入对应 `RockOreBlock`（`block_ore_*`）；整块矿层本身不生成外缘贫瘠矿壳，保持与其他岩层直接硬切交错。其余材料走 `GTOreBlockResolver#resolve(host, material, small)`（拒绝一切含方块实体或非宿主方块）。
   - **宿主岩带覆写与防串岩边界（`GTOreBlockResolver#isNaturalIntrusionTarget` / `GTOreBlockResolver#canHostIntrusiveOre`）**：矿脉写入宿主岩带（`Body#containsIntrusion`）时，**仅允许替换未占用的原版基底岩石**（主世界仅限 `Blocks.STONE` / `Blocks.DEEPSLATE`，下界/末地仅限 `Blocks.NETHERRACK` / `Blocks.END_STONE`），严格避让原版花岗岩/闪长岩/安山岩/凝灰岩、紫水晶晶洞、滴水石、外模组岩石、空气、流体、基岩、方块实体、松散沉积物与一切已有矿石；同样，带专属 `host_rocks` 的侵入矿脉在落矿时也仅允许在未占用原版基底岩或同种目标宿主岩中生成，遇到其他矿脉的异种宿主岩带直接跳过，防止交叠矿脉相互串岩；若浅层侵入替换了素色地表石子正下方的原版基底岩石，同步更新上方 `Appearance.MATERIAL` 石子的岩石材料。
   - **跨模组可替换标签**：11 种原生 GT 岩石（仅 `StoneVariant.STONE`）在双平台同步注册至 `#minecraft:base_stone_overworld`、`#minecraft:overworld_carver_replaceables`，并按深浅分别注册至 `#minecraft:stone_ore_replaceables`（7 种沉积与变质岩）和 `#minecraft:deepslate_ore_replaceables`（4 种深层火成岩），使其他模组的矿石与地下特征可在 GT 大岩带内正常生成。
3. **基岩底板占位与流体泉双阶段避让**：
   - `GTBedrockOreFeature#floorContents` 扫描当前区块最底层 `floor = level.getMinBuildHeight()` 上 `x/z ∈ [3..12]`（10×10 范围，覆盖流体泉全部泉眼落点及基岩矿核心 `5..10`），区分 `BedrockOccupancy.NONE`、`ORE`、`SPRING`。
   - `GTBedrockOreFeature#placeVein`（自然基岩矿、钶钽核心、地牢基岩矿房共用）若检测到 `SPRING` 则立即放弃；若检测到 `ORE`（例如 `gt_coltan` 先于 `gt_bedrock_ores` 落核，或同区块命中多条自然基岩矿），允许共享基岩底板但将 `prepare` 置为 `false`，不再清刷上方既有矿体。
   - `GTFluidSpringsFeature` 对基岩矿执行**双阶段避让**：
     1. **预测阶段**：刻坑前调用 `GTBedrockOreFeature#reservesSpringSite(level, generator, chunk)`，若当前区块在自然基岩矿配置下命中任意基岩矿且该生物群系挂载了 `GTBedrockOreFeature`，直接放弃生成流体泉，将底板让给基岩矿及其指示物。
     2. **实地阶段**：刻坑入口调用 `GTBedrockOreFeature#canPlaceSpringField(level, minX, minZ)`，要求 `(minX + 8, floor, minZ + 8)` 为 `Blocks.BEDROCK` 且 `floorContents == BedrockOccupancy.NONE`（借此避让已落放的钶钽基岩核心、自然基岩矿或其他流体泉）；实际写入流体与填充层时再次跳过基岩矿与方块实体。
   - 地牢基岩矿房（`GTDungeonChunkRoomMiningBedrock`）在 `top_layer_modification` 阶段调用同一 `GTBedrockOreFeature#placeVein`，若该区块已被流体泉占用则拒绝建房并回退其他候选房间。

---

## 4. 旧 Y 坐标映射与现代绝对高度语义

### 非线性映射公式

`WorldgenHeights#overworldHeight(int oldY, int floor)`（锚点 `HEIGHT_ANCHOR_Y = 40`，`LEGACY_ORE_FLOOR = -48`）为沿用 1.7.10 旧坐标（`0..255`）的附属矿脉、附属散矿、钶钽矿区与地牢将主世界 Y 坐标映射至现代负 Y 深度：

- 当 `oldY >= 40`：恒等返回 `oldY`（浅层与地表高度不变）；
- 当 `0 < oldY < 40`：按幂次曲线平滑拉伸
  $$\text{mappedY} = \operatorname{round}\!\left(\text{floor} + (40 - \text{floor}) \cdot \left(\frac{\text{oldY}}{40}\right)^{1.5}\right)$$
- 当 `oldY <= 0`：线性下移返回 `floor + oldY`。

`WorldgenHeights#legacyHeight(String dimension, int declaredY)` 仅对主世界（`minecraft:overworld`）执行 `overworldHeight(declaredY, LEGACY_ORE_FLOOR)`（旧 `0` → `-48`、旧 `10` → `-37`、旧 `20` → `-17`；钶钽旧 `[20, 40)` → **`[-17, 39]`**），其他维度原样返回 `declaredY`。

### `HeightCoordinates` 与区间端点语义

公开枚举 `gregtech.api.addon.worldgen.HeightCoordinates`（详见 [材料与世界生成契约](../addon/contracts.md#材料与世界生成)）与 `GTOreVeins.Distribution` 区分两类高度声明：

- **`HeightCoordinates.ABSOLUTE`**：`WorldgenNames#checkAbsoluteHeight` 允许 `[-2032, 2031]` 且 `minY <= maxY`，生成前与维度地形 `HeightRange` 求交，**大矿脉与散矿均为双闭区间 `[min, max]`**。主世界全部 45 条内置矿体（8 条整岩矿层 + 37 条围岩矿脉，`OVERWORLD_VEINS`）、下界 9 条大矿脉（`NETHER_VEINS`）、末地 5 条大矿脉（`END_VEINS`）均以 Datapack JSON 为唯一事实源并直接使用现代绝对双闭区间；内置主世界/下界/末地散矿同样使用现代绝对双闭区间。
- **`HeightCoordinates.LEGACY`**：`WorldgenNames#checkHeight` 要求 `0..255` 且 `minY < maxY`；
  - 大矿脉映射后为双闭区间 `[legacyHeight(dim, minY), legacyHeight(dim, maxY)]`；
  - 旧坐标散矿（`GTOreVeins.Distribution.LEGACY`，用于沿用 6 参旧构造器的附属 `SmallOreDeclaration`）保持 GT6 原始的**半开区间 `[min, max)`** 语义，实现上取上界为 `Math.max(min, legacyHeight(dim, maxY) - 1)` 转为内部闭区间采样。

---

## 5. 纯 GT 岩体与贫瘠矿边缘规则

### 纯 GT 岩带（`RockPocketLayout` / `StratumShape` / `GTRockPocketFeature`）

主世界保留约 55% 原版石头与深板岩作为基底，GT 岩层（矿脉宿主岩带 + 纯 GT 岩带）合占约 35%～45%；全部 **11 种 GT 独有 `StoneType`** 既按地质共生关系充当对应矿脉的狭长层叠宿主岩带（玄武岩与绿片岩、黑花岗岩与红花岗岩均严格分离），也通过 `RockPocketLayout` 共用 `StratumShape.Ribbon`（3D 低频域扭曲 + 多层错位叠片/分叉）生成无矿纯岩带，并在浅层向地表抛撒素色石子，使有矿岩带与无矿纯岩带在地下和地面自然共存：

| 形态（`RockPocketLayout.Form` / `StratumShape.Form`） | 覆盖岩种（11 种 `StoneType`） | 典型深度与空间几何特征 |
| --- | --- | --- |
| `SLAB`（沉积倾斜叠层岩席） | `Limestone`、`Shale`（2 种） | `-12..+88`；全长约 84～116 格，主岩席叠加上/下错位薄夹层与波浪起伏 |
| `BAND`（变质狭长褶皱条带） | `Marble`、`Slate`、`Quartzite`、`Greenschist`、`Blueschist`（5 种） | 浅中层 `-24..+76`、深层 `-62..+4`；全长约 76～124 格，S 型褶皱弯曲并带约 16° 分叉副带 |
| `DIKE`（火成陡倾窄岩墙+岩床） | `GraniteBlack`、`GraniteRed`、`Komatiite`、`Kimberlite`（4 种） | `-62..+12`；走向全长约 56～104 格，水平窄（约 12～20 格，挖道易绕行）并附带薄水平岩床分支 |

### 大矿脉贫瘠矿边缘、整块矿层与保底核心

- 在 `OreVeinLayout.Body#column` / `Column#sample` 中，常规金属矿脉归一化形状距离达到边缘阈值（`MEDIUM` / `LARGE` 为 `distance >= 0.80`，`SMALL` 为 `distance >= 0.85`）输出 `FRINGE`（贫瘠矿 `oreSmall`），其余输出 `CORE`（标准矿 `ore`）。
- **整块岩矿矿层（`ore_layers.json` / `OreVeinLayout#isWholeRockSeam`）**：`coal`、`lignite`、`bauxite`、`oilshale`、`salt`、`rocksalt`、`gypsum`、`quartz` 8 条主世界矿层直接以 GT6 整块矿岩（`block_ore_*`）作为实心 `StratumShape.Ribbon` 带状岩体（默认 `fill_percent = 100`，无外缘贫瘠矿过渡壳、直接与周边岩层硬切交错），伴生副矿按 `spread_percent`（`1%..3%`）点缀嵌生；其中 `coal`、`lignite`、`oilshale` 三条燃料矿层各自独立成层，互不混杂。
- 保底矿脉（`center.guaranteed()`）在中心 `3×3×3` 盒内（`|x - cx| <= 1 && |z - cz| <= 1 && |y - cy| <= 1`）无条件输出标准矿 `CORE`，按 `((x - cx) & 1) + 2 * ((z - cz) & 1)` 循环分配 `BOTTOM` / `BETWEEN` / `TOP` / `SPREAD` 四角色；若矿脉声明了多伴生 `spreadPool`，`Column#material(y, sample)` 按坐标种子确定性选取对应矿物。

---

## 6. 主世界、下界与末地独立分层大矿脉与 `VeinTerrain` 贴合算法

### 三维度独立分层三档 3D 分布（`OreVeinLayout`）

- **三档独立分层叠加（`OreVeinLayout.Scale`）**：主世界 38 条金属/宝石大矿脉（`ore_veins.json`，`spacing = 132..336`）与 8 条整块岩矿矿层（`ore_layers.json`，`spacing = 104..240`）、下界 9 条矿脉（`spacing = 128..288`）与末地 5 条矿脉（`spacing = 136..160`）均声明基准间距 `spacing`（按 `ore_veins.json` 中 `spacing_scale_percent` 缩放），附属矿脉由 `GTOreVeins#spacingFromWeight`（$\sqrt{2.6 \times 10^6 / \text{weight}}$，夹紧至 `[128, 384]`）单调映射。每条矿脉按固定顺序独立展开为三个尺寸档位（按维度加盐派生独立相位偏移）：
  - **`LARGE`（低频富集大矿体）**：主世界间距为基准的 `2.55×`（深层 `-Y` 矿脉为 `2.20×`），下界为基准的 `0.90×`，末地为基准的 `2.05×`；半径约 `1.45×` 中型（上限 `MAX_RADIUS = 38`），垂直半高 `14..24` 格，填充率 `+8%`，配主干大宿主岩带（长半轴最高 `68` 格），生成地面指示物（矿石指示石 `3..5` 颗；带围岩时另配素色围岩石子 `1` 颗）；
  - **`MEDIUM`（中型主矿脉）**：主世界间距为基准的 `1.80×`（深层 `-Y` 矿脉为 `1.55×`），下界为基准的 `0.62×`，末地为基准的 `1.40×`；半径 `15..25` 格、垂直半高 `10..18` 格，配主力长条叠层宿主岩带（长半轴 `36..64` 格），生成地面指示物（矿石指示石 `2..3` 颗；带围岩时另配素色围岩石子 `1` 颗）；
  - **`SMALL`（高频紧凑小矿包）**：主世界间距为基准的 `0.38×`（深层 `-Y` 矿脉为 `0.34×`，下限 `40` 格），下界为基准的 `0.34×`、末地为基准的 `0.75×`；半径收束至 **`6..8` 格**、垂直半高 `4..7` 格，填充率 `+6%`，配紧凑斜带宿主岩带（长半轴 `14..28` 格），生成 `1` 颗矿石指示石（开阔低地向上限高 `25` 格以保持平地清爽，主世界林地与高海拔列沿用 `vein.MaxHeightAbove` 无额外封顶；带围岩时另配 `1` 颗素色围岩石子）。
- **深层 `-Y` 倾斜与相位错开**：深层矿脉（`OreVein#isDeepOverworld`，中心低于 `Y = 0`）收紧基准间距并将高度窗口下延至 `-60..-52`，垂直中心在深层改用均匀分布（`Distribution.UNIFORM`，下限放宽至 `low + min(halfHeight, 2)`，上限仍严守 `high - halfHeight` 以不突破地表安全边距），避免深层 `DIKE` 矿脉中心被挤到中段而造成 `-63..-40` 底层矿石与围岩真空；浅中层矿脉继续采用三角分布（`Distribution.TRIANGLE`）。每个 `(dimension, vein, scale)` 层以 `WorldgenRandom` 派生独立随机相位 `(phaseX, phaseZ) ∈ [0, spacing)²`，在每个 `spacing × spacing` 单元内留出 `margin = max(8, spacing / 8)` 边界后确定性落点。
- **狭长层叠宿主岩带（`HostMatch.INTRUSION` + `StratumShape.Ribbon`）**：
  - 声明了 `hostRocks` 的主世界矿脉（除原版石头宿主系的 `iron`、`jasper`、`tigereye` 外）按矿脉种子经 `OreVeinLayout#chooseHostRock` 从 `hostRocks` 中确定性选定 1 种岩石，并由 `StratumShape#formForHostRock` 匹配沉积叠层岩席、变质褶皱条带或火成窄岩墙+岩床；
  - 开启 `worldgen.veins.HostMatchingEnabled` 且 `intrusionHaloThickness > 0`（默认 `t = 3` 对应尺度因子 `1.0×`，可调范围 `0..6`）时，矿脉矿石自带该围岩宿主，并偏置嵌入沿走向拉长且带 3D 域扭曲的多层叠片宿主岩带中（沿走向偏置 `12%..32%`，矿体紧邻外围保留约 `2` 格薄过渡壳自然衔接，仅替换原版 `STONE`/`DEEPSLATE`）。
- **下界与末地矿脉特化**：
  - **下界（9 条热液/火山/耐火矿脉，`Y 12..112`）**：`nether_sulfur`（硫/黄铁/闪锌）、`nether_tetrahedrite`（黝铜/黄铜矿/辉锑/雄黄）、`nether_nickel`（镍黄铁/辉砷钴/黄铜矿）、`nether_redstone`（朱砂/红石/硫）、`nether_gold`（金）、`nether_arsenopyrite`（黄铁/砷黄铁）、`nether_saltpeter`（硝石/硼砂/盐/钾石盐）、`nether_refractory`（白钨/辉钼/钨酸盐/钼钙/钼铅）以及仅开启小型簇与基岩档的 `nether_efrine`（绿晶/远古残骸，`weights = [100, 0, 0, 100]`），采用更紧凑的三档系数（`0.34× / 0.62× / 0.90×`）并向中层洞壁延伸以对冲下界大空腔与熔岩海损耗；主世界对应矿脉（`tetrahedrite`、`redstone`、`sulfur_volcanic`、`nickel`、`gold`、`arsenopyrite`）同步适度放宽基准间距以凸显下界富集价值。下界与末地均启用 `requireLocalOre = true`，仅当矿脉在本区块实际落矿后才投送指示石。
  - **末地（5 条 `ORE_END` 矿脉，`Y 20..72`）**：`cassiterite`（锡石/黄锡/锌黄锡/钨锰）、`trinium`（特林金属）、`naquadah`（硅岩金属）、`platinum`（硫砷铂/砷铂/铱）、`molybdenum`（钼铅/辉钼/钼钙），高度区间贴合外岛末地石实体岩段，经 `VeinTerrain#fitStratified` 自动跳过虚空列。
  - **自定义附属维度**：非主世界/下界/末地的自定义附属维度继续使用 `RegionalPlan`。
- **四种矿脉形态与稀疏密度公式**：

| 形态（`OreVeinLayout.Shape`） | `maxHalfHeight`（小 / 中 / 大） | 空间几何特征 |
| --- | --- | --- |
| `VEINED` | `5 / 11 / 15` | 两条正弦起伏、横向错位的矿带 |
| `LAYERED` | `4 / 10 / 14` | 沿倾斜层面展开的薄矿床 |
| `DIKE` | `7 / 18 / 24` | 竖向较高、横向窄长的岩墙 |
| `CLUSTER` | `5 / 11 / 15` | 多团簇、存在高度差的矿体 |

  - 常规密度（`density > 1`）：基础填充率 `fill = min(92, 43 + 6 * min(6, density) + scale.fillBonus())`，体素实际保留概率为 `fill - (int)(25 * distance)`（百分比）。
  - **`density == 1` 稀疏矿脉公式**（供稀疏自定义矿脉或 `density: 1` 覆写使用）：沿用 GT6 双轴独立掷点等价公式，`spanX = radius + |x - center.x|`、`spanZ = radius + |z - center.z|`、`fill = 100 * (spanX + spanZ - 1) / (spanX * spanZ)`，且体素采样不再按距离衰减。

### `VeinTerrain` 地形贴合与海底回退

- **按列与按体双层缓存**：`VeinTerrain` 以 `ServerLevel` 为弱引用键维护 `PRELIMINARY_SURFACES`（上限 `16384`，按 4×4 `QuartPos` 缓存主世界 2D 粗地表结果）、`COLUMNS`（上限 `16384`，按未对齐精确 `(x, z)` 缓存 `getBaseColumn` 扫描结果）、`STRATIFIED_BODIES`（上限 `4096`，按配置快照与 `WorldgenDatapackConfig` 隔离）、`ROCK_POCKET_BODIES`（上限 `4096`）与每线程编译的 `SURFACE_PROBES`；自定义附属维度另保留 `REGIONS` 缓存及短距螺旋搜索。
- **主世界 2D 粗地表快速估算与安全回退**：
  - 在使用 `NoiseBasedChunkGenerator` 且基底默认方块满足 `isNaturalIntrusionTarget`、且 `NoiseRouter#initialDensityWithoutJaggedness` 存在有效正值的主世界中，`VeinTerrain` 先按 `QuartPos`（4×4）对中心列执行纯 2D 粗地表估算（与原版 `NoiseChunk#computePreliminarySurfaceLevel` 同一 `0.390625` 阈值，编译 `FlatCache`/`Cache2D` 子树使其每列仅求值一次并在命中的 `cellHeight` 单元内做整数二分细化），命中后直接得到 `[scanMin, surfaceY]` 连续岩柱而避免为每个矿脉/岩带中心构造整套 3D `NoiseChunk`；该密度函数忽略海平面水体，因此在深海列仍自然给出海底岩面高程以触发海底回退。
  - 若 2D 估算未命中（如自定义空岛/洞穴/超深海沟）、处于下界/末地/自定义附属维度，或使用超平坦等非噪声生成器，自动回退到未对齐原始 `(x, z)` 坐标的单次 `ChunkGenerator#getBaseColumn` 精确扫描（写入 `COLUMNS` 精确缓存，不与 4×4 快速缓存混用）并同时产出 `allHostable` 与 `naturalIntrusionOnly` 两套连续岩带。
- **就地岩带贴合（`VeinTerrain#fitStratified`）**：
  - 直接在中心列 `(center.x, center.z)` 采样连续可承矿基础岩带与顶部岩面 `surfaceY`，按 `SURFACE_MARGIN = 2` 裁剪顶部留白后就地贴合高度区间（主世界贴合陆地/海底深板岩柱，下界自动跳过熔岩与开放洞腔选择最厚岩层，末地自动跳过虚空列并贴合浮岛 `END_STONE` 岩体）。
- **海底回退高度带（`GTOreVeins#reserveHeights` / `reservePlacement`）**：
  - 适用于主世界名义下限 `heights.min() >= 20` 的浅层矿脉；当中心列位于深海导致常规高度带无陆地岩体时，回退到 `[-32, nominalMin - 1]`，并在该列裁剪为距海底留白 `SURFACE_MARGIN = 2`、向下最大厚度 `COASTAL_RESERVE_DEPTH = 32` 格。

---

## 7. 基岩矿推导、深度平衡与配置优先级

### 主世界派生与下界定表（`OreSourceCatalog` / `GTBedrockOres`）

- **主世界候选并集**：`OreSourceCatalog.Builder#deriveOverworldBedrock` 将**主世界全部大矿脉（含附属）的上层 `top` 与下层 `bottom` 主矿集合**，与 **`GTBedrockOres#historicalMaterials()`（源自 `bedrock_ores.json` `overworld_overrides` 中 32 种历史材料 / 33 条矿床，其中 `Gold` 对应 `gold_a` 与 `gold_b` 两朵指示花）**取并集并按材料名排序生成。
- **基准分母与指示花**：命中 `bedrock_ores.json` `overworld_overrides` 的材料沿用历史矿床名、基准分母与指示花 ID；未命中且主矿最大权重 `primaryVeinWeight > 0`（且小写名不与 `overworld_overrides` 冲突）的材料自动派生，基准分母取 `max(8000, 1_600_000 / primaryVeinWeight)`，无指示花（`flowerId = null`）。
- **下界与固定维度基岩矿**：`GTBedrockOres#registerFixedDimensions` 从 `bedrock_ores.json` `dimensions` 加载固定维度基岩矿（默认含下界 5 种、无指示花：`glowstone` 4000、`netherquartz` 2000、`ancientdebris` 4000、`efrine` 2000、`firestone` 8000；其中 `efrine` 与 `ancientdebris` 归属 `nether_efrine`，受其第 4 位基岩权重调控）。
- **附属自定义维度基岩矿**：附属可通过 `AddonWorldgenContributor#bedrockOres()` 提交 `BedrockOreDeclaration`，由 `AddonOreVeins` 解析后写入 `OreSourceCatalog`。非主世界自定义维度直接使用声明的 `chanceDivisor`（不做主世界深度平衡修正），按目标维度的 `Level#getMinBuildHeight()` 探测基岩底板，并支持完整 `namespace:path` 指示花方块 ID（方块缺失时自动退回粗矿石子）。

### 深度平衡修正（`OreSourceCatalog#applyDepth`）

仅对主世界且 `geology != Geology.DISABLED` 的自然基岩矿计算净值 `depthBalance`：

- 遍历该材料在主世界处于激活状态的普通矿源（`Kind.VEIN` 与 `Kind.SMALL_ORE`，排除 `BEDROCK` 以及全部 `specialDeposit()`：`COLTAN_FIELD`、`COLTAN_BEDROCK`、`DUNGEON_BEDROCK`、`BLACK_SAND`、`NETHER_QUARTZ`、`NETHER_CRYSTALS`）：
  - 按实际可用高度下限 `heights.min()`：`minY < 0` 令 `depthBalance--`，`minY >= 40` 令 `depthBalance++`，`0 <= minY < 40` 计 `0`。
- 净值映射：
  - `depthBalance > 0` → `Depth.SHALLOW`，分母乘 **`5 / 4`**（降低自然基岩矿频次）；
  - `depthBalance < 0` → `Depth.DEEP`，分母乘 **`3 / 4`**（提高深层稀有矿在基岩层的频次）；
  - `depthBalance == 0` → `Depth.NEUTRAL`，分母不变。

### 七级配置优先级（`GTBedrockOreDimensions`）

自然基岩矿按以下固定顺序逐级生效：

1. **`worldgen.bedrock_ores`（`BEDROCK_ORES`）**：总开关，关闭则自然基岩矿与特殊基岩矿全部停用；
2. **`worldgen.bedrock.DensityPercent`**：默认 `100`（范围 `0..400`），设为 `0` 即关闭全部随机自然基岩矿；单区块命中公式为 `SplittableRandom#nextLong(divisor * 100L) < densityPercent`（`BedrockDepositLayout#hits`）；
3. **`worldgen.bedrock.DisabledDimensions`**：按维度 ID（大小写不敏感，如 `minecraft:the_nether`，支持 `*`）关闭该维度的自然基岩矿；
4. **`worldgen.bedrock.DisabledOres`**：按矿床名或材料名（大小写不敏感）禁用，支持通配符 `*` 禁用全部自然基岩矿；
5. **`worldgen.bedrock.DisabledDepths`**：按深度分组名（`shallow` / `deep` / `neutral`）整体禁用；
6. **数据包矿脉第 4 元基岩权重 / 整岩层 `bedrock_weight`（`BedrockVeinMapping#weightPercent` + `WorldgenDatapackConfig#scaleBedrockDivisor`）**：当未命中第 7 级显式 `ChanceOverrides` 时，取归属矿脉/岩层的最大基岩权重百分比——`0` 直接禁用该基岩矿，正值则按 `round(divisor * 100 / weightPercent)` 缩放深度修正后的分母；
7. **`worldgen.bedrock.ChanceOverrides`**：`deposit_name=divisor` 或 `material=divisor`（矿床名优先于材料名，例如 `gold_b=16000` 覆盖 `gold=32000`），优先级高于第 6 级数据包基岩权重，直接替换深度修正后的分母，再交由第 2 级的 `DensityPercent` 缩放。

> [!IMPORTANT]
> **特殊基岩矿不受自然基岩矿调参影响**：钶钽中心基岩核心（`GTColtanFeature`）与地牢基岩矿房（`GTDungeonChunkRoomMiningBedrock`）直接调用 `GTBedrockOreFeature#placeVein`，仅受 `worldgen.bedrock_ores` 总开关及各自所属特性开关（`worldgen.geology` 或 `worldgen.dungeons` + `worldgen.dungeon.Room.Mining_Bedrock`）控制，不受 `DensityPercent`、`DisabledDimensions`、`DisabledOres`、`DisabledDepths`、`ChanceOverrides` 限制。

---

## 8. 五路地面指示物生成源与 `RockBlock` 状态/渲染契约

### 五条独立生成管线

| 生成源 | 实现类 | 配置门控 | 放置与内容规则 |
| --- | --- | --- | --- |
| **1. 矿脉探矿指示石** | `GTOreVeinFeature`、`VeinIndicatorPlanner`、`GTRockPlacement#placeVeinMarker` | 随 `worldgen.geology` 与 `worldgen.indicators.Enabled`；细项归 `indicators.json` 中 `vein.enabled`、`vein.density_percent`（默认 `100`）、`vein.max_height_above`（默认 `0` 无上限）与 `vein.max_depth_below`（默认 `0` 无上限）；覆盖 `SMALL` / `MEDIUM` / `LARGE` 全部三档 | 由 `VeinIndicatorPlanner` 为三档矿脉在有效水平足迹内确定性规划带条纹矿石指示石（100% 密度基准：小型 `1` 颗、中型 `2..3` 颗、大型 `3..5` 颗，按 `density_percent` 确定性随机舍入缩放；按 `{TOP, TOP, BOTTOM, BETWEEN, SPREAD}` 池抽角色，支持 `spreadPool`），裁剪至本区块后在**区块内 3×3 邻域**（中心优先，其次四邻与对角，严禁越区）先**向上搜索**、全部受阻再**向下回退**（表示该 X-Z 竖柱存在矿脉，不限定上下方向，3×3 保证垂直矿井即可暴露邻接面）：中型/大型沿 `vein.max_height_above`（默认 `0` 无上限）优先落于矿脉上方首个洞穴自然地面，无洞穴阻断则直达地表或湖/海底（含水）；小型在开阔低地向上限高 `25` 格（避免平地被大量中深层小矿包铺满），在主世界林地（森林、针叶林、丛林、风袭森林、樱花树林、红树林沼泽、疏林恶地及常见跨模组林地标签）与高海拔地形（`surfaceY >= seaLevel + 27`，即标准主世界 `Y >= 90`，或山地/丘陵/恶地群系标签）放开至沿用 `vein.max_height_above`（默认 `0` 无上限）以提升高起伏地形的矿种覆盖率；向上受阻（如下界顶棚矿脉）时自 `veinMinY - 1` 沿 `vein.max_depth_below`（默认 `0` 无上限）向下落于首个可站立洞穴自然地面。自然承托涵盖 `OVERWORLD_CARVER_REPLACEABLES`、`SCULK_REPLACEABLE`、`DIRT`、`SAND`、`TERRACOTTA`、`SNOW`、`ICE`、`NYLIUM`、`BASE_STONE_NETHER`、滴水石块、平滑玄武岩、幽匿块、`OreBlock` 与 `DenseOreBlock` 等现代 MC 全版本自然地表方块，跳过流体/原木/树叶/疣块、遇下界 `Y=127` 基岩顶停止，不覆盖已有指示石 |
| **2. 地质围岩与纯岩体素色石子** | `GTOreVeinFeature`、`GTRockPocketFeature`、`VeinIndicatorPlanner#planHostPebbles`、`RockPocketLayout.Body#surfacePebbles`、`GTRockPlacement#placeHostPebble` | 随 `worldgen.geology` 与 `worldgen.indicators.Enabled`（纯岩体另受 `worldgen.rock_pockets.Enabled` 约束）；细项归 `indicators.json` 中 `layer.enabled`、`layer.density_percent`（默认 `100`）与 `layer.max_height_above`（默认 `25`） | 偏心围岩矿脉（三档均为 100% 密度基准 `1` 颗）与纯 GT 岩体（100% 密度基准 `1` 颗）各自确定性规划对应岩石的素色石子（`Appearance.MATERIAL`），在区块内 3×3 邻域内按 `layer.max_height_above`（默认 `25` 格，`0` 表示无上限）优先向上、受阻再向下搜寻首个洞穴自然地面或浅层地表/湖底 |
| **3. 基岩矿三环指示物** | `GTBedrockOreFeature`、`BedrockIndicatorPlanner`、`BedrockIndicatorPlacement` | 随 `worldgen.bedrock_ores`、自然基岩矿配置与 `worldgen.indicators.Enabled`；细项归 `indicators.json` 中 `bedrock.enabled`、`bedrock.density_percent`（默认 `100`）与 `bedrock.flower_chance_percent`（默认 `75`） | 由 `BedrockIndicatorPlanner`（实现 `SurfaceIndicatorPlanner`）在 3×3 区块内分三环抛撒（100% 密度对应 8×8 4 次、16×16 8 次、32×32 16 次，共 28 次）：主世界沿 `WORLD_SURFACE` 遇流体即弃，有指示花时按 `bedrockFlowerChancePercent`（默认 `75%`）优先放花，否则或花无法存活时回退为 `oreRaw` 粗矿石子（`Appearance.MATERIAL` + `rawOre=true`）；下界在 `terrainTop - 2` 下方寻顶棚下含两格空气的坚固平台放 `oreRaw` 石子 |
| **4. 普通地表散落石子与下界散落物** | `GTRocksFeature`（主世界）、`GTNetherScatterFeature`（下界）、`TerrainWorldgenRules#litter` | 随 `worldgen.indicators.Enabled`；细项归 `indicators.json` 中 `surface.enabled` 与 `surface.density_percent`（默认 `100`） | 主世界温带群系（`ROCK_BIOMES`）100% 密度下每区块选 1 格掷 `1/3`（1/2 普通石子、11/24 燧石、1/24 磁铁矿石子）；下界跳过半数区块，100% 密度下每区块 16 次向下 40 格射线，按 1/24 基底表放置石英/萤石宝石或石子、远古残骸粗矿、燧石、玄武岩、黑石、黑曜石 |
| **5. 流体泉地表指示草方块** | `GTFluidSpringsFeature#indicators` | 随 `worldgen.fluid_springs` 与 `worldgen.indicators.Enabled`；细项归 `indicators.json` 中 `fluid_spring.enabled` 与 `fluid_spring.density_percent`（默认 `100`） | 地下流体泉生成后在地表对应位置生成变色 GT 草方块草斑（100% 密度基准为 6 处草斑，关闭指示物开关后不影响地下流体泉本体） |

### `RockBlock` 状态、方块实体与渲染契约

- **方块状态（`RockBlock`）**：携带 `APPEARANCE`（`RockBlock.Appearance`：`MATERIAL` / `INDICATOR` / `FLINT`）与 `GTWaterloggable.WATERLOGGED`；方块状态在网络同步时先于方块实体数据到达客户端。
- **方块实体（`RockBlockEntity`）**：持久化 `material`（默认 `"Stone"`，加载时经 `RetiredStoneIds` 清洗退役岩石名）、`rawOre`、`item`（显式物品 ID）、`count`（`1..64`），并通过 `ModelData` 暴露 `MATERIAL_PROPERTY`、`RAW_ORE_PROPERTY`（兼容手动放置的 `oreRaw` 物品）与 `FLINT_PROPERTY`。
- **拾取与掉落（`RockBlock#yields`）**：非指示石且存在显式 `item` 时直接返回该物品；否则按 `rawOre` 返回对应材料的 `oreRaw` 或 `rockGt`（指示石若目标材料无 `rockGt`，依次回退至粉碎目标材料的 `rockGt` 与 `Stone`）。
- **渲染路由与旧档回退（`SurfaceRockModels`）**：
  1. `FLINT_PROPERTY == true` → 燧石模型；
  2. `APPEARANCE == INDICATOR` → 普通石子模型叠加 1 像素宽矿物色条纹贴图 `block/rock_vein`（`tint = 0`，按材料色染色）；
  3. `RAW_ORE_PROPERTY == true` → `block/rock_raw` 粗矿模型，按铜/铁/金原版粗矿块或材料 `blockraw` 图标集（含可选叠加层）换肤；
  4. 其余走 `Palette#natural(material)`：命中内置岩石映射表直接套用岩石方块粒子纹理；否则若材料带 `MaterialProperty.STONE` 则套用染色原版石头纹理；若为非岩石矿物则回退至 `stripe` 条纹外观。
  - **旧档兼容**：旧版存档未保存 `appearance` 属性，区块加载后均落为默认 `Appearance.MATERIAL`，由上述 `natural(material)` 规则自动区分岩石与矿物；仅当旧档中岩层名与矿石材料同名时无法区隔，按岩层外观显示。

---

## 9. 矿石宿主解析与无方块实体存储

### 无方块实体状态设计（`OreBlock` / `OreHostStone`）

- `OreBlock` 刻意**不实现 `EntityBlock`**，避免大量矿石方块各自创建方块实体和 `WorldGenRegion` 的 `DUMMY` 占位标签开销。
- 所有背景宿主通过方块状态属性 `OreBlock.STONE`（`EnumProperty<OreHostStone>`）直接存储，共 **26 种 `OreHostStone`**：
  - **11 种原版与特殊宿主**：`STONE`、`GRANITE`、`DIORITE`、`ANDESITE`、`BASALT`、`DEEPSLATE`、`TUFF`、`SANDSTONE`、`NETHERRACK`、`END_STONE`、`BEDROCK`（其中花岗岩、闪长岩、安山岩、玄武岩地层均直接使用原版方块 `minecraft:granite`/`diorite`/`andesite`/`basalt`）；
  - **4 种松散沉积矿砂宿主（`isSediment() == true`）**：`SAND`、`RED_SAND`、`GRAVEL`、`MUD`（对应 GT6 `DUST_ORE`）；
  - **11 种 GT6 原生岩石**：`GRANITE_BLACK`、`GRANITE_RED`、`MARBLE`、`LIMESTONE`、`KOMATIITE`、`GREENSCHIST`、`BLUESCHIST`、`KIMBERLITE`、`QUARTZITE`、`SLATE`、`SHALE`。
- 物品形态的宿主通过 `OreBlock#withStone` 仅写入 `BlockStateTag`（1.20.1）/ `DataComponents.BLOCK_STATE`（1.21.1），不再写入 `BlockEntityTag`（确保无方块实体的矿石物品正常参与材料回收）；`OreBlock#stoneOfStack` 优先读状态组件并保留旧存档 `BlockEntityTag` 的只读兼容。

### 宿主解析分层与快路径边界（`GTOreBlockResolver`）

| 方法 | 识别范围 | 设计边界 |
| --- | --- | --- |
| `stoneOf(BlockState)` | 原版岩石（含虫蚀石/凝灰岩/深板岩/下界岩/玄武岩/黑石→玄武岩宿主/末地石）、三类砂岩（`SANDSTONE` / `CUT_SANDSTONE` / `CHISELED_SANDSTONE`）、**优先匹配的 GT 原生岩块（`StoneVariant.STONE`）**，以及兜底的 `DEEPSLATE_ORE_REPLACEABLES`（优先）/ `STONE_ORE_REPLACEABLES` / `BASE_STONE_OVERWORLD` / `BASE_STONE_NETHER` 标签 | GT 原生岩石判定早于通用可替换矿石标签，确保加入可替换标签后 GT 矿石仍保留精确岩种纹理；拒绝 `hasBlockEntity()` 与任何 `OreBlock`；**刻意永不匹配 `Blocks.BEDROCK`** |
| `sedimentOf(BlockState)` | `SAND`、`RED_SAND`、`GRAVEL`、`MUD` 四类松散沉积物 | `oreHost(BlockState)` 依次查 `stoneOf` → `sedimentOf`，供大矿脉、散矿、钶钽矿区与 `VeinTerrain` 统一解析 |
| `placeBedrockOre(...)` | 仅 `pos.getY() == level.getMinBuildHeight()` 且方块为 `Blocks.BEDROCK` | 仅供 `GTBedrockOreFeature` 写入 `OreHostStone.BEDROCK`，禁止普通矿脉误写基岩 |
| `setInChunk(...)` | `GTOreVeinFeature`、`GTRockPocketFeature` 批量写入快路径 | 仅当 `level.getClass() == WorldGenRegion.class` 且 `!state.hasBlockEntity()` 时经 `region.ensureCanWrite(pos)` + `chunk.setBlockState(pos, state, false)` 直写并补调 `onBlockStateChange`、移除旧方块实体与 `markPosForPostprocessing`；面对自定义/包装 `WorldGenLevel` 或带方块实体的目标状态自动回退 `level.setBlock(pos, state, Block.UPDATE_CLIENTS)` |

### 退役宿主状态解码

`OreHostStone#property()` 覆写 `EnumProperty#getValue`，`OreHostStone#byId` 同步查 `RetiredStoneIds#hostTarget`：对已统一为原版岩石的 4 种旧宿主（`stone_granite`、`stone_diorite`、`stone_andesite`、`stone_basalt`）分别平滑解码为原版 `GRANITE`、`DIORITE`、`ANDESITE`、`BASALT`；对 8 种已退役兼容岩石宿主（`stone_chalk`、`stone_dolomite`、`stone_gabbro`、`stone_gneiss`、`stone_sylvite`、`stone_rhyolite`、`stone_talc`、`stone_oilshale`）统一解码为 `OreHostStone.STONE`，确保旧存档加载时保留矿石方块与其余状态属性。`stone_prismarine_light`、`stone_prismarine_dark`、`stone_gypsum` 与 `stone_salt` 均不保留旧存档映射（见[物品移除](../decisions/parity/item-removal.md)）。

---

## 10. 服务端快照同步、查看器生命周期与两阶段找矿边界

### 服务端快照与线协议（`OreGenerationSummary` / `PacketSyncOreGeneration`）

1. **快照采集**：`OreGenerationSummary#capture(MinecraftServer)` 遍历服务端已加载维度，利用弱引用缓存 `WeakHashMap<ChunkGenerator, Features>` 读取各维度实际挂载的 Feature（`veins`/`smallOres`/`bedrock`/`coltan`/`blackSand`/`netherDeposits`），结合 `terrainHeights`、服务器配置（含 `worldgen.deposits`）与当前 `WorldgenDatapackConfig`（含 `ore_veins.json` 的 `spacing_scale_percent`）及地牢结构集状态，生成包含 `dimensions`、`bedrock`、`bedrockDensity`、`specialDeposits` 与 `veinSpacingScalePercent` 的不可变快照；同时附带当前生效的 `WorldgenDatapackConfig.SyncPayload`（仅传输相对内置默认有改动的 `gt6ce_worldgen` 基础文档与 `overrides/*.json` 补丁，无覆写时为空负载）。
2. **触发时机与网络通道**：
   - 在 `OnDatapackSyncEvent`（玩家登录与 `/reload`）下发给目标玩家或全体在线玩家；
   - Forge 1.20.1 注册独立可选通道 `GTPackets.ORE_GENERATION`（`gt6ce:ore_generation`，协议 `"4"`，`acceptMissingOr`）；NeoForge 1.21.1 在 `MachinePayloads` 注册 `.optional()` 的 `playToClient` payload `gt6ce:ore_generation`（版本 `"4"`）；
   - 解码端对所有集合计数执行上限校验（汇总表 `0..4096`，数据包基础文档 `0..16`、补丁 `0..256`、单文档最大 `262144` 字符）。
3. **特殊矿点序列化规则**：
   - `specialDeposits` 按 `OreSourceCatalog.Kind#name()` 字符串名与高度范围序列化（校验 `Kind#specialDeposit()`），不依赖枚举 `ordinal()` 或手写数字编号表；解码端遇到未知或已退役名称时静默跳过，避免新增或移除特殊矿点破坏协议解析。

4. **联机版本要求与查看器默认目录回退**：
   - **联机环境要求客户端与服务端 GT6CE 版本一致**（主同步通道协议强校验）。
   - **默认目录回退**：当客户端尚未收到服务端 `PacketSyncOreGeneration` 快照时（例如登录前构建或服务端未下发可选快照），`OreGenerationSummary#current()` 自动回退至本地 `OreSourceCatalog`、默认维度高度（`OreSourceCatalog#defaultTerrain`）与本地配置的默认目录快照展示，不会导致查看器世界生成页空白或崩溃。
5. **查看器刷新、宿主索引与断线清理（`RecipeViewerRefresh` / `WorldgenInfoData`）**：
   - `WorldgenInfoData` 通过 `MixedVein#aliases`、`collectOreAliases`、`collectSmallOreAliases`、`collectSpecialSiteAliases` 与 `collectBedrockAliases` 建立 JEI/EMI 反查索引：声明特定石质 `hostRocks` 的侵入矿脉与整块岩矿层按实际宿主收窄别名（不含不会生成的 `DUST_ORE` 沙/砂岩/沙砾/泥巴宿主，整块岩矿层不含外缘贫瘠矿），无宿主矿脉、散矿、特殊矿点与基岩矿继续覆盖非基岩全宿主（`OreHostStone.NON_BEDROCK_HOSTS`）及 8 种整块岩矿（`gt6ce:block_ore_*`），并按服务端同步的 `WorldgenDatapackConfig` 与 `veinSpacingScalePercent` 展示三维度分层矿脉信息。
   - 单装 JEI 时由 `GregTechJEIPlugin` 通过 `RecipeViewerRefresh#beginBuild` / `finishBuild` 与客户端 tick 监听 `OreGenerationSummary#received()` 与 `OreSourceCatalog#current()` 变化，经公开 `IRecipeManager` 刷新矿物图鉴与多方块页（详见[runtime 查看器刷新](packages/runtime.md#查看器的失败恢复)）；EMI 遵循 0 反射/0 Mixin 原则，在原生重载调用 `GregTechEMIPlugin#register` 时读取 `OreGenerationSummary#current()`。
   - 客户端触发 `ClientPlayerNetworkEvent.LoggingOut` 时，`RecipeViewerRefresh#disconnected` 递增代数、清空刷新回调，并同步重置 `OreGenerationSummary#acceptClientSummary(null)`、`WorldgenDatapackConfig#resetToDefaults()`、`OreSourceCatalog#reloadDatapack()` 与 `GTBedrockOreDimensions#clearCache()`，彻底丢弃上一服务端快照与数据包覆写，防止跨服或切档后残留错误矿源信息。

### 两阶段找矿与并发边界（`WorldgenLocate` / `WorldgenProspecting`）

- **命令入口**：`/gt6ce worldgen locate <kind> <target> [radius_chunks]` 与 `/locate gt6ce <kind> <target> [radius_chunks]`（需 2 级权限；半径 `1..512` 区块，默认 `256`；Tab 补全按当前服务端 `OreGenerationSummary#capture` 实时过滤）：
  - `ore <material>`：按材料搜索非基岩矿源（大矿脉/矿层、散矿与特殊矿点）；
  - `vein <vein_id>`：按当前维度启用的大矿脉或整块矿层 ID 搜索（经已注册的 `gt6ce:vein_id` 参数类型 `VeinIdArgument` 支持大小写不敏感短 ID 与可选 `gt6ce:` 前缀，跳过阶段 1）；
  - `vein_ore <material>`：按材料跨当前维度所有含该材料的启用大矿脉/矿层搜索最近落点（跳过阶段 1）；
  - `bedrock_ore <material>`：按材料搜索基岩矿（含自然/钶钽/地牢基岩矿）。
- **两阶段流程**：
  1. **阶段 1（服务端主线程）**：对 `ore`、`bedrock_ore`，先经 `WorldgenLocate#loaded` 扫描以玩家为中心、半径 `min(radius, 3)` 区块内**已加载区块**的实际方块，命中即返回 `"block"`，并将已扫区块写入 `checked`；**`vein` 与 `vein_ore` 刻意跳过阶段 1**，因为普通 `OreBlock` 不记录来源矿脉 ID 且不区分大矿脉与散矿，预扫已加载区块会把周边散矿或其他矿脉误报为目标矿脉。
  2. **阶段 2（异步后台线程 `Util.backgroundExecutor()`）**：调用 `WorldgenProspecting#find` 基于种子、配置与地形噪声柱在未加载区块中推演候选，跳过 `checked`，命中返回 `"planned"`（`veinOre` 以玩家坐标夹紧至矿脉水平包络后的最近锚点向外按环搜索，结合距离下界剪枝保证返回矿脉内距玩家水平最近的可落矿格；命中矿脉或矿层时附带 `VeinHit` 元数据，主行按原版 `/locate` 格式显示本地化目标名、坐标与水平距离，副行标明规模档位与本地化矿脉/矿层名称并悬停展示矿脉 ID），完成后通过 `server.execute(...)` 回主线程发聊天反馈。
- **单服并发锁 `SEARCHING`**：`WorldgenLocate.SEARCHING`（`ConcurrentHashMap.newKeySet()`）按 `MinecraftServer` 实例加锁，同一服务端同时仅允许 1 个勘探任务在途，并发调用直接返回 `busy` 失败提示；任务完成、异常或服务端停止时均无条件释放锁。
- **远距步进采样与已知局限**：
  - 散矿推演（`WorldgenProspecting#sample`）采用两段策略：8 区块以内逐区块并按水平距离下界返回最近可落矿点；超出 8 区块后改按 `farStep = max(1, (radius + 31) / 32)` 跳扫，经 `SmallOre#scatter` 在整区块 16×16 范围内投点。
  - 推演阶段仅读取 `ChunkGenerator#getBaseColumn` 基础噪声柱，**无法预知洞穴雕刻、含水层、废矿/要塞/地牢等结构削切以及玩家既有改动**，因此 `"planned"` 坐标反映的是理论生成落点，实机生成时可能被洞穴或结构局部切空。

---

## 服务器配置与 Datapack 世界生成数据

世界生成配置采用 **“顶层总开关归 `GT6CE/common.toml`，细粒度权重与参数归 Datapack JSON”** 的分层管理方式：

### 1. Datapack JSON（`data/gt6ce/gt6ce_worldgen/` 与 `data/<ns>/gt6ce_worldgen/overrides/`）

内置默认值位于 `data/gt6ce/gt6ce_worldgen/`，由 `WorldgenDatapackLoader`（`SimpleJsonResourceReloadListener`，目录名 `gt6ce_worldgen`，与原版 `worldgen/` 目录完全隔离）在世界加载与 `/reload` 时自动加载并注入 `WorldgenDatapackConfig`（服务端停机时自动重置回内置默认），与 `:core` 及 `:worldgen-tools` 共享同一套数据模型。全部权重均采用整数百分比（`100 = 1×` 基准，`0` 表示关闭该条目或档位）：

| 数据文件 | 职责 |
| --- | --- |
| `data/gt6ce/gt6ce_worldgen/indicators.json` | 5 路地面指示物（`surface` / `layer` / `vein` / `bedrock` / `fluid_spring`）的启用状态、密度百分比、向上/向下搜寻限高与基岩指示花概率。 |
| `data/gt6ce/gt6ce_worldgen/rock_strata.json` | 16 条分层纯 GT 岩带（7 条浅中层沉积/变质岩带 + 9 条深层岩带：4 条深层火成岩墙 `-62..+12` 与 5 条深层变质岩带 `-62..+4`，深层均匀分布并带 `-4` 格贴底截断补偿，平滑覆盖 `-63..-1` 全段深板岩与浅/深过渡区）及 `shallow_percent` / `deep_percent` 密度倍率。 |
| `data/gt6ce/gt6ce_worldgen/ore_layers.json` | 整块矿物层的**唯一事实源**（按维度分组，内置主世界 8 条：`coal` / `lignite` / `bauxite` / `oilshale` / `salt` / `rocksalt` / `gypsum` / `quartz`，其中 `gypsum` 为低频小型稀有矿层）：岩席本体即 100% 实心整块 `block_ore_*`（无外缘贫瘠矿壳，不另包普通围岩包壳，直接与其他岩层硬切交错），完整声明 `top`/`bottom`/`between`/`spread`/`spread_pool` 材料、间距、Y 范围、岩席尺寸以及 `weight`/`bedrock_weight`。 |
| `data/gt6ce/gt6ce_worldgen/ore_veins.json` | 围岩型矿脉的**唯一事实源**：包含全局 `intrusion_halo_thickness`（默认 `3`）、`spacing_scale_percent`（默认 `100`），以及按维度（`minecraft:overworld`、`minecraft:the_nether`、`minecraft:the_end`）分组的完整矿脉定义（`top`/`bottom`/`between`/`spread`/`spread_pool`、`host_rocks`、`shape`、`spacing`、`min_y`/`max_y`、`density`/`size`）与四元整数权重 `weights: [small, medium, large, bedrock]`。前三位按 `spacing / sqrt(weight / 100)` 缩放各档间距（`0` 关闭该档）；第 4 位经 `BedrockVeinMapping` 归属表按 `divisor * 100 / weight` 折算对应维度的归属基岩矿除数（`0` 禁用专属基岩矿）。 |
| `data/gt6ce/gt6ce_worldgen/small_ores.json` | 贫瘠散矿的**唯一事实源**：按维度（主世界 39 条、下界 17 条、末地 29 条）声明每条散矿的 `material`、`min_y`/`max_y`、`amount`、`distribution`（`UNIFORM`/`TRIANGLE`）、`chunk_chance_divisor` 与 `enabled` 开关。 |
| `data/gt6ce/gt6ce_worldgen/bedrock_ores.json` | 基岩矿特例与归属表的**唯一事实源**：包含主世界历史基岩矿覆盖表 `overworld_overrides`（`material`/`divisor`/`flower`/`owners`）、附加归属 `explicit_owners`，以及按维度分组的固定基岩矿目录（如 `minecraft:the_nether`，其中 `efrine` 与 `ancientdebris` 归属 `nether_efrine`）。 |
| `data/<ns>/gt6ce_worldgen/overrides/*.json` | 任意数据包或整合包可放置的增量局部补丁（按资源 ID 字典序合并），可只覆写想调整的 `indicators`、`strata`、`layers.<dim>.<id>`（整数、`[layer, bedrock]` 或局部字段对象）、`veins.<dim>.<id>`（`[small, medium, large, bedrock]` 简写或局部/完整定义对象）、`small_ores.<dim>.<id>`（布尔开关或局部字段对象）与 `bedrock_ores`，也可直接新增自定义条目；未列出的键自动沿用内置最新默认值。 |

### 2. `GT6CE/common.toml` 顶层开关总表

`GT6CE/common.toml` 保留简洁的顶层开关与维度过滤（仅作用于随后新生成的区块；全部 `worldgen.*` 键标记 `worldRestart`）：

| 配置键 | 默认值 / 范围 | 作用与交互说明 |
| --- | --- | --- |
| `worldgen.geology` | `true` | 开启主世界整块矿物层、大矿脉、纯 GT 岩带、散矿与钶钽矿区（不含自然基岩矿，但钶钽矿区及其基岩核要求本项开启）。 |
| `worldgen.bedrock_ores` | `true` | 基岩矿总开关：控制自然基岩矿及其指示物，同时控制钶钽基岩核心与地牢基岩矿房。 |
| `worldgen.deposits` | `true` | 开启黏土坑、泥炭、磁铁矿黑沙与下界红黏土/水晶/石英层等露天与沉积矿床。 |
| `worldgen.fluid_springs` | `true` | 开启主世界底层流体泉及其地表指示草方块。 |
| `worldgen.fluid_springs_probability` | `100`（`1..1,000,000`） | 流体泉基础概率分母，按 `FluidSprings.ALL` 各自权重缩放（原油 `400`、天然气/岩浆 `200`、地热水 `100`）。 |
| `worldgen.indicators.Enabled` | `true` | 全部 5 路地面指示物的一键总开关；各管线细项由 `data/gt6ce/gt6ce_worldgen/indicators.json`（或 `data/<ns>/gt6ce_worldgen/overrides/*.json`）管理。 |
| `worldgen.veins.Enabled` | `true` | 整块矿物层与大矿脉独立开关（仍需开启 `worldgen.geology`）；关闭后停用所有维度并从图鉴与 `/locate gt6ce vein` / `vein_ore` 隐藏。 |
| `worldgen.veins.DisabledDimensions` | `[]` | 按维度 ID 禁用大矿脉与矿物层（如 `minecraft:overworld`，支持 `*`）。 |
| `worldgen.veins.HostMatchingEnabled` | `true` | 为声明了 `hostRocks` 的主世界嵌入式矿脉生成狭长层叠宿主岩带；关闭后全部矿脉直接嵌入周围岩石。 |
| `worldgen.rock_pockets.Enabled` | `true` | 主世界纯 GT 岩带独立开关（仍需开启 `worldgen.geology`）；岩带参数由 `rock_strata.json` 管理。 |
| `worldgen.dungeons` | `true` | 开启 GT 大型地下地牢生成及其结构定位目标（同时影响 `DUNGEON_BEDROCK` 是否进入快照与找矿）。 |
| `worldgen.dungeon.Room.Mining_Bedrock` | `true` | 开启地牢基岩矿房；实际生效还需同时开启 `worldgen.dungeons` 与 `worldgen.bedrock_ores`。 |
| `worldgen.bedrock.DensityPercent` | `100`（`0..400`） | 自然基岩矿整体密度百分比；设为 `0` 关闭全部随机自然基岩矿（不影响钶钽/地牢基岩核心）。 |
| `worldgen.bedrock.DisabledDimensions` | `[]` | 按维度 ID 禁用自然基岩矿（如 `minecraft:the_nether`，支持 `*`），不影响钶钽/地牢基岩核心。 |
| `worldgen.bedrock.DisabledOres` | `[]` | 按矿床名或材料名禁用自然基岩矿，支持 `*` 禁用全部自然矿床。 |
| `worldgen.bedrock.DisabledDepths` | `[]` | 按深度分组禁用自然基岩矿，接受 `shallow`、`deep`、`neutral`。 |
| `worldgen.bedrock.ChanceOverrides` | `[]` | 显式覆盖自然基岩矿分母（格式 `name=divisor` 或 `material=divisor`，高于 Datapack 第 4 位权重），随后再应用 `DensityPercent`。 |
| `general.DisableVanillaOres` | `true` | 禁用原版普通矿石（含 `OreVeinifier` 巨型铜/铁矿脉），并影响主世界基岩矿深度平衡统计。 |
| `worldgen.DisableVanillaDecorativeStone` | `false` | 是否在新生成区块中禁用原版花岗岩、闪长岩、安山岩矿团（默认保留原版装饰石）。 |
| `worldgen.GenerateNetherGoldOre` | `true` | 独立于 `general.DisableVanillaOres` 控制原版下界金矿生成。 |
| `worldgen.GenerateAncientDebris` | `false` | 独立于 `general.DisableVanillaOres` 控制原版远古残骸生成（默认关闭，改由下界 `nether_efrine` 小型簇、下界散落物与下界基岩矿产出）。 |

---

## 相关文档

- [世界生成勘探与离线工具](../../tools/worldgen/README.md)：`/locate gt6ce`、创造模式调试魔杖 `worldgen_debug_wand`、存档扫描 `scanSave` 与离线采样命令。
- [材料与世界生成契约](../addon/contracts.md#材料与世界生成)：附属大矿脉、散矿、基岩矿与自定义维度 biome modifier 契约。
- [原版世界生成差异](../decisions/parity/worldgen.md)：相对 1.7.10 原版 GT6 的行为差异与取舍记录。
- [API 包职责](packages/api.md)：`api.addon.worldgen` 公共契约位置与验收范围。
