# 发行资源检查

本目录提供发行包资源完整性检查脚本，均使用 Python 3 标准库只读运行。

## check_packaged_resources.py

核对发行 JAR、同一次构建的 core 和平台资源输出目录，以及 `--material-source` 指定的内置材料源码目录。完成对应平台的发行构建后，在仓库根目录执行：

```powershell
python tools/resources/check_packaged_resources.py minecraft/versions/1.21.1-neoforge/build/libs/gt6ce-neoforge-1.21.1-<version>.jar --material-source core/src/main/resources/gt6ce/materials --resources core/build/resources/main minecraft/versions/1.21.1-neoforge/build/resources/main
```

按当前版本号调整 JAR 文件名。Forge 使用 `distributionJar` 的 `build/libs` 产物，不使用中间 JAR；可通过 `--max-static-json` 调整静态模型与方块状态总数上限（默认 `450`）。

检查内容：

- 包内不存在已退役的 `META-INF/gt6ce/model-json-aliases.json`，无重复 ZIP 条目或空目录条目。
- `gt6ce/materials/` 下的材料和 `groups.json` 在源码、处理目录与发行 JAR 中路径和字节一致。
- `index.json` 不得出现在源码中。处理目录中的[生成清单](../../docs/decisions/material-system/builtin-catalog-json.md#资源布局)须完整列出排序后的材料路径，且与 JAR 内清单逐字节一致。
- 处理后资源目录与发行 JAR 均不携带 `assets/gt6ce/stack_groups/` 静态 JSON（改由 `StackGroupCatalog` 从代码规则与 `stack_groups_items.tsv`、`stack_groups_regex.tsv` 延迟提供）。
- 静态模型、静态方块状态、`assets/gt6ce/` 顶层 `.tsv` 表（`model_definitions.tsv`、`blockstate_definitions.tsv`、`stack_groups_items.tsv`、`stack_groups_regex.tsv`、`machine_models.tsv`、`texture_palettes.tsv` 等）与全部 PNG 与 `build/resources/main` 逐字节一致，跨输入根无重复声明，且静态模型与方块状态总数不超过 `--max-static-json`。

PNG 以 `processResources` 过滤后的文件为准，不与源码贴图比较。成功时输出 JAR 大小、条目数及各类资源数量；不匹配时以非零退出码结束。

## check_png_metadata.py

审计 PNG 块结构、源码树资产卫生与视觉重复贴图，可指向源码目录、处理后资源目录或发行 JAR（规范细则见[美术与贴图资产规范](../../docs/architecture/asset-standards.md)）：

```powershell
# 源码树无状态全量门禁（与 CI verify 作业一致）
python tools/resources/check_png_metadata.py --source-tree --strict core/src/main/resources minecraft/src/main/resources

# 发行产物必须零元数据、零尾随字节、零保留块 CRC 错误
python tools/resources/check_png_metadata.py minecraft/versions/1.21.1-neoforge/build/libs/gt6ce-neoforge-1.21.1-<version>.jar --strict
python tools/resources/check_png_metadata.py core/build/resources/main minecraft/versions/1.21.1-neoforge/build/resources/main --strict

# 按需扫描像素级视觉重复贴图（参考输出，退出码恒为 0）
python tools/resources/check_png_metadata.py --duplicates core/src/main/resources

# 兼容旧基线模式或只读巡检
python tools/resources/check_png_metadata.py core/src/main/resources --baseline work/png-baseline.txt
python tools/resources/check_png_metadata.py core/src/main/resources
```

检查内容：

- 8 字节 PNG 签名、`IHDR` 必须位于首块、`IEND` 必须存在、块长度不得越过文件末尾。
- 块类型集合必须为 `IHDR`、`PLTE`、`tRNS`、`IDAT`、`IEND`；其余块（`pHYs`、`tIME`、`iCCP`、`tEXt` 等）报告为元数据。
- 保留块的 CRC32 校验与 `IEND` 之后的尾随字节。保留块 CRC 错误、签名缺失、结构截断始终失败。
- `--source-tree` 额外检查 `interlace == 0`、`IDAT` 可解压性、`assets/` 路径命名（`^[a-z0-9/._-]+$`）、`textures/` 扩展名白名单（仅 `.png` 与 `.png.mcmeta`）、`.mcmeta` 配对/JSON/动画帧整除与索引范围，以及未登记在 `SOURCE_TRANSPARENT_ALLOWLIST` 中的全透明贴图。
- `--transparent` 额外用标准库解码 IDAT 并反过滤，报告全透明（无可见像素）贴图。
- `--duplicates` 先按 `(width, height, has_mcmeta)` 分桶，再按 `alpha == 0` 归一化像素与配套 `.mcmeta` 计算 SHA-256，列出像素级重复贴图供人工排查。
- `--baseline` 逐行读取允许列表，支持 `#` 注释与 shell 通配；未命中的发现即失败。
- `--strict` 与 `--baseline` 互斥，要求零元数据、零尾随字节、零 CRC 错误。

## sanitize_png.py

面向贴图贡献者的无损 PNG 清洗脚本（Python 3 标准库）：

```powershell
# 仅清洗当前 git 工作树中新增/修改的 PNG（默认只剥离元数据块与尾随字节，不重编码 IDAT）
python tools/resources/sanitize_png.py --changed

# 清洗指定文件或目录（支持 --dry-run 预览）
python tools/resources/sanitize_png.py core/src/main/resources minecraft/src/main/resources

# 可选：对 256 色以内非隔行贴图尝试无损 1/2/4/8-bit 索引色压缩（强制 RGBA 往返校验，仅更小时写回）
python tools/resources/sanitize_png.py --changed --optimize
```

## test_png_tools.py

使用 `unittest` 覆盖 `check_png_metadata.py` 与 `sanitize_png.py` 的正反合成用例（CI `verify` 作业自动执行）：

```powershell
python tools/resources/test_png_tools.py
```

`-PdirectCoreResources=true` 跳过 core 的 `processResources`，构建期 PNG 块过滤不生效。检查 `build/resources/main` 或发行 JAR 时保持默认配置。

本工具不替代游戏内渲染及资源包重载验证。
