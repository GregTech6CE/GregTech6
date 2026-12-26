# 注册表别名与方块迁移

Forge 侧通过 `MissingMappingsEvent`、NeoForge 侧通过 `RegisterEvent#addAlias` 实现注册表别名（当前仅 NeoForge 侧对水与木材存在节点 GameTest）；另含重置前旧方块与变体迁移。

### 退役岩层与原版岩石别名

- 范围：`MissingStoneMappings`（Forge）、`RetiredStoneAliases`（NeoForge）、`RetiredStoneIds`
- 内容：将 `<v1.0.5a` 废弃岩层与 `<v1.0.10` 花岗岩/闪长岩/安山岩/玄武岩映射至原版方块。
- 意见：最多兼容至 `v1.1`。清理时同步解耦 `OreHostStone`、`RockBlockEntity`、`SharedOreCrushingRows` 对 `RetiredStoneIds` 的引用。

### 旧水体别名

- 范围：`MissingWaterMappings`（Forge）、`LegacyWaterAliases`（NeoForge）、`LegacyWorldWater`
- 内容：将 `<v1.0.8` 的 `riverwater` / `seawater` 映射至 `minecraft:water`。
- 意见：最多兼容至 `v1.1`。

### 旧木梁与蓝桃花心木别名

- 范围：`MissingWoodMappings`（Forge）、`LegacyWoodAliases`（NeoForge）、`LegacyWoodIds`
- 内容：将 `<v1.0.0` 的 `beam_*` 映射至 `stripped_log_*`（见[原版优先](../decisions/parity/prefer-origin.md)），以及 `<v1.0.9` 的 `bluemahoe` 映射至 `blue_mahoe`。
- 意见：最多兼容至 `v1.1`。当前 Forge 侧 `beam_*` 硬编码列表较 `WoodSpecies` 多出 `white_mahoe`，与 NeoForge 存在不对称。

### 无色建筑方块旧身份

- 范围：`LegacyConstructionBlockItem`、`GTConstructionVariants`
- 内容：重置前无色建筑方块旧注册身份向具体颜色方块的兼容转换（数据包配方重写器 `ConstructionRecipeMigration` 已移除）。
- 意见：最多兼容至 `v1.1`。`ConstructionRecipeMixin` 承载配置禁用配方逻辑，清理旧建筑方块时须保留该 Mixin。

### 无品种灌木 BE 标签迁移

- 范围：`BushBlockEntity`（`legacyBerry`）
- 内容：重置前无品种灌木按方块实体标签迁移至具体灌木方块。
- 意见：最多兼容至 `v1.1`。可随 `v1.1` 食物/农业迁出或独立清理一并移除。

### 旧颜色属性蜂巢迁移

- 范围：`BumbleHiveBlock`、`BumbleHiveBlockEntity.migrateLegacyVariant`
- 内容：重置前按 `COLOR` 属性注册的蜂巢向固定方块迁移。
- 意见：最多兼容至 `v1.1`。随 `v1.1` 养蜂系统移除一并删除。
