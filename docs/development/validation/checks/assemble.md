# assemble：资源、打包与产物检查

## 验证方式

`assembleBothPlatforms`、Forge `distributionJar` 与 NeoForge `jar` 证明资源处理、打包和产物组成正确：资源路径与版本目录匹配、公共 API 与 core 被正确合并、API 类只有一份、SDK 与模组产物分离、发行 JAR 不含测试类或临时文件。

修改 `src/main/resources/**`、资源处理或打包逻辑、跨版本资源路径、`META-INF` 元数据或模组声明，以及需要确认最终交付物内容时执行。

## 验证原理

### 产物位置

| 产物 | 任务与输出目录 |
| --- | --- |
| Forge 最终模组 | `:minecraft:1.20.1-forge:distributionJar` → 节点 `build/libs/` |
| NeoForge 最终模组 | `:minecraft:1.21.1-neoforge:jar` → 节点 `build/libs/` |
| 公共 API 库 | `:api:assemble` → `api/common/build/libs/` |
| 附属平台 SDK | 节点 `addonSdk` → 节点 `build/addon-sdk/`；坐标与消费方式见 [Java 附属开发指南](../../../addon/README.md#sdk-构建与依赖) |
| 主模组开发包 | 节点 `addonDevJar` → 节点 `build/addon-dev/`；仅供重型附属编译，不随 SDK 交付，见[开发包说明](../../../addon/README.md#主模组开发包) |

节点目录为 `minecraft/versions/<version-loader>/`。两平台最终模组均携带 core、公共 API 与游戏 API；公共库与 SDK 是开发依赖。

## 注意事项

- 打包成功不等于运行正常；仍需编译、GameTest 或游戏内验证。
- Forge 中间 `jar` 与 `reobfJar` 输出到 `build/forge-intermediates/`，不作为最终安装包。
- 开发包、SDK、sources、javadoc JAR 不是模组，不能放进 `mods/`。
- 资源路径大小写、有效 JSON、目标版本路径、引用存在、发行包不含临时文件；各 package 的具体规则写在对应 package 文档的验收章节。

## 运行命令

```bash
./gradlew assembleBothPlatforms
./gradlew :api:jar
./gradlew :api:assemble
./gradlew :minecraft:1.20.1-forge:distributionJar
./gradlew :minecraft:1.21.1-neoforge:jar
./gradlew :minecraft:1.20.1-forge:assemble
./gradlew :minecraft:1.21.1-neoforge:assemble
./gradlew :minecraft:1.20.1-forge:addonSdk
./gradlew :minecraft:1.21.1-neoforge:addonSdk
```

源码树资产卫生检查（见[美术与贴图资产规范](../../../architecture/asset-standards.md)）：

```bash
python tools/resources/test_png_tools.py
python tools/resources/check_png_metadata.py --source-tree --strict core/src/main/resources minecraft/src/main/resources
```

资源 JAR 检查：

```bash
python tools/resources/check_packaged_resources.py <发行JAR> --material-source core/src/main/resources/gt6ce/materials --resources core/build/resources/main minecraft/versions/<node>/build/resources/main
python tools/resources/check_png_metadata.py <发行JAR> --strict
python tools/resources/check_png_metadata.py core/build/resources/main minecraft/versions/<node>/build/resources/main --strict
```

`check_packaged_resources.py` 逐字节比对处理目录与发行 JAR 中的内置材料（含替代组和生成清单）、静态模型、方块状态、顶层 TSV 和 PNG。材料还要与源码目录核对，静态 JSON 预算只计模型和方块状态。完整规则见[发行资源检查](../../../../tools/resources/README.md)。

验收时不要启用 `-PdirectCoreResources=true`：它会跳过 core 的 `processResources`，不执行[PNG 块过滤](../../../architecture/resources.md#数据生成与打包)。
