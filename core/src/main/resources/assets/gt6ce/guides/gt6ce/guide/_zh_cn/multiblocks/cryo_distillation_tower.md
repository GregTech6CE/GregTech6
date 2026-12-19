---
navigation:
  title: "低温蒸馏塔核心"
  icon: "gt6ce:cryo_distillation_main"
  parent: "multiblocks/index.md"
  position: 220
item_ids:
  - gt6ce:cryo_distillation_main
---

# 低温蒸馏塔核心

**3×9×3** 低温分馏塔，结构与[蒸馏塔核心](distillation_tower.md)相同，仅使用低温能 **CU** 驱动（输入范围 1–1,024 CU/t，额定 512 CU/t；不接收热能）。

<gt6ce:MultiblockScene id="gt6ce:cryo_distillation_main" />

## 搭建

- **底座层：** 塔体正下方 3×3 共 **9** 块热吸收装置。
- **塔体：** 直接架设在热吸收装置底座之上的实心 3×8×3，共 **71** 块蒸馏塔壁（除去主方块）。
- **主方块：** 位于塔体底层前方中央，紧贴热吸收装置底座上方，正面朝外。

## 输入输出端口

- **低温能输入：** 底座层 9 块热吸收装置仅接收 **CU** 低温能（不接收热能）。
- **输入：** 仅塔体底层（主方块所在层）接收原料。
- **固体输出：** 从塔体底层背面中央的输出口自动排出。
- **流体输出：** 各馏分流体从上方 7 层塔体背面中央的输出口自动排出。
