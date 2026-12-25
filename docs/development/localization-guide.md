# 本地化翻译指南 / Localization & Translator Guide

本指南面向为 GT6CE 贡献或维护语言包/资源包的译者。架构与设计取舍见 [多语言材料与形态命名决策](../decisions/localization.md)。  
*This guide is for translators maintaining GT6CE language files or resource packs. See [localization.md](../decisions/localization.md) for the full design decision.*

## 1. 单一基线与核心原则 / Single Source of Truth & Principles

- **唯一英文基线（Single English Source of Truth）**：`core/src/main/resources/assets/gt6ce/lang/en_us.json`。所有默认形态模板、语义域模板、矿物词槽与最小英文特例覆盖（如 `oredict.dustWheat = "Flour"`、`oredict.oreBone = "Fossil"`、`oredict.rockGtFlint = "Mario"`）均直接维护在 `en_us.json` 中，不再存在独立的运行期英文 TSV 规则表。
- **零 Mixin、纯原版回落链**：游戏运行期直接将 `NameExpr` 编译为标准原版 `Component.translatableWithFallback` 嵌套组件，无需客户端 Mixin，也无需批量展开上万条 `oredict.*` 键（**严禁展开母岩矿石 `oredict.oreBasalt*` 等键**）。
- **原版 `{**en_us, **locale}` 底层叠加规则（重要） / Vanilla `en_us` Base-Layer Overlay**：Minecraft 客户端总是先加载 `en_us.json` 再叠加当前语言文件。凡是 `en_us.json` 中已存在的 `oredict.*` 覆盖键或 `block.gt6ce.ore_hosted.<hostId>` 键，都属于普通待翻译键——若目标语言未写入对应键，客户端会直接显示 `en_us.json` 的英文值而非回落到目标语言模板。因此，完整翻译应为 `en_us.json` 中的这些覆盖键提供对应译文或模板遮罩（例如日语将 `block.gt6ce.ore_hosted.netherrack` 显式写为 `"%1$sの%2$s"` 以遮罩英文的 `"Nether %2$s"`）。
- **允许渐进翻译**：新语言文件滞后于 `en_us.json` 新增键时不会触发 CI 失败；缺失键会在客户端自然回落到英文或基础模板。
- **资源包永远优先**：如果某个具体物品必须例外命名，在语言包/资源包中直接写入 `oredict.<prefix><Material>` 即可覆盖模板合成结果（NeoForge 1.21.1 同样优先尊重组件翻译 `getComponent`）。

## 2. 语义域模板（5 个白名单域）/ Domain Templates (5 Allowlisted Domains)

当某种形态对特定类别材料有固定行业/语言习惯词形时，使用 `<baseKey>.<domain>` 键，而非为每个材料单独写 `oredict.*`：

| 域 / Domain | 客观判定来源 / Objective Source | 典型键示例 / Example Keys (`en_us` / `zh_cn` / `ja_jp`) |
| --- | --- | --- |
| `wood` | `MaterialProperty.WOOD` | `item.gt6ce.dust.wood` (`%s Pulp` / `%s锯末` / `%sのパルプ`), `item.gt6ce.plate.wood` (`%s Plank` / `%s板` / `%sの板材`) |
| `stone` | `MaterialProperty.STONE` | `item.gt6ce.rock_gt.stone` (`%s Rock` / `%s岩石` / `%sの岩石`), `item.gt6ce.scrap_gt.stone` (`%s Pebbles` / `%s碎石` / `%sの小石`) |
| `native` | 稳定可锻单质金属矿石 | `block.gt6ce.ore.native` (`Native %s Ore` / `原生%s矿石` / `%s鉱石`) |
| `polymer` | `RUBBER` 材质集或 `BOUNCY` | `item.gt6ce.plate.polymer` (`%s Sheet` / `%s片` / `%sシート`), `item.gt6ce.ingot.polymer` (`%s Bar` / `%s锭` / `%sバー`) |
| `fuel` | `LIGNITE` 材质集且可燃 | `item.gt6ce.ingot.fuel` (`%s Brick` / `%s锭` / `%sのレンガ`), `item.gt6ce.nugget.fuel` (`%s Pellet` / `%s粒` / `%sのペレット`) |

