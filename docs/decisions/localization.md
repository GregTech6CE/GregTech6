# 多语言材料与形态命名决策（`NameExpr` 零 Mixin 四层契约）

- 状态：接受（P2/P3 已落地）。
- 日期：2026-12-25。
- 替代/被替代关系：替代并退役历史运行期英文规则表 `OriginalMaterialNameRules` 与 `data/gt6ce/material_name_rules.tsv`，以及此前服务端探测 `Language.getInstance()`、烘焙英文 `Component.literal(...)` 的做法。

## 背景与约束

GT6CE 拥有上千种材料、百余种物品/方块形态及 27 种矿石母岩前缀。旧实现存在四类系统性问题：

1. **服务端语言泄露**：`MaterialPresentation.formName` 与 `GTFluidType.describe` 在服务端/公共逻辑调用 `Language.getInstance().has(...)` 与 `language.code`，导致中文局域网房主向英/日客户端发送原始键，或英文服务端向中/日客户端发送硬编码英文 `Component.literal`。
2. **双轨英文规则表**：`OriginalMaterialNameRules` + `material_name_rules.tsv` 将英文命名特例硬编码在运行期 Java/TSV 中，脱离 `en_us.json`，其他语言既无法复用结构，也容易与英文行为产生漂移。
3. **非英语语言被迫手工展开**：木材、石材、原生金属、高分子聚合物、固体燃料与矿物别称缺少跨语言语义模板，导致 `ja_jp.json` 曾手工展开 1,103 条 `oredict.*` 键。
4. **双仓权威边界**：GT6CE 维护 `en_us.json` 英文单一事实源与运行时结构契约，`GregTech6-Translation-Groupware` 维护中文术语知识库与双端对账（`kb:reconcile`）。

不可破坏的边界：

- `api/` 公开签名与 ABI 不变；`core/` 保持纯 Java（零 `net.minecraft.*` 依赖）。
- 不引入任何额外的 `ClientLanguage` Mixin（保持既有 `GeneratedTagLanguageMixin` 仅处理 `tag.*`）。
- 资源包覆盖（显式 `oredict.*` 键与 NeoForge 1.21.1 `ClientLanguage.getComponent`）永远具有最高优先级。
- `en_us` 所有活跃注册物品/方块/母岩矿石与原规则保持 100% 英文一致；`zh_cn.json` 既有历史死键与冗余展开键已完成清理，并纳入 `LanguageFilesTest` 校验。

## 备选与决定

### 1. 四层 `NameExpr` AST 与零 Mixin 直接编译为原版 `Component`

在 `core` 中定义纯 Java 不可变 AST `gregtech.engine.material.NameExpr`（四变体密封接口：`Key`、`Material`、`Format`、`Override`）、无副作用求值器 `NameExprEvaluator` 以及 AST 构造器 `MaterialNameResolver`；在 `minecraft` 边界由 `MaterialPresentation.toComponent(NameExpr)` 1:1 编译为标准原版 `Component.translatable` / `Component.translatableWithFallback` 树：

1. **Layer 1 — 显式覆盖（`Override(key, fallback)`）**：编译为 `Component.translatableWithFallback(key, "%s", toComponent(fallback))`。资源包与语言文件中的显式 `oredict.<prefix><Material>`（以及 NeoForge 1.21.1 `getComponent`）永远最先命中。
2. **Layer 2 — 语境/域模板（`Format(baseKey, qualifier, args)`）**：无 `qualifier` 时编译为 `Component.translatable(baseKey, compArgs)`；存在 `qualifier` 时将 `Component.translatable(baseKey, compArgs)` 追加为第 `n+1` 个参数，并编译为 `Component.translatableWithFallback(baseKey + "." + qualifier, "%" + (n + 1) + "$s", extendedArgs)`。缺失域/母岩特化键时自动无损回落基础模板。
3. **Layer 3 — 材料词槽（`Material(matId, slot, fallback)`）**：基础组件为 `material.gt6ce.<matId>`（带英文默认回落）；若存在 `slot` 则包裹 `Component.translatableWithFallback("material.gt6ce." + matId + "." + slot, "%s", base)`。
4. **Layer 4 — 基础键（`Key(key, fallback)`）**：直接编译为 `Component.translatableWithFallback(key, fallback)` 或 `Component.translatable(key)`。

零 `ClientLanguage` Mixin 的收益：

- **传输安全与双平台零分叉**：网络传输内容 100% 为原版 `TranslatableContents`，不依赖客户端 Mixin，Forge 1.20.1 与 NeoForge 1.21.1 行为完全一致。
- **专用服务端同等准确**：专用服务端加载 `en_us.json` 后调用 `.getString()`（`BehaviorScanner`、`RecipeDump`、服务端日志）即可直接产出完整英文名称（如 `Flour`、`Fossil`、`Oak Pulp`、`Nether Native Gold Ore`），永不泄露原始 `oredict.*` 键。
- **构造期杜绝循环递归**：有限深度 AST 直接映射为有限深度原版组件树，绝不将译文二次解析为语言键。

### 2. 固定白名单：5 个语义域 + 3 个材料词槽

`MaterialNameResolver` 严格限制在以下白名单内（禁止硬编码材料名表或裁剪 CJK 字符串）：

- **5 个语义域（`ALLOWED_DOMAINS`）**，完全由客观 `GTMaterial` 属性、材质集与内部加工标志推导：
  - `wood`：`MaterialProperty.WOOD`
  - `stone`：`MaterialProperty.STONE`
  - `native`：矿石及矿石加工形态 + `MaterialNameResolver.isNativeElementMetal`
  - `polymer`：`MaterialTextureSet.RUBBER` 或 `MaterialProcessingFlag.BOUNCY`
  - `fuel`：`MaterialTextureSet.LIGNITE` 且 `FLAMMABLE` 且非金属/非木材
