---
navigation:
  title: "避雷针电力输出口"
  icon: "gt6ce:lightning_rod_electric_output"
  parent: "multiblocks/index.md"
  position: 450
item_ids:
  - gt6ce:lightning_rod_electric_output
---

# 避雷针电力输出口

竖直 **3×5×3** 基座配可向上延伸的中央避雷针柱，捕获雷击并从主方块向下输出 **32,768 EU** 能量包（16 A）。

<gt6ce:MultiblockScene id="gt6ce:lightning_rod_electric_output" />

## 搭建与端口

- **基座（`y = 0..4`）：** 交替堆叠实心 3×3 的钨壁板（`y = 0, 2, 4`，共 **26** 块）与大型铌钛合金线圈（`y = 1, 3`，共 **18** 个）。
- **主方块：** 位于底层正中央（`y = 0`），向下输出 **EU**。
- **可重复延伸杆柱（`y = 5+`）：** 在顶层正中央向上堆叠 1×1 的避雷针。该段在结构校验中为**可重复节**（最少 0 节，向上无固定上限），3D 预览仅展示 **1** 节示例。
- **高度与间距：** 避雷针顶端需达到 **Y ≥ 100** 且露天；杆柱长度 **100 格** 时效率最高；**256 格** 内存在其他避雷针会降低效率。
