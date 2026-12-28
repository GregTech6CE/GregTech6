# 方块实体、机器与存储迁移垫片

机器、能量节点、模具、管道与容器类方块实体中残留的旧 NBT 键迁移及超限兼容逻辑。

### 自动抽液暂存

`MachineAutoIO` 将待入罐的流体保存在机器自身的 `gt.pending_fluid_input` 中。该键只接受流体复合标签列表，空时省略，无旧格式读取分支。见[余量结算规则](../decisions/machine-system/README.md#自动输送与余量结算)。

### 粉尘漏斗旧槽位与模式迁移

- 范围：`DustFunnelBlockEntity.loadProcess`
- 内容：`<v1.0.6` 单槽扩 2 槽及 `gt.mode` 同步。
- 意见：最多兼容至 `v1.1`。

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

### 容器、管道、流体泉与锅炉超限及旧元数据兜底

- 范围：`FluidTankGT.setCapacityPreservingContents`、`DrawerQuadBlockEntity`（`LegacyOverflow`）、`FluidSpringBlockEntity`、`ItemPipeBlockEntity.splitLegacyStacks`、`FluidPipeBlockEntity` / `FluidPipeContents`、`ProcessingToolBlockEntity`、`BulkStorageState`、`DungeonPortalBlockEntity`、`KineticDieselEngineBlockEntity`、`OriginalLargeBoilerControllerBlockEntity`
- 内容：旧存档容量/堆叠超限拆分与旧元数据字段兼容兜底。
- 意见：最多兼容至 `v1.1`。清理时区分“旧存档迁移”与“防命令/配置调整丢数据”的现行保护逻辑。
