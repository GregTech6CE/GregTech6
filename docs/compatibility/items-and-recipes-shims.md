# 物品、工具、覆盖板与蓝图迁移垫片

物品栈、电动工具、覆盖板及自动合成蓝图相关的旧格式迁移与归一化垫片。

### 旧电动工具模块化迁移

- 范围：`ElectricToolItem`（无 `gt.battery` 仅 `gt.capacity`）
- 内容：`<=v1.0.10` 旧电动工具向模块化电动工具迁移（见[电动工具模块化重构](../decisions/parity/electric-tool-modularization.md)）。
- 意见：最多兼容至 `v1.1`。待下一正式版发布后至少保留一个小版本迁移窗口。

### 旧筛选/取回覆盖板样本归一化

- 范围：`CoverUtilityBehaviors`
- 内容：拆下或掉落的 `<=v1.0.10` 旧物品筛选/取回覆盖板清理旧通配标志与样品耐久，以与新品合堆。
- 意见：最多兼容至 `v1.1`。待下一正式版发布后至少保留一个小版本迁移窗口。

### 旧列表格式自动合成蓝图读取

- 范围：`CraftingBlueprintData`、`AutocraftingRules.LEGACY_KEY`（`gt.CraftingPattern`）
- 内容：早期列表格式自动合成蓝图的读取兼容。
- 意见：最多兼容至 `v1.1`。移除时同步清理 `AutocraftingRecipes` 中对 `AutocraftingRules.LEGACY_KEY` 的引用。

### 早期硬编码核燃料棒保留项

- 范围：`GTFuelRods`（`FUEL_ROD_AM_243`、`FUEL_ROD_MOX`）、`FuelRodItem.FuelType.{Am_243, MOX}`
- 内容：在 `ReactorRodCatalog` 之外保留 `gt6ce:fuel_rod_am_243` 与 `gt6ce:fuel_rod_mox` 两项早期注册 ID（无常规合成配方，对应现行目录燃料棒），避免旧存档缺失注册项。
- 意见：最多兼容至 `v1.1`。移除时同步清理 `blockstate_definitions.tsv`、`model_definitions.tsv` 及三语语言键。