如果目标语言在某个域不需要区分词形（例如日语原生矿石不加“原生”前缀），直接填写与基础模板一致的值（如 `"block.gt6ce.ore.native": "%s鉱石"`）即可。

## 3. 可选材料词槽（3 个白名单槽）/ Optional Material Slots (3 Allowlisted Slots)

当同一材料在矿石、粉末或岩石形态下使用不同词根时，可按需添加 `material.gt6ce.<mat>.<slot>`：

| 词槽 / Slot | 生效形态族 / Applicable Prefixes | 示例 / Examples |
| --- | --- | --- |
| `.ore` | `ore`、`oreSmall`、`oreRaw`、`blockRaw`、母岩矿石、`crushed*`（黄铁矿愚人金伪装不含 `crushed*`） | `material.gt6ce.talc.ore` (`Soapstone` / `皂石` / `ソープストーン`), `material.gt6ce.pyrite.ore` (`Gold` / `金` / `金`) |
| `.dust` | `dust*`、`blockDust`、`crateGt*Dust` | 可选，用于某语言粉末词根独立于材料本名的情形 |
| `.rock` | `rockGt` | `material.gt6ce.talc.rock` (`Soapstone` / `皂石` / `ソープストーン`) |

未声明词槽时自动回落到基础键 `material.gt6ce.<mat>`。

## 4. 母岩矿石语序与特化 / Hosted Ore Word Order (`ore_hosted`)

- 通用母岩矿石模板为 `block.gt6ce.ore_hosted`，接收两个位置参数：`%1$s` = 母岩名，`%2$s` = 基础矿石名。
  - English: `"%1$s %2$s"` → `Basalt Iron Ore`
  - 日本語: `"%1$sの%2$s"` → `玄武岩の鉄鉱石`
  - 中文: `"%1$s%2$s"` → `玄武岩铁矿石`
  - Русский（可倒装）: `"%2$s (%1$s)"` → `Железная руда (базальт)`
- 若特定母岩需要独立词形，可添加 `block.gt6ce.ore_hosted.<hostId>`（`<hostId>` 必须属于有效母岩 ID，如 `sand`、`red_sand`、`gravel`、`netherrack`、`end_stone`、`stone_granite_black` 等）：
  - 英文示例：`"block.gt6ce.ore_hosted.netherrack": "Nether %2$s"`、`"block.gt6ce.ore_hosted.end_stone": "End %2$s"`。
  - 中文示例：`"block.gt6ce.ore_hosted.sand": "%2$s矿沙"`、`"block.gt6ce.ore_hosted.red_sand": "%2$s红矿沙"`、`"block.gt6ce.ore_hosted.gravel": "%2$s沙砾"`。

## 5. 提交前自检 / Automated Validation (`LanguageFilesTest`)

运行 `./gradlew :core:test --tests gregtech.engine.material.LanguageFilesTest` 会自动校验所有 `assets/gt6ce/lang/*.json`：

1. JSON 语法有效且**零重复键**；
2. 所有与 `en_us.json` 共享的键保持 **格式占位符集合一致**（`%s`、`%1$s`、`%2$s` 等；`block.gt6ce.ore_hosted.*` 允许使用 `{1, 2}` 的任意合法子集）；
3. 所有 `RecipeMapSpec` 键均存在于 `en_us.json`；
4. `en_us.json` 的每条 `oredict.*` 必须为有效活跃前缀与注册材料、严禁母岩矿石展开键且与默认 `NameExpr` 求值结果不同；非英语非豁免语言（`ja_jp.json` 及未来语言；`zh_cn.json` 暂留 P3 历史豁免）允许为 `en_us.json` 已存在的 `oredict.*` 键提供本地化遮罩，但严禁新增与模板输出相同的未遮罩冗余 `oredict.*`、母岩矿石展开键或废弃前缀（如 `qwertech.*`、`gt.multiitem.*`）；随模组发布的 `ja_jp.json` 与 `zh_cn.json` 还需 100% 遮罩 `en_us.json` 中的 `oredict.*` 与 `block.gt6ce.ore_hosted.*`。
