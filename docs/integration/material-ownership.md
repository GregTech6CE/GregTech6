# 外部模组材料归属与内化保留策略

原版 GT6（1.7.10）习惯将大量外部模组的专属材料直接注册进主模组；经 [#626](https://github.com/GregTech6CE/GregTech6/issues/626) 停注 32 种无独立玩法消费的遗留跨模组材料、[#675](https://github.com/GregTech6CE/GregTech6/pull/675) 统一海晶石系列及 [#502](https://github.com/GregTech6CE/GregTech6/issues/502) 停注 `Craponite`/`Celestine` 后，GT6CE 当前 714 个内置材料 JSON 中仍有 176 个带有外部来源标注（覆盖 42 个来源），主体为现实工业材料、深度内化白名单、待迁出的食物材料以及另案讨论组。本文件界定哪些外部来源材料**必须留在主模组**、哪些应**迁入外部附属或待 RFC 复核**，作为持续治理外部材料边界的直接依据。

## 归属原则

1. **禁止主模组新增外部专属材料**：外部模组专属材料统一由外部附属（例如通用兼容附属或对应模组的专项附属）经公共 Addon Material API 注册，不再写入主模组内置目录。
2. **现实材料与深度内化材料保留在本体**：材料是否保留取决于其本身是否属于现实世界/原版通用体系，或是否已在 GT6/GT6CE 本体形成稳定的生存来源与消费闭环，而**不取决于原起源模组在现代是否仍在更新**。
3. **移除既有跨模组材料必须走 RFC**：批量停注本体现存的跨模组材料前须通过 RFC 社区评审，并逐项核查六类来源（石头矿脉、小型/贫瘠矿、矿层/矿坑、基岩矿、战利品/结构、副产/化学合成）及本体消费端，防止误删玩法链材料。

## 一、保留：现实与通用材料

原版 GT6 `MT.java` 中为许多现实元素、矿物、常规合金与化学品标注了外部模组来源，仅表示“该模组中也常见此矿词”，并非某模组的私有幻想设定。以下类别统一留在本体（已于 `docs/decisions/parity/material-removal.md` 主动停注的少数条目维持现状，不回滚）：

- **常见工业金属与合金**：`Invar`（殷钢）、`Electrum`（琥珀金）、`Bronze`、`Steel`、`Brass`、`Constantan`、`TinAlloy`、`DamascusSteel`、`CastIron`、`Duralumin`、`TitaniumIridium`、`Germanium`、`Indium`、`TungstenCarbide`、`WroughtIron`、`Bismuth`、`RoseGold`、`SterlingSilver`、`Aluminium`、`Cobalt`、`AluminiumBrass` 等。
- **燃料、化工与常见矿物/宝石**：`CoalCoke`、`Creosote`、`WoodTreated`、`Oil`、`Fuel`、`Sulfur`、`Potassium`、`PotassiumNitrate`、`SulfuricAcid`、`AquaRegia`、`SodiumHydroxide`、`SodiumHydrogencarbonate`、`Rubber`、`Plastic`、`Apatite`、`Ashes`、`Peat`、`Fluorite`、`Lubricant`、`Zircon`、`Azurite`、`Amber`、`Cinnabar`、`Mercury`、`BlueTopaz`、`Jade`、`Sphalerite`、`Lignite`、`Blueschist`、`Greenschist`、`Bentonite`、`Kaolinite`、`Palygorskite`、HBM 来源的 13 种现实元素/矿物/聚合物（`Asbestos`、`Niobium`、`Tantalum`、`PVC` 等）以及 GT5U 来源的 `HSSE`/`HSSG`/`HSSS`/`PlatinumGroupSludge`。
- **已被现代原版吸收的材料**：Et Futurum / Netherite Plus 标注的 `Netherite`、`AncientDebris`、`Andesite`、`Diorite`、`Deepslate`、`Basalt` 等。海晶石系列按[原版碎片与砂粒](../decisions/material-system/item-composition.md#原版海晶石系列)建模，不保留独立暗海晶石材料。

## 二、保留：GT6 深度内化材料白名单

以下材料虽起源于外部模组原创设定，但已深度内化为 GT6/GT6CE 本体科技树、能源、电路、冶金或矿产链的一环；**后续材料清理 RFC 默认保留以下全部条目，不得顺手移除**：

### 电路、红石与导线体系（RedPower 2 / Project Red / Ender IO）

- `RedAlloy`、`BlueAlloy`、`Nikolite`、`NikolineAlloy`、`ElectrotineAlloy`、`RedstoneAlloy`、`EnderiumBase`。

### 热力合金与元素（Thermal Expansion）

- `Signalum`、`Lumium`、`Enderium`、`Blizz`、`Blitz`、`Basalz`。

### 神秘金属（Thaumcraft）

- `Thaumium`（广泛用于本体熔炉、便携容器与工具体系）。

### 传统能源与建材（IndustrialCraft 2）

- `EnergiumRed`、`EnergiumCyan`、`ConstructionFoam`、`HydratedCoal`。

### 应用能源石英体系（Applied Energistics 2）

- `CertusQuartz`、`ChargedCertusQuartz`、`Fluix`、`SkyStone`（若部分条目无本体矿石来源，仅按形态移除无效矿石形态，材料身份本身保留）。

### 群峦冶金合金（TerraFirmaCraft）

- `BlackSteel`、`BlueSteel`、`RedSteel`、`BismuthBronze`、`BlackBronze`。

### 下界基岩矿、末地副产与时代/特化工具材料

- `Firestone`（Railcraft，下界基岩矿来源）、`Efrine`（Netherlicious，下界基岩矿来源）、`Soularium`（Ender IO，纯原版灵魂沙与金低温坩埚合成，承担早期下界高效率时运 II / 抢夺 II 工具合金生态位）、`Tritanium` 与 `TritaniumElemental`（Matter Overdrive，末地硅岩矿副产链）、`Adamantine`（Metallurgy，科技时代材料与基岩粉磁选来源）。

## 三、待迁入附属或另案复核材料

以下现存外部来源虚构/挂接材料暂未于 [#626](https://github.com/GregTech6CE/GregTech6/issues/626) 移除，分别交由独立专题讨论或食物系统迁出处理：

### Twilight Forest 深度挂靠金属 B 组（4 项，见 [#624](https://github.com/GregTech6CE/GregTech6/issues/624)）

- `Ironwood`、`Knightmetal`、`FierySteel`、`Steeleaf`（本体绑定了蒸汽机、汽轮机、冶炼炉、储物桶与遗迹结构，另伴随 `fieryblood`/`fierytears` 流体，单独专题讨论去留与替代方案）。

### Nikolite 家族（另案复核，见 [#623](https://github.com/GregTech6CE/GregTech6/issues/623)）

- `Nikolite`、`BlueAlloy`、`ElectrotineAlloy`、`NikolineAlloy`、`EnergiumCyan`（虽列于上方传统电路白名单，但因上游零生存来源问题在 `#623` 单独讨论去留或补源方案）。

### 食物与农业体系（随 `v1.1` 食物系统迁出统一复核）

- `Cheese`（Galacticraft）、`Chocolate`、`Cinnamon`、`Cinnamonwood`、`OliveOil`、`Rye`（HarvestCraft）、`Hazelnut`（Binnie's Mods）。

## 四、已停注历史材料

- 已执行的跨模组材料停注（含 [#626](https://github.com/GregTech6CE/GregTech6/issues/626) 停注的 32 种遗留跨模组材料：Botania 13 项、Twilight Forest A 组 4 项含 `Carminite`、Thaumcraft `Greatwood`/`Silverwood`、HarvestCraft `WaxPlant`、Extra Planets 4 种彩钻、Avaritia `CosmicNeutronium`/`CrystalMatrix`、Big Reactors `Cyanite`、Tinkers' Construct `Alumite`、Galacticraft `MarsSand`、Ender IO 非白名单 3 项，以及此前停注的 Metallurgy 28 项、The Betweenlands 13 项、Thaumcraft 碎片、Alfheim、The Aether、Ars Magica、Big Reactors 燃料、HEXCraft `Hexorium*`、Actually Additions 晶体、Draconic Evolution、太空类岩层含 `TitanRock` 等）继续维持停注，完整清单维护于 `docs/decisions/parity/material-removal.md`。
