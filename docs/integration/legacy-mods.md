# 1.7.10 历史兼容模组归类

原版 GT6（1.7.10）曾对百余个外部模组声明常量、材料或兼容代码。为明确“哪些模组现代仍活跃可交由附属对接、哪些已停更断层不再兼容”，本页将历史外部模组按现代生态状态与兼容方向归类；现行主模组已有代码联动者见[现行运行期兼容与联动台账](runtime-compat.md)，具体材料去留见[外部模组材料归属与内化保留策略](material-ownership.md)。

## 一、现代仍活跃（含直系社区延续）——仅限附属承接

以下内容模组在 1.20.1 / 1.21.1 至少一端仍活跃（含官方版或直系社区重制），但主模组不再接入其玩法联动或专属材料；如有联动需求，统一由外部附属（通用兼容附属或对应模组的专项附属）实现：

- **工业与科技**：Thermal 系列（Thermal Expansion / Foundation）、Railcraft（Reborn）、Ender IO、PneumaticCraft: Repressurized、Big Reactors（Extreme Reactors）、Actually Additions、Draconic Evolution、Avaritia、Galacticraft。
- **农业、群系与锻造**：Forestry（CE，养蜂在主模组计划移除）、Binnie's Mods（CE）、Tinkers' Construct、TerraFirmaCraft、Biomes O' Plenty。
- **外部维度**：The Aether、Tropicraft（外部维度世界生成与传送门统一归附属层）。

## 二、现代仍活跃但无主模组兼容必要

以下模组虽在现代版本仍有更新或续作，但原版 GT6 的接入方式已被现代原版/加载器标准能力替代，或与 GT6CE 玩法定位冲突，主模组不接入：

- **标准能力已覆盖**：Storage Drawers、Translocator、Carbon Config、Mantle、Warp Book、Hardcore Questing Mode、Mineralogy。
- **定位冲突或边缘玩法**：ProjectE（EMC 与工业平衡冲突）、Mystical Agriculture（资源种植）、Blue Power、Open Modular Turrets、Cooking for Blockheads / Growthcraft（食物体系已规划迁出）、Lycanites Mobs / Exotic Birds / ChocoCraft / Grimoire of Gaia / DivineRPG / Fossils and Archeology（生物掉落与饰品识别，现代无需硬编码兼容）。

## 三、1.7.10 / 老版本停更或断层——停止兼容

以下模组止步于 1.7.10 / 1.12.2 / 1.16.5，或现代仅存不同体系的精神续作/重构，主模组不再提供任何运行期联动、ASM/Mixin 或专属材料注册：

- **已有现实或内化材料保留在本体（仅停止模组兼容，不删除已内化材料）**：IndustrialCraft 2、RedPower 2、Thaumcraft、Metallurgy、Matter Overdrive、Netherlicious、HBM's Nuclear Tech Mod、RotaryCraft、ReactorCraft、BuildCraft、Factorization、PFAA Geologica、Underground Biomes、Et Futurum、Netherite Plus、IHL、Mariculture、Steamcraft 2、Salty Mod、MineFactory Reloaded、Ars Magica 2、The Erebus、Hardcore Ender Expansion、Galaxy Space、Advanced Rocketry、GregTech 5 Unofficial。
- **无本体内化材料且已随停注清理**：The Betweenlands、Alfheim、HEXCraft、ChromatiCraft、AbyssalCraft、CandyCraft、Falling Meteors、Magic Bees、Random Things、Advanced Solar Panels、DartCraft、Equivalent Exchange 2、Extra Utilities、Forge Microblocks、Treecapitator、Forbidden Magic、Witchery、Techguns、OpenComputers、OpenBlocks、QwerTech、NEI、Waila、CraftGuide、Baubles、AppleCore、Hunger Overhaul、Chisel、Carpenter's Blocks、BiblioCraft、Enhanced Biomes、ExtrabiomesXL、Highlands、DragonAPI 等其余 1.7.10 历史模组与前置库。
- **仅余待复核或拟移除材料残留**：Extra Planets（4 种彩钻待 RFC 复核、`TitanRock` 拟移除，详见[外部模组材料归属与内化保留策略](material-ownership.md)）。
