# 营养系统移除

## v1.1 食品迁出与升级

[食品拆分提案 #582](https://github.com/GregTech6CE/GregTech6/issues/582) 将扩展作物、餐点、专用饮料、食用罐头及叠层三明治交给可选附属 [GT6 Foodworks](https://github.com/GregTech6CE/gt6-foodworks)。纯本体不再用 GT 肉排替换猪牛肉，也不再生成可食用的浆果灌木。产线用的棉花灌木仍掉落线。安装 Foodworks 不是启动本体的前提。

**升级前备份存档。** 下列清单对比本体 `3dbb51c84`，不含其他模组的注册项。退役 ID 没有自动重映射；背包、容器、管道与储罐中的旧内容、已种植的灌木以及已放置的三明治和夹层可能丢失。请先处理旧库存和设施、导出需要保留的配方或脚本，再在存档副本上验证升级。Foodworks 使用 `gt6food:`，不要全局替换 `gt6ce:` 前缀；同名物品、流体、方块实体和脚本字段并非同一契约。附属的战利品替换并不迁移旧存档。

Forge 1.20.1 与 NeoForge 1.21.1 共用本体退役范围；Foodworks 的公开版本面向 Forge 1.20.1，NeoForge 用户暂不能靠它恢复这些玩法。

### 保留边界

- 药物和空气罐按原 ID 暂留。消辐宁每次减 50 点辐射，万灵药清零。植物蜡、石蜡或蜂蜡经瓶形模具挤出空胶囊，空胶囊与碘粉在装箱机中制成消辐宁；万灵药仍在杂项战利品中。未新增其他药物的疗效和来源。
- 风味罐头由附属提供。本体保留三种空气罐和空罐（`empty_food_can`）。空气罐每罐 16,000 mB。灌装机、瓶箱、通用杯罐、木桶、工业瓶、切片模具与附属仍使用的 `foodmold_shape_*` 模具保留。热食用油（`Oil_Frying` / `gt6ce:hotfryingoil`）和油脂加热工序仍供 Foodworks 的炸薯条和用油加工配方调用；本体不再注册对应食品。
- 蜂窝、树脂、黏土、角蹄、草和工业残渣不是待移除的食品。保留树汁、蜂产品、制糖、染料、材料压制和发酵等生产用途；材料锭不再归并到已退役的可食用条。无附属时地牢的饮料位可使用水或空瓶。
- 需要重新检查整合包中直接引用已退役物品、`gt6ce:food/*` 专用物品标签、`gt6ce:food/source/*` 合成配方、下列流体 ID 或对应 `AddonFluids` 字段的脚本。原版作物及外部作物的注册不受影响。

#### 食品表中保留的物品（命名空间 gt6ce）（76）

`aero_comb`、`amnesic_comb`、`antidote`、`antler`、`blue_clay`、`blue_pill`、`boar_tusk`、`brown_clay`、
`canned_air`、`canned_hot_air`、`canned_space_air`、`clay_comb`、`clouded_bottle`、`cow_hoof`、`cow_horn`、`cryo_comb`、
`cure_all`、`deer_antler`、`deer_hoof`、`donkey_hoof`、`dry_bark`、`dry_grass`、`elephant_tusk`、`empty_wax_pill`、
`end_comb`、`fish_oil`、`frozen_comb`、`glue_bottle`、`grass_2`、`green_slime_bottle`、`hemp_oil`、`hoglin_tusk`、
`honey_comb`、`hoof`、`horn`、`horse_hoof`、`ink_bottle`、`jungle_comb`、`laxative`、`lin_oil`、
`lubricant_bottle`、`magic_comb`、`medicine`、`mercury_bottle`、`military_comb`、`moldy_grass`、`mud_2`、`mule_hoof`、
`nether_comb`、`nut_oil`、`olive_oil`、`peppermint`、`plant_remains`、`pyro_comb`、`radaway`、`red_clay`、
`red_pill`、`rock_comb`、`rotten_grass`、`royal_comb`、`rubber_resin`、`sandy_comb`、`seed_oil`、`sheep_horn`、
`shroomy_comb`、`slimeball`、`soul_comb`、`sticky_comb`、`sticky_goo`、`sunflower_oil`、`tera_comb`、`tusk`、
`vegetable_remains`、`water_comb`、`white_clay`、`yellow_clay`

### 退役清单

以下均省略 `gt6ce:`。方块条目同时包含对应物品，`sandwich_block` 还包括方块实体类型。

#### 食品及专用原料（193）

`abyssal_dough`、`ananas`、`ananas_ice_cream`、`ananas_slice`、`apple`、`apple_2`、`apple_3`、`apple_core`、
`apple_core_2`、`apple_core_3`、`apple_core_4`、`apple_ice_cream`、`apple_slice`、`apple_slice_2`、`apple_slice_3`、`apple_slice_4`、
`bacon_ice_cream`、`bacon_sandwich`、`bag_of_chili_chips`、`bag_of_potato_chips`、`baguette`、`baguettes`、`banana`、`banana_ice_cream`、
`banana_slice`、`barbecue_ribs`、`bear_ice_cream`、`black_currants`、`blackberry`、`blackberry_ice_cream`、`blueberry`、`blueberry_ice_cream`、
`boiled_egg`、`boiled_egg_2`、`breads`、`bun`、`buns`、`cake_bottom`、`candleberry`、`caramel_ice_cream`、
`carrot_slice`、`cerublossom`、`cheese`、`cheese_bar`、`cheese_burger`、`cheese_sandwich`、`cheese_slice`、`cherry_ice_cream`、
`chili_chips`、`chili_pepper`、`chocolate_bar`、`chocolate_dough`、`chocolate_ice_cream`、`chocolate_raisins`、`chum`、`chum_burger`、
`chum_ice_cream`、`chum_on_a_stick`、`cinnamon_bark`、`coconut`、`cooked_fish_bar`、`cooked_ham`、`cooked_ham_slice`、`cooked_meat_bar`、
`cookie`、`cookie_shaped_abyssal_dough`、`cookie_shaped_chocolate_raisin_dough`、`cookie_shaped_dough`、`cookie_shaped_raisin_dough`、`cranberry`、`cranberry_ice_cream`、`cucumber`、
`cucumber_slice`、`currant_ice_cream`、`desert_nova`、`dogmeat`、`donkey_meat`、`dough`、`dough_baguette`、`dough_bread`、
`dough_bun`、`dough_toast_loaf`、`egg`、`egg_dough`、`egg_white`、`egg_yolk`、`emerald_green_bar`、`fish_burger`、
`flat_dough_with_ketchup`、`flattened_dough`、`flattened_egg_dough`、`fried_egg`、`fries`、`fries_2`、`fruit_remains`、`gooseberry`、
`gooseberry_ice_cream`、`grape_ice_cream`、`green_grapes`、`green_raisins`、`grilled_bacon`、`grilled_dogmeat`、`grilled_donkey_meat`、`grilled_horse_meat`、
`grilled_mule_meat`、`grilled_rib_eye_steak`、`grilled_ribs`、`hamburger`、`hazelnut`、`honey_ice_cream`、`horse_meat`、`ice_cream`、
`kiwi_ice_cream`、`large_bacon_sandwich`、`large_cheese_sandwich`、`large_steak_sandwich`、`large_veggie_sandwich`、`lemon`、`lemon_ice_cream`、`lemon_slice`、
`loaf_of_toast`、`maple_ice_cream`、`maxim_tomato`、`melon_ice_cream`、`mince_meat_pizza`、`mint_chocolate_chip_ice_cream`、`mint_ice_cream`、`mocha_ice_cream`、
`mule_meat`、`nut_remains`、`nutella_ice_cream`、`onion`、`onion_slice`、`pickle`、`pickle_slice`、`pizza_hawaii`、
`pizza_margherita`、`pomegranate`、`pomeraisins`、`potato_chips`、`potato_chips_raw`、`potato_on_a_stick`、`potato_strips`、`purple_grapes`、
`purple_raisins`、`rainbow_ice_cream`、`raisin_cookie`、`raisin_ice_cream`、`raspberry`、`raspberry_ice_cream`、`raw_bacon`、`raw_cake_bottom`、
`raw_fish_bar`、`raw_ham`、`raw_ham_slice`、`raw_meat_bar`、`raw_mince_meat_pizza`、`raw_pizza_hawaii`、`raw_pizza_margherita`、`raw_rib_eye_steak`、
`raw_ribs`、`raw_veggie_pizza`、`red_currants`、`red_grapes`、`red_raisins`、`roasted_potato_on_a_stick`、`rye`、`scrambled_egg`、
`scrap_meat`、`sliced_baguette`、`sliced_bread`、`sliced_bun`、`sliced_egg`、`soylent_burger`、`spumoni_chocolate_ice_cream`、`steak_sandwich`、
`stracciatella_ice_cream`、`strawberry`、`strawberry_ice_cream`、`sugary_chocolate_raisin_dough`、`sugary_dough`、`sugary_raisin_dough`、`superman_ice_cream`、`toast`、
`toasted_toast`、`tomato`、`tomato_slice`、`veggie_burger`、`veggie_pizza`、`veggie_sandwich`、`white_currants`、`white_grapes`、
`white_raisins`

#### 专用瓶装物品（122）

`alcopops`、`ambrosia`、`ananas_cider`、`ananas_juice`、`ananas_smoothie`、`apple_cider_vinegar`、`apple_juice`、`apple_smoothie`、
`apricot_smoothie`、`banana_juice`、`banana_smoothie`、`barbecue_sauce`、`bawls`、`beet_juice`、`blackberry_juice`、`blackberry_smoothie`、
`blueberry_juice`、`blueberry_smoothie`、`cactus_water`、`cane_vinegar`、`carrot_juice`、`cave_johnsons_grenade_juice`、`cherry_smoothie`、`chili_sauce`、
`chocolate_cream`、`cider`、`coconut_cream`、`coconut_milk`、`coconut_smoothie`、`cranberry_juice`、`cranberry_smoothie`、`currant_juice`、
`currant_smoothie`、`dark_beer`、`diablo_sauce`、`diabolo_sauce`、`dragon_blood`、`dressing`、`elderberry_smoothie`、`fig_juice`、
`fig_smoothie`、`froot_smoothie`、`golden_apple_juice`、`golden_carrot_juice`、`golden_cider`、`gooseberry_juice`、`gooseberry_smoothie`、`grape_juice_3`、
`grape_juice_4`、`grape_smoothie`、`grape_smoothie_2`、`grape_smoothie_3`、`grape_smoothie_4`、`grape_vinegar`、`grapefruit_smoothie`、`heavy_cream`、
`holy_water`、`honeydew`、`hops_mash`、`hot_sauce`、`ice_water`、`iduns_apple_juice`、`juice`、`kiwi_juice`、
`kiwi_smoothie`、`lemon_juice`、`lemon_smoothie`、`lemonade`、`leninade`、`lime_smoothie`、`limoncello`、`mango_juice`、
`mango_smoothie`、`maple_sap`、`maple_syrup`、`mayo`、`mead`、`melon_juice`、`melon_smoothie`、`milk`、
`milk_2`、`mineral_soda`、`mineral_water`、`notches_brew`、`nutella`、`orange_smoothie`、`papaya_juice`、`papaya_smoothie`、
`peach_smoothie`、`pear_smoothie`、`persimmon_juice`、`persimmon_smoothie`、`pi_a_colada`、`pirate_brew`、`plum_smoothie`、`pomegranate_juice`、
`pomegranate_smoothie`、`potato_juice`、`pumpkin_juice`、`purple_drink`、`rainbow_sap`、`raspberry_juice`、`raspberry_smoothie`、`reedwater`、
`ricardo_sanchez`、`rotten_drink`、`royal_jelly`、`rum`、`sake`、`sea_water`、`short_mead`、`soda`、
`soy_milk`、`starfruit_juice`、`starfruit_smoothie`、`strawberry_juice`、`strawberry_smoothie`、`there_is_no_cow_sauce`、`tomato_juice`、`tomato_ketchup`、
`vodka`、`wine`

#### 风味罐头（54）

`huge_food_can_bread`、`huge_food_can_chum`、`huge_food_can_cookies`、`huge_food_can_fish`、`huge_food_can_fruits`、`huge_food_can_meat`、`huge_food_can_rotten`、`huge_food_can_unknown`、
`huge_food_can_vegetables`、`large_food_can_bread`、`large_food_can_chum`、`large_food_can_cookies`、`large_food_can_fish`、`large_food_can_fruits`、`large_food_can_meat`、`large_food_can_rotten`、
`large_food_can_unknown`、`large_food_can_vegetables`、`small_food_can_bread`、`small_food_can_chum`、`small_food_can_cookies`、`small_food_can_fish`、`small_food_can_fruits`、`small_food_can_meat`、
`small_food_can_rotten`、`small_food_can_unknown`、`small_food_can_vegetables`、`tall_food_can_bread`、`tall_food_can_chum`、`tall_food_can_cookies`、`tall_food_can_fish`、`tall_food_can_fruits`、
`tall_food_can_meat`、`tall_food_can_rotten`、`tall_food_can_unknown`、`tall_food_can_vegetables`、`tiny_food_can_bread`、`tiny_food_can_chum`、`tiny_food_can_cookies`、`tiny_food_can_fish`、
`tiny_food_can_fruits`、`tiny_food_can_meat`、`tiny_food_can_rotten`、`tiny_food_can_unknown`、`tiny_food_can_vegetables`、`wide_food_can_bread`、`wide_food_can_chum`、`wide_food_can_cookies`、
`wide_food_can_fish`、`wide_food_can_fruits`、`wide_food_can_meat`、`wide_food_can_rotten`、`wide_food_can_unknown`、`wide_food_can_vegetables`

#### 方块（10）

`bale_rye`、`bush_black_currants`、`bush_blackberry`、`bush_blueberry`、`bush_candleberry`、`bush_cranberry`、`bush_raspberry`、`bush_red_currants`、`bush_white_currants`、`sandwich_block`

#### 流体（58）

左列为字段，右列为注册路径。饮用效果表不等于注册表；未在基线注册的饮料不算本次退役。

| 字段 | 注册路径 |
| --- | --- |
| `Alcopops` | `potion_alcopops` |
| `CafeAuLait` | `potion_cafeaulait` |
| `CafeAuLait_Dark` | `potion_darkcafeaulait` |
| `ChocolateMilk` | `potion_chocolatemilk` |
| `ChocolateMilk_Dark` | `potion_darkchocolatemilk` |
| `Cider_Ananas` | `binnie_winepineapple` |
| `Cider_Apple` | `binnie_ciderapple` |
| `Coffee` | `potion_coffee` |
| `Coffee_Dark` | `potion_darkcoffee` |
| `Cream` | `grcmilk_cream` |
| `Cream_Chocolate` | `chocolatecream` |
| `Cream_Nutella` | `nutella` |
| `Grenade_Juice` | `potion_cavejohnsonsgrenadejuice` |
| `Juice_Ananas` | `binnie_juicepineapple` |
| `Juice_Apple` | `binnie_juiceapple` |
| `Juice_Banana` | `binnie_juicebanana` |
| `Juice_Blackberry` | `blackberryjuice` |
| `Juice_Blueberry` | `blueberryjuice` |
| `Juice_Carrot` | `binnie_juicecarrot` |
| `Juice_Cranberry` | `binnie_juicecranberry` |
| `Juice_Cucumber` | `cucumberjuice` |
| `Juice_Gooseberry` | `gooseberryjuice` |
| `Juice_Lemon` | `binnie_juicelemon` |
| `Juice_Melon` | `melonjuice` |
| `Juice_Onion` | `onionjuice` |
| `Juice_Pomegranate` | `pomegranatejuice` |
| `Juice_Pumpkin` | `pumpkinjuice` |
| `Juice_Raspberry` | `raspberryjuice` |
| `Juice_Strawberry` | `strawberryjuice` |
| `Juice_Tomato` | `binnie_juicetomato` |
| `Ketchup` | `ketchup` |
| `LaitAuCafe` | `potion_laitaucafe` |
| `Lemonade` | `potion_lemonade` |
| `Mayo` | `mayo` |
| `Mead` | `mead` |
| `Rum_Dark` | `binnie_rumdark` |
| `Rum_White` | `binnie_rumwhite` |
| `ShortMead` | `short_mead` |
| `Smoothie_Apple` | `applesmoothie` |
| `Smoothie_Blackberry` | `blackberrysmoothie` |
| `Smoothie_Blueberry` | `blueberrysmoothie` |
| `Smoothie_Cranberry` | `cranberrysmoothie` |
| `Smoothie_Melon` | `melonsmoothie` |
| `Smoothie_Raspberry` | `raspberrysmoothie` |
| `Tea` | `tea` |
| `Tea_Sweet` | `sweettea` |
| `Vinegar_Apple` | `applevinegar` |
| `Vinegar_Cane` | `canevinegar` |
| `Wine_Banana` | `binnie_winebanana` |
| `Wine_Carrot` | `binnie_winecarrot` |
| `Wine_Cranberry` | `binnie_winecranberry` |
| `Wine_Lemon` | `limoncello` |
| `Wine_Tomato` | `binnie_winetomato` |
| `goldencarrotjuice` | `goldencarrotjuice` |
| `potion.goldenapplejuice` | `potion_goldenapplejuice` |
| `potion.goldencider` | `potion_goldencider` |
| `potion.idunsapplejuice` | `potion_idunsapplejuice` |
| `potion.notchesbrew` | `potion_notchesbrew` |

## 历史记录：食品迁出前的营养移除

以下数字和保留范围描述此前的营养统计精简，不是 v1.1 的注册清单。

本端移除 GT6 的酒精、咖啡因、脱水、糖、脂肪五项食物统计，连同其阈值效果、衰减、过量伤害、五种伤害类型与两个配置项；辐射只保留反应堆/附魔来源与两条医疗清除行。饮料侧的对齐口径是 `F(饮料, 玩家, 配置)` 不变：饮料自身属性、玩家饱腹状态与 `general.drinks_always_drinkable` 共同决定能否饮用。按“无独立生产配方来源”的闭包停注 69 条流体；65 个受影响瓶装物品通过包私有的 `BottleDrinkFallback` 保持同一 F，5 个金色瓶保留原流体并按原版路径饮用。枫树液、彩虹树汁与枫树糖浆因取汁洞/彩虹染料链保留；`Ambrosia` 作为来源产物保留，`Med_Heal` 停注。RFC 见 [#363](https://github.com/GregTech6CE/GregTech6/issues/363)。

| 内容 | 差异 | 原因 |
| --- | --- | --- |
| 五项统计 | 删除酒精、咖啡因、脱水、糖、脂肪的累积、每 100 tick 衰减、每 50 tick 阈值效果与 100 点过量伤害；`gt.props.food` 不再读取，旧存档中的该复合标签保留为孤儿数据。 | 系统没有 HUD、GUI、tooltip 数值、命令或成就，写入点只有吃食物、喝饮料与三明治/罐头三处，与机器、能源、材料、世界生成无交互；RFC #363 判定其玩法深度与反馈不足。 |
| 伤害类型 | 删除 `alcohol`、`caffeine`、`dehydration`、`sugar`、`fat` 五个 `damage_type` JSON、`GTDamageTypes` 的常量/工厂/`ALL` 条目、四个共享伤害标签中的成员，以及中英文各 10 条死亡键；radiation 与其标签/语言键保留。 | 五个伤害类型只被五项统计的过量伤害使用，统计移除后没有调用方。 |
| 配置 | 删除 `general.NutritionSystem` 与 `general.DeathByOverdosingCertainFoods`；保留 `general.AFK_Hunger` 与 `general.drinks_always_drinkable`。 | 原配置只关闭脱水/糖/脂肪的效果，不能真正关闭系统；移除后不再保留半失效开关。旧 TOML 键由加载器忽略。 |
| 饮料可饮用判定 | 饮料侧只对齐 `F(饮料, 玩家, 配置)`：饮料自身属性（食物值、饱和度、即时效果、`alwaysEdible`、milk/extinguish/explosive 等）、玩家饱腹状态与 `general.drinks_always_drinkable` 决定右键与持续使用是否进入饮用。被停注流体的 65 个瓶装物品通过 `BottleDrinkFallback` 保持同一 F；5 个金色瓶保留原流体，走原版路径。 | 移除流体不应改变“这瓶饮料能不能喝”的结果；流体、世界生成等内容的清理不属于该判定口径。 |
| 食物与饮料数据 | `FoodStatisticRows` 从 191 行缩为 2 条医疗清除行；`GTFoodItemsGen` 251 行、`CannedFoodCatalog` 57 行、`DrinkNutritionRows`/`GTDrinksGen` 从 199 行降至 131 行、`SandwichBottleFoods` 29 行删除五项统计列，保留食物值、饱和度、容器、罐头/三明治行为、饮料即时效果、`invisibleParticles`、`temperatureEffect`。 | 五项统计与普通食物/饮料行为解耦；删列不影响 `FoodProperties`、空容器返还、罐头腐烂、三明治层、饮料 milk/extinguish/explosive 或饮用音效。 |
| 辐射 | 保留 `PlayerRadiation` 的剂量、症状、伤害与克隆逻辑；食物/饮料不再增加辐射，`FoodStatisticRows` 只保留 `radaway`（-50）与 `cure_all`（-999）两条医疗清除行；4 条香蕉饮料的辐射值置 0。`cure_all` 的 `-999` 是重置哨兵，经 0..127 clamp 后归零。 | 辐射来源只保留反应堆与附魔照射；食物/饮料的正向辐射与核玩法无关。Radaway/Cure All 是清除辐射的医疗物品，不属于食品辐射。 |
| AFK 饥饿 | 从 `PlayerFoodStats.tick` 迁到 `AfkHungerEvents`：仍按 `player.tickCount % 2400 == 1200`、背包/盔甲重量与 `general.AFK_Hunger` 结算。 | AFK 饥饿是 GT6 的独立分支，不属于五项统计；迁移保持触发相位、权重与配置语义不变。 |
| 无独立来源饮料流体 | 停注 69 条流体：14 条纯闭环/孤立（13 条纯闭环 + `Tea_Ice`）+ 49 条无独立生产配方/死配方闭包 + 6 条源头物品不可获得的死冰沙。删除对应 `GTDrinksGen` 行（68 行）、Canner 装/倒配方、语言键与流体贴图。分组清单见[附录A](#附录a-停注的饮料流体)。 | 闭包规则：世界生成与瓶装 Canner 环不算来源；当死流体导致下游配方失去唯一输入时，下游流体一并删除。BAWLS/HolyWater/Purple_Drink 等原世界生成饮也按此规则删除，地牢流体改为现有饮品/水。`Ambrosia` 因蜂巢与 Mixer 来源保留，`Med_Heal` 按饮料流体停注。 |
| 瓶装物品保留与回退 | 保留 `GTBottlesGen` 的 137 条映射、`GTMultiItemsGen` 的物品 id、模型/贴图、`item.gt6ce.*` 语言键、堆组与创造页位置。65 个受影响瓶装物品在 `BottleItem.fluid() == null` 时读取 `BottleDrinkFallback`（65 条），右键仍可饮用；回退行与正常路径共用 `GTDrinks.canEat`，因此 `F(饮料, 玩家, 配置)` 与停注前一致。5 个金色瓶（`golden_apple_juice`、`golden_cider`、`iduns_apple_juice`、`notches_brew`、`golden_carrot_juice`）的流体仍注册，走原版路径，不进入 fallback。生存消耗并返还空瓶，创造模式不消耗、不返还。`BottleMachineRecipes.missing()` 记录这 65 个物品。 | 原版 GT6 中这些瓶装物品可饮用；保留物品与 F 不变，避免移除流体引入新的可饮用性差异。5 个金色瓶本来就有流体，按原版表现处理，不额外补回退行。创造模式不返还空瓶与原版 `FoodStat.onEaten` 的 `hasInfiniteItems` 行为一致。 |
| 地牢世界生成 | 走廊、兵营、工坊杯桶和酒瓶箱优先用 GT6 Food 中同种饮品。储藏室三个原饮品槽可从附属恢复圣水和紫饮料。未安装附属时，使用本体原有饮品或水，缺少的瓶装物品回退为空瓶。 | 通过注册表查询附属物品和流体。避难所保留各槽位、用量和随机抽取次数。 |
| Cure All | `cure_all` 从创造页隐藏集合移除，恢复创造模式与 EMI 可见；`gt.misc` 战利品表按原版 `Loader_Loot` 增加 `36|2|4` 行。辐射清除仍由 `-999` 行执行；原版 Cure All 的直接使用仍只做辐射清除，清药水效果与灭火在 Cure All 作为三明治层时由 `SandwichNutrition` 执行，治疗僵尸尚未移植，记录为差异。 | 用户要求来源参照原版并补创造模式/EMI；当前最小对齐只恢复可获得性与可见性。 |
| 资源清理 | 删除 69 条流体的 `fluid.gt6ce.*`、`fluid_type.gt6ce.*`、中文遗留 `fluid.*` 与 `gt.drink.*` 键（英文 137 条、中文 273 条），以及 136 个流体贴图/mcmeta（68 组）；保留物品侧语言键、模型与贴图。 | 避免无主语言键与无主贴图；物品保留时不能删除物品侧资源。 |
| 存档兼容 | 旧 `gt.props.food` 不再读取；旧储罐/机器中的已停注流体按本端既有流体处理方式静默清空；65 个受影响瓶装物品 ID 不变；旧 TOML 的两个键被忽略。 | 本端没有流体迁移机制，且物品身份优先保留；不新增迁移工具。 |
| 无来源物品 | `chum`、`chum_burger`、`chum_on_a_stick`、`chum_ice_cream` 的物品 id、模型、贴图、语言键、堆组与创造页位置保留；`SingleItemSourceRecipes.chum()` 因输入 `Purple_Drink` 停注而删除，`chum` 与 `chum_ice_cream` 失去唯一来源，`chum_burger`/`chum_on_a_stick` 在本端原本就没有配方，因此四个物品均为惰性（已注册、不可合成）。 | 物品身份优先保留；不为死配方补替代输入，避免引入未声明的玩法变化。 |
| API 与附属 | 不新增公开饮料 API，不改 API 版本；`BottleDrinkFallback` 是 `content.item` 内的包私有表，只被 `BottleItem` 使用。保留 `GTDrinks`、`GTBottles`、`BottleItem`、`DrinkNutritionRows` 等现有公开类可被引用。`FoodNutritionRows.Entry`、`DrinkNutritionRows.Row`、`GTFoodStats.Row` 的 record 形状变化，直接引用这些内部类的附属需要重新编译；`api/` 子模块与 API 版本未动。 | 物品级回退只修复“移除流体导致物品不可用”的差异，不开放新的附属契约；生存来源与世界生成由附属后续处理。 |

## 附录A 停注的饮料流体

### 第一批：纯闭环与孤立流体（14 条）

| 流体 | 注册名 | 瓶装物品 |
| --- | --- | --- |
| `Sake` | `potion.sake` | `sake` |
| `Dressing` | `potion.dressing` | `dressing` |
| `Smoothie_Apricot` | `apricotsmoothie` | `apricot_smoothie` |
| `Smoothie_Cherry` | `cherrysmoothie` | `cherry_smoothie` |
| `Smoothie_Elderberry` | `elderberrysmoothie` | `elderberry_smoothie` |
| `Smoothie_Grapefruit` | `grapefruitsmoothie` | `grapefruit_smoothie` |
| `Smoothie_Lime` | `limesmoothie` | `lime_smoothie` |
| `Smoothie_Orange` | `orangesmoothie` | `orange_smoothie` |
| `Smoothie_Peach` | `peachsmoothie` | `peach_smoothie` |
| `Smoothie_Pear` | `pearsmoothie` | `pear_smoothie` |
| `Smoothie_Plum` | `plumsmoothie` | `plum_smoothie` |
| `Smoothie_Grape_Red` | `redgrapesmoothie` | `grape_smoothie_2` |
| `Smoothie_Grape_White` | `whitegrapesmoothie` | `grape_smoothie` |
| `Tea_Ice` | `icetea` | 无 |

### 第二批：无独立来源/死配方闭包（49 条）

| 类别 | 流体 |
| --- | --- |
| 无来源果汁/树液 | `Juice`、`Juice_Coconut`、`Juice_Currant`、`Juice_Fig`、`Juice_Kiwi`、`Juice_Mango`、`Juice_Papaya`、`Juice_Persimmon`、`Juice_Starfruit`、`Juice_Hellderberry`、`Juice_AppleGrC`、`Juice_Grape_Green`、`Juice_Grape_Purple`、`Juice_Potato`、`Sap` |
| 死冰沙 | `Smoothie_Fruit`、`Smoothie_Currant`、`Smoothie_Fig`、`Smoothie_Kiwi`、`Smoothie_Mango`、`Smoothie_Papaya`、`Smoothie_Persimmon`、`Smoothie_Starfruit`、`Smoothie_Grape_Green`、`Smoothie_Grape_Purple`、`Smoothie_Coconut` |
| 椰奶下游 | `Cream_Coconut`、`Pina_Colada` |
| 酒/醋/药 | `Mash_Hops`、`Wine_Grape_Green`、`Wine_Grape_Purple`、`Vinegar_Grape`、`Med_Laxative`、`Med_Heal`、`Vodka`、`Leninade`、`Beer_Dark`、`Beer_Dragonblood` |
| 酱汁链 | `Sauce_Chili`、`Sauce_BBQ`、`Sauce_Hot`、`Sauce_Diabolo`、`Sauce_Diablo`、`Sauce_Cow_Level` |
| 无来源/世界生成饮 | `BAWLS`、`Holywater`、`Purple_Drink`、`Rotten_Drink`、`MilkSoy` |

### 第三批：源头物品不可获得的死冰沙（6 条）

`gt6ce:banana`、`gt6ce:ananas`、`gt6ce:gooseberry`、`gt6ce:lemon`、`gt6ce:pomegranate`、`gt6ce:strawberry` 在本端只有食物条目/标签，没有作物、种子、浆果丛或世界生成来源，因此对应果汁与冰沙都是死配方。

| 流体 | 注册名 | 瓶装物品 |
| --- | --- | --- |
| `Smoothie_Ananas` | `pineapplesmoothie` | `ananas_smoothie` |
| `Smoothie_Banana` | `bananasmoothie` | `banana_smoothie` |
| `Smoothie_Gooseberry` | `gooseberrysmoothie` | `gooseberry_smoothie` |
| `Smoothie_Lemon` | `lemonsmoothie` | `lemon_smoothie` |
| `Smoothie_Pomegranate` | `pomegranatesmoothie` | `pomegranate_smoothie` |
| `Smoothie_Strawberry` | `strawberrysmoothie` | `strawberry_smoothie` |

`Water_Geothermal` 不属于饮料闭包，作为锅炉/热交换/化学环境水保留。

## 附录B 保留的辐射行

| 食物 | 辐射值 |
| --- | ---: |
| `gt6ce:radaway` | -50 |
| `gt6ce:cure_all` | -999（重置哨兵，clamp 后为 0） |

`banana`、`banana_slice`、`banana_ice_cream` 与 `bananasmoothie`、`binnie.juicebanana`、`binnie.liqueurbanana`、`binnie.winebanana` 的辐射值已全部置 0 或移除；食物/饮料不再增加辐射。

## 附录C 数据规模

| 项目 | 变化 |
| --- | --- |
| `FoodStatisticRows` | 191 → 2 |
| `GTFoodItemsGen` | 251 行，删除统计列 |
| `CannedFoodCatalog` | 57 行，删除统计列 |
| `GTDrinksGen` | 199 → 131（删除 68 行） |
| `SandwichBottleFoods` | 29 行，删除统计列 |
| `GTBottlesGen` | 137 条不变 |
| `BottleDrinkFallback` | 65 条（13 条首批 + 46 条第二批 + 6 条第三批） |
| 营养伤害类型 | 5 删除，radiation 保留 |
| 营养死亡键 | 每语言 10 条删除，radiation 保留 |
| 营养配置键 | 2 删除 |
| 流体语言键 | 英文 137、中文 273 删除 |
| 流体贴图 | 136 个文件（68 组）删除 |
| Cure All | 创造页/EMI 恢复可见，`gt.misc` 增加 `36|2|4` 行 |
| 地牢流体 | 杯/桶/储罐替换为现有饮品或水，数组长度与 RNG 顺序不变 |
