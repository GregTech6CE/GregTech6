<div align="center">
  <img src="minecraft/src/main/resources/icon.png" width="128" alt="GregTech 6 Community Edition" />
  <h1>GregTech 6 Community Edition</h1>
  <p><strong>Bringing GregTech 6 to modern Minecraft.</strong></p>
  <p>
    <strong>English</strong> | <a href="README.zh-CN.md">简体中文</a> | <a href="https://www.curseforge.com/minecraft/mc-mods/gregtech-6-ce">CurseForge</a> | <a href="https://github.com/GregTech6CE/GregTech6/releases">Releases</a> | <a href="docs/changelog/v1.0.md">Changelog</a> | <a href="https://github.com/GregTech6CE/GregTech6/issues">Issues</a>
  </p>
  <p>
    <a href="https://www.curseforge.com/minecraft/mc-mods/gregtech-6-ce"><img src="https://cf.way2muchnoise.eu/1769962.svg?badge_style=for_the_badge" alt="CurseForge" /></a>
    <a href="https://github.com/GregTech6CE/GregTech6/releases"><img src="https://img.shields.io/github/v/release/GregTech6CE/GregTech6?style=for-the-badge&label=Release" alt="Latest Release" /></a>
    <img src="https://img.shields.io/badge/Minecraft-1.20.1%20Forge%20%7C%201.21.1%20NeoForge-3b82f6?style=for-the-badge" alt="Supported Minecraft Versions" />
    <a href="COPYING.LESSER"><img src="https://img.shields.io/badge/License-LGPL--3.0--or--later-22c55e?style=for-the-badge" alt="License" /></a>
  </p>
</div>

**GregTech 6 Community Edition (GT6CE)** is a community port and continuation of GregTech 6 for **Minecraft 1.20.1 (Forge)** and **Minecraft 1.21.1 (NeoForge)**.

> [!WARNING]
> GT6CE is still under active development. Updates before `v1.1` may change blocks, items, recipes, or world generation, so save compatibility across versions is not guaranteed yet. Back up your worlds and keep your previous JAR before updating. Once a world is saved on a newer build, it cannot be downgraded.

---

## Download & Installation

Download the matching JAR from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/gregtech-6-ce) or [GitHub Releases](https://github.com/GregTech6CE/GregTech6/releases), then place it in your instance's `mods` folder.

| Platform | Minecraft | Loader | Java |
| --- | --- | --- | --- |
| **Forge** | 1.20.1 | Forge 47.4.20+ | Java 17 |
| **NeoForge** | 1.21.1 | NeoForge 21.1.243+ | Java 21 |

---

## Progression

In GT6CE, production happens out in the workshop rather than behind abstract progress bars, evolving across distinct industrial ages:

- **Stone, Pottery, and Bronze**: Prospect surface rocks and twigs, fire Clay Crucibles over burning boxes, and cast bronze and pig iron into hand-carved `5×5` molds.
- **Steam and Mechanical Industry**: Drive early workshops with Steam Boilers, turbines, engines, axles, and gearboxes, feeding heat, rotation, and kinetic power straight into lathes, shredders, and presses.
- **Electrification, Chemistry, Optics, and Nuclear Power**: Expand into chemical processing, crystal growth, lasers, fission and fusion reactors, and quantum synthesis, linking machines, multiblocks, pipes, hoppers, and covers into an automated industrial base.

---

## What It Plays Like

- **Crucible Metallurgy**: Melt, mix, and cast metals driven by real Kelvin melting points, boiling points, and heat capacities. Start by firing a Clay Crucible over a burning box and pouring molten alloys through Crucible Faucets and Crucible Crossings into molds, then scale up to Smelting Crucibles and multiblock Large Crucibles.
- **Workshops Built Around Physical Energies**: Instead of climbing a single voltage ladder, each machine calls for the energy that fits its job, and converting between energies comes with real losses. Burn fuel to heat crucibles and Steam Boilers, run early lathes, shredders, and presses off turbines, axles, and gearboxes, and branch out into electricity, refrigeration, magnetism, lasers, and quantum energy as your factory matures.
- **Hands-On In-World Crafting**: Build a living workshop rather than clicking through menus. Carve `5×5` casting molds directly in the world with a chisel, hammer heated ingots on Stone, Bronze, or Steel Anvils (later automated with Automatic Hammers), read physical dial sensors, and scoop or feed materials right on the block.
- **Covers & Face-Level Control**: Every machine face doubles as a programmable port. Attach conveyors, pumps, item or fluid filters, selector panels, and redstone sensors, then configure routing, filtering, and redstone interlocks directly on the block face with wrenches, monkey wrenches, screwdrivers, and wire cutters.
- **Native Pipes, Hoppers, and Bulk Storage**: Wire up your factory with dedicated item pipes, fluid pipes, and power cables alongside regular hoppers, queue hoppers, and dust funnels. Pair them with drums, tanks, Mass Storage units, and multiblock Logistics Cores for a self-contained physical automation network.
- **Multiblock Industrial Facilities**: Grow from early Coke Ovens into Distillation Towers, Cryo Distillation Towers, Large Crucibles, Large Heat Exchangers, Nuclear Reactors, and Fusion Reactors to tie metallurgy, chemistry, and power generation together.
- **Geology, Underground Shelters, and Built-In Atlases**: Follow surface rocks, wood twigs, bedrock indicator flowers, and fluid spring grass to uncover stratified ore veins, pure rock bands, and bedrock deposits across dimensions, and explore procedural underground shelters stocked with loot crates and ingot piles. With JEI or EMI installed, you can browse material tool stats, horizontal ore processing routes, and worldgen layers right in game; with the optional **GuideME** mod installed, you can read the GregTech 6 Guidebook and interactive 3D multiblock guides (hold `G` on any controller; in multiplayer, both client and server must install it if used).

---

## Roadmap & Issues

- **Changelog**: [v1.0 Changelog](docs/changelog/v1.0.md)
- **Roadmap**: [GT6CE Roadmap](docs/roadmap/README.md) (Chinese)
- **Bug Reports & Suggestions**: Use the issue templates on our [Issue Tracker](https://github.com/GregTech6CE/GregTech6/issues).

---

## Development

Source builds, modpack customization, and Java Addon API documentation are maintained in Chinese:

- [Documentation Index](docs/README.md)
- [Getting Started](docs/development/getting-started.md)
- [Modpack & Scripting Guide](docs/modpack/README.md)
- [Java Addon API](docs/addon/README.md)

---

## Mod Compatibility

| Mod | 1.20.1 Forge | 1.21.1 NeoForge |
| --- | --- | --- |
| **JEI** | `15.59.0+` | `19.54.0+` |
| **EMI** | `1.1.0+` | `1.1.13+` |
| **Jade** | `11.0.3+` | `15.1.6+` |
| **GuideME** | `20.1.15+` | `21.1.22+` |
| **KubeJS** | `2001.6.5+` | `2101.7.2+` |
| **REMI** | `4.6.7+` | `4.0.0+` |

---

## Credits & License

- **Code**: Licensed under **LGPL-3.0-or-later** ([COPYING.LESSER](COPYING.LESSER), [COPYING](COPYING)).
- **Upstream & Assets**: Based on **GregTech 6** by **Gregorius Techneticies** and its community. Default upstream assets are CC0-1.0 unless noted otherwise, and GregTech logos and derivatives are CC BY-NC 4.0. See [NOTICE](NOTICE) for details.
