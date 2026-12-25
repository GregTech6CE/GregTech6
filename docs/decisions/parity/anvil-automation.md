# 旋转动能引擎、自动锻造锤与铁砧自动化改造

- **状态**：接受
- **关联议题**：[#552](https://github.com/GregTech6CE/GregTech6/issues/552)

## 背景

原版 GT6（1.7.10）中，旋转动能引擎（`engine_rotation_*`）固定向轴向两端各发 50% `KU` 并按 `WASTE_ENERGY` 每 tick 排空输入缓冲；自动锻造锤（`auto_hammer_*`）未接入标准机器覆盖板宿主与就绪传感，且负半周蓄能不足落锤失败时会直接清空已蓄 `KU`；铁砧不允许自动化抽取且漏斗跳过铁砧上方；同时锻铁（`WroughtIron`）与退火铜（`AnnealedCopper`）不在铁砧自锻白名单中。这导致早期蒸汽/石油期的 `RU -> KU -> 砧` 自动锻焊产线单侧连接折损严重、青铜旋转引擎驱动高磨损配方时容易在半周内反复清零、单板入砧会被抢先砸成物品外壳，也无法按 GT6 惯例通过传感器与红石开关在源头控源省油。

## 差异清单

| 对象 | 原版 GT6 行为 | GT6CE 当前行为 | 原因 |
| --- | --- | --- | --- |
| 旋转动能引擎（`KineticRotationEngineBlockEntity`） | 固定两端各发 1 包、每 tick 按 `WASTE_ENERGY` 扣空 `ruBuffer`；全 6 面可贴覆盖板并支持 `ITileEntityAdjacentOnOff` 启停 | 保持 GT6 `WASTE_ENERGY` 每 tick 排空 `ruBuffer`（`ruBuffer = max(0, ruBuffer - inputRate * 2)`）的耗能规则，仅修正机械转化分配：单侧连接负载时保持单包 `size <= outputRate` 不超青铜自动锻造锤 `16 KU` 过压线，单侧每 tick 最多发 `amount = 2` 包实现 100% 转化（`1 RU = 1 KU`）；两端连接维持 50% + 50%；覆写 `getEnergySizeOutputMax` 为单包上限 `outputRate`（与每 tick 最多 2 包、合计 `2 * outputRate` 的总吞吐量区分）；同时对齐原版 GT6 接入 `MachineControl.Provider` / `AdjacentEnergyControl.Provider` 并修正 `CoverAdmission`，恢复旋转动能引擎与燃油引擎全 6 面贴装红石机械开关等覆盖板（仅蒸汽/电动/通量活塞引擎保留轴向两面限制） | 消除单侧悬空 50% 折损并避免过压炸锤，同时遵守 GT6 默认开启即耗能与标准覆盖板控源机制，避免背压导致上游燃油引擎卡死在 `0 RU/t` |
| 自动锻造锤（`AutoHammerBlockEntity` / `AutoHammerBlock`） | 仅支持软锤/潜行空手启停，按接触面落锤，蓄能不足落锤失败时清零已蓄 `KU`，过压 `KU` 直接调用 `explode()` 爆炸，不支持标准机器覆盖板与红石信号传感 | 接入 `PanelCoverHost`、`MachineControl.Provider`、`ProgressSources.Provider` 与 `coverPossible` / `coverSuccess`，支持贴装全套标准红石信号板与开关覆盖板——包括「活动传感器 (就绪 / 运行 / 处理 / 完成)」、「进度传感器」、「状态显示覆盖板」、红石/自动机器开关与红石发射/传导板；未停机时按 GT6 惯例正常消耗有效电压范围内的 `KU` 包，不阻塞上游供能；对于超过额定上限（`|size| > 2 * input`）的 `KU` 包，改为直接丢弃（消费包但不蓄能、不触发落锤、不爆炸）；面对空砧、未满足就绪条件、输出满仓或仅支持点火的燃烧室时不触发落锤，有效锻造跨半周蓄能时在负半周保留已蓄 `KU` 直至达标落锤，无后续就绪任务时清零残余 `KU` 以保证运行/进度传感器准确回落；新增螺丝刀循环 4 档敲击面模式（按接触面判定 / 强制顶面锻焊 / 强制小端弯曲 / 强制大端弯曲）与活动扳手循环 3 档工件就绪条件（非空 / 仅单槽 / 仅双槽），红石启停按 GT6 原则统一交由红石机械开关覆盖板实现，软锤保留全局启停；配置持久化至 NBT 并在 Tooltip / Jade / 放大镜展示 | 玩家可通过「自动锻造锤工件就绪条件 → 活动传感器 (就绪) 等红石信号板 → 红石信号 → 上游燃油引擎/旋转动能引擎红石开关」在源头控源省油，同时避免单板误砸物品外壳、跨半周清零蓄能及过压 `KU` 直接炸毁机器 |
| 金属砧（`MaterialAnvilBlockEntity`）与漏斗（`HopperBlockEntity` / `QueueHopperBlockEntity`） | 全六面等价输入，禁止自动化抽取，自动锻造锤产物直接掉落在世界，漏斗跳过上方铁砧 | 新增 2 格内部输出缓冲槽（玩家手敲仍直接进背包，自动锻造锤产物进缓冲槽且满仓拒绝落锤且使 `coverPossible` 转为 `false`，不白扣砧耐久）；六面定向 I/O：底面（`DOWN`）自动向下方容器输出并允许漏斗抽取，小端面定向输入 `work[0]`、大端面定向输入 `work[1]`，宽侧面与顶面通过单槽均分入口按数量较少格 1:1 均分任意批量输入（`simulate=true/false` 保持一致并兼容指定数量输出的 GT 漏斗）；解除漏斗与队列漏斗对上方铁砧抽取的跳过限制 | 支持单/双漏斗及批量物流稳定喂料合成双倍至五倍板及弯曲件，避免世界掉落物散落与空耗耐久 |
| 砧自锻白名单（`AnvilMaterialCatalog#SELF_FORGING`） | 不含 `WroughtIron`、`AnnealedCopper` 与 `SteelGalvanized` | 补入 `WroughtIron`（锻铁）与 `AnnealedCopper`（退火铜）；继续保持 `SteelGalvanized`（镀锌钢）不可在砧上热锻 | 锻铁与退火铜在现实与游戏早期均可锻焊；保留镀锌钢不走热锻，作为进入 LV 制作电弧焊接器的自然衔接 |

## 兼容说明与能量边界

- **GT6 `WASTE_ENERGY` 与源头控源**：未安装传感器与红石开关时，旋转动能引擎与自动锻造锤均遵循 GT6 默认开启即消耗输入能量的原则，上游燃油引擎、电机保持正常输出计量而不卡死；省油与按需启停通过自动锻造锤上的「活动传感器 (就绪)」向源头红石开关输出信号实现。
- **单包上限与每 tick 总量**：旋转动能引擎的 `IEnergyBlock#getEnergySizeOutputMax` 返回单包上限 `outputRate`（供扫描器与附属查询），每 tick 最多输出 2 包（总吞吐上限 `2 * outputRate`），Jade 速率范围按每 tick 总量展示。
- **存档向后兼容**：自动锻造锤新增的 `gt.strike_mode` / `gt.readiness_mode`、标准覆盖板槽 `gt_cover_*` 与铁砧新增的 `gt.out0` / `gt.out1` 均向后兼容旧存档，旧存档缺失字段或遇到未知枚举值时自动回退默认模式（按接触面判定、非空）与空输出缓冲。
- 玩家手持硬锤手动敲击铁砧的体验与原有交互完全一致，不经过内部输出缓冲。
