<div align="center">
  <img src="minecraft/src/main/resources/icon.png" width="128" alt="GregTech 6 Community Edition" />
  <h1>GregTech 6 Community Edition</h1>
  <p><strong>面向现代 Minecraft 的 GregTech 6 社区移植与演进项目</strong></p>
  <p>
    <a href="README.md">English</a> | <strong>简体中文</strong> | <a href="https://www.curseforge.com/minecraft/mc-mods/gregtech-6-ce">CurseForge</a> | <a href="https://github.com/GregTech6CE/GregTech6/releases">版本下载</a> | <a href="docs/changelog/v1.0.zh-CN.md">更新日志</a> | <a href="https://github.com/GregTech6CE/GregTech6/issues">问题反馈</a>
  </p>
  <p>
    <a href="https://www.curseforge.com/minecraft/mc-mods/gregtech-6-ce"><img src="https://cf.way2muchnoise.eu/1769962.svg?badge_style=for_the_badge" alt="CurseForge" /></a>
    <a href="https://github.com/GregTech6CE/GregTech6/releases"><img src="https://img.shields.io/github/v/release/GregTech6CE/GregTech6?style=for-the-badge&label=Release" alt="最新版本" /></a>
    <img src="https://img.shields.io/badge/Minecraft-1.20.1%20Forge%20%7C%201.21.1%20NeoForge-3b82f6?style=for-the-badge" alt="支持版本" />
    <a href="COPYING.LESSER"><img src="https://img.shields.io/badge/License-LGPL--3.0--or--later-22c55e?style=for-the-badge" alt="许可证" /></a>
  </p>
</div>

**GregTech 6 Community Edition（GT6CE）** 是面向 **Minecraft 1.20.1（Forge）** 与 **Minecraft 1.21.1（NeoForge）** 的 GregTech 6 社区移植与演进项目。

> [!WARNING]
> GT6CE 目前仍在持续迭代。在 `v1.1` 之前，版本更新可能会改动方块、物品、配方或世界生成，暂不保证跨版本存档兼容。更新前请先备份存档并保留旧版模组文件，一旦用新版本打开并保存了世界，就无法再退回旧版本。

---

## 下载与安装

