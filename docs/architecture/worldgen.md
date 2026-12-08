# 岩层与矿物生成

本文档说明 GT6CE 当前世界生成（岩层、接触矿、交界小宝石、大矿脉、散矿、钶钽矿区、基岩矿、流体泉与地表指示物）的架构分层、10 项核心不变量、三端共享规则入口、网络快照同步、找矿勘探边界以及服务端配置项。后续算法改动与特性扩展必须遵守文内核心不变量。

按需阅读：[区块顺序与零邻区读取](#1-区块顺序无关性与零邻区读取不变量) · [确定性与三端共享入口](#2-无状态-worldgenrandom-确定性与三端强一致契约) · [Feature 管线与互斥](#3-feature-执行管线顺序与互斥协议) · [双下限旧 Y 映射](#4-双下限旧-y-坐标映射语义) · [岩层与贫瘠矿边缘](#5-地质省深层调色板接触矿与四类贫瘠矿边缘规则) · [大矿脉网格与地形贴合](#6-区域大矿脉保底网格与-veinterrain-贴合算法) · [基岩矿与配置优先级](#7-基岩矿推导深度平衡与配置优先级) · [地表指示物与渲染契约](#8-四路地表石子指示物生成源与-rockblock-状态渲染契约) · [矿石宿主解析](#9-矿石宿主解析与无方块实体存储) · [快照同步与找矿边界](#10-服务端快照同步查看器生命周期与两阶段找矿边界) · [服务器配置总表](#服务器配置总表)。

---

## 1. 区块顺序无关性与零邻区读取不变量

世界生成结果不得依赖区块加载或装饰的先后顺序，禁止在核心矿物生成阶段跨区块读取邻区方块来反推地质结构。

1. **岩层场纯种子解析外扩**：
   - `StoneLayerField.Samples` 在构造时将请求包围盒在 6 个方向（`Face`：`ABOVE`、`BELOW`、`WEST`、`EAST`、`NORTH`、`SOUTH`）各外扩 `StoneLayerField.CORE_DEPTH = 3` 格（水平 `(width + 6) × (depth + 6)`、竖向 `height + 6`），所有边界岩性完全由世界种子解析求值。
   - `Samples#contacts(x, y, z, Contacts)` 仅记录游标并在首次查询时懒求值（`Contacts#measure`），单区块扫描复用同一个 `Contacts` 实例，绝不读取邻区方块状态。
2. **大矿脉按最大触达半径全覆盖并只写本区块**：
   - `GTOreVeinFeature` 按 `±OreVeinLayout.MAX_REACH`（`MAX_RADIUS + MAX_INTRUSION_HALO + 1 = 41` 格，覆盖矿脉本体与保底侵入围岩包壳）外扩包围盒，枚举所有可能触及当前区块的 `RegionalPlan` 区域或 `CELL_SIZE`（`48` 格）加权单元。
   - 经 `touches(body, chunkPos)`（按 `body.reach()`）过滤后，`placeBody` 将迭代范围裁剪至 `[max(chunkMin, center - reach), min(chunkMax, center + reach)]`，只写入本区块内的矿石、侵入围岩与地表指示石。
   - 大矿脉地表指示石由 `VeinIndicatorPlanner`（实现共享接口 `SurfaceIndicatorPlanner<M>`）基于矿脉全局种子生成确定性落点，再经 `placeInChunk(chunkX, chunkZ, ...)` 裁剪到本区块，严禁按区块本地状态或生成顺序补放。
3. **基岩矿 3×3 邻区指示物确定性重放**：
   - `GTBedrockOreFeature#place` 遍历以当前区块为中心的 3×3 邻区：仅对本区块调用 `placeVein` 放置基岩矿体；对 3×3 内所有命中 `BedrockDepositLayout#hits` 的来源区块均调用 `BedrockIndicatorPlacement#place`。
   - `BedrockIndicatorPlacement` 使用独立于矿体随机流的种子 `BedrockDepositLayout#indicatorSeed(depositSeed)`，经 `BedrockIndicatorPlanner#placeInChunk(targetX, targetZ, ...)` 重放完整三环散落坐标与花朵偏好掷点，仅写入落在本区块内的指示花或粗矿石子，避免跨区块写方块。
   - 邻区来源在回放前会经 `WorldGenRegion` 的 3×3 读窗口检查 `(origin.getMinBlockX() + 8, minBuildHeight, origin.getMinBlockZ() + 8)` 是否满足 `OreBlock#isBedrockFloor`（基岩或已落放基岩矿均返回真，对生成顺序不变）。

---

## 2. 无状态 `WorldgenRandom` 确定性与三端强一致契约

### 无状态 `SplittableRandom` 派生约定

`gregtech.content.worldgen.WorldgenRandom` 基于标准 JDK `java.util.SplittableRandom` 统一承担关键地质与矿源掷点（零手写哈希与零十六进制魔数盐）：

- `domain(String tag)` / `WorldgenRandom.Domain` / `named(long seed, String name)`：通过可读领域标签（如 `"strata.fold"`、`"vein.region"`、`"bedrock.indicators"`）经 `SplittableRandom` 派生不透明的 `Domain` 值对象（提供 `seed` 与 `rng` 派生方法，零手写位运算/异或混合），完整保留世界种子高位信息；
- `at(long seed, int x, int z)` / `at(long seed, int x, int y, int z)` / `atY(long columnSeed, int y)`：对 `(x, z)` 做无冲突 64 位打包后经 `SplittableRandom` 求值，纯坐标函数、无调用顺序依赖；竖向循环内可按列提升 `columnSeed = at(seed, x, z)` 后用 `atY(columnSeed, y)` 零开销派生各层位点种子（与 `at(seed, x, y, z)` 位级一致）；
- `step(long seed, int index)`：按层带、Y 坐标或索引派生独立子种子；
- `of(...)`：返回无取模偏差的 `SplittableRandom`（直接提供 `nextInt(bound)`、`nextLong(bound)`、`nextDouble()`、`nextBoolean()`）。

**约束**：岩层省界、层序、接触矿、交界小宝石、大矿脉排布/侵入包壳/指示石/体素、散矿种子、钶钽区域种子、基岩矿命中与指示物种子、流体泉区块种子均必须通过 `WorldgenRandom` 派生，严禁用依赖调用顺序的 `context.random()` 或原始十六进制魔数替代关键结构掷点。

### 三端强一致契约与 `:core` 共享入口清单

世界生成 Feature（`GTStoneLayerFeature`、`GTOreVeinFeature`、`GTSmallOreFeature`、`GTColtanFeature`、`GTBedrockOreFeature`）、游戏内找矿勘探（`WorldgenProspecting` / `WorldgenLocate`）与 `:worldgen-tools` 离线采样（`WorldgenSurvey` / `OreSurveyChunk` / `WorldgenSampler` / `OreWorldgenReport`）共同消费 `:core` 中同一套纯 Java 规则与矿源目录：

| 领域 | `:core` 共享类型与入口方法 | 游戏 Feature 消费方 | 找矿勘探消费方 | `:worldgen-tools` 消费方 |
| --- | --- | --- | --- | --- |
| 无状态种子与随机 | `WorldgenRandom#domain`、`Domain`、`named`、`at`、`atY`、`step`、`of`；`SpecialOreDeposits#coltanCenter`、`coltanFieldSeed`、`coltanCoreSeed`；`BedrockDepositLayout#dimensionSeed`、`depositSeed`、`indicatorSeed`、`hits` | `GTStoneLayerFeature`、`GTOreVeinFeature`、`GTColtanFeature`、`GTBedrockOreFeature`、`GTFluidSpringsFeature` | `WorldgenProspecting` | `OreSurveyChunk`、`OreWorldgenReport` |
| 矿源总目录 | `OreSourceCatalog#current`、`veins`、`regionalPlans`、`smallOres`、`bedrockOres`、`sources`、`materialsWithSources` | `GTOreVeinFeature`、`GTSmallOreFeature`、`GTBedrockOreDimensions` | `WorldgenLocate`、`WorldgenProspecting` | `WorldgenSurvey`、`OreWorldgenReport` |
| 岩层场与接触矿 | `StoneLayerField#layers`、`maxScanY`、`layerMatchesHostRocks`、`provincesForHostRocks`、`column`、`sample`、`Column#layerIndex`、`Column#provinceAt`、`Column#fill`；`StratumOreSampler#sample`、`layerOres`、`canProvide`；`BoundaryGemOres#choose` | `GTStoneLayerFeature`、`VeinTerrain` | `WorldgenLocate`、`WorldgenProspecting` | `WorldgenSampler`、`WorldgenSurvey`、`OreSurveyChunk` |
| 岩层地表石子与指示规划 | `SurfaceRockColumn`（`replaced`、`ore`、`trySample`、`Pebble`）；`SurfaceIndicatorPlanner`（`BedrockIndicatorPlanner`、`VeinIndicatorPlanner`）；`SurfaceIndicatorSettings` | `GTStoneLayerFeature`、`GTOreVeinFeature`、`BedrockIndicatorPlacement`、`GTRockPlacement` | — | `OreSurveyChunk`、`WorldgenSurvey` |
| 大矿脉网格、宿主匹配与几何 | `OreVeinLayout#regionCells`、`regionalPlans`、`RegionalPlan#centers`、`weightedCenter`、`selectVein`、`subBands`、`Center#fit`、`Center#body`、`Body#column`、`Body#containsIntrusion`、`Column#sample`、`Shape#forVein`；`OreVeinSettings`；`GTOreVeins#reserveHeights`、`reservePlacement`、`selectionWeight` | `GTOreVeinFeature`、`VeinTerrain` | `WorldgenProspecting` | `WorldgenSurvey`、`OreSurveyChunk`、`OreWorldgenReport` |
| 高度换算与散矿 | `WorldgenHeights#overworldHeight`、`legacyHeight`、`stratumOreMinY`、`stratumOreMaxY`；`OrePlacementSink`；`GTOreVeins.SmallOre#attempts`、`heights`、`scatter` | `GTSmallOreFeature`、`GTOreVeinFeature`、`GTStoneLayerFeature`、`GTBumbleHivesFeature`、`GTDungeonLayout` | `WorldgenProspecting` | `WorldgenSurvey`、`OreSurveyChunk` |
| 特殊矿点与基岩矿体 | `SpecialOreDeposits#scatterColtan`、`ColtanCenter`、`COLTAN_HEIGHTS`、`COLTAN_ROLLS`、`DUNGEON_ROLLS`；`BedrockDepositLayout#carve`、`chancePercent`；`GTBedrockOres#overworld`、`historicalMaterials` | `GTColtanFeature`、`GTBedrockOreFeature`、`GTDungeonChunkRoomMiningBedrock` | `WorldgenProspecting`、`GTDungeonGenerator` | `OreSurveyChunk` |
| 流体泉目录与刻坑 | `FluidSprings#ALL`、`byFluid`、`carveCrater`、`Spring#blockPath`、`rolls`、`positiveAmount` | `GTFluidSpringsFeature`、`GTFluidSprings`、`FluidSpringBlock`、`FluidSpringBlockEntity` | — | — |

> [!NOTE]
> `WorldgenSurvey` 面向无 Minecraft 世界的合成主世界连续岩柱（`Y = -63..surfaceY`），复用相同的 `StoneLayerField`、`StratumOreSampler`、`SurfaceRockColumn`、`VeinIndicatorPlanner`、`BedrockIndicatorPlanner`、`OreVeinLayout`（含宿主匹配、`Center#fit` 与 `reserveHeights`）、`SmallOre#scatter`、`SpecialOreDeposits#scatterColtan` 与 `BedrockDepositLayout#carve`，并额外输出 `surface-markers.csv` 与 `vein-hosts.csv`；但它不包含真实地形噪声起伏、洞穴/海洋削切以及 `VeinTerrain` 的水平螺旋移位，真实存档的洞穴与地形差异交由 `scanSave` 统计。

---

## 3. Feature 执行管线顺序与互斥协议

### 维度 Feature 管线顺序

Forge 1.20.1（`data/gt6ce/forge/biome_modifier/`）与 NeoForge 1.21.1（`data/gt6ce/neoforge/biome_modifier/`）保持完全一致的挂载步骤与 Feature 顺序：

| 维度 | 阶段（`step`） | Biome Modifier / Structure | 精确执行顺序 |
| --- | --- | --- | --- |
| **主世界**（`#minecraft:is_overworld`） | `underground_ores` | `gt_overworld_ores.json` | 1. `gt6ce:gt_stone_layers` → 2. `gt6ce:gt_ore_veins` → 3. `gt6ce:gt_small_ores` → 4. `gt6ce:gt_coltan` → 5. `gt6ce:gt_bedrock_ores` |
| 主世界（原版矿石移除） | `underground_ores` | `remove_vanilla_overworld_ores.json` + Mixin | 移除原版 18 项主世界矿石 PlacedFeature；`VanillaOreConfigMixin` 与 `VanillaOreVeinMixin` 分别按配置拦截原版矿团/装饰石与 `OreVeinifier` 巨型矿脉 |
| 主世界 | `underground_decoration` | `gt_fluid_springs.json` | `gt6ce:gt_fluid_springs` |
| 主世界 | `vegetal_decoration` | `gt_rocks.json`（及地表植被/树木等） | `gt6ce:gt_rocks` |
| 主世界（结构） | `top_layer_modification` | `worldgen/structure/gt_dungeon.json` | `gt6ce:gt_dungeon`（在所有地下装饰之后写入，并避让 `stronghold`、`trial_chambers`、`ancient_city`） |
| **下界**（`#minecraft:is_nether`） | `underground_ores` | `gt_nether_ores.json`、`gt_nether_bedrock_ores.json` | `gt6ce:gt_small_ores` → `gt6ce:gt_nether_deposits`；另挂 `gt6ce:gt_bedrock_ores` |
| 下界 | `underground_decoration` | `gt_nether_scatter.json` | `gt6ce:gt_nether_scatter` |
| **末地**（`#minecraft:is_end`） | `underground_ores` | `gt_end_ores.json` | `gt6ce:gt_ore_veins` → `gt6ce:gt_small_ores` |

### 覆写边界与底板互斥协议

1. **岩层优先提供宿主**：`gt_stone_layers` 必须在 `gt_ore_veins`、`gt_small_ores` 与 `gt_coltan` 之前执行，以便将原版基础石替换为 GT 岩层，使后续矿脉自动继承真实的 `OreHostStone`。
2. **大矿脉覆写边界（`GTOreVeinFeature#placeOre`）**：
   - 当目标位置不是 `OreBlock` 时，调用 `GTOreBlockResolver#resolve(host, material, small)`（拒绝一切含方块实体或非宿主方块）。
   - 当目标位置已是 `OreBlock` 时：**严禁覆写异种材料矿石或基岩矿（`OreBlock#isBedrockOre`）**；仅当同材料且已有方块为贫瘠矿（`ore.isSmall()`）而当前采样为标准矿（`!small`）时，允许就地保留原宿主并升级为标准矿。
   - **侵入围岩覆写边界（`GTOreBlockResolver#isNaturalIntrusionTarget`）**：保底矿脉回退到侵入围岩包壳（`Body#containsIntrusion`）时，**仅允许替换普通自然岩石**（`GTStoneBlock` 的 `STONE` 变体与原版基础岩石），严禁覆盖空气、流体、基岩、方块实体、松散沉积物或任何已有矿石方块；若浅层侵入（无论落成侵入围岩还是侵入矿石）替换了地表石子正下方的普通自然岩石，同步更新上方 `Appearance.MATERIAL` 石子的岩石材料。
   - 散矿（`GTSmallOreFeature`）与钶钽散矿（`GTColtanFeature`）经 `GTOreBlockResolver#placeOre` 写入，同样跳过任何已有 `OreBlock` 与方块实体。
3. **基岩底板占位与流体泉双阶段避让**：
   - `GTBedrockOreFeature#floorContents` 扫描当前区块最底层 `floor = level.getMinBuildHeight()` 上 `x/z ∈ [3..12]`（10×10 范围，覆盖流体泉全部泉眼落点及基岩矿核心 `5..10`），区分 `BedrockOccupancy.NONE`、`ORE`、`SPRING`。
   - `GTBedrockOreFeature#placeVein`（自然基岩矿、钶钽核心、地牢基岩矿房共用）若检测到 `SPRING` 则立即放弃；若检测到 `ORE`（例如 `gt_coltan` 先于 `gt_bedrock_ores` 落核，或同区块命中多条自然基岩矿），允许共享基岩底板但将 `prepare` 置为 `false`，不再清刷上方既有矿体。
   - `GTFluidSpringsFeature` 对基岩矿执行**双阶段避让**：
     1. **预测阶段**：刻坑前调用 `GTBedrockOreFeature#reservesSpringSite(level, generator, chunk)`，若当前区块在自然基岩矿配置下命中任意基岩矿且该生物群系挂载了 `GTBedrockOreFeature`，直接放弃生成流体泉，将底板让给基岩矿及其指示物。
     2. **实地阶段**：刻坑入口调用 `GTBedrockOreFeature#canPlaceSpringField(level, minX, minZ)`，要求 `(minX + 8, floor, minZ + 8)` 为 `Blocks.BEDROCK` 且 `floorContents == BedrockOccupancy.NONE`（借此避让已落放的钶钽基岩核心、自然基岩矿或其他流体泉）；实际写入流体与填充层时再次跳过基岩矿与方块实体。
   - 地牢基岩矿房（`GTDungeonChunkRoomMiningBedrock`）在 `top_layer_modification` 阶段调用同一 `GTBedrockOreFeature#placeVein`，若该区块已被流体泉占用则拒绝建房并回退其他候选房间。

---

## 4. 双下限旧 Y 坐标映射语义

### 非线性映射公式

`WorldgenHeights#overworldHeight(int oldY, int floor)`（锚点 `HEIGHT_ANCHOR_Y = 40`）将原版 GT6（1.7.10 的 `0..255`）主世界 Y 坐标映射至现代负 Y 深度：

- 当 `oldY >= 40`：恒等返回 `oldY`（浅层与地表高度不变）；
- 当 `0 < oldY < 40`：按幂次曲线平滑拉伸
  $$\text{mappedY} = \operatorname{round}\!\left(\text{floor} + (40 - \text{floor}) \cdot \left(\frac{\text{oldY}}{40}\right)^{1.5}\right)$$
- 当 `oldY <= 0`：线性下移返回 `floor + oldY`。

`WorldgenHeights#legacyHeight(String dimension, int declaredY)` 仅对主世界（`minecraft:overworld`）执行 `overworldHeight(declaredY, LEGACY_ORE_FLOOR)`，其他维度原样返回 `declaredY`。

### 双下限区分

| 下限常量 / 值 | 适用入口 | 覆盖对象 | 典型映射结果 |
| --- | --- | --- | --- |
| `LEGACY_ORE_FLOOR = -48` | `WorldgenHeights#legacyHeight`、`SpecialOreDeposits.COLTAN_HEIGHTS`、`GTDungeonLayout#y` | 旧坐标大矿脉（`HeightCoordinates.LEGACY`）、旧坐标附属散矿（`Distribution.LEGACY`）、钶钽矿区、地牢基础高度 | 旧 `0` → `-48`；旧 `10` → `-37`；旧 `20` → `-17`；钶钽旧 `[20, 40)` → **`[-17, 39]`** |
| `STRATUM_ORE_FLOOR = -64` | `WorldgenHeights#stratumOreMinY`、`stratumOreMaxY`、`stratumOreRange` | `GTStoneLayersGen` 全部岩层伴生矿与接触矿 | 旧 `0` → `-64`；旧 `16` → `-38`；旧 `32` → `10`（完整覆及主世界深板岩底板 `-64`） |

### `HeightCoordinates` 与区间端点语义

公开枚举 `gregtech.api.addon.worldgen.HeightCoordinates`（API 1.11，详见[附属矿物生成（API 1.11）](../ADDON_API.zh-CN.md#附属矿物生成api-111)）与 `GTOreVeins.Distribution` 区分两类高度声明：

- **`HeightCoordinates.ABSOLUTE`**：`WorldgenNames#checkAbsoluteHeight` 允许 `[-2032, 2031]` 且 `minY <= maxY`，生成前与维度地形 `HeightRange` 求交，**大矿脉与散矿均为双闭区间 `[min, max]`**。内置 `gt6ce:chromite`（`-38..18`）与主世界内置 `OVERWORLD_SMALL_ORES`（`Distribution.UNIFORM` / `TRIANGLE`）均使用现代双闭区间。
- **`HeightCoordinates.LEGACY`**：`WorldgenNames#checkHeight` 要求 `0..255` 且 `minY < maxY`；
  - 大矿脉映射后为双闭区间 `[legacyHeight(dim, minY), legacyHeight(dim, maxY)]`；
  - 旧坐标散矿（`GTOreVeins.Distribution.LEGACY`，用于沿用 6 参旧构造器的附属 `SmallOreDeclaration`）保持 GT6 原始的**半开区间 `[min, max)`** 语义，实现上取上界为 `Math.max(min, legacyHeight(dim, maxY) - 1)` 转为内部闭区间采样。

---

## 5. 地质省、深层调色板、接触矿与四类贫瘠矿边缘规则

### 384 格 Worley 地质省场（`StoneLayerField`）

1. **水平网格与坐标扭曲**：
   - 水平面按 `REGION_SIZE = 384` 格划分 Worley 网格；每格地质中心落在单元中间一半范围 `[0.25, 0.75]`（保证 3×3 邻域之外任意格点到当前点的平方距离至少比最近中心多出 $\frac{7}{16} \times 384^2$）。
   - 每列由两层平滑值噪声 `fold`（尺度 `112`）与 `stretch`（尺度 `192`）在 X/Z 上各偏置最多 `REGION_WARP = 20.0` 格；同时决定竖向褶皱变换：
     $$\text{warpedHeight}(y) = y \cdot (1 + 0.12 \cdot \text{stretch}) + (18 \cdot \text{fold} + 5 \cdot \text{noise}_{40})$$
     即竖向伸缩 `0.88..1.12`，叠加最高 `±23` 格位移。
2. **倾角夹紧与 3×3 邻域精确性**：
   - 3×3 邻域内 9 个中心按 `score = dx² + dz² + clamp(y - 32, -320, 320) * dip` 竞争，其中 `REGION_DATUM_Y = 32`、`MAX_REGION_DEPTH = 320`、`dip ∈ [-84.0, +84.0]`（`REGION_DIP = 84.0`）。
   - 因深度差被夹紧至 `±320`、倾角最大 `84`，最大深度偏置差绝对不会弥补 3×3 邻域之外的 $\frac{7}{16} \times 384^2$ 距离鸿沟，**严格保障 3×3 邻域即为全局精确最近解**；同时评分是深度的仿射函数，每个中心在单列上最多连续胜出一段，`Column#fill` 据此用二分查找（`firstDifferentRegion`）分段批量填充。
3. **三大地质省（`StoneLayerField.Province`）岩种归属（`matches`）**：按 `layer.material()` 归类（整块矿层 `isOreSeam()` 优先归入沉积省）：
   - `IGNEOUS`（火成）：`Basalt`、`Komatiite`、`Kimberlite`、`Andesite`、`Diorite`、`Granite`、`GraniteBlack`、`GraniteRed`，以及 `layer.material()` 为 `Stone` 且 `surfaceMaterial` 为 `Pumice` / `Dacite` 的保留宿主层。
   - `SEDIMENTARY`（沉积）：`Limestone`、`Shale`、所有整块矿层 `isOreSeam()`，以及 `layer.material()` 为 `Stone` 且 `surfaceMaterial` 为 `Chert` 的保留宿主层。
   - `METAMORPHIC`（变质）：`Marble`、`Greenschist`、`Blueschist`、`Slate`、`Quartzite`。
   - 其余未限定层（如普通 `Stone` 层）三省共享。

### 层带、深层调色板与沉积薄煤层

- **层带划分**：按 `BAND_THICKNESS = 12` 格在变换高度上取 `band = floor(warpedHeight / 12)`。
- **深浅调色板切换**：当 `band * 12 < DEEP_TRANSITION_Y`（`-22`）时选用该省的 `deep` 调色板，否则选用 `shallow` 调色板。
- **`deep` 调色板过滤（`StoneLayerField#deepRock`）**：按 `layer.material()` 过滤：
  - 排除所有 `noDeep == true` 的层以及 `Shale`（页岩）；
  - `Stone` 普通层仅保留含伴生矿的条目（`!layer.ores().isEmpty()`）；
  - **`Limestone` 深层特例**：仅保留至少有一条伴生矿满足 `WorldgenHeights#stratumOreMaxY(ore) < -22` 的石灰岩变体（即含白钨矿 `Scheelite` 与钨酸盐 `Tungstate`、旧高度 `0..16` → 现代 `-64..-38` 的石灰岩层）；
  - 每个地质省的 `deep` 调色板末尾统一追加 **2 份 `minecraft:deepslate` + 1 份 `minecraft:tuff`**（`GTStoneLayersGen.DEEP_LAYERS`，其中凝灰岩携带 `Alunite` 明矾石）。
- **浅层硬门槛 `SHALLOW_LAYER_MIN_Y = -7`**：即使当前层带落在 `shallow` 调色板，只要实际方块 `y < -7` 且选中层标记为 `noDeep`（8 种整块矿层与 3 种浅层特殊表面花岗岩），即强制替换为 `DEEPSLATE`。
- **沉积省薄煤层**：`ANTHRACITE`（`block_ore_anthracite`）与 `LIGNITE`（`block_ore_lignite`）不进入常规调色板池，而是在每个 `SEDIMENTARY` 区域内按 `fuelHorizon ∈ [18, 23]` 选定层位，在变换高度 `[horizon, horizon + 1.5)` 放置无烟煤、在 `[horizon + 8, horizon + 9.5)` 放置褐煤（`FUEL_SEAM_THICKNESS = 1.5`、`LIGNITE_SEAM_OFFSET = 8`）。

### 同材分组与接触矿（`ROCKS[]` / `StratumOreSampler`）

- **同材分组 `ROCKS[]`**：`StoneLayerField` 按 `LayerDef#material()` 给所有层建立材质分组编号。相邻两层即使属于 `GTStoneLayersGen.LAYERS` 的不同条目（例如两种不同配矿的 `Basalt` 或 `Stone`），只要 `ROCKS[a] == ROCKS[b]` 就**不视为岩性交界**，既不触发接触矿，也不计入贫瘠边缘或交界小宝石。
- **接触带判定（`CONTACT_DEPTH = 2`）**：在 `StratumOreSampler#sampleContact` 中检查六向中距离 `<= 2` 且在当前 `y` 具备有效矿表的最近接触面（距离为 `1` 时立即结束搜索）：
  - `bothSides = false`（仅 `GraniteBlack` / `Basalt` 的钻石、粉钻、石墨接触带）：**仅纵向定向接触**——要求 `materialA` 位于 `materialB` 正上方（`Face.ABOVE` 时 `other == A && rock == B`，`Face.BELOW` 时 `rock == A && other == B`），上下反序与水平四向均不触发；
  - `bothSides = true`：**六向双向接触**——垂直正反两序与东/西/南/北四向均触发对应接触矿表。

### 四类贫瘠矿（`oreSmall`）边缘规则

| 类别 | 触发入口 | 判定条件与边界 |
| --- | --- | --- |
| **1. 岩层伴生矿** | `StratumOreSampler#sampleOres`（`contactDistance == 0`） | 仅针对 `blockId.isEmpty()` 的 GT 矿石；距任意异质岩层边界 `contacts.nearest() <= CORE_DEPTH`（`<= 3` 格）时为贫瘠矿，深于 3 格为标准矿 |
| **2. 接触矿** | `StratumOreSampler#sampleOres`（`contactDistance > 0`） | 仅针对 `blockId.isEmpty()` 的 GT 矿石；接触带第 2 格（`contactDistance > 1`）或位于该矿种允许高度的顶/底端点（`y == ore.minY() || y == ore.maxY()`）时为贫瘠矿，其余第 1 格为标准矿 |
| **3. 交界小宝石** | `GTStoneLayerFeature#tryBoundaryGem` + `BoundaryGemOres` | **优先让位**于岩层矿与接触矿（仅在前两者均未命中时判定）；要求 `contacts.nearest() == 1`（紧贴交界第 1 格）且宿主满足 `GTOreBlockResolver#stoneOf`（排除整块矿层）；按 `BoundaryGemProbability`（默认 `1/100`）从 24 种宝石等概率抽选，**恒为贫瘠矿** |
| **4. 大矿脉边缘与保底核心** | `OreVeinLayout.Body#column` / `Column#sample` | 归一化形状距离 `distance >= 0.68` 输出 `FRINGE`（贫瘠矿），`< 0.68` 输出 `CORE`（标准矿）；但**保底矿脉（`center.guaranteed()`）在中心 `3×3×3` 盒内（`|x - cx| <= 1 && |z - cz| <= 1 && |y - cy| <= 1`）无条件强置标准矿 `CORE`**，按 `((x - cx) & 1) + 2 * ((z - cz) & 1)` 循环分配 `BOTTOM` / `BETWEEN` / `TOP` / `SPREAD` 四角色 |

---

## 6. 区域大矿脉保底网格与 `VeinTerrain` 贴合算法

### 区域保底网格（`OreVeinLayout`）

- **单元与半径**：每单元边长 `CELL_SIZE = 48` 格，中心缩进 `CENTER_MARGIN = 7` 格（落于每单元 `[7, 40]`）；矿脉半径 `radius = 5 + min(MAX_RADIUS - 5, 2 * size / 3)`，上限 `MAX_RADIUS = 34` 格。
- **区域边长公式（`OreVeinLayout#regionCells`）**：
  - 记 `subregional` 为次区域保底矿脉数，`shared` 为普通矿脉及 `weight > 0` 的次区域矿脉数：
    $$\text{side} = \max\!\left(8,\;\left\lceil\sqrt{\max(2 \cdot \text{shared},\; N + 3 \cdot \text{subregional})}\right\rceil,\;2\left\lceil\sqrt{\text{subregional}}\right\rceil\right)$$
  - 当前内置主世界 31 条矿脉（含 2 条次区域矿脉：`titanium` 与 `gt6ce:chromite`）得出 `side = 8`，即 `8 × 48 = 384` 格大区、四象限各 `192 × 192` 格。
- **四象限次区域保底**：对每条 `subregional` 矿脉，按 `subregionCell`（距象限中心平方距离×8 + 哈希微扰 `0..31`）在四个象限各锁定 1 个空槽。内置 `gt6ce:chromite` 声明 `weight = 0`、`HeightCoordinates.ABSOLUTE`（`-38..18`）、`subregional = true`，**完全依赖四象限次区域保底，不进入权重抽签池**。
- **均匀随机排列 `cellOrder`**：基于 `WorldgenRandom#of(regionSeed)` 执行 Fisher-Yates 洗牌，生成无冲突全排列（兼容任意非 2 的幂次边长，无线性同余对角条纹），顺序填入其余保底矿脉。
- **附属矿脉槽位分配与溢出计划（`regionalPlans`）**：
  - 主世界先统计内置大区剩余空槽，**至少预留 1 个空槽给额外权重抽签**：`fit = min(addons.size(), max(0, side * side - reserved - 1))`；前 `fit` 条附属矿脉填补内置大区空槽，超出部分以 `ADDON_RESERVE_DOMAIN`（`WorldgenRandom.domain("vein.addon_reserve")`）派生第二份独立 `RegionalPlan`。所有主世界附属矿脉均参与空槽 `1 / bonusCellChance`（默认 `1/8`，可由 `worldgen.veins.BonusCellChance` 调整，设为 `0` 关闭）概率的额外权重抽签。
  - 末地内置矿脉（5 条）与末地附属矿脉共享按单元独立抽签（`weightedCenter`），权重池计入 `EMPTY_VEIN_WEIGHT = 243`（即 `(170 - 17) + (100 - 10)`）；末地附属矿脉另建一份独立保底 `RegionalPlan`。其他自定义维度自动按 `RegionalPlan` 规划，同样计入 `243` 份空权重用于额外抽签。
- **四种矿脉形态与稀疏密度公式**：

| 形态（`OreVeinLayout.Shape`） | `maxHalfHeight` | 空间几何特征 |
| --- | --- | --- |
| `VEINED` | `9` | 两条正弦起伏、横向错位的矿带 |
| `LAYERED` | `7` | 沿倾斜层面展开的薄矿床 |
| `DIKE` | `18` | 竖向较高、横向窄长的岩墙 |
| `CLUSTER` | `11` | 多团簇、存在高度差的矿体 |

  - 常规密度（`density > 1`）：基础填充率 `fill = 43 + 6 * min(6, density)`，体素实际保留概率为 `fill - (int)(25 * distance)`（百分比）。
  - **`density == 1` 稀疏矿脉公式**（如末地 `trinium`）：沿用 GT6 双轴独立掷点等价公式，`spanX = radius + |x - center.x|`、`spanZ = radius + |z - center.z|`、`fill = 100 * (spanX + spanZ - 1) / (spanX * spanZ)`，且体素采样不再按距离衰减。

### `VeinTerrain` 地形贴合与海岸回退

- **两级缓存**：`VeinTerrain.LEVELS` 以 `ServerLevel` 为弱引用键（`weakKeys()`），每个维度维护上限 `64` 个区域项（`maximumSize(64)`，键包含 `OreVeinSettings`）的 LRU 缓存；`body(...)` 同步执行，避免多区块并发重复采样同一大区。
- **螺旋寻址、宿主软匹配与侵入回退（`VeinTerrain#fit` / `fitBonus`）**：
  - 每个候选列经 `ChunkGenerator#getBaseColumn` 与 `StoneLayerField#Column#fill(layers, provinces)` 单次计算连续可承矿岩带 `rockBands`、真实地表高度 `surfaceY` 与逐格岩层/地质省，由 `OreVeinLayout#subBands` 切出精确宿主子带与地质省子带，`Center#fit` 始终使用真实 `surfaceY` 裁剪地表留白。
  - 当启用 `worldgen.veins.HostMatchingEnabled` 且矿脉声明了非空 `hostRocks`（内置主世界矿脉除通用 `iron`、`copper` 外均绑定 GT6 对应岩石，地质省由 `StoneLayerField#provincesForHostRocks` 自动推导）且维度存在岩层场时：
    1. **保底矿脉**：在所属大区（次区域矿脉限所属象限）内以 `BlockPos.spiralAround` 螺旋搜索（主世界步长 `CELL_SIZE / 2 = 24` 格，末地 `16` 格），按 **厚层 `EXACT`（立即返回）→ 薄层 `EXACT` → 厚层 `PROVINCE` → 薄层 `PROVINCE` → 厚层 `INTRUSION` → 薄层 `INTRUSION`** 优先级选择；仅当回退到 `INTRUSION` 且 `intrusionHaloThickness > 0` 时，以 `hostRocks.get(0)` 生成围绕矿脉各轴厚度在 `t - 1..t + 1`（默认 `t = 3` 即 2～4 格）平滑起伏的 3D 侵入围岩包壳。
    2. **非保底额外矿脉**：在其中心列依次尝试 `EXACT` → `PROVINCE`；均无自然宿主时直接跳过，不强制生成侵入包壳。
  - 关闭 `HostMatchingEnabled`、`hostRocks` 为空或维度无岩层场（如下界、末地）时，保底与额外矿脉均按实际岩带与 `surfaceY` 执行无限制匹配（`HostMatch.UNRESTRICTED`）。
- **海岸回退高度带（`GTOreVeins#reserveHeights` / `reservePlacement`）**：
  - 仅适用于主世界内置浅层保底矿脉（映射后名义下限 `heights.min() >= HEIGHT_ANCHOR_Y` 即 `>= 40`）。
  - 当常规高度带在全区无陆地岩体（如大片深海）时，回退到 `[COASTAL_RESERVE_MIN_Y, nominalMin - 1]`（即 `[16, nominalMin - 1]`），并在每列由 `reservePlacement` 裁剪为距地表留白 `SURFACE_MARGIN = 2`（`top = min(reserve.max, surfaceY - 2)`）、向下最大厚度 `COASTAL_RESERVE_DEPTH = 28` 格（`[max(reserve.min, top - 28), top]`）。

---

## 7. 基岩矿推导、深度平衡与配置优先级

### 主世界派生与下界定表（`OreSourceCatalog` / `GTBedrockOres`）

- **主世界候选并集**：`OreSourceCatalog.Builder#deriveOverworldBedrock` 将**主世界全部大矿脉（含附属）的上层 `top` 与下层 `bottom` 主矿集合**，与 **`GTBedrockOres.historicalMaterials()`（`OVERRIDES` 中 32 种历史材料 / 33 条矿床，其中 `Gold` 对应 `gold_a` 与 `gold_b` 两朵指示花）**取并集并按材料名排序生成。
- **基准分母与指示花**：命中 `OVERRIDES` 的材料沿用历史矿床名、基准分母与指示花 ID；未命中且主矿最大权重 `primaryVeinWeight > 0`（且小写名不与 `HISTORICAL_NAMES` 冲突）的材料自动派生，基准分母取 `max(8000, 1_600_000 / primaryVeinWeight)`，无指示花（`flowerId = null`）。
- **下界基岩矿**：`GTBedrockOres#registerNether` 固定注册 5 种（无指示花）：`glowstone`（4000）、`netherquartz`（2000）、`ancientdebris`（4000）、`efrine`（2000）、`firestone`（8000）。
- **附属自定义维度基岩矿（API 1.13）**：附属可通过 `AddonMaterialContributor#bedrockOres()` 提交 `BedrockOreDeclaration`，由 `AddonOreVeins` 解析后写入 `OreSourceCatalog`。非主世界自定义维度直接使用声明的 `chanceDivisor`（不做主世界深度平衡修正），按目标维度的 `Level#getMinBuildHeight()` 探测基岩底板，并支持完整 `namespace:path` 指示花方块 ID（方块缺失时自动退回粗矿石子）。

### 深度平衡修正（`OreSourceCatalog#applyDepth`）

仅对主世界且 `geology != Geology.DISABLED` 的自然基岩矿计算净值 `depthBalance`：

- 遍历该材料在主世界处于激活状态的普通矿源（**排除 `BOUNDARY_GEM`、`BEDROCK` 以及全部 `specialDeposit()`：`COLTAN_FIELD`、`COLTAN_BEDROCK`、`DUNGEON_BEDROCK`、`BLACK_SAND`、`NETHER_QUARTZ`、`NETHER_CRYSTALS`**，且经当前维度地形与禁用块过滤）：
  - `Kind.SEAM` 视为 `minY = HEIGHT_ANCHOR_Y`（`40`），即 `+1`；
  - 其余矿源按实际可用高度下限 `heights.min()`：`minY < 0` 令 `depthBalance--`，`minY >= 40` 令 `depthBalance++`，`0 <= minY < 40` 计 `0`。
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
| **1. 岩层石子与岩层指示石** | `GTStoneLayerFeature`、`SurfaceRockColumn`、`GTRockPlacement#placeStratum` | 指示石随 `worldgen.geology`（即使 `surface_rocks=false` 仍放）；普通岩层石子需同时开启 `geology` 与 `worldgen.surface_rocks`；由 `SurfaceIndicatorSettings` 调参 | 沿列向上维护 `SurfaceRockColumn`，切入不同岩层时清零 `lastOre`（阻止深层伴生矿跨层泄漏）；在坚固表面上方的可替换格（`allowCaveRocks=true` 默认含洞底与崖壁，关闭后仅限 `OCEAN_FLOOR` 露天面）掷 `1/stratumChanceDivisor`（默认 `1/128`）；当 `lastOre` 存在且 `y - lastOreY <= stratumMaxOreTraceDepth`（默认 `16` 格）时 50% 放置 `Appearance.INDICATOR`（粉碎目标材料），否则放置 `lastRock` 的 `Appearance.MATERIAL` |
| **2. 大矿脉指示石** | `GTOreVeinFeature`、`VeinIndicatorPlanner`、`GTRockPlacement#placeVeinMarker` | 随 `worldgen.geology`（不受 `surface_rocks=false` 影响）；由 `SurfaceIndicatorSettings` 调参 | 由 `VeinIndicatorPlanner`（实现 `SurfaceIndicatorPlanner`）为整条矿脉在有效水平足迹内确定性规划 `veinMinMarkers..veinMaxMarkers`（默认 `1..3`）个落点，按 GT6 `{TOP, TOP, BOTTOM, BETWEEN, SPREAD}` 池抽角色，裁剪至本区块后在纵向窗口 `[veinMinY - maxDepthBelow, min(surfaceY, veinMaxY + maxHeightAbove)]`（其中 `surfaceY = ChunkAccess#getHeight(OCEAN_FLOOR)` 即最高固体地表/海底方块 Y，等价于 `firstAvailable - 1`；默认下方 `10` 格、上方 `25` 格）内搜寻自然地面，支持湖/海底含水 `Appearance.INDICATOR` |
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

- `OreBlock` 刻意**不实现 `EntityBlock`**，避免每区块约 ~497 个矿石各自创建方块实体和 `WorldGenRegion` 的 `DUMMY` 占位标签开销。
- 所有背景宿主通过方块状态属性 `OreBlock.STONE`（`EnumProperty<OreHostStone>`）直接存储，共 **28 种 `OreHostStone`**（移除与原版重复的 GT 花岗岩/闪长岩/安山岩/玄武岩与 GT 海晶石宿主后）：
  - **11 种原版与特殊宿主**：`STONE`、`GRANITE`、`DIORITE`、`ANDESITE`、`BASALT`、`DEEPSLATE`、`TUFF`、`SANDSTONE`、`NETHERRACK`、`END_STONE`、`BEDROCK`（其中花岗岩、闪长岩、安山岩、玄武岩地层均直接使用原版方块 `minecraft:granite`/`diorite`/`andesite`/`basalt`）；
  - **4 种松散沉积矿砂宿主（`isSediment() == true`）**：`SAND`、`RED_SAND`、`GRAVEL`、`MUD`（对应 GT6 `DUST_ORE`）；
  - **13 种 GT6 原生岩石**：`GRANITE_BLACK`、`GRANITE_RED`、`MARBLE`、`LIMESTONE`、`KOMATIITE`、`GREENSCHIST`、`BLUESCHIST`、`KIMBERLITE`、`QUARTZITE`、`SLATE`、`SHALE`、`GYPSUM`、`SALT`。
- 物品形态的宿主通过 `OreBlock#withStone` 仅写入 `BlockStateTag`（1.20.1）/ `DataComponents.BLOCK_STATE`（1.21.1），不再写入 `BlockEntityTag`（确保无方块实体的矿石物品正常参与材料回收）；`OreBlock#stoneOfStack` 优先读状态组件并保留旧存档 `BlockEntityTag` 的只读兼容。

### 宿主解析分层与快路径边界（`GTOreBlockResolver`）

| 方法 | 识别范围 | 设计边界 |
| --- | --- | --- |
| `stoneOf(BlockState)` | 原版岩石（含虫蚀石/凝灰岩/深板岩/下界岩/末地石）、三类砂岩（`SANDSTONE` / `CUT_SANDSTONE` / `CHISELED_SANDSTONE`）、GT 原生岩块（`StoneVariant.STONE`）以及 `DEEPSLATE_ORE_REPLACEABLES`（优先）/ `STONE_ORE_REPLACEABLES` / `BASE_STONE_OVERWORLD` 标签 | 拒绝 `hasBlockEntity()` 与任何 `OreBlock`；**刻意永不匹配 `Blocks.BEDROCK`** |
| `sedimentOf(BlockState)` | `SAND`、`RED_SAND`、`GRAVEL`、`MUD` 四类松散沉积物 | `oreHost(BlockState)` 依次查 `stoneOf` → `sedimentOf`，供大矿脉、散矿、钶钽矿区与 `VeinTerrain` 统一解析；交界小宝石仅查 `stoneOf`，不替换松散沉积物 |
| `placeBedrockOre(...)` | 仅 `pos.getY() == level.getMinBuildHeight()` 且方块为 `Blocks.BEDROCK` | 仅供 `GTBedrockOreFeature` 写入 `OreHostStone.BEDROCK`，禁止普通矿脉误写基岩 |
| `setInChunk(...)` | `GTStoneLayerFeature`、`GTOreVeinFeature` 批量写入快路径 | 仅当 `level.getClass() == WorldGenRegion.class` 且 `!state.hasBlockEntity()` 时经 `region.ensureCanWrite(pos)` + `chunk.setBlockState(pos, state, false)` 直写并补调 `onBlockStateChange`、移除旧方块实体与 `markPosForPostprocessing`；面对自定义/包装 `WorldGenLevel` 或带方块实体的目标状态自动回退 `level.setBlock(pos, state, Block.UPDATE_CLIENTS)` |

### 退役宿主状态解码

`OreHostStone#property()` 覆写 `EnumProperty#getValue`，`OreHostStone#byId` 同步查 `RetiredStoneIds#hostTarget`：对已统一为原版岩石的 4 种旧宿主（`stone_granite`、`stone_diorite`、`stone_andesite`、`stone_basalt`）分别平滑解码为原版 `GRANITE`、`DIORITE`、`ANDESITE`、`BASALT`；对 8 种已退役兼容岩石宿主（`stone_chalk`、`stone_dolomite`、`stone_gabbro`、`stone_gneiss`、`stone_sylvite`、`stone_rhyolite`、`stone_talc`、`stone_oilshale`）统一解码为 `OreHostStone.STONE`，确保旧存档加载时保留矿石方块与其余状态属性。`stone_prismarine_light` 与 `stone_prismarine_dark` 不保留旧存档映射。

---

## 10. 服务端快照同步、查看器生命周期与两阶段找矿边界

### 服务端快照与线协议（`OreGenerationSummary` / `PacketSyncOreGeneration`）

1. **快照采集**：`OreGenerationSummary#capture(MinecraftServer)` 遍历服务端已加载维度，利用弱引用缓存 `WeakHashMap<ChunkGenerator, Features>` 读取各维度实际挂载的 Feature（`veins`/`smallOres`/`strata`/`bedrock`/`coltan`/`blackSand`/`netherDeposits`），结合 `terrainHeights`、服务器配置（含 `worldgen.deposits`）与地牢结构集状态，生成包含 `dimensions`、`boundaryGemDivisor`、`bedrock`、`bedrockDensity`、`disabledStratumBlocks` 与 `specialDeposits` 的不可变快照。
2. **触发时机与网络通道**：
   - 在 `OnDatapackSyncEvent`（玩家登录与 `/reload`）下发给目标玩家或全体在线玩家；
   - Forge 1.20.1 注册独立可选通道 `GTPackets.ORE_GENERATION`（`gt6ce:ore_generation`，协议 `"2"`，`acceptMissingOr`）；NeoForge 1.21.1 在 `MachinePayloads` 注册 `.optional()` 的 `playToClient` payload `gt6ce:ore_generation`（版本 `"2"`）；
   - 解码端对所有集合计数执行 `0..4096` 上限校验。
3. **特殊矿点序列化规则**：
   - `specialDeposits` 按 `OreSourceCatalog.Kind#name()` 字符串名与高度范围序列化（校验 `Kind#specialDeposit()`），不依赖枚举 `ordinal()` 或手写数字编号表；解码端遇到未知或已退役名称时静默跳过，避免新增或移除特殊矿点破坏协议解析。

4. **联机版本要求与查看器默认目录回退**：
   - **联机环境要求客户端与服务端 GT6CE 版本一致**（主同步通道协议强校验）。
   - **默认目录回退**：当客户端尚未收到服务端 `PacketSyncOreGeneration` 快照时（例如登录前构建或服务端未下发可选快照），`OreGenerationSummary#current()` 自动回退至本地 `OreSourceCatalog`、默认维度高度（`OreSourceCatalog#defaultTerrain`）与本地配置的默认目录快照展示，不会导致查看器世界生成页空白或崩溃。
5. **查看器刷新与断线清理（`RecipeViewerRefresh`）**：
   - 单装 JEI 时由 `GregTechJEIPlugin` 通过 `RecipeViewerRefresh#beginBuild` / `finishBuild` 与客户端 tick 监听 `OreGenerationSummary#received()` 变化，经公开 `IRecipeManager` 刷新矿物图鉴与多方块页（详见[runtime 查看器刷新](packages/runtime.md#查看器的失败恢复)）；EMI 遵循 0 反射/0 Mixin 原则，在原生重载调用 `GregTechEMIPlugin#register` 时读取 `OreGenerationSummary#current()`。
   - 客户端触发 `ClientPlayerNetworkEvent.LoggingOut` 时，`RecipeViewerRefresh#disconnected` 递增代数、清空刷新回调并调用 `OreGenerationSummary#acceptClientSummary(null)`，彻底丢弃上一服务端快照，防止跨服或切档后残留错误矿源信息。

### 两阶段找矿与并发边界（`WorldgenLocate` / `WorldgenProspecting`）

- **命令入口**：`/gt6ce worldgen locate <kind> <material> [radius_chunks]` 与 `/locate gt6ce <kind> <material> [radius_chunks]`（需 2 级权限；`<kind>` 为 `ore` / `vein` / `layer` / `bedrock_ore`；半径 `1..512` 区块，默认 `256`；Tab 补全按当前服务端 `OreGenerationSummary#capture` 实时过滤）。
- **两阶段流程**：
  1. **阶段 1（服务端主线程）**：对 `ore`、`bedrock_ore`、`layer`，先经 `WorldgenLocate#loaded` 扫描以玩家为中心、半径 `min(radius, 3)` 区块内**已加载区块**的实际方块，命中即返回 `"block"`，并将已扫区块写入 `checked`；**`vein` 刻意跳过阶段 1**，因为普通 `OreBlock` 不区分大矿脉、散矿与岩层矿，预扫已加载区块会把周边散矿/岩层矿误报为大矿脉。
  2. **阶段 2（异步后台线程 `Util.backgroundExecutor()`）**：调用 `WorldgenProspecting#find` 基于种子、配置与地形噪声柱在未加载区块中推演候选，跳过 `checked`，命中返回 `"planned"`，完成后通过 `server.execute(...)` 回主线程发聊天反馈。
- **单服并发锁 `SEARCHING`**：`WorldgenLocate.SEARCHING`（`ConcurrentHashMap.newKeySet()`）按 `MinecraftServer` 实例加锁，同一服务端同时仅允许 1 个勘探任务在途，并发调用直接返回 `busy` 失败提示；任务完成、异常或服务端停止时均无条件释放锁。
- **远距步进采样与已知局限**：
  - 岩层与散矿推演（`WorldgenProspecting#sample`）共享同一套外层区块步进策略：8 区块以内逐区块采样，超出 8 区块后改按 `farStep = max(1, (radius + 31) / 32)` 跳扫；在每个被访问区块内，**仅岩层推演（`Strata#find`）采样区块中心单列 `(cx << 4) + 8, (cz << 4) + 8`**，散矿则经 `SmallOre#scatter` 在整区块 16×16 范围内投点。
  - 推演阶段仅读取 `ChunkGenerator#getBaseColumn` 基础噪声柱与 `StoneLayerField`，**无法预知洞穴雕刻、含水层、废矿/要塞/地牢等结构削切以及玩家既有改动**，因此 `"planned"` 坐标反映的是理论生成落点，实机生成时可能被洞穴或结构局部切空。

---

## 服务器配置总表

所有服务端世界生成配置均位于 `GT6CE/common.toml`（仅作用于随后新生成的区块；全部 `worldgen.*` 键在 `GregTechConfig` 中均标记 `worldRestart`，`general.DisableVanillaOres` 因隶属 `general.` 分组未调用 `worldRestart()`，修改后仍建议重启或重载以同步 `OreVeinifier` 与图鉴快照）。

| 配置键 | 默认值 / 范围 | 作用与交互说明 |
| --- | --- | --- |
| `worldgen.geology` | `true` | 开启主世界岩层、岩层/接触矿、交界小宝石、大矿脉、散矿与钶钽矿区（不含自然基岩矿，但钶钽矿区及其基岩核要求本项开启）。 |
| `worldgen.bedrock_ores` | `true` | 基岩矿总开关：控制自然基岩矿及其指示物，同时控制钶钽基岩核心与地牢基岩矿房。 |
| `worldgen.deposits` | `true` | 开启黏土坑、泥炭、磁铁矿黑沙与下界红黏土/水晶/石英层等露天与沉积矿床。 |
| `worldgen.fluid_springs` | `true` | 开启主世界底层流体泉及其地表指示草方块。 |
| `worldgen.fluid_springs_probability` | `100`（`1..1,000,000`） | 流体泉基础概率分母，按 `FluidSprings.ALL` 各自权重缩放（原油 `400`、天然气/岩浆 `200`、地热水 `100`）。 |
| `worldgen.indicators.stratum.ChanceDivisor` | `128`（`0..1,000,000`） | 岩层地表石子与岩层伴生矿指示石的列触发分母（`1/N`，设为 `0` 关闭）。 |
| `worldgen.indicators.stratum.MaxOreTraceDepth` | `16`（`0..128`） | 岩层伴生矿可向上映射为地表指示石的最大垂直距离（格数）。 |
| `worldgen.indicators.stratum.AllowCaveRocks` | `true` | 允许岩层石子与指示石生成在洞穴地面及悬崖露头上（与原版 GT6 一致）；关闭后仅限露天表面。 |
| `worldgen.indicators.vein.MinMarkers`、`MaxMarkers` | `1`（`0..16`）、`3`（`0..32`） | 每条大矿脉在全局足迹内确定性规划的地表指示石数量区间（`MaxMarkers = 0` 关闭）。 |
| `worldgen.indicators.vein.MaxHeightAbove`、`MaxDepthBelow` | `25`（`0..384`）、`10`（`0..384`） | 大矿脉地表指示石允许出现的纵向邻近窗口 `[veinMinY - MaxDepthBelow, min(surfaceY, veinMaxY + MaxHeightAbove)]`。 |
| `worldgen.indicators.bedrock.AttemptsScalePercent` | `100`（`0..200`） | 基岩矿三环指示物投点次数的百分比缩放（设为 `0` 关闭）。 |
| `worldgen.indicators.bedrock.FlowerChancePercent` | `75`（`0..100`） | 具备指示花的基岩矿优先尝试放花（失败后回退粗矿石子）的百分比概率。 |
| `worldgen.veins.Enabled` | `true` | 大矿脉独立开关（仍需开启 `worldgen.geology`）；关闭后停用所有维度的大矿脉并从图鉴与 `/locate gt6ce vein` 中隐藏，但不影响岩层与散矿。 |
| `worldgen.veins.DisabledDimensions` | `[]` | 按维度 ID 禁用大矿脉（如 `minecraft:overworld`，支持 `*`）；被禁维度仍保留岩层与散矿，其余维度大矿脉正常生成。 |
| `worldgen.veins.HostMatchingEnabled` | `true` | 启用大矿脉宿主岩石软匹配（精确宿主 → 同地质省 → 保底侵入围岩包壳；额外加权矿脉无自然宿主时跳过）。 |
| `worldgen.veins.IntrusionHaloThickness` | `3`（`0..6`） | 保底矿脉回退侵入围岩包壳的目标厚度（实际平滑起伏为 `t - 1..t + 1`，默认 2～4 格；设为 `0` 关闭包壳）。 |
| `worldgen.veins.BonusCellChance` | `8`（`0..1000`） | 区域大矿脉空槽触发额外权重抽签的概率分母（`1/N`，设为 `0` 关闭额外矿脉）。 |
| `worldgen.surface_rocks` | `true` | 开启主世界普通地表石子（`GTRocksFeature`）、普通岩层石子与下界散落物（`GTNetherScatterFeature`）；矿物指示石跟随各自矿源开关。 |
| `worldgen.surface.rocks.Amount`、`worldgen.surface.rocks.Probability` | `2`（`0..64`）、`3`（`1..1,000,000`） | 控制 `GTRocksFeature` 每区块标靶格数与单格触发概率 `1/Probability`。 |
| `worldgen.dungeons` | `true` | 开启 GT 大型地下地牢生成及其结构定位目标（同时影响 `DUNGEON_BEDROCK` 是否进入快照与找矿）。 |
| `worldgen.dungeon.Room.Mining_Bedrock` | `true` | 开启地牢基岩矿房；实际生效还需同时开启 `worldgen.dungeons` 与 `worldgen.bedrock_ores`。 |
| `worldgen.geology_settings.BoundaryGemProbability` | `100`（`1..1,000,000`） | 岩层交界第 1 格随机小宝石概率分母（`1/N`）。 |
| `worldgen.bedrock.DensityPercent` | `100`（`0..400`） | 自然基岩矿整体密度百分比；设为 `0` 关闭全部随机自然基岩矿（不影响钶钽/地牢基岩核心）。 |
| `worldgen.bedrock.DisabledDimensions` | `[]` | 按维度 ID 禁用自然基岩矿（如 `minecraft:the_nether`，支持 `*`），不影响钶钽/地牢基岩核心。 |
| `worldgen.bedrock.DisabledOres` | `[]` | 按矿床名或材料名禁用自然基岩矿，支持 `*` 禁用全部自然矿床。 |
| `worldgen.bedrock.DisabledDepths` | `[]` | 按深度分组禁用自然基岩矿，接受 `shallow`、`deep`、`neutral`。 |
| `worldgen.bedrock.ChanceOverrides` | `[]` | 覆盖深度平衡后的自然基岩矿分母（格式 `name=divisor` 或 `material=divisor`，如 `gold_b=16000`），随后再应用 `DensityPercent`。 |
| `general.DisableVanillaOres` | `true` | 禁用原版普通矿石（含 `OreVeinifier` 巨型铜/铁矿脉与岩层表中的 `minecraft:*_ore`），并影响主世界基岩矿深度平衡统计；下界金矿与远古残骸由下方独立开关控制。 |
| `worldgen.DisableVanillaDecorativeStone` | `true` | 在新生成区块中禁用原版花岗岩、闪长岩、安山岩矿团（避免与 GT 岩层重复）。 |
| `worldgen.GenerateNetherGoldOre` | `true` | 独立于 `general.DisableVanillaOres` 控制原版下界金矿生成。 |
| `worldgen.GenerateAncientDebris` | `true` | 独立于 `general.DisableVanillaOres` 控制原版远古残骸生成。 |

---

## 相关文档

- [世界生成勘探与离线工具](../../tools/worldgen/README.md)：`/locate gt6ce`、创造模式调试魔杖 `worldgen_debug_wand`、存档扫描 `scanSave` 与离线采样命令。
- [附属矿物生成（API 1.11）](../ADDON_API.zh-CN.md#附属矿物生成api-111)：附属大矿脉、散矿与 `HeightCoordinates` 声明契约。
- [原版世界生成差异](../decisions/parity/worldgen.md)：相对 1.7.10 原版 GT6 的行为差异与取舍记录。
- [API 包职责](packages/api.md)：`api.addon.worldgen` 公共契约位置与验收范围。
