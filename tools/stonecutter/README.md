# stonecutter

对共享输入中的 Stonecutter `//?` 条件块做闭环解析、二维归因分类、波次切片与硬违规检查。

## 定位与边界

- **只读本地工具**：纯 Python 3.10+ 标准库实现（UTF-8），不修改源码，不调用 Gradle。
- **不接入 CI 工作流**：按需在本地运行（不修改 `.github/workflows/build.yml`）。
- **无数值棘轮、无手工豁免清单**：不设块数上限阈值，也不维护人工 `isolation_manifest.json`；每条硬违规都基于客观、可机械复核的结构或语法不变量。
- **目录布局**：
  - `audit_stonecutter_matrix.py`：静态扫描与硬违规检查入口脚本。
  - `test/`：扫描器单元测试目录（`test/test_audit_stonecutter_matrix.py`，当前包含 `21` 项单元测试）。

## 依赖

Python 3.10 或更新版本，仅使用标准库（UTF-8）。

## 输入

- **活动 Stonecutter 共享源码**：`minecraft/src/bridge/java`（目录不存在或为空时安全跳过）、`api/minecraft/src`。
- **禁入 `//?` 共享业务源码**（`SHARED_MAIN_ROOTS`，执行 `SHARED_MAIN_SC` 0-`//?` 检查，同时保留 `SHARED_PLATFORM_REF`、`IMPORT_AFTER_CLASS_JAVADOC`、`MALFORMED_UUID`、`COMPAT_RAW_STACK_NBT` 与 `INVALIDATE_CAPS_WITHOUT_REVIVE` 5 项非 `//?` 静态不变量检查）：`minecraft/src/main/java`。
- **禁入 `//?` 节点源码**（用于 `VERSION_NODE_SC`、`MALFORMED_UUID` 与 `1.20.1-forge` 能力生命周期检查）：`minecraft/versions/1.20.1-forge/src/main/java`、`minecraft/versions/1.21.1-neoforge/src/main/java`（及 `minecraft/versions/*/src/main/java` 下新增版本节点；注：本脚本仅扫描节点 `src/main/java`，当前共 `130` 文件，而 Gradle 任务 `checkBridgeBoundaries` 同时覆盖节点 `src/test/java`，当前共 `135` 文件）。
- **禁入 `//?` 纯领域源码**（用于 `PURE_CORE_SC` 检查）：`core/src/main/java`、`api/common/src/main/java`。

## 二维归因矩阵

每个 `//?` 条件块沿两个正交维度归因：

- **Origin（差异来源）**：`MC_VERSION` | `LOADER` | `SELF_DEFECT` | `COMPAT`
- **Disposition（处置去向）**：`BASE_CLASS` | `REMOVE` | `FACADE` | `FOLLOW_BODY` | `FLOOR_KEEP`

