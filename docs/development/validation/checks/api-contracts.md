# api-contracts：公共 API 打包产物契约检查

## 验证方式

位于独立的 `contractTest` 源集（`api/common/src/contractTest/java`），属于 Layer 0 打包制品消费者 E2E 检查，与直接面向 `sourceSets.main.output` 的 L1a 纯单元测试（`:api:test`，见[junit](junit.md)）彻底分离。

`:api:apiContracts` 仅将 `:api:jar` 产出的 `gt6ce-api.jar` 与 JDK 17 放入编译和运行类路径（隔离 `sourceSets.main.output`、`sourceSets.test.output`、JUnit 与主模组实现），在独立 JVM 中以无第三方依赖的外部附属视角运行 `gregtech.api.contracts.ApiContracts`，验证：

- **打包产物闭包与公开签名**：JAR 内仅包含 `gregtech/api/**` 类，全部类签名仅凭打包 JAR 与 JDK 可解析；非 `gregtech.api.internal` 的 public/protected 类型、父类、接口、泛型与成员均不得暴露 `gregtech.api.internal` 类型（同时自检签名守卫规则对泄漏父类、泄漏受保护字段的拦截与私有字段豁免）。
- **二进制常量与材料包依赖方向**：使用 JDK 17 的 `jdeps` 扫描交付 JAR 的字节码级类依赖（覆盖私有字段、继承和方法体引用），确保 `gregtech.api.material` 及其子包不直接依赖 `gregtech.api.addon`，`gregtech.api.addon.material` 不直接依赖配方或世界生成 SPI。
- **冷启动未绑定宿主诊断与外部 SPI 生命周期**：在无宿主绑定的全新 JVM 中验证 `GregTechMaterials` / `ModData` 的未绑定失败信息、`Material` 构造可见性、`AddonMaterialContributor` 外部实现以及 `GregTechAddons` 与 `MachineRecipeDocumentTypes` 的注册/分派关闭流程。

修改 `api/common/src/main/java/**` 的公开签名、默认方法、异常或生命周期声明，修改 `api/common/src/contractTest/**`，修改 `api/minecraft/src/main/java/**` 中随 SDK 提供给附属的游戏侧类型，或修改 API 版本、发布坐标与 SDK 组成时执行。

直接继承主模组实现的附属不属于公共契约消费者，须在附属工程中用[对应节点的开发包](../../../addon/README.md#主模组开发包)验证。

## 注意事项

- `contractTest` 仅依赖打包后的 `gt6ce-api.jar` 与 JDK 17，不借用 `sourceSets.main.output`、core 类或 JUnit/Mockito；测试通过不代表主模组行为已验证。
- 面向值对象、构造器与边界入参的常规单元测试统一归入 `api/common/src/test`（`:api:test`），不在 `contractTest` 中重复编写。
- 不替代附属 SPI 发现、冲突失败信息和基础启动、启用集成两种运行验证。
- 需要全新生命周期的测试使用独立 JVM，不添加生产 reset 入口。
- 含 Minecraft 类型的 API 还要按目标平台编译；两个平台 SDK 不能互换。

## 运行命令

```bash
./gradlew :api:apiContracts
./gradlew :api:check
./gradlew :api:assemble
```

修改平台 SDK 时，按目标平台执行：

```bash
./gradlew :minecraft:1.20.1-forge:addonSdk
./gradlew :minecraft:1.21.1-neoforge:addonSdk
```