前往 [CurseForge](https://www.curseforge.com/minecraft/mc-mods/gregtech-6-ce) 或 [GitHub Releases](https://github.com/GregTech6CE/GregTech6/releases) 下载对应平台的发行 JAR，放入游戏实例的 `mods` 目录即可。

| 平台 | Minecraft | 加载器要求 | Java |
| --- | --- | --- | --- |
| **Forge** | 1.20.1 | Forge 47.4.20+ | Java 17 |
| **NeoForge** | 1.21.1 | NeoForge 21.1.243+ | Java 21 |

---

## 科技历程

在 GT6CE 中，工业生产不是坐在菜单里盯进度条，而是一步步搭起真实运转的工业时代：

- **火与陶冶时代**：根据地表散落的石块勘探矿脉，烧制粘土坩埚，在手雕 `5×5` 模具中浇铸青铜与生铁，在砧上锻打出最初的工具与零件。
- **蒸汽与钢铁机械时代**：用蒸汽锅炉、涡轮、引擎、轴和齿轮箱把热能、旋转与动能直接送进机械工坊，让车床、研磨机与压力成型机协同运转。
- **电气化、化工、光学与核能时代**：进一步迈向电化学、石油化工、激光加工、裂变与聚变反应堆以及量子合成，用管道、线缆、料斗、覆盖板与大型多方块搭起环环相扣的自动化工业基地。

---

## 游玩体验

- **坩埚冶金系统**：金属的熔化、合金配比与浇铸都遵循真实的开尔文熔点、沸点与比热容。前期在燃烧室上架起粘土坩埚，赶在金属液凝固前通过坩埚浇铸口和浇铸道注入模具成型，中后期再扩展到高阶熔炼坩埚与多方块大型坩埚。
- **多能量协同工坊**：这里没有一路换壳升电压的单一套娃，跨能源转换还伴随着实打实的损耗，驱动你按设备特性就地搭配能源。前期烧燃料给坩埚供热并驱动蒸汽锅炉，经涡轮、轴和齿轮箱把旋转与动能直接传给车床、研磨机与压力成型机，随着工厂扩张再逐步引入电能、低温、磁力、光能与量子能。
- **世界内实体交互**：把工业做成看得见摸得着的车间，而不是堆在菜单里的进度条。亲手用凿子把 `5×5` 模具刻出零件外形，把烧热的金属锭放到石头砧、青铜砧或钢砧上敲打成型（后期可接入自动锻造锤），装上带物理指针的传感器表盘，直接对着方块完成投料、舀取与调试。
- **覆盖板与表面控制**：机器的六个面都可以按需扩展。在任意侧面贴上输送机模块、电动泵、物品或液体过滤器、选择面板与红石传感器，拿起扳手、活动扳手、螺丝刀与剪线钳就能直接在表面调好分流、筛选和红石联锁，免去在层层菜单里反复翻找。
- **原生物流、管网与存储**：用物品管道、流体管道与能量线缆串联整座车间，搭配普通料斗、队列料斗、筛粉漏斗、储罐、储物桶、量子存储器以及多方块物流核心，纯靠本体即可搭出完整自洽的物理自动化产线。
- **多方块工业设施**：从早期的焦炉起步，逐步建造蒸馏塔、低温蒸馏塔、大型坩埚、大型热交换器、核反应堆与聚变反应堆，把冶金、化工与能源生产连成成规模的工业基地。
- **地质勘探、地下避难所与内置图鉴**：循着地表散落的石块、木棍、基岩矿指示花与液体泉指示草方块追查跨维度矿脉、纯岩带与基岩矿藏，还能在地底探索由多种功能房间组成的地下避难所，收获战利品板条箱与金属锭堆。搭配 JEI 或 EMI 时，可在游戏内直接查阅材料图鉴、横向矿物处理路线与岩层矿脉；安装可选模组 **GuideME** 后，可阅读格雷科技 6 引导手册与交互式 3D 多方块指南（对任意多方块主控方块长按 `G` 直达；联机时若安装需客户端与服务端同时安装）。

---

## 路线图与问题反馈

- **更新日志**：[v1.0 更新日志](docs/changelog/v1.0.zh-CN.md)
- **开发路线图**：[整体路线图](docs/roadmap/README.md)
- **缺陷反馈与建议**：请前往 [GitHub Issues](https://github.com/GregTech6CE/GregTech6/issues) 按模板提交。

---

## 开发

源码构建、整合包魔改与 Java 附属开发请直接查阅项目文档：

- [开发文档总入口](docs/README.md)
- [开发上手](docs/development/getting-started.md)
- [整合包与脚本扩展](docs/modpack/README.md)
- [Java 附属开发](docs/addon/README.md)

---

## 兼容模组

| 模组 | 1.20.1 Forge | 1.21.1 NeoForge |
| --- | --- | --- |
| **JEI** | `15.59.0+` | `19.54.0+` |
| **EMI** | `1.1.0+` | `1.1.13+` |
| **Jade** | `11.0.3+` | `15.1.6+` |
| **GuideME** | `20.1.15+` | `21.1.22+` |
| **KubeJS** | `2001.6.5+` | `2101.7.2+` |
| **REMI** | `4.6.7+` | `4.0.0+` |

---

## 致谢与许可证

- **代码许可**：采用 **LGPL-3.0-or-later** 许可协议（详见 [COPYING.LESSER](COPYING.LESSER)、[COPYING](COPYING)）。
- **上游与美术致谢**：基于 **Gregorius Techneticies** 及原版 **GregTech 6** 社区的工作构建。原版 GT6 默认美术资产除另有说明外均采用 CC0-1.0，GregTech 标志及其衍生物采用 CC BY-NC 4.0，完整声明见 [NOTICE](NOTICE)。
