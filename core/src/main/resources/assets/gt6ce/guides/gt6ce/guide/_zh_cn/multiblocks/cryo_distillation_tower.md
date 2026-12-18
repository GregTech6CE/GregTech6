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

**3×9×3** 低温分馏塔（`y = -1` 至 `7`），结构与[蒸馏塔核心](distillation_tower.md)相同，使用低温能 **CU** 驱动（输入范围 1–1,024 CU/t，额定 512 CU/t）。

<gt6ce:MultiblockScene id="gt6ce:cryo_distillation_main" />

## 搭建与端口

- **底座层（`y = -1`）：** 3×3 共 **9** 块热吸收装置（同样可输入 **CU** 低温能）。
- **塔体（`y = 0..7`）：** 实心 3×8×3 共 **71** 块蒸馏塔壁与 1 个主方块。
- **主方块：** 位于塔体前方底层中央（`y = 0`），正面朝外。
- **输入：** 仅塔体底层（`y = 0`）接收原料。
- **输出：** 各馏分流体从背面 `y = 1..7` 中央输出口自动排出；固体产物从背面 `y = 0` 中央输出口排出。
