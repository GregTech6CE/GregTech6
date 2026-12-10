# format：格式检查

## 验证方式

Spotless 使用 Palantir Java Format 检查 Java 源码格式：4 空格缩进、120 列。CI 的 `verify` 与双节点 `build` 都包含 `spotlessCheck`，格式问题不能留到 CI 才处理。

| 项目 | 是否接入 Spotless |
| --- | --- |
| `:core` | 是 |
| `:buildtools` | 是 |
| `:worldgen-tools` | 是 |
| `:minecraft` 共享源码 | 是 |
| `:minecraft:1.20.1-forge` | 是 |
| `:minecraft:1.21.1-neoforge` | 是 |
| `:api` | 否，已知缺口 |
| `:api-platform` | 否，已知缺口 |

`:api` 与 `:api-platform` 当前未接入 Spotless。修改这两层时仍要按现有文件风格书写，但不能把 `spotlessCheck` 通过解读为这两层已格式化；补齐接入属于单独的构建改动。

存在 `origin/master` 时默认检查相对它的改动，缺失时检查已接入的源码；`-PspotlessRatchet=HEAD` 使用现有构建参数，仅检查当前工作区相对 HEAD 的改动，适合隔离分支上既有的无关格式问题。`-PspotlessRatchet=` 禁用 ratchet 并检查所有纳入范围的源码；CI 使用空值关闭 ratchet。HEAD 范围通过不能代替默认全分支或 CI 全量检查，失败仍须单独报告。

Spotless 排除 `**/generated/**` 与包含 Stonecutter `//?` 标记的共享文件；后两者由节点级处理。不要直接对生成副本套用格式任务。

## 注意事项

- 代码改动必须在本地先通过 `spotlessCheck`，不要留到 CI。
- 格式通过不证明编译、测试或运行行为。
- 不为了通过而关闭 Spotless、扩大排除范围或跳过项目。
- 不顺手批量格式化未改动的文件；`format` 后检查 diff，保留无关文件的原有格式。

## IntelliJ IDEA 配置

根目录 `.editorconfig` 已设置 `ij_java_*` 导入规则，将静态导入置顶、非静态导入合并为单一分组并禁用自动通配符折叠，以对齐 Spotless 的 Palantir Java Format 顺序：

- 确保开启 `Settings -> Editor -> Code Style -> Enable EditorConfig support`（默认启用）。
- 如需代码体 120 列折行也与 CI 保持一致，可安装 JetBrains Marketplace 的 `palantir-java-format` 插件并在项目设置中启用。
- 提交或推送前优先运行 `./gradlew checkFormat` 或 `./gradlew format`（默认仅检查相对 `origin/master` 的改动文件）。

## 运行命令

```bash
./gradlew checkFormat
./gradlew spotlessCheck
./gradlew format

./gradlew :core:spotlessApply
./gradlew :buildtools:spotlessApply
./gradlew :worldgen-tools:spotlessApply
./gradlew :minecraft:spotlessApply
./gradlew :minecraft:1.20.1-forge:spotlessApply
./gradlew :minecraft:1.21.1-neoforge:spotlessApply
```
