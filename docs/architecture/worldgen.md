# 矿物与岩石生成

本文档说明 GT6CE 当前世界生成（主世界独立分层大矿脉、偏心围岩包壳、纯 GT 岩体、散矿、钶钽矿区、基岩矿、流体泉与地表指示物）的架构分层、核心不变量、三端共享规则入口、网络快照同步、找矿勘探边界以及服务端配置项。后续算法改动与特性扩展必须遵守文内核心不变量。

按需阅读：[区块顺序与零邻区读取](#1-区块顺序无关性与零邻区读取不变量) · [确定性与三端共享入口](#2-无状态-worldgenrandom-确定性与三端强一致契约) · [Feature 管线与互斥](#3-feature-执行管线顺序与互斥协议) · [旧 Y 坐标映射](#4-旧-y-坐标映射与现代绝对高度语义) · [纯岩体与贫瘠矿边缘](#5-纯-gt-岩体与贫瘠矿边缘规则) · [大矿脉独立分层与地形贴合](#6-主世界独立分层大矿脉与-veinterrain-贴合算法) · [基岩矿与配置优先级](#7-基岩矿推导深度平衡与配置优先级) · [地表指示物与渲染契约](#8-四路地表石子指示物生成源与-rockblock-状态渲染契约) · [矿石宿主解析](#9-矿石宿主解析与无方块实体存储) · [快照同步与找矿边界](#10-服务端快照同步查看器生命周期与两阶段找矿边界) · [服务器配置总表](#服务器配置总表)。

---

## 1. 区块顺序无关性与零邻区读取不变量

世界生成结果不得依赖区块加载或装饰的先后顺序，禁止在核心矿物与岩石生成阶段跨区块读取邻区方块来反推地质结构。

1. **大矿脉按最大触达半径全覆盖、按固定声明顺序只写本区块**：
   - `GTOreVeinFeature` 经 `OreVeinLayout#overworldCentersInArea` 按固定尺寸档位顺序（`LARGE` → `MEDIUM` → `SMALL`）与固定矿脉声明顺序，按各档位精确外扩半径（上限 `OreVeinLayout.MAX_REACH = 49` 格，覆盖矿脉本体与偏心围岩包壳）枚举全部可能触及当前区块的独立分层中心；末地与自定义维度沿用 `weightedCenter` / `RegionalPlan`。
   - 经 `touches(body, chunkPos)`（按 `body.reach()`）过滤后，`placeBody` 将迭代范围裁剪至 `[max(chunkMin, center - reach), min(chunkMax, center + reach)]`，只写入本区块内的矿石、偏心围岩与地表指示物。
   - 固定档位与声明顺序配合“永不覆写已有异种 `OreBlock` / `DenseOreBlock`”的写边界，确保 3D 重叠矿脉在任意区块生成顺序下完全一致。
   - 全部三档矿脉（`LARGE` / `MEDIUM` / `SMALL`）的地表指示石与浅层围岩石子均由 `VeinIndicatorPlanner`（实现共享接口 `SurfaceIndicatorPlanner<M>`）基于矿脉全局种子生成确定性落点，再经 `placeInChunk` / `placeHostPebblesInChunk` 裁剪到本区块，严禁按区块本地状态或生成顺序补放。
2. **纯 GT 岩体按最大触达半径只写本区块且永不覆写矿脉**：
   - `GTRockPocketFeature` 在 `gt_ore_veins` 之后运行，按 `±RockPocketLayout.MAX_REACH`（`28` 格）按固定 `SPECS` 顺序枚举中心，裁剪至当前区块且只替换未被占用的 `Blocks.STONE` / `Blocks.DEEPSLATE`。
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
| 纯 GT 岩体 | `RockPocketLayout#SPECS`、`centersInArea`、`fit`、`Body#contains`、`Body#surfacePebbles` | `GTRockPocketFeature` | — | `WorldgenSampler`、`WorldgenSurvey`、`OreSurveyChunk` |
| 地表指示与石子规划 | `SurfaceIndicatorPlanner`（`BedrockIndicatorPlanner`、`VeinIndicatorPlanner`）；`VeinIndicatorPlanner#planHostPebbles`、`placeHostPebblesInChunk`；`SurfaceIndicatorSettings` | `GTOreVeinFeature`、`GTRockPocketFeature`、`BedrockIndicatorPlacement`、`GTRockPlacement` | — | `OreSurveyChunk`、`WorldgenSurvey` |
| 大矿脉分布、围岩与几何 | `OreVeinLayout#overworldCentersInArea`、`stratifiedCenter`、`phase`、`chooseHostRock`、`regionCells`、`regionalPlans`、`RegionalPlan#centers`、`weightedCenter`、`selectVein`、`Center#fit`、`Center#body`、`Body#column`、`Body#containsIntrusion`、`Column#sample`、`Column#material`、`Shape#forVein`；`OreVeinSettings`；`GTOreVeins#spacingFromWeight`、`reserveHeights`、`reservePlacement`、`selectionWeight` | `GTOreVeinFeature`、`VeinTerrain` | `WorldgenProspecting` | `WorldgenSampler`、`WorldgenSurvey`、`OreSurveyChunk`、`OreWorldgenReport` |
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
| **下界**（`#minecraft:is_nether`） | `underground_ores` | `gt_nether_ores.json`、`gt_nether_bedrock_ores.json` | `gt6ce:gt_small_ores` → `gt6ce:gt_nether_deposits`；另挂 `gt6ce:gt_bedrock_ores` |
| 下界 | `underground_decoration` | `gt_nether_scatter.json` | `gt6ce:gt_nether_scatter` |
| **末地**（`#minecraft:is_end`） | `underground_ores` | `gt_end_ores.json` | `gt6ce:gt_ore_veins` → `gt6ce:gt_small_ores` |

### 覆写边界与底板互斥协议

1. **大矿脉优先、纯岩体随后、散矿兜底**：
   - `gt_ore_veins` 率先写入大矿脉与偏心围岩包壳；
   - `gt_rock_pockets` 随后运行，**仅替换仍为原版 `Blocks.STONE` / `Blocks.DEEPSLATE` 的未占用岩石**（`GTRockPocketFeature#isPocketTarget`），绝不覆盖矿脉、矿脉围岩、原版装饰石、流体、基岩或方块实体；
   - `gt_small_ores` 与 `gt_coltan` 随后运行，可在原版岩石、矿脉围岩与纯 GT 岩体中自然承宿，跳过任何已有 `OreBlock` 与方块实体。
2. **大矿脉覆写边界（`GTOreVeinFeature#placeOre`）**：
   - 当目标位置已是 `DenseOreBlock`（如 `RockOreBlock`）时，仅在同材料时返回已落位，严禁覆写异种材料；当目标位置已是 `OreBlock` 时，**严禁覆写异种材料矿石或基岩矿（`OreBlock#isBedrockOre`）**，仅当同材料且已有方块为贫瘠矿（`ore.isSmall()`）而当前采样为标准矿（`!small`）时，允许就地升级为标准矿（或对应整块 `block_ore_*`）。
   - 主世界标准矿核采样（`!small`）若命中 GT6 原版 8 种整块岩矿材料（`SpecialOreDefinitions#overworldRockOreBlockId`：`Coal`、`Lignite`、`Salt`、`Sylvite`、`Bauxite`、`OilShale`、`Gypsum`、`MilkyQuartz`），通过 `GTOreBlockResolver#resolveOverworldRockOre` 直接写入对应 `RockOreBlock`（`block_ore_*`）；其外缘 `FRINGE` 采样（`small = true`）仍以嵌入宿主岩的贫瘠小矿（`OreBlock`）过渡。其余材料走 `GTOreBlockResolver#resolve(host, material, small)`（拒绝一切含方块实体或非宿主方块）。
   - **偏心围岩包壳覆写边界（`GTOreBlockResolver#isNaturalIntrusionTarget`）**：矿脉写入围岩包壳（`Body#containsIntrusion`）时，**仅允许替换普通自然岩石**（`GTStoneBlock` 的 `STONE` 变体与原版基础岩石），严禁覆盖空气、流体、基岩、方块实体、松散沉积物或任何已有矿石方块；若浅层侵入替换了素色地表石子正下方的普通自然岩石，同步更新上方 `Appearance.MATERIAL` 石子的岩石材料。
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

- **`HeightCoordinates.ABSOLUTE`**：`WorldgenNames#checkAbsoluteHeight` 允许 `[-2032, 2031]` 且 `minY <= maxY`，生成前与维度地形 `HeightRange` 求交，**大矿脉与散矿均为双闭区间 `[min, max]`**。主世界全部 40 条内置大矿脉（`OVERWORLD_VEINS`）与内置主世界散矿（`OVERWORLD_SMALL_ORES`）均直接使用现代绝对双闭区间。
- **`HeightCoordinates.LEGACY`**：`WorldgenNames#checkHeight` 要求 `0..255` 且 `minY < maxY`；
  - 大矿脉映射后为双闭区间 `[legacyHeight(dim, minY), legacyHeight(dim, maxY)]`；
  - 旧坐标散矿（`GTOreVeins.Distribution.LEGACY`，用于沿用 6 参旧构造器的附属 `SmallOreDeclaration`）保持 GT6 原始的**半开区间 `[min, max)`** 语义，实现上取上界为 `Math.max(min, legacyHeight(dim, maxY) - 1)` 转为内部闭区间采样。

---

## 5. 纯 GT 岩体与贫瘠矿边缘规则

### 纯 GT 岩体（`RockPocketLayout` / `GTRockPocketFeature`）

主世界以原版石头与深板岩（约占地下基岩柱 85%）为地质基底；全部 **13 种 GT 独有 `StoneType`** 除充当对应矿脉的偏心围岩包壳外，还通过 `RockPocketLayout` 以独立分层 3D 方式生成无矿纯岩体，并在浅层向地表抛撒素色石子，使纯岩体与含矿围岩在地面自然共存：

| 形态（`RockPocketLayout.Form`） | 覆盖岩种（13 种 `StoneType`） | 典型深度与空间几何特征 |
| --- | --- | --- |
| `SLAB`（沉积薄板） | `Limestone`、`Shale`、`Gypsum`、`Salt`（4 种） | `-12..+88`；倾斜扁平透镜体 |
| `BAND`（变质褶皱带） | `Marble`、`Slate`、`Quartzite`、`Greenschist`、`Blueschist`（5 种） | `-32..+76`；正弦弯曲与起伏的窄带 |
| `DIKE`（火成窄岩墙） | `GraniteBlack`、`GraniteRed`、`Komatiite`、`Kimberlite`（4 种） | `-56..+24`；高陡、水平总宽约 8～12 格，深层挖道易绕行 |

### 大矿脉贫瘠矿边缘与保底核心

- 在 `OreVeinLayout.Body#column` / `Column#sample` 中，归一化形状距离达到边缘阈值（`MEDIUM` / `LARGE` 为 `distance >= 0.80`，`SMALL` 为 `distance >= 0.85`）输出 `FRINGE`（贫瘠矿 `oreSmall`），其余输出 `CORE`（标准矿 `ore`，其中 8 种原版岩矿材料在主世界输出对应整块 `block_ore_*`）。
- 保底矿脉（`center.guaranteed()`）在中心 `3×3×3` 盒内（`|x - cx| <= 1 && |z - cz| <= 1 && |y - cy| <= 1`）无条件输出标准矿 `CORE`，按 `((x - cx) & 1) + 2 * ((z - cz) & 1)` 循环分配 `BOTTOM` / `BETWEEN` / `TOP` / `SPREAD` 四角色；若矿脉声明了多伴生 `spreadPool`，`Column#material(y, sample)` 按坐标种子确定性选取对应矿物。

---

## 6. 主世界独立分层大矿脉与 `VeinTerrain` 贴合算法

### 主世界独立分层三档 3D 分布（`OreVeinLayout`）

- **三档独立分层叠加（`OreVeinLayout.Scale`）**：40 条内置主世界矿脉各自声明基准间距 `spacing`（`144..336` 格，按 `worldgen.veins.SpacingScalePercent` 缩放并夹紧至 `[64, 768]`），附属矿脉由 `GTOreVeins#spacingFromWeight`（$\sqrt{2.6 \times 10^6 / \text{weight}}$，夹紧至 `[128, 384]`）单调映射。每条主世界矿脉按固定顺序独立展开为三个尺寸档位（各自拥有独立相位偏移）：
  - **`LARGE`（低频富集大矿体）**：间距为基准的 `2.55×`（深层 `-Y` 矿脉为 `2.20×`，面积频次为中型的约一半），半径约 `1.45×` 中型（上限 `MAX_RADIUS = 34`），垂直半高 `14..24` 格，填充率 `+8%`，围岩厚度 `+1` 格，生成地表指示物（矿石指示石 `min+2..max+3` 默认 `5..9` 颗、素色围岩石子 `3..5` 颗）；
  - **`MEDIUM`（中型主矿脉）**：间距为基准的 `1.80×`（深层 `-Y` 矿脉为 `1.55×`），半径 `15..21` 格、垂直半高 `10..18` 格与默认围岩厚度，生成地表指示物（矿石指示石 `min..max` 默认 `3..6` 颗、素色围岩石子 `2..4` 颗）；
  - **`SMALL`（高频紧凑小矿包）**：间距为基准的 `0.38×`（深层 `-Y` 矿脉为 `0.34×`，下限 `40` 格），半径收束至 **`6..8` 格**、垂直半高 `4..7` 格，填充率 `+6%`，围岩收薄至 `1..2` 格，生成轻量地表指示物（矿石指示石按基准约 `1/3` 缩放、默认 `1..2` 颗，带围岩时另配 `1` 颗素色围岩石子）。
- **深层 `-Y` 倾斜与相位错开**：深层矿脉（`OreVein#isDeepOverworld`，中心低于 `Y = 0`）收紧基准间距并将高度窗口锚定至深板岩层，使 `-Y` 区间单位体积矿石密度显著高于表层以鼓励纵深探索。每个 `(vein, scale)` 层以 `WorldgenRandom` 派生独立随机相位 `(phaseX, phaseZ) ∈ [0, spacing)²`，在每个 `spacing × spacing` 单元内留出 `margin = max(8, spacing / 8)` 边界后确定性落点；矿脉垂直中心在可用岩带内采用**三角分布**（`Distribution.TRIANGLE`），允许不同矿脉在三维空间自然交叠。
- **偏心围岩包壳（`HostMatch.INTRUSION`）**：
  - 声明了 `hostRocks` 的主世界矿脉（除无限制的通用 `iron`、`copper` 外）按矿脉种子经 `OreVeinLayout#chooseHostRock` 从 `hostRocks` 中确定性选定 1 种岩石；
  - 开启 `worldgen.veins.HostMatchingEnabled` 且 `intrusionHaloThickness > 0`（默认 `t = 3`）时，矿脉矿石自带该围岩宿主，并在外围生成偏心 3D 围岩包壳（`ECCENTRICITY_RATIO = 0.65`，中型默认 `t = 3` 时薄侧约 `1.2..2.8` 格、厚侧约 `5.2..6.8` 格，保证完整包裹矿核但矿核偏置一侧）。
- **末地与自定义维度**：末地内置矿脉（5 条）与末地附属矿脉保留按 `CELL_SIZE = 48` 格独立加权抽签（`weightedCenter`，计入 `EMPTY_VEIN_WEIGHT = 243`），末地附属矿脉与非主世界自定义维度继续使用 `RegionalPlan`。
- **四种矿脉形态与稀疏密度公式**：

| 形态（`OreVeinLayout.Shape`） | `maxHalfHeight`（小 / 中 / 大） | 空间几何特征 |
| --- | --- | --- |
| `VEINED` | `5 / 11 / 15` | 两条正弦起伏、横向错位的矿带 |
| `LAYERED` | `4 / 10 / 14` | 沿倾斜层面展开的薄矿床 |
| `DIKE` | `7 / 18 / 24` | 竖向较高、横向窄长的岩墙 |
| `CLUSTER` | `5 / 11 / 15` | 多团簇、存在高度差的矿体 |

  - 常规密度（`density > 1`）：基础填充率 `fill = min(92, 43 + 6 * min(6, density) + scale.fillBonus())`，体素实际保留概率为 `fill - (int)(25 * distance)`（百分比）。
  - **`density == 1` 稀疏矿脉公式**（如末地 `trinium`）：沿用 GT6 双轴独立掷点等价公式，`spanX = radius + |x - center.x|`、`spanZ = radius + |z - center.z|`、`fill = 100 * (spanX + spanZ - 1) / (spanX * spanZ)`，且体素采样不再按距离衰减。

### `VeinTerrain` 地形贴合与海底回退

- **按列缓存**：`VeinTerrain.COLUMNS` 以 `ServerLevel` 为弱引用键，缓存每列 `ChunkGenerator#getBaseColumn` 采样出的连续可承矿岩带 `List<HeightRange>`（上限 `2048` 列），同时服务于 `GTOreVeinFeature` 与 `GTRockPocketFeature`；末地/自定义维度另保留 `REGIONS` 缓存及短距岛屿螺旋搜索。
- **主世界就地贴合（`VeinTerrain#fitOverworld`）**：
  - 直接在中心列 `(center.x, center.z)` 采样基础岩带与真实地表高度 `surfaceY`，按 `SURFACE_MARGIN = 2` 裁剪地表留白后就地贴合高度区间。
- **海底回退高度带（`GTOreVeins#reserveHeights` / `reservePlacement`）**：
  - 适用于主世界名义下限 `heights.min() >= 20` 的浅层矿脉；当中心列位于深海导致常规高度带无陆地岩体时，回退到 `[-32, nominalMin - 1]`，并在该列裁剪为距海底留白 `SURFACE_MARGIN = 2`、向下最大厚度 `COASTAL_RESERVE_DEPTH = 32` 格。

---

## 7. 基岩矿推导、深度平衡与配置优先级

### 主世界派生与下界定表（`OreSourceCatalog` / `GTBedrockOres`）

- **主世界候选并集**：`OreSourceCatalog.Builder#deriveOverworldBedrock` 将**主世界全部大矿脉（含附属）的上层 `top` 与下层 `bottom` 主矿集合**，与 **`GTBedrockOres.historicalMaterials()`（`OVERRIDES` 中 32 种历史材料 / 33 条矿床，其中 `Gold` 对应 `gold_a` 与 `gold_b` 两朵指示花）**取并集并按材料名排序生成。
- **基准分母与指示花**：命中 `OVERRIDES` 的材料沿用历史矿床名、基准分母与指示花 ID；未命中且主矿最大权重 `primaryVeinWeight > 0`（且小写名不与 `HISTORICAL_NAMES` 冲突）的材料自动派生，基准分母取 `max(8000, 1_600_000 / primaryVeinWeight)`，无指示花（`flowerId = null`）。
- **下界基岩矿**：`GTBedrockOres#registerNether` 固定注册 5 种（无指示花）：`glowstone`（4000）、`netherquartz`（2000）、`ancientdebris`（4000）、`efrine`（2000）、`firestone`（8000）。
- **附属自定义维度基岩矿（API 1.13）**：附属可通过 `AddonMaterialContributor#bedrockOres()` 提交 `BedrockOreDeclaration`，由 `AddonOreVeins` 解析后写入 `OreSourceCatalog`。非主世界自定义维度直接使用声明的 `chanceDivisor`（不做主世界深度平衡修正），按目标维度的 `Level#getMinBuildHeight()` 探测基岩底板，并支持完整 `namespace:path` 指示花方块 ID（方块缺失时自动退回粗矿石子）。

### 深度平衡修正（`OreSourceCatalog#applyDepth`）

仅对主世界且 `geology != Geology.DISABLED` 的自然基岩矿计算净值 `depthBalance`：

- 遍历该材料在主世界处于激活状态的普通矿源（`Kind.VEIN` 与 `Kind.SMALL_ORE`，排除 `BEDROCK` 以及全部 `specialDeposit()`：`COLTAN_FIELD`、`COLTAN_BEDROCK`、`DUNGEON_BEDROCK`、`BLACK_SAND`、`NETHER_QUARTZ`、`NETHER_CRYSTALS`）：
  - 按实际可用高度下限 `heights.min()`：`minY < 0` 令 `depthBalance--`，`minY >= 40` 令 `depthBalance++`，`0 <= minY < 40` 计 `0`。
- 净值映射：
  - `depthBalance > 0` → `Depth.SHALLOW`，分母乘 **`5 / 4`**（降低自然基岩矿频次）；
  - `depthBalance < 0` → `Depth.DEEP`，分母乘 **`3 / 4`**（提高深层稀有矿在基岩层的频次）；
  - `depthBalance == 0` → `Depth.NEUTRAL`，分母不变。

### 六级配置优先级（`GTBedrockOreDimensions`）

自然基岩矿按以下固定顺序逐级生效：

1. **`worldgen.bedrock_ores`（`BEDROCK_ORES`）**：总开关，关闭则自然基岩矿与特殊基岩矿全部停用；
2. **`worldgen.bedrock.DensityPercent`**：默认 `100`（范围 `0..400`），设为 `0` 即关闭全部随机自然基岩矿；单区块命中公式为 `SplittableRandom#nextLong(divisor * 100L) < densityPercent`（`BedrockDepositLayout#hits`）；
3. **`worldgen.bedrock.DisabledDimensions`**：按维度 ID（大小写不敏感，如 `minecraft:the_nether`，支持 `*`）关闭该维度的自然基岩矿；
4. **`worldgen.bedrock.DisabledOres`**：按矿床名或材料名（大小写不敏感）禁用，支持通配符 `*` 禁用全部自然基岩矿；
5. **`worldgen.bedrock.DisabledDepths`**：按深度分组名（`shallow` / `deep` / `neutral`）整体禁用；
6. **`worldgen.bedrock.ChanceOverrides`**：`deposit_name=divisor` 或 `material=divisor`（矿床名优先于材料名，例如 `gold_b=16000` 覆盖 `gold=32000`），替换深度修正后的分母，再交由第 2 级的 `DensityPercent` 缩放。

> [!IMPORTANT]
> **特殊基岩矿不受自然基岩矿调参影响**：钶钽中心基岩核心（`GTColtanFeature`）与地牢基岩矿房（`GTDungeonChunkRoomMiningBedrock`）直接调用 `GTBedrockOreFeature#placeVein`，仅受 `worldgen.bedrock_ores` 总开关及各自所属特性开关（`worldgen.geology` 或 `worldgen.dungeons` + `worldgen.dungeon.Room.Mining_Bedrock`）控制，不受 `DensityPercent`、`DisabledDimensions`、`DisabledOres`、`DisabledDepths`、`ChanceOverrides` 限制。

---

## 8. 四路地表石子/指示物生成源与 `RockBlock` 状态/渲染契约

### 四条独立生成管线

| 生成源 | 实现类 | 配置门控 | 放置与内容规则 |
| --- | --- | --- | --- |
| **1. 矿脉指示石与浅层围岩石子** | `GTOreVeinFeature`、`VeinIndicatorPlanner`、`GTRockPlacement#placeVeinMarker` / `placeHostPebble` | 随 `worldgen.geology`（不受 `surface_rocks=false` 影响）；由 `SurfaceIndicatorSettings` 调参；覆盖 `SMALL` / `MEDIUM` / `LARGE` 全部三档 | 由 `VeinIndicatorPlanner` 为三档矿脉在有效水平足迹内确定性规划带条纹指示石（中型 `veinMinMarkers..veinMaxMarkers` 默认 `3..6` 颗，大型 `min+2..max+3` 默认 `5..9` 颗，小型按约 `1/3` 缩放默认 `1..2` 颗；`MaxMarkers = 0` 关闭全部三档；按 `{TOP, TOP, BOTTOM, BETWEEN, SPREAD}` 池抽角色，支持 `spreadPool`），并另为浅层围岩矿脉规划对应岩石的素色石子（小型 `1` 颗、中型 `2..4` 颗、大型 `3..5` 颗，`Appearance.MATERIAL`），裁剪至本区块后在纵向窗口 `[minY - maxDepthBelow, min(surfaceY, maxY + maxHeightAbove)]`（默认下方 `10` 格、上方 `25` 格）内搜寻自然地面，支持湖/海底含水且不覆盖已有指示石 |
| **2. 纯岩体浅层素色石子** | `GTRockPocketFeature`、`RockPocketLayout.Body#surfacePebbles`、`GTRockPlacement#placeHostPebble` | 随 `worldgen.geology` 与 `worldgen.rock_pockets.Enabled` | 每个纯 GT 岩体确定性规划 `2..4` 颗对应 `StoneType` 的素色石子（`Appearance.MATERIAL`），经同一纵向窗口裁剪（深层岩体不会在地表出现），与浅层矿脉围岩石子共同呈现自然的地面岩石分布 |
| **3. 基岩矿三环指示物** | `GTBedrockOreFeature`、`BedrockIndicatorPlanner`、`BedrockIndicatorPlacement` | 随 `worldgen.bedrock_ores` 及自然基岩矿配置；由 `SurfaceIndicatorSettings` 调参 | 由 `BedrockIndicatorPlanner`（实现 `SurfaceIndicatorPlanner`）在 3×3 区块内分三环抛撒（默认 100% 缩放对应 8×8 4 次、16×16 8 次、32×32 16 次，共 28 次）：主世界沿 `WORLD_SURFACE` 遇流体即弃，有指示花时按 `bedrockFlowerChancePercent`（默认 `75%`）优先放花，否则或花无法存活时回退为 `oreRaw` 粗矿石子（`Appearance.MATERIAL` + `rawOre=true`）；下界在 `terrainTop - 2` 下方寻顶棚下含两格空气的坚固平台放 `oreRaw` 石子 |
| **4. 普通地表石子与下界散落物** | `GTRocksFeature`（主世界）、`GTNetherScatterFeature`（下界）、`TerrainWorldgenRules#litter` | `worldgen.surface_rocks`（主世界另受 `worldgen.surface.rocks.Amount`/`Probability` 调控） | 主世界温带群系（`ROCK_BIOMES`）每区块选 2 格各掷 `1/3`，1/2 普通石子、11/24 燧石（`Appearance.FLINT`）、1/24 磁铁矿石子；下界跳过半数区块，每区块 16 次向下 40 格射线，按 1/24 基底表放置石英/萤石宝石或石子、远古残骸粗矿、燧石、玄武岩、黑石、黑曜石 |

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
- 所有背景宿主通过方块状态属性 `OreBlock.STONE`（`EnumProperty<OreHostStone>`）直接存储，共 **28 种 `OreHostStone`**：
  - **11 种原版与特殊宿主**：`STONE`、`GRANITE`、`DIORITE`、`ANDESITE`、`BASALT`、`DEEPSLATE`、`TUFF`、`SANDSTONE`、`NETHERRACK`、`END_STONE`、`BEDROCK`（其中花岗岩、闪长岩、安山岩、玄武岩地层均直接使用原版方块 `minecraft:granite`/`diorite`/`andesite`/`basalt`）；
  - **4 种松散沉积矿砂宿主（`isSediment() == true`）**：`SAND`、`RED_SAND`、`GRAVEL`、`MUD`（对应 GT6 `DUST_ORE`）；
  - **13 种 GT6 原生岩石**：`GRANITE_BLACK`、`GRANITE_RED`、`MARBLE`、`LIMESTONE`、`KOMATIITE`、`GREENSCHIST`、`BLUESCHIST`、`KIMBERLITE`、`QUARTZITE`、`SLATE`、`SHALE`、`GYPSUM`、`SALT`。
- 物品形态的宿主通过 `OreBlock#withStone` 仅写入 `BlockStateTag`（1.20.1）/ `DataComponents.BLOCK_STATE`（1.21.1），不再写入 `BlockEntityTag`（确保无方块实体的矿石物品正常参与材料回收）；`OreBlock#stoneOfStack` 优先读状态组件并保留旧存档 `BlockEntityTag` 的只读兼容。

### 宿主解析分层与快路径边界（`GTOreBlockResolver`）

| 方法 | 识别范围 | 设计边界 |
| --- | --- | --- |
| `stoneOf(BlockState)` | 原版岩石（含虫蚀石/凝灰岩/深板岩/下界岩/末地石）、三类砂岩（`SANDSTONE` / `CUT_SANDSTONE` / `CHISELED_SANDSTONE`）、GT 原生岩块（`StoneVariant.STONE`）以及 `DEEPSLATE_ORE_REPLACEABLES`（优先）/ `STONE_ORE_REPLACEABLES` / `BASE_STONE_OVERWORLD` 标签 | 拒绝 `hasBlockEntity()` 与任何 `OreBlock`；**刻意永不匹配 `Blocks.BEDROCK`** |
| `sedimentOf(BlockState)` | `SAND`、`RED_SAND`、`GRAVEL`、`MUD` 四类松散沉积物 | `oreHost(BlockState)` 依次查 `stoneOf` → `sedimentOf`，供大矿脉、散矿、钶钽矿区与 `VeinTerrain` 统一解析 |
| `placeBedrockOre(...)` | 仅 `pos.getY() == level.getMinBuildHeight()` 且方块为 `Blocks.BEDROCK` | 仅供 `GTBedrockOreFeature` 写入 `OreHostStone.BEDROCK`，禁止普通矿脉误写基岩 |
| `setInChunk(...)` | `GTOreVeinFeature`、`GTRockPocketFeature` 批量写入快路径 | 仅当 `level.getClass() == WorldGenRegion.class` 且 `!state.hasBlockEntity()` 时经 `region.ensureCanWrite(pos)` + `chunk.setBlockState(pos, state, false)` 直写并补调 `onBlockStateChange`、移除旧方块实体与 `markPosForPostprocessing`；面对自定义/包装 `WorldGenLevel` 或带方块实体的目标状态自动回退 `level.setBlock(pos, state, Block.UPDATE_CLIENTS)` |

### 退役宿主状态解码

`OreHostStone#property()` 覆写 `EnumProperty#getValue`，`OreHostStone#byId` 同步查 `RetiredStoneIds#hostTarget`：对已统一为原版岩石的 4 种旧宿主（`stone_granite`、`stone_diorite`、`stone_andesite`、`stone_basalt`）分别平滑解码为原版 `GRANITE`、`DIORITE`、`ANDESITE`、`BASALT`；对 8 种已退役兼容岩石宿主（`stone_chalk`、`stone_dolomite`、`stone_gabbro`、`stone_gneiss`、`stone_sylvite`、`stone_rhyolite`、`stone_talc`、`stone_oilshale`）统一解码为 `OreHostStone.STONE`，确保旧存档加载时保留矿石方块与其余状态属性。`stone_prismarine_light` 与 `stone_prismarine_dark` 不保留旧存档映射。

---

## 10. 服务端快照同步、查看器生命周期与两阶段找矿边界

### 服务端快照与线协议（`OreGenerationSummary` / `PacketSyncOreGeneration`）

1. **快照采集**：`OreGenerationSummary#capture(MinecraftServer)` 遍历服务端已加载维度，利用弱引用缓存 `WeakHashMap<ChunkGenerator, Features>` 读取各维度实际挂载的 Feature（`veins`/`smallOres`/`bedrock`/`coltan`/`blackSand`/`netherDeposits`），结合 `terrainHeights`、服务器配置（含 `worldgen.deposits` 与 `worldgen.veins.SpacingScalePercent`）与地牢结构集状态，生成包含 `dimensions`、`bedrock`、`bedrockDensity`、`specialDeposits` 与 `veinSpacingScalePercent` 的不可变快照。
2. **触发时机与网络通道**：
   - 在 `OnDatapackSyncEvent`（玩家登录与 `/reload`）下发给目标玩家或全体在线玩家；
   - Forge 1.20.1 注册独立可选通道 `GTPackets.ORE_GENERATION`（`gt6ce:ore_generation`，协议 `"3"`，`acceptMissingOr`）；NeoForge 1.21.1 在 `MachinePayloads` 注册 `.optional()` 的 `playToClient` payload `gt6ce:ore_generation`（版本 `"3"`）；
   - 解码端对所有集合计数执行 `0..4096` 上限校验。
3. **特殊矿点序列化规则**：
   - `specialDeposits` 按 `OreSourceCatalog.Kind#name()` 字符串名与高度范围序列化（校验 `Kind#specialDeposit()`），不依赖枚举 `ordinal()` 或手写数字编号表；解码端遇到未知或已退役名称时静默跳过，避免新增或移除特殊矿点破坏协议解析。

4. **联机版本要求与查看器默认目录回退**：
   - **联机环境要求客户端与服务端 GT6CE 版本一致**（主同步通道协议强校验）。
   - **默认目录回退**：当客户端尚未收到服务端 `PacketSyncOreGeneration` 快照时（例如登录前构建或服务端未下发可选快照），`OreGenerationSummary#current()` 自动回退至本地 `OreSourceCatalog`、默认维度高度（`OreSourceCatalog#defaultTerrain`）与本地配置的默认目录快照展示，不会导致查看器世界生成页空白或崩溃。
5. **查看器刷新、全宿主索引与断线清理（`RecipeViewerRefresh` / `WorldgenInfoData`）**：
   - `WorldgenInfoData` 通过 `MixedVein#aliases`、`collectOreAliases`、`collectSmallOreAliases`、`collectSpecialSiteAliases` 与 `collectBedrockAliases` 索引全部 27 种非基岩宿主（`OreHostStone.NON_BEDROCK_HOSTS`）的标准矿与贫瘠矿以及 8 种整块岩矿（`gt6ce:block_ore_*`），使 JEI 与 EMI 对任意岩石宿主的矿石均可按 R/U 反查所属矿脉与散矿页，并按服务端同步的 `veinSpacingScalePercent` 展示主世界矿脉间距。
   - 单装 JEI 时由 `GregTechJEIPlugin` 通过 `RecipeViewerRefresh#beginBuild` / `finishBuild` 与客户端 tick 监听 `OreGenerationSummary#received()` 变化，经公开 `IRecipeManager` 刷新矿物图鉴与多方块页（详见[runtime 查看器刷新](packages/runtime.md#查看器的失败恢复)）；EMI 遵循 0 反射/0 Mixin 原则，在原生重载调用 `GregTechEMIPlugin#register` 时读取 `OreGenerationSummary#current()`。
   - 客户端触发 `ClientPlayerNetworkEvent.LoggingOut` 时，`RecipeViewerRefresh#disconnected` 递增代数、清空刷新回调并调用 `OreGenerationSummary#acceptClientSummary(null)`，彻底丢弃上一服务端快照，防止跨服或切档后残留错误矿源信息。

### 两阶段找矿与并发边界（`WorldgenLocate` / `WorldgenProspecting`）

- **命令入口**：`/gt6ce worldgen locate <kind> <material> [radius_chunks]` 与 `/locate gt6ce <kind> <material> [radius_chunks]`（需 2 级权限；`<kind>` 为 `ore` / `vein` / `bedrock_ore`；半径 `1..512` 区块，默认 `256`；Tab 补全按当前服务端 `OreGenerationSummary#capture` 实时过滤）。
- **两阶段流程**：
  1. **阶段 1（服务端主线程）**：对 `ore`、`bedrock_ore`，先经 `WorldgenLocate#loaded` 扫描以玩家为中心、半径 `min(radius, 3)` 区块内**已加载区块**的实际方块，命中即返回 `"block"`，并将已扫区块写入 `checked`；**`vein` 刻意跳过阶段 1**，因为普通 `OreBlock` 不区分大矿脉与散矿，预扫已加载区块会把周边散矿误报为大矿脉。
  2. **阶段 2（异步后台线程 `Util.backgroundExecutor()`）**：调用 `WorldgenProspecting#find` 基于种子、配置与地形噪声柱在未加载区块中推演候选，跳过 `checked`，命中返回 `"planned"`，完成后通过 `server.execute(...)` 回主线程发聊天反馈。
- **单服并发锁 `SEARCHING`**：`WorldgenLocate.SEARCHING`（`ConcurrentHashMap.newKeySet()`）按 `MinecraftServer` 实例加锁，同一服务端同时仅允许 1 个勘探任务在途，并发调用直接返回 `busy` 失败提示；任务完成、异常或服务端停止时均无条件释放锁。
- **远距步进采样与已知局限**：
  - 散矿推演（`WorldgenProspecting#sample`）采用外层区块步进策略：8 区块以内逐区块采样，超出 8 区块后改按 `farStep = max(1, (radius + 31) / 32)` 跳扫，经 `SmallOre#scatter` 在整区块 16×16 范围内投点。
  - 推演阶段仅读取 `ChunkGenerator#getBaseColumn` 基础噪声柱，**无法预知洞穴雕刻、含水层、废矿/要塞/地牢等结构削切以及玩家既有改动**，因此 `"planned"` 坐标反映的是理论生成落点，实机生成时可能被洞穴或结构局部切空。

---

## 服务器配置总表

所有服务端世界生成配置均位于 `GT6CE/common.toml`（仅作用于随后新生成的区块；全部 `worldgen.*` 键在 `GregTechConfig` 中均标记 `worldRestart`，`general.DisableVanillaOres` 因隶属 `general.` 分组未调用 `worldRestart()`，修改后仍建议重启或重载以同步 `OreVeinifier` 与图鉴快照）。

| 配置键 | 默认值 / 范围 | 作用与交互说明 |
| --- | --- | --- |
| `worldgen.geology` | `true` | 开启主世界大矿脉、纯 GT 岩体、散矿与钶钽矿区（不含自然基岩矿，但钶钽矿区及其基岩核要求本项开启）。 |
| `worldgen.bedrock_ores` | `true` | 基岩矿总开关：控制自然基岩矿及其指示物，同时控制钶钽基岩核心与地牢基岩矿房。 |
| `worldgen.deposits` | `true` | 开启黏土坑、泥炭、磁铁矿黑沙与下界红黏土/水晶/石英层等露天与沉积矿床。 |
| `worldgen.fluid_springs` | `true` | 开启主世界底层流体泉及其地表指示草方块。 |
| `worldgen.fluid_springs_probability` | `100`（`1..1,000,000`） | 流体泉基础概率分母，按 `FluidSprings.ALL` 各自权重缩放（原油 `400`、天然气/岩浆 `200`、地热水 `100`）。 |
| `worldgen.indicators.vein.MinMarkers`、`MaxMarkers` | `3`（`0..16`）、`6`（`0..32`） | 中型主矿脉地表带条纹指示石的基准数量区间；小型按约 `1/3` 缩放（默认 `1..2`）、大型按 `+2..+3` 放大（默认 `5..9`），`MaxMarkers = 0` 关闭全部三档。 |
| `worldgen.indicators.vein.MaxHeightAbove`、`MaxDepthBelow` | `25`（`0..384`）、`10`（`0..384`） | 大矿脉指示石及浅层围岩/纯岩体素色石子允许出现的纵向邻近窗口 `[minY - MaxDepthBelow, min(surfaceY, maxY + MaxHeightAbove)]`。 |
| `worldgen.indicators.bedrock.AttemptsScalePercent` | `100`（`0..200`） | 基岩矿三环指示物投点次数的百分比缩放（设为 `0` 关闭）。 |
| `worldgen.indicators.bedrock.FlowerChancePercent` | `75`（`0..100`） | 具备指示花的基岩矿优先尝试放花（失败后回退粗矿石子）的百分比概率。 |
| `worldgen.veins.Enabled` | `true` | 大矿脉独立开关（仍需开启 `worldgen.geology`）；关闭后停用所有维度的大矿脉并从图鉴与 `/locate gt6ce vein` 中隐藏，但不影响纯岩体与散矿。 |
| `worldgen.veins.DisabledDimensions` | `[]` | 按维度 ID 禁用大矿脉（如 `minecraft:overworld`，支持 `*`）；被禁维度仍保留纯岩体与散矿，其余维度大矿脉正常生成。 |
| `worldgen.veins.HostMatchingEnabled` | `true` | 为声明了 `hostRocks` 的主世界大矿脉生成偏心围岩包壳；关闭后全部矿脉直接嵌入周围原版岩石。 |
| `worldgen.veins.IntrusionHaloThickness` | `3`（`0..6`） | 主世界大矿脉偏心围岩包壳的基准厚度（中型使用 `t`，默认 `t = 3` 时薄侧约 `1.2..2.8` 格、厚侧约 `5.2..6.8` 格；小型收束至 `1..2` 格，大型取 `t + 1`；设为 `0` 关闭包壳）。 |
| `worldgen.veins.SpacingScalePercent` | `100`（`50..200`） | 主世界各矿种独立分层间距的百分比缩放（调小更密，调大更稀疏）。 |
| `worldgen.rock_pockets.Enabled` | `true` | 主世界纯 GT 岩体独立开关（仍需开启 `worldgen.geology`）。 |
| `worldgen.surface_rocks` | `true` | 开启主世界普通地表石子（`GTRocksFeature`）与下界散落物（`GTNetherScatterFeature`）；矿物指示石与浅层围岩/纯岩体石子跟随各自地质开关。 |
| `worldgen.surface.rocks.Amount`、`worldgen.surface.rocks.Probability` | `2`（`0..64`）、`3`（`1..1,000,000`） | 控制 `GTRocksFeature` 每区块标靶格数与单格触发概率 `1/Probability`。 |
| `worldgen.dungeons` | `true` | 开启 GT 大型地下地牢生成及其结构定位目标（同时影响 `DUNGEON_BEDROCK` 是否进入快照与找矿）。 |
| `worldgen.dungeon.Room.Mining_Bedrock` | `true` | 开启地牢基岩矿房；实际生效还需同时开启 `worldgen.dungeons` 与 `worldgen.bedrock_ores`。 |
| `worldgen.bedrock.DensityPercent` | `100`（`0..400`） | 自然基岩矿整体密度百分比；设为 `0` 关闭全部随机自然基岩矿（不影响钶钽/地牢基岩核心）。 |
| `worldgen.bedrock.DisabledDimensions` | `[]` | 按维度 ID 禁用自然基岩矿（如 `minecraft:the_nether`，支持 `*`），不影响钶钽/地牢基岩核心。 |
| `worldgen.bedrock.DisabledOres` | `[]` | 按矿床名或材料名禁用自然基岩矿，支持 `*` 禁用全部自然矿床。 |
| `worldgen.bedrock.DisabledDepths` | `[]` | 按深度分组禁用自然基岩矿，接受 `shallow`、`deep`、`neutral`。 |
| `worldgen.bedrock.ChanceOverrides` | `[]` | 覆盖深度平衡后的自然基岩矿分母（格式 `name=divisor` 或 `material=divisor`，如 `gold_b=16000`），随后再应用 `DensityPercent`。 |
| `general.DisableVanillaOres` | `true` | 禁用原版普通矿石（含 `OreVeinifier` 巨型铜/铁矿脉），并影响主世界基岩矿深度平衡统计；下界金矿与远古残骸由下方独立开关控制。 |
| `worldgen.DisableVanillaDecorativeStone` | `false` | 是否在新生成区块中禁用原版花岗岩、闪长岩、安山岩矿团（默认保留原版装饰石）。 |
| `worldgen.GenerateNetherGoldOre` | `true` | 独立于 `general.DisableVanillaOres` 控制原版下界金矿生成。 |
| `worldgen.GenerateAncientDebris` | `true` | 独立于 `general.DisableVanillaOres` 控制原版远古残骸生成。 |

---

## 相关文档

- [世界生成勘探与离线工具](../../tools/worldgen/README.md)：`/locate gt6ce`、创造模式调试魔杖 `worldgen_debug_wand`、存档扫描 `scanSave` 与离线采样命令。
- [材料与世界生成契约](../addon/contracts.md#材料与世界生成)：附属大矿脉、散矿、基岩矿与自定义维度 biome modifier 契约。
- [原版世界生成差异](../decisions/parity/worldgen.md)：相对 1.7.10 原版 GT6 的行为差异与取舍记录。
- [API 包职责](packages/api.md)：`api.addon.worldgen` 公共契约位置与验收范围。
