# 跨版本 NBT 与 DFU 读取垫片

本项目不保证 `1.20.1 → 1.21.1` 跨版本存档升级；以下既有读取逻辑仅作为历史垫片纳管，不构成跨版本存档承诺。

### 物品/流体/储罐 DFU 与旧键读取入口

- 范围：`NbtCompat.readItem` / `readFluid` / `readTank`（`gregtech.bridge.stack`）
- 内容：1.21.1 侧手动调用 DFU `3465` 升级物品栈、读取旧 `FluidName`/`Amount`/`Tag` 与嵌套 `Fluid` 槽。
- 意见：最多兼容至 `v1.1`。同文件中的 `computeSavedData` 属于平台 API 差异，非旧存档垫片。下方两节为代表性调用方，全仓另有数十处方块实体与物品读取逻辑直接调用 `NbtCompat.readItem`。

### 物品容器 `Items` 列表兼容读取

- 范围：`HandlerNbt.load`、`GTItemStackHandler.loadNbt`
- 内容：逐行经 `NbtCompat.readItem` 读取容器 `Items` 列表。
- 意见：最多兼容至 `v1.1`。随 `NbtCompat.readItem` 一并清理。

### 旧覆盖板物品 NBT 读取

- 范围：`CoverStore`、`ComponentCoverStorage`
- 内容：读档时经 `NbtCompat.readItem` 兼容旧 `1.20` 风格覆盖板物品 NBT。
- 意见：最多兼容至 `v1.1`。随 `NbtCompat.readItem` 一并清理。
