# 物品移除

本端移除的物品、方块及其替代处理；移除重复 ID 不等于删除对应功能。

| 内容 | 差异 | 原因 |
| --- | --- | --- |
| 植物及玻璃管形态 | 停注 `plantGtBerry`、`plantGtBlossom`、`plantGtFiber`、`plantGtTwig`、`plantGtWart`、`glasstube` 物品及对应配方。 | 本端无可达获取路径，减少无用注册。 |
| 材料灌木 | 删除 `bush_plant_gt_berry_*`；普通蓝莓、棉花等灌木保留，旧材料灌木 ID 会缺失。 | 随材料浆果形态一并取消。 |
| 赞助证书 | 删除 `supporter_certificate` 及关联实现。 | 原版赞助体系未沿用。 |
| 重复钥匙 | 删除 `key_*` 旧项及贴图，保留 `brass_key` 等 `*_key`。 | 同一把钥匙只保留一套身份。 |
| 蜂蜜瓶 | 删除 `gt6ce:honey` 及其模型、贴图和语言键，所有产出改用 `minecraft:honey_bottle`，不保留旧注册。 | 使用现代 MC 蜂蜜瓶，详见[原版优先](prefer-origin.md)。 |
| 重复主控 | 旧 `large_crucible_main/large_boiler_main/bedrock_drill_main/lightning_rod_main` 入口移除，使用对应原版型号。 | 去掉移植期重复主控。 |
| 光谱露物品 | 删除 `spectral_dew` 瓶、`wooden_bucket_*_spectral_dew` 木桶（9 种）及对应模型、贴图、堆组和语言键。 | 对应流体 `spectral_dew` 停注，见[流体移除](fluid-removal.md)。 |
| 毒瓶与毒性木桶 | 删除 `bottle_of_poison` 与 9 个 `wooden_bucket_<band>_poison`（`copper`、`tin`、`zinc`、`lead`、`bismuth`、`brass`、`bronze`、`bismuth_bronze`、`gold`）及对应模型、贴图、堆组和语言键；三明治表中的毒瓶条目一并移除。 | 两者都绑定已停注的 `potion.poison.strong` 流体；详见[药水系统移除](potion-removal.md)。 |
| 防火板条箱 | 删除 `crate_fireproof` 方块、模型与药水沐浴配方。 | 唯一仍在用药水流体作沐浴介质的木制品；本端未注册 GT6 防火木料家族，改随 lootbox 移植。 |
| 材料板条箱 | 删除 12 个 `crateGt*` 前缀，共 4,018 个方块与 4,018 个物品，连同装箱/拆箱配方、模型、贴图、堆组与语言键；地牢储物间改用单一 `material_crate`。 | 材料板条箱不再按材料注册，见[板条箱重构](crate-rework.md)。 |
| Draconic Evolution、Avaritia、Fossils and Archeology、Botania 材料物品 | 删除 `Infinity`、`Draconium`、`DraconiumAwakened`、`DominicanAmber`、`ManaQuartz` 的存储块、书架金属、漏斗/队列漏斗、流体单元/管道/储罐、砧、长距离管道及全部材料形态物品。 | 对应材料停注，见[材料移除](material-removal.md)。 |
| 热锭与旧矿粉形态 | 删除 `ingotHot`、`dustImpure`、`dustPure`、`dustRefined` 前缀及其注册、配方入口、专用模型/贴图、堆组和语言键；不保留旧物品 ID。普通粉末与粉碎、纯净粉碎、离心粉碎矿石保留。 | 按 #314 清理本端无独立生产用途的形态；纯净、精炼粉末虽已不生成 GT 物品，残留的前缀和外部配方入口也一并移除。 |
| 硬币物品与硬币方块 | 删除 `coin` 前缀与 351 个 `coin_<material>` 物品、`tab_icon_coin`、`coin_pile` 与 `coin_mold` 方块及其方块实体，连同模型、贴图、堆组与语言键；不保留旧物品 ID，地牢硬币堆位置改由 `ingot_pile` 承接。 | 硬币系统整体移除，见[硬币系统移除](coin-removal.md)。 |
| 遗留特殊矿石方块（`VanillaOreBlock`） | 删除 16 种 1.7.10 兼容矿石方块（`block_ore_amber`、`block_ore_amethyst`、`block_ore_apatite`、`block_ore_bastnasite`、`block_ore_borax`、`block_ore_cassiterite`、`block_ore_galena`、`block_ore_graphite`、`block_ore_pentlandite`、`block_ore_pitchblende`、`block_ore_ruby`、`block_ore_rutile`、`block_ore_scheelite`、`block_ore_sheldonite`、`block_ore_sulfur`、`block_ore_tetrahedrite`）及其 `IconPlantCatalog` 条目、贴图、虚拟模型/方块状态、配方、语言键与 `functional_special_ores` 分组；将 `block_ore_anthracite` 补入 `functional_rock_ores` 首位。完整保留全部 9 种 `RockOreBlock`、12 种 `CrystalOreBlock` 及 `VanillaUnificationDefinitions#vanillaOreForm`。 | 本端普通 `OreBlock` 已为纯 `BlockState` 无方块实体实现，这 16 种遗留兼容方块在全维度世界生成次数为 0 且在查看器中与普通矿石重复；见 #474。 |
| GT 海晶石方块与矿石宿主 | 删除 GT `PRISMARINE_LIGHT` 与 `PRISMARINE_DARK` 共 64 种石材与半砖方块（各 16 种完整方块和 16 种半砖）、2 种矿石宿主状态（`stone_prismarine_light`、`stone_prismarine_dark`）及 `oreLightprismarine`/`oreDarkprismarine` 前缀与对应贴图、配方、标签、堆组和语言键；不保留旧方块 ID。`Prismarine` 与 `PrismarineDark` 材料及其与原版海晶石方块的映射保留。 | 现代 MC 已内置原版海晶石系列且本端已停止生成深海海晶石柱，移除重复石材方块与宿主状态；见 #325 与[世界生成](worldgen.md)。 |
| GT 花岗岩、闪长岩、安山岩与玄武岩方块 | 删除 GT `GRANITE`、`DIORITE`、`ANDESITE`、`BASALT` 共 128 种石材与半砖方块（各 16 种完整方块和 16 种半砖）、3 种重复矿石宿主状态（`GT_GRANITE`、`GT_DIORITE`、`GT_ANDESITE`）及对应贴图、配方、标签、堆组和语言键，并将 `OreHostStone.BASALT` 转为原版宿主 `basalt`。通过 1.20.1 Forge 缺失映射与 1.21.1 NeoForge 注册别名将旧方块与物品过渡映射到对应原版方块/半砖（平滑花岗岩/闪长岩/安山岩映射至原版磨制变体，平滑玄武岩映射至 `minecraft:smooth_basalt`，玄武岩砖类映射至 `minecraft:polished_basalt`）。`Granite`、`Diorite`、`Andesite`、`Basalt` 材料与对应加工形态完整保留。 | 现代 MC 已内置这四种岩石，按 #325 统一改用原版方块；详见[原版优先](prefer-origin.md)与[世界生成](worldgen.md)。 |
| GT 装饰性石膏石与盐石方块 | 删除非原版 GT6 装饰石 `StoneType.GYPSUM` 与 `StoneType.SALT` 共 64 种石材与半砖方块（各 16 种完整方块和 16 种半砖）、2 种矿石宿主状态（`stone_gypsum`、`stone_salt`）及对应贴图、生存石材配方、标签、堆组和语言键；不保留旧存档方块/宿主映射。原版 GT6 整块岩矿 `block_ore_gypsum`、`block_ore_salt` 以及 `Gypsum`、`Salt` 材料与加工链完整保留。 | 原版 GT6 本身不存在装饰性 `stone_gypsum` / `stone_salt` 石材变体，按 #505 对齐原版 11 种 GT 独有岩石与 8 种整块岩矿；见[世界生成](worldgen.md)。 |
| 喷漆与去色喷漆 | 删除 16 色满罐与已使用喷漆（`spray_paint_<color>`、`spray_paint_<color>_2`，共 32 个）及去色喷漆满罐与已使用（`paint_removal_spray`、`paint_removal_spray_2`，共 2 个）共 34 个物品，连同 16 条装罐机染色喷漆配方、18 张专用贴图、34 条模型定义、`functional_spray_paint` 堆组与对应语言键；不保留旧物品 ID。该次改动保留空喷罐（`empty_spray_can`）、二氧化碳灭火器、建筑泡沫移除喷罐与建筑泡沫硬化喷罐及全部染料、着色建筑方块、6 种 GT 草方块、画布与染色书籍（染色书籍后于 #446 移除）。 | 按 #535 方案 A 整体移除喷漆系统，逐项台账与存档兼容说明见[喷漆系统移除](spray-paint-removal.md)。 |
| 旧版彩色成书、材料词典与打印纸 | 删除 28 个 `ColoredBookItem`（11 色 `book_*`、11 色 `large_book_*` 及 `book_bronze`、`large_book_bronze`、`book_dictionary`、`large_book_dictionary`、`book_radiation`、`large_book_radiation`）、`dusty_material_dictionary`、`loot_chest_matdicts`、`printed_pages` 与 `many_printed_pages`（共 32 个物品/方块），连同 4 个 `ColoredBook*` Mixin、`BookRecipePack`（290 条运行期配方）、`gt6ce:book_binding` 序列化器、30 张贴图、32 条模型定义、1 条方块状态定义、2 个堆组、15 个标签与对应语言键；不保留旧 ID。`dusty_guide_book`、`loot_chest_books`、全部木质/金属书架、`GTMaterialEnchants`、`book_binding/leather` 标签及地图/蓝图/画布扫描打印链保留；新增单一 `gt6ce:guide_book` 搭配可选 GuideME 承接 17 本可达旧手册与多方块指南。 | 按 #446 清理 1.7.10 遗留书籍与材料词典体系，详见[旧版书籍系统移除与 GuideME 引导手册迁移](book-and-guide-migration.md)。 |
