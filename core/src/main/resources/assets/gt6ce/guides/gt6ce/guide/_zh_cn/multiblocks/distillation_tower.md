---
navigation:
  title: "蒸馏塔核心"
  icon: "gt6ce:distillation_tower_main"
  parent: "multiblocks/index.md"
  position: 210
item_ids:
  - gt6ce:distillation_tower_main
---

# 蒸馏塔核心

**3×9×3** 高塔分馏结构，使用热能 **HU** 驱动（输入范围 1–1,024 HU/t，额定 512 HU/t）。

<gt6ce:MultiblockScene id="gt6ce:distillation_tower_main" />

## 搭建与端口

- **底座层：** 塔体正下方 3×3 共 **9** 块热吸收装置（热能输入）。
- **塔体：** 实心 3×8×3 共 **71** 块蒸馏塔壁与 1 个主方块，直接架设在热吸收装置底座之上。
- **主方块：** 位于塔体底层前方中央（紧贴热吸收装置底座上方），正面朝外。
- **输入：** 仅塔体底层（主方块所在层）接收物品与流体原料。
- **输出：** 各馏分流体从上方 7 层塔体背面中央的输出口自动排出；固体产物从塔体底层背面中央的输出口排出。