其中 `FLOOR_KEEP` 对应 [方案 A 永久地板](../../docs/architecture/stonecutter/design.md#方案-a-永久地板)：Capability API、纯 Loader 1:1 顶部 `import`（由 `FLOOR_LOADER_TYPE_RE` 精确限定为 `fluids.{FluidStack,FluidType,FluidUtil,FluidTank,capability.{IFluidHandler,IFluidHandlerItem,templates.FluidTank,*},*}`、`items.{IItemHandler,IItemHandlerModifiable,ItemStackHandler,ItemHandlerHelper,SlotItemHandler,wrapper.{InvWrapper,RangedWrapper},*}`、`energy.{IEnergyStorage,EnergyStorage,*}` 与 `capabilities.*` / `common.capabilities.*` / `common.util.LazyOptional`），以及 `compat/`、`mixin/`、自定义配方序列化器/成分与旧存档迁移；与 `Actionable Backlog` 分离统计，避免把永久边界计入待清理负债。

## 硬违规与确定性反模式清单

执行 `--check-hard-violations` 时，出现以下任意一项即返回非 0 退出码：

| 违规类型 | 类别 | 检测规则与边界 |
| --- | --- | --- |
| `UNCLOSED_MARKER` | 闭环结构 | 存在未闭合的 `//? if ... {` 栈或孤立的 `//?}` / `//?} else {` 标记 |
| `SHARED_PLATFORM_REF` | 分层边界 | 共享输入（含 `minecraft/src/main/java`、`minecraft/src/bridge/java` 与 `api/minecraft/src`）中引用 `gregtech.platform.forge` 或 `gregtech.platform.neoforge` |
| `SHARED_MAIN_SC` | 分层边界 | 共享业务源码（`minecraft/src/main/java`）中出现任意 `//?` Stonecutter 标记（忽略字符串、文本块与普通注释中的正文引用） |
| `VERSION_NODE_SC` | 分层边界 | 版本节点源码（`minecraft/versions/*/src/main/java`）中出现任意 `//?` Stonecutter 标记（忽略字符串、文本块与普通注释中的正文引用） |
| `PURE_CORE_SC` | 分层边界 | 纯领域源码（`core/src/main/java` 或 `api/common/src/main/java`）中出现任意 `//?` Stonecutter 标记（忽略字符串、文本块与普通注释中的正文引用） |
| `EMPTY_BLOCK` | 死分支 | `//?` 块两侧均无有效代码行（全空或纯注释） |
| `IDENTICAL_BRANCH` | 死分支 | 双侧 `//? ... else` 块规范化空白后代码完全一致 |
| `SPLIT_DUPLICATE` | 死分支 | 同文件内两个单侧条件块包含完全相同的重复正文 |
| `EMPTY_ELSE_BRANCH` | 反模式 | 带 `else` 的 `//?` 块恰好有一侧无代码行（应改写为单侧 `//? if >=1.21.1 {` 或 `//? if <1.21.1 {`） |
| `UNBALANCED_BRACE_BRANCH` | 反模式 | 剔除注释、字符串/字符字面量与 Stonecutter 包裹符后，分支两侧 `{`/`}` 净增量不相等（对称非零增量如方法头分叉仅作信息项 `symmetric_brace_split_blocks` 统计，不判硬违规） |
| `IMPORT_AFTER_CLASS_JAVADOC` | 反模式 | 在任一目标版本展开视图中，位于 `package` 之后的类 Javadoc 后又出现 `import` 语句（忽略 `package-info.java`、文件头版权注释与多行文本块） |
| `MALFORMED_UUID` | 反模式 | 共享层或节点层中 `UUID.fromString("...")` 字面量长度不为 36 或不符合标准十六进制 UUID 格式（忽略动态变量参数与注释） |
| `COMPAT_RAW_STACK_NBT` | 反模式 | `minecraft/src/main/java/gregtech/compat/` 或 `minecraft/src/bridge/java/gregtech/compat/` 中绕过 `NbtCompat` 直接调用 `ItemStack.of(...)`、`FluidStack.loadFluidStackFromNBT(...)`、`.save(new CompoundTag...)` 或 `.writeToNBT(...)` |
| `INVALIDATE_CAPS_WITHOUT_REVIVE` | 反模式 | 共享层或 `1.20.1-forge` 中覆写 `void invalidateCaps()` 却未实现 `void reviveCaps()` 的 `BlockEntity`（排除非 `BlockEntity` 辅助类，以及在 `invalidateCaps()` 中清空全部 `LazyOptional` 引用/映射并在 `getCapability()` 中通过 `LazyOptional.of(...)` 按需重建或纯委托子对象的安全实现） |

## 命令

在仓库根目录执行：

```bash
# 全量闭环校验、二维交叉矩阵、Wave 汇总与硬违规列表
python -I tools/stonecutter/audit_stonecutter_matrix.py .

# 按波次导出文件清单与块数（Wave 1a/1b/1c、Wave 2a/2b/2c、Wave 3、Wave 4、Floor）
python -I tools/stonecutter/audit_stonecutter_matrix.py . --wave "Wave 1a"

# 仅列出硬违规项
python -I tools/stonecutter/audit_stonecutter_matrix.py . --violations

# 导出完整结构化 JSON（写入工作区外或临时 work/ 目录，不纳入 git）
python -I tools/stonecutter/audit_stonecutter_matrix.py . --json ../work/stonecutter-audit/matrix.json

# 本地门禁检查：0 硬违规返回 0，存在任意硬违规或未闭合标记返回非 0 退出码
python -I tools/stonecutter/audit_stonecutter_matrix.py . --check-hard-violations

# 运行扫描器单元测试
python -I -m unittest discover -s tools/stonecutter/test -p "test_*.py" -v
```

配合代码与文档改动时的常规本地验证：

```bash
./gradlew checkFormat checkCorePurity checkBridgeBoundaries compileBothPlatforms --console=plain
python -I tools/validation/route.py check
```

## 输出

- **闭环统计**：扫描文件数、含 `//?` 文件数、总块数（双侧 / 单侧 / 双空）、嵌套块数、对称括号分裂数（信息项）、未闭合栈与孤立标记（必须为 0）。
- **源码根分层统计**：在文本汇总（`Source Root Breakdown`）与 JSON 报告（`layers`、`forbidden_roots` 及每条块的 `layer` 字段）中分别统计活动 Stonecutter 源根（`minecraft/src/bridge`、`api/minecraft/src`）的文件数、含 `//?` 文件数、块数与待清理/地板数量，并汇总 5 个禁入 `//?` 根目录（`minecraft/src/main/java`、`1.20.1-forge`、`1.21.1-neoforge`、`core/src/main/java`、`api/common/src/main/java`）的扫描文件数与违规数（目录为空或缺失时计 0）。
- **二维矩阵**：按 `origin` × `disposition` 统计，并分离 `Actionable Backlog` 与 `FLOOR_KEEP`。
- **Wave 汇总与切片**：按 `Wave 1a`–`Wave 4` 与 `Floor` 输出文件数、块数及排序文件清单（JSON 同时包含 Wave 1a `BlockEntity` 父类分布与节点子类检查）。
- **硬违规**：按上表 14 条规则输出文件、行号、类型与摘要；无违规时输出空列表。

## 当前扫描基线（Stage 5）

以 `python -I tools/stonecutter/audit_stonecutter_matrix.py . --check-hard-violations` 实测为准（能量/物品/流体传输隔离完成、`SmeltingCrucibleBlock#getDrops` 双端统一、`minecraft/src/main/java` 归零并物理脱离 Stonecutter 预处理，且 `src/bridge` 收口 41 个共享门面与桥接适配器 + 28 个共享薄基类 + 3 个高频能力接口 + 4 个单一职责根类桥接 Mixin 完成后）：

| 活动 Stonecutter 源根 | Java 文件 | 含 `//?` 文件 | `//?` 总块数 | Actionable | Floor |
| --- | ---: | ---: | ---: | ---: | ---: |
| `minecraft/src/bridge` | 76 | 72 | 228 | 193 | 35 |
| `api/minecraft/src` | 24 | 3 | 3 | 0 | 3 |
| **合计** | **100** | **75** | **231** | **193** | **38** |

- **闭环与违规**：双侧 `210` / 单侧 `21` / 双空 `0` / 嵌套 `0` / 对称括号分裂 `4`（信息项）；未闭合栈 `0`、孤立标记 `0`、硬违规 `0`。
- **禁入 `//?` 根目录（均为 `0` 违规）**：
  - `minecraft/src/main/java`（`1449` 文件，`0 SHARED_MAIN_SC`）
  - `minecraft/versions/1.20.1-forge/src/main/java`（`69` 文件，`0 VERSION_NODE_SC`）
  - `minecraft/versions/1.21.1-neoforge/src/main/java`（`61` 文件，`0 VERSION_NODE_SC`）
  - `core/src/main/java`（`590` 文件，`0 PURE_CORE_SC`）
  - `api/common/src/main/java`（`150` 文件，`0 PURE_CORE_SC`）
- **`capability-api` 分布**：`minecraft/src/main/java` 整体为 `0 //?`；全仓 `capability-api` 共 `12` 块且全部位于 `minecraft/src/bridge`（`AdjacentCapabilityCache` `6`、`BlockCapabilities` `2`、`GTBlockEntity` `2`、`GTItem` `1`、`GTBlockItem` `1`）。
- **业务层与游戏侧 API 边界**：`minecraft/src/main/java` 已彻底清零并纳入 `SHARED_MAIN_SC` 与 `checkBridgeBoundaries` 双重守卫；`api/minecraft/src` 保留公开 `FluidStack` 签名不变，待清理为 `0`（仅余 `3` 处顶层导入地板）。

跨版本裁决原则、四层架构与 `//?` 写法规范见 [Stonecutter 跨版本维护](../../docs/architecture/stonecutter/README.md) 与 [Stonecutter 设计](../../docs/architecture/stonecutter/design.md)。
