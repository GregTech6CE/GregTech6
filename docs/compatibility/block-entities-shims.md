# 方块实体、机器与存储迁移垫片

过滤器、机器、能量节点、模具、管道与容器类方块实体的旧 NBT 迁移及超限兼容逻辑。

### 粉尘漏斗旧槽位与模式迁移

- 范围：`DustFunnelBlockEntity.loadProcess`
- 内容：`<v1.0.6` 单槽扩 2 槽及 `gt.mode` 同步。
- 意见：最多兼容至 `v1.1`。

### 流体过滤器旧容器模板迁移

- 范围：`FilterBlockEntity.readFluidTemplate`，仅限流体过滤器（`filter_fluids`）和物品与流体混合过滤器（`filter_items_fluids`）。
- 内容：同一 MC 版本内，加载 `<=v1.0.11` 的 `gt.filter_templates` 时，仅对缺少 `Fluid` 字段的槽位从旧容器物品提取流体。若容器已失效或无法读出流体，该槽位的流体规则无法恢复。`gt.blacklist` 保持不变。
  - 下次保存时，纯流体槽只写入槽号 `Slot` 和流体注册名 `Fluid`。混合槽另存有效的物品模板及其匹配模式 `IgnoreItemData`；只有物品的槽位显式写入 `Fluid: "minecraft:empty"`。
  - 已有 `Fluid` 字段时不再从物品推断流体。即使混合槽的容器物品后来消失，只要目标流体仍注册，流体规则就继续生效。
- 意见：最多兼容至 `v1.1`，至少保留一个正式补丁版本的迁移窗口。到期仅移除缺少 `Fluid` 时的旧容器读取分支、`ItemFilterTests.legacyFluidRulesSurviveMissingMixedItems` 中的旧格式用例及本条目；保留玩家设置模板时的采样逻辑和新格式下容器失效的回归测试。

### 磁力节点旧键读取

- 范围：`MagnetNode`（`gt.magnet_stopped` / `gt.magnet_mode`）
- 内容：早期能量节点旧键读取（已停止双写旧键，仅保留现行 `gt.magnet_overloads`）。
- 意见：最多兼容至 `v1.1`。

### 蒸汽轮机旧转子返还

- 范围：`SteamTurbineNode`（`gt.rotor`）
- 内容：早期蒸汽轮机遗留转子物品的返还逻辑。
- 意见：最多兼容至 `v1.1`。

### 单槽模具向多腔模具迁移

- 范围：`MoldBlockEntity`（`gt.mold.solid_output` 等）
- 内容：`<=v1.0.10` 单槽模具数据向多腔模具列表迁移。
- 意见：最多兼容至 `v1.1`。待下一正式版发布后至少保留一个小版本迁移窗口。

### 流体管旧管壁温度

- 范围：`FluidPipeBlockEntity` 的 `gt.temperature` 与 `gt.temperature_tick`。
- 内容：旧管道只有温度而没有时间戳时，以加载时的世界刻为起点继续向环境温度靠近。旧管内库存不迁移，升级前须[排空管道](../decisions/parity/fluid-distribution.md)。
- 意见：最多兼容至 `v1.1`。届时只移除无时间戳的读取分支，保留正常的温度与世界刻存档。

### 容器、管道、流体泉与锅炉超限及旧元数据兜底

- 范围：`FluidTankGT.setCapacityPreservingContents`、`DrawerQuadBlockEntity`（`LegacyOverflow`）、`FluidSpringBlockEntity`、`ItemPipeBlockEntity.splitLegacyStacks`、`ProcessingToolBlockEntity`、`BulkStorageState`、`DungeonPortalBlockEntity`、`KineticDieselEngineBlockEntity`、`OriginalLargeBoilerControllerBlockEntity`
- 内容：旧存档容量/堆叠超限拆分与旧元数据字段兼容兜底。
- 意见：最多兼容至 `v1.1`。清理时区分“旧存档迁移”与“防命令/配置调整丢数据”的现行保护逻辑。
