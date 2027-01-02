# 美术与贴图资产规范

本规范约定仓库内 `core/src/main/resources` 与 `minecraft/src/main/resources` 下的 PNG 贴图及 `.mcmeta` 提交标准，配合[资源、生成内容与来源](resources.md)与[发行资源检查](../../tools/resources/README.md)使用。

## 强制规范（CI 门禁）

所有提交到源码树的贴图与资源路径必须满足以下五项硬约束，由 CI `verify` 作业中的 `check_png_metadata.py --source-tree --strict` 静态无状态全量校验：

1. **PNG 结构完整、零 CRC 损坏、禁止隔行扫描**：必须具备标准 PNG 签名、`IHDR` 位于首块、`IEND` 闭合、所有块 CRC32 校验通过、`IDAT` 可正常解压，且 `interlace == 0`（不使用 Adam7 隔行扫描）。
2. **零编辑器元数据与零尾随字节**：源码树与打包产物保持同一块集合约束，仅保留游戏实际读取的 5 类块：`IHDR`、`PLTE`、`tRNS`、`IDAT`、`IEND`，不得包含 `iCCP`、`pHYs`、`tIME`、`tEXt`、`iTXt`、`zTXt`、`gAMA`、`sRGB`、`cHRM` 等辅助元数据块，且 `IEND` 之后不得有尾随字节。
3. **禁止意外全透明贴图**：除 `tools/resources/check_png_metadata.py` 中显式登记的少量 `void.png` 占位图、`material_icons/none/` 空白屏蔽掩码与 tint-free 资源包覆层槽位外，不得提交所有像素 `alpha == 0` 的空贴图。
4. **路径命名与目录白名单**：`assets/` 下所有路径仅允许小写 ASCII 字母、数字与 `/ . _ -`（`^[a-z0-9/._-]+$`）；`assets/<namespace>/textures/` 下仅允许 `.png` 与 `.png.mcmeta` 文件，不得提交 `.psd`、`.aseprite`、`.xcf`、`.kra`、`Thumbs.db`、`.DS_Store` 等源工程或系统文件。
5. **`.mcmeta` 合法性与帧尺寸闭合**：每个 `.png.mcmeta` 必须存在同名配对 `.png` 且为合法 UTF-8 JSON 对象；包含 `"animation"` 字段时，配对 PNG 的宽高必须能被帧宽高整除（未显式指定宽高时按原版规则取 `min(width, height)` 为方形帧），且 `"frames"` 索引不得越界。不含 `"animation"` 字段的元数据（如 `gui` 九宫格或 `texture` 采样配置）仅校验配对与 JSON 合法性。

## 推荐实践（不阻塞 CI）

- **单图维护与外部资源包覆写**：保持单贴图 `.png` 结构，不将多张独立图标打包为 `minecraft:unstitch` 图集，避免覆盖外部资源包的单图替换。
- **优先复用已有贴图**：新增材料图标与机器贴图前先检查继承链与共享目录，避免复制像素完全一致的贴图；`MaterialIconIntegrityTest` 与 `MachineModelIntegrityTest` 会按 `alpha == 0` 归一化像素指纹拦截继承链内和机器树内可归并的重复图。
- **可选索引色无损压缩**：对色彩数不超过 256 的新贴图，可使用 `sanitize_png.py --optimize` 转为无损 1/2/4/8-bit 索引色 PNG（自动执行 RGBA 往返一致校验，仅在体积严格变小时写回）。

## 提交前工作流

新增或修改 PNG 贴图后，在仓库根目录运行：

```bash
# 1. 无损剥离本次改动 PNG 中的编辑器元数据与尾随字节（不重编码 IDAT）
python tools/resources/sanitize_png.py --changed

# 可选：对新画的 256 色以内贴图尝试无损索引色压缩（仅更小时写回）
python tools/resources/sanitize_png.py --changed --optimize

# 2. 运行与 CI 一致的源码树全量校验
python tools/resources/check_png_metadata.py --source-tree --strict core/src/main/resources minecraft/src/main/resources

# 可选：排查视觉重复贴图（参考信息，退出码恒为 0）
python tools/resources/check_png_metadata.py --duplicates core/src/main/resources
```

若需要提交新的合法全透明贴图（例如专用的空白覆层槽位或 `void` 占位），需在 `tools/resources/check_png_metadata.py` 的 `SOURCE_TRANSPARENT_ALLOWLIST` 中登记确切路径并说明用途。

## 与构建期过滤的配合

`gradle/png-chunk.gradle` 保留作为防御性兜底：源码树保持零元数据后，正常构建中的 `:core:processResources` 应报告 `0 PNG filtered`，同时在第三方输入或本地未清洗构建时仍可确保发行 JAR 零元数据。