- **3 个材料词槽（`ALLOWED_SLOTS`）**，按形态前缀族映射：
  - `ore`：`ore`、`oreSmall`、`oreRaw`、`blockRaw`、母岩矿石 `ore<Host>` 与 `crushed*`（其中黄铁矿的愚人金伪装仅限 `#ORE` 原始/方块矿石，不波及 `crushed*`）
  - `dust`：`dust*`、`blockDust`、`crateGt*Dust`
  - `rock`：`rockGt`

母岩矿石通过嵌套 `Format("block.gt6ce.ore_hosted", hostId, [Key(hostKey), baseOreExpr])` 组合：

- 英文 6 种特化母岩前缀（`stone_granite_black`/`stone_granite_red` → `Granite %2$s`，`stone_blueschist`/`stone_greenschist` → `Schist %2$s`，`netherrack` → `Nether %2$s`，`end_stone` → `End %2$s`）与中文 3 种沉积物母岩（`sand` → `%2$s矿沙`，`red_sand` → `%2$s红矿沙`，`gravel` → `%2$s沙砾`）均以单条 `block.gt6ce.ore_hosted.<hostId>` 表达，**零 `oredict.ore<Host>*` 展开键**。

### 3. `en_us.json` 作为英文单一事实源、原版叠层遮罩规则与 TSV 退役

- 对全部活跃注册形态（28,499 物品 + 3,429 方块 + 27 种母岩 × 381 矿石）静态计算最小差异集，仅将真正偏离默认 `NameExpr` 模板求值的英文特例导出至 `en_us.json`（545 条非母岩 `oredict.*` 覆盖，含 8 条 `rockGt` 石材特例 + 6 条英文 `block.gt6ce.ore_hosted.<hostId>` + 2 条未知矿石键），彻底删除 `OriginalMaterialNameRules.java` 与 `data/gt6ce/material_name_rules.tsv`。
- **原版 `{**en_us, **locale}` 叠层语义**：原版 Minecraft `ClientLanguage.loadFrom` 始终先加载 `en_us.json` 再叠加目标语言文件。因此，凡是出现在 `en_us.json` 中的 `oredict.*` 覆盖或 `block.gt6ce.ore_hosted.<hostId>` 特化键，在其他语言中都被视为普通可翻译键：若目标语言未显式提供同名键，将命中 `en_us.json` 底层值并泄露英文。因此，随模组发布的非英语语言文件（`ja_jp.json`、`zh_cn.json`）必须为 `en_us.json` 中的每条 `oredict.*` 覆盖和 `block.gt6ce.ore_hosted.*` 提供本地化/遮罩条目。
- `LanguageFilesTest` 对 `en_us.json` 强制执行严格**零冗余门禁**；对非英语非豁免语言（`ja_jp.json` 及未来语言）执行**遮罩感知的零冗余门禁**（允许遮罩 `en_us.json` 中已存在的 `oredict.*` 键，禁止新增与模板输出相同的未遮罩冗余 `oredict.*` 与任何 `oredict.ore<Host>*` 展开键），并校验 `ja_jp.json` 与 `zh_cn.json` 对 `en_us.json` 覆盖键与母岩特化键的 100% 遮罩。

### 4. 双仓权威边界与跨仓 CI 联动

- **GT6CE 仓库**：权威定义 `en_us.json`（含所有语义域模板、词槽与最小英文特例）、`NameExpr` / `MaterialNameResolver` 契约、`LanguageFilesTest` 与外部译者指南（[本地化翻译指南](../development/localization-guide.md)）。
- **`GregTech6-Translation-Groupware` 仓库**：权威维护中文术语知识库与双端键对账（`kb:reconcile`）。
- **跨仓 CI 注意事项**：本决策向 `en_us.json` 新增的 `<baseKey>.<domain>` 含 `%s` 模板键、英文 `block.gt6ce.ore_hosted.<hostId>` 含 `%2$s` 模板键以及 `material.gt6ce.<mat>.<slot>` 词槽键，在合入 `master` 后会被 `gt6-translation` 的 `kb:reconcile`（`extractGt6ceGlossaryTargetKeys` 与 `startsWith("material.gt6ce.")`）识别为新增目标键；需在 `gt6-translation` 同步登记对应键或派生族，以保持 `kb:reconcile` 零未解释。

## 影响、落地与验证

- **涉及模块**：`core`（`NameExpr`、`NameExprEvaluator`、`MaterialNameResolver`、`TagNameTranslations`、语言文件、`MaterialNameParityTest`、`LanguageFilesTest`；退役 `OriginalMaterialNameRules` 与 `material_name_rules.tsv`）、`minecraft`（`MaterialPresentation`、`OreDisplayNames`、`OreBlock`、`MaterialBlock`、`MaterialArrowItem`、`GTFluidType`、Jade 矿石提供器；零新增 Mixin）。
- **兼容性**：`rockGt` + `stone` 保持 `item.gt6ce.rock_gt.stone` → `item.gt6ce.rock_gt_stone` → `item.gt6ce.rock_gt` 三级回落兼容；`zh_cn.json` 既有历史冗余键与死键已完成清理。
- **验证**：`:core:check`、双平台 `:minecraft:1.20.1-forge:test` / `:minecraft:1.21.1-neoforge:test`、`assemble`、`checkFormat`、`python tools/validation/route.py check` 与 `python tools/resources/check_packaged_resources.py`。
