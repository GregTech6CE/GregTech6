# 现行运行期兼容与联动台账

本页登记 GT6CE 当前源码中所有已落地的外部模组运行期集成、冲突避让与纯标签互通。核心生态 6 项（EMI、JEI、Jade、REMI、GuideME、KubeJS）的版本下界与清单声明见[跨模组兼容与联动](README.md)。

## 软兼容与冲突避让（无清单依赖）

以下模组仅通过 `@Pseudo`（`require = 0`）Mixin、Mixin 插件条件加载、方块标签或纯字符串 ID 判定实现低成本兼容，不构成运行期硬依赖，也不修改或删除对方配方。对应 Mixin 的完整门控状态与白名单治理见[Mixin 白名单台账](../architecture/mixin/whitelist.md)。

### Polymorph

- 实现：双端 `PolymorphToolResultMixin` 与 `1.21.1-neoforge` 的 `PolymorphFormConversionCacheMixin`（均为 `@Pseudo`、`require = 0`）。
- 作用：避免工具配方输出与动态形态转换缓存在配方冲突切换时异常。

### FerriteCore

- 实现：双端 `GTMixinConfigPlugin`（检测到 `ferritecore` 时放弃加载 `GTStateTransitionsMixin`）。
- 作用：避免与 FerriteCore 的方块状态邻接表优化发生重复改造或冲突。

### JustEnoughCharacters / ModernFix（搜索树）

- 实现：双端 `GTMixinConfigPlugin`（检测到 `jecharacters` 或 `modernfix` 时放弃加载 `SuffixArrayMixin`）。
- 作用：将后缀树构建交由专用搜索树/拼音搜索优化模组接管，避免 `HEAD` 截断导致拼音索引失效。

### Packet Fixer / XL Packets

- 实现：`1.20.1-forge` 的 `GTMixinConfigPlugin`（检测到 `packetfixer` 或 `xlpackets` 时放弃加载 3 个联机帧长/登录载荷上限 Mixin）。
- 作用：将联机包长放宽交由专用网络上限模组接管；1.21.1 NeoForge 无需此避让。

### Dynamic Trees

- 实现：`AxeColumnHarvest` 通过静态 `TagKey<Block>`（`dynamictrees:branches` 与 `dynamictrees:stripped_branches`）跳过整列砍树（1.20.1 与 1.21.1 同名）。
- 作用：防止 GT 斧整列砍伐破坏 Dynamic Trees 的动态树体结构。

## 纯标签与零依赖互通（无内容配方覆写）

主模组已移除旧版 4 个 `CompatSpecs` 内容模组配方/删除模块（`AppliedEnergisticsCompat`、`ImmersiveEngineeringCompat`、`ProjectRedCompat`、`HarvestCraftCompat`）、`ModMaterialUnification` 私有 Botania 绑定与 `CatalogVisibility` 中的 `ae2:facade` 特判；主模组不再向他模组注入机器/合成覆写或删除对方配方，以下均以纯标签、别名或纯字符串 ID 零依赖互通实现。

### Immersive Engineering（`immersiveengineering`）

- 实现：`MaterialTagAliases`、`MaterialTagPack`、`wood_wall.json`、`slab_treated.json`。
- 内容：
  - `MaterialTagAliases` 登记 `wood_treated` ↔ `treated_wood`，自动双向打通 `forge:rods/treated_wood`、`c:rods/treated_wood` 与 `gt6ce:crafting_inputs/rods/wood_treated`；
  - `MaterialTagPack` 将 `gt6ce:planks_treated` 导出至 `immersiveengineering:treated_wood`（1.21.1）与 `forge:treated_wood`（1.20.1）物品/方块标签，将 `gt6ce:slab_treated` 导出至 `immersiveengineering:treated_wood_slab` 与 `forge:treated_wood_slab` 物品/方块标签；
  - `MaterialTagPack` 通过可选标签引用（`required: false`）将 `#immersiveengineering:treated_wood` 与 `#forge:treated_wood` 拉入 `c:plates/wood_treated` 与 `forge:plates/wood_treated`，`wood_wall.json` 与 `slab_treated.json` 统一消费 `#gt6ce:crafting_inputs/plates/wood_treated`。

### Applied Energistics 2（`ae2`）

- 实现：`MaterialTagPack`。
- 内容：将 GT 的 `plate/Silicon` 与 `plateGem/Silicon` **单向导出**至 `#c:silicon` 与 `#forge:silicon`（使 AE2 压印机等配方可直接消费 GT 硅板/硅晶板），不将 `#c:silicon` / `#forge:silicon` 反向导入 GT 的 `plate/silicon` 或 `ingot/silicon`。其余赛特斯石英、福鲁伊克斯与金属均经标准 `c:`/`forge:` 标签自然互通。

### Twilight Forest（`twilightforest`）

- 实现：双端可选实体标签 `were_creatures.json`、`MagicFieldAbsorberRules`、`SolarPanelNode`、`MaterialTagAliases`。
- 内容：
  - `were_creatures.json`（4 个条目，均 `required: false`）用于狼人/银器判定扩展；
  - `MagicFieldAbsorberRules` 通过纯字符串方块 ID 为 9 组暮色森林 Boss 奖杯（`twilightforest:*_trophy` / `*_wall_trophy`）提供魔力场吸收能量输出；
  - `SolarPanelNode` 通过纯字符串维度 ID（`twilightforest:twilight_forest`）执行暮色维度光照判定；
  - 常规金属经标准 `c:`/`forge:` 标签与 `MaterialTagAliases`（`fiery_steel` → `fiery`）自然互通。

### 自有伴生探测与防御性测试（非外部模组运行期联动）

- `gt6food`：`DungeonDrinks` 对自有食物附属物品做存在性探测，缺失时回退本体或原版物品。
- `TerraFirmaCraft`：本体无任何运行期联动，仅 `1.21.1-neoforge` 的 `CraftingOutputComponentTests` 借用 `tfc:heat` 验证合成输出保留外部数据组件。
