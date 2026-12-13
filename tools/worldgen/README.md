# 世界生成勘探与离线工具

## 游戏内定位

需要 2 级命令权限。两个入口接受相同的参数，按 Tab 可补全当前维度启用的目标名称和搜索半径。

```text
/gt6ce worldgen locate ore Chromite 128
/locate gt6ce vein galena_sphalerite 128
/locate gt6ce vein_ore Galena 128
/locate gt6ce bedrock_ore Iron 128
```

四个子命令分工如下：

- `ore <material>`：按材料查找非基岩矿源（先扫已加载区块，再勘探大矿脉/矿层、特殊矿点与散矿）。
- `vein <vein_id>`：按大矿脉或整块矿层 ID 勘探（支持大小写不敏感短 ID 与可选 `gt6ce:` 前缀，跳过已加载区块扫描）。
- `vein_ore <material>`：按材料跨所有含该材料的启用大矿脉/矿层搜索最近候选（跳过已加载区块扫描）。
- `bedrock_ore <material>`：按材料查找基岩矿（先扫已加载区块，再勘探自然/钶钽/地牢基岩矿）。

半径单位为区块，默认 256，范围 1～512。`ore` 与 `bedrock_ore` 先检查周围 3 区块内已加载的实际方块，再在指定半径内按种子和生成配置寻找候选。聊天结果主行对齐原版 `/locate` 格式（显示本地化目标名、可点击传送坐标与水平距离），副行标明已加载方块或理论候选详情（命中矿脉/矿层时显示规模与本地化名称，悬停名称可查看矿脉 ID）。未探索区域的候选受地形、洞穴/结构削切与可替换方块影响。

`WorldgenLocate` 持有单服并发锁（`SEARCHING`）：同一服务端同时只允许运行 1 次定位搜索，前一搜索尚未结束时重复调用会直接提示忙并拒绝，完成后（无论命中、未找到或异常）自动释放。两阶段找矿与底层规则详见[矿物与岩石生成](../../docs/architecture/worldgen.md#10-服务端快照同步查看器生命周期与两阶段找矿边界)。

## 创造模式调试魔杖

物品 `gt6ce:worldgen_debug_wand`（世界生成工具(调试用)，位于创造模式物品栏 `equipment` 分类，实现见 `BehaviorWorldgenDebugger`）仅限**创造模式且具备 2 级管理员权限**的玩家使用。右键点击任意方块后，会清除其所在**已加载区块**内从 `minBuildHeight + 1` 到 `maxBuildHeight - 1` 的普通遮挡地形（原版与 GT 基础岩石、现代洞穴地质方块如平滑玄武岩/方解石/滴水石块/砂岩/陶瓦/泥巴/苔藓/冰雪、带通用岩石或洞穴可替换标签的模组自然岩石，以及泥土、沙、沙砾、黏土与流体），同时保留底板基岩、所有 GT 与通用标签矿石（含整块矿层）、方块实体（含地表石子与指示石）以及结构包围盒内的方块，用于实机直观核查地下岩体、矿脉形态与地表指示物的对应关系。

## 扫描已有存档

关闭世界或使用已停止写入的存档副本。从仓库根目录运行，输出选一个全新的目录。下面读取从区块 (0, 0) 开始的 16×16 个区块，并为铬铁矿画热力图。

```powershell
.\gradlew.bat :worldgen-tools:scanSave '--args="D:/Minecraft/saves/Example" reports/chromite minecraft:overworld 0 0 16 Chromite'
```

`scanSave <存档> <输出目录> <维度 ID> <起点区块 X> <起点区块 Z> <边长 1～256> [材料]` 支持两端存档、原版和自定义维度。省略材料会在图中合计所有识别到的矿种。数据表始终包含扫描到的全部 GT 矿物。

| 输出 | 内容 |
| --- | --- |
| `ore-map.svg`、`ores.csv` | 按区块统计普通矿、贫矿、基岩矿和地表粗矿。 |
| `markers.csv`、`rocks.csv` | 石子的坐标、外观、材料和物品，以及已识别岩石的体积。指示石和同材料普通石子分别记录。 |
| `heights.csv`、`skipped.csv` | 区块最高非空区段，以及未保存、不完整或不可读的区块与区段。 |
| `sample.properties` | 种子、维度、区域和完整标记，数据写完后生成。有缺失的区域可查看热力图，比较工具只接受完整样本。 |

对两个版本生成的存档分别运行 `scanSave`，选择同一种子、维度、起点和边长，把结果目录分别命名为 `reports/old`、`reports/new`。下面排除边缘 2 个区块的统计起点，输出两个版本的矿量、岩石体积、最近矿点距离分位数，以及（任一样本存在 `surface-markers.csv` 时的）地表指示物对比表 `markers.csv`。

```powershell
.\gradlew.bat :worldgen-tools:compareWorldgen '--args=reports/comparison 2 reports/old reports/new --mineral=Chromite'
```

## 按种子预览

```powershell
.\gradlew.bat :worldgen-tools:sampleWorldgen '--args=73 reports/layers 0 0 512 -35 --mineral=Chromite'
.\gradlew.bat :worldgen-tools:sampleWorldgen '--args=73 reports/legacy 0 0 512 -35 --legacy'
.\gradlew.bat :worldgen-tools:surveyWorldgen '--args=73 reports/survey 0 0 32 143'
.\gradlew.bat :worldgen-tools:checkWorldgenDistribution '--args=reports/check Chromite=512 reports/survey'
```

`sampleWorldgen` 的参数为种子、输出、中心方块 X/Z、边长和切片 Y，输出水平及两个垂直剖面（展示独立分层大矿脉与纯 GT 岩体分布）。旧版对照读取 `9b64bc17d` 的原始岩层顺序和矿物标记，默认假设岩石延续到世界顶。已有覆盖整个切片的存档扫描时可在 `--legacy` 后加 `--heights=reports/chromite/heights.csv`，按实际最高非空区段截断。

`surveyWorldgen` 的参数为 `<种子> <输出目录> <起点区块 X> <起点区块 Z> <边长 1～64> [地表 Y，默认 143，范围 -63～319]`，使用相同的矿源、大矿脉和纯岩体选点规则，在指定区块区域和地表高度的连续岩体中计算矿量与距离，并额外输出 `surface-markers.csv`（各路地表石子与指示物计数）、`vein-hosts.csv`（各大矿脉围岩匹配与分布统计）、`rock-volume.csv`、`rock-by-stone.csv` 与 `depth-bands.csv`。洞穴、海洋和玩家改造留给存档扫描统计。`checkWorldgenDistribution` 可接受多个种子或扫描样本，检查普通矿的第 99 百分位距离，阈值单位为方块。
