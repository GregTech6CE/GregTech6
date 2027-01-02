# manual-ingame：游戏内人工验收

## 验证方式

游戏内验收覆盖自动检查无法证明的行为：视觉渲染、客户端模组联动、操控手感、宏观世界生成、发行包完整性、完整 `/reload` 回归与端侧隔离（完整分层边界与豁免条件见[测试分级与准入指南](../testing-tiers.md)）。它不替代 JUnit、GameTest 或编译，而是在这些检查之外确认玩家实际看到和操作到的行为。

修改客户端渲染、GUI、交互手感、Mixin、网络、可选集成、完整 `/reload` 链路或 package 文档验收章节要求游戏内确认时执行。纯公共 API、纯内部重构、纯文档/构建脚本改动，以及无客户端可感知变化且已被 L1 / L2 锁定的纯服务端逻辑修复免除客户端手测。当改动不涉及 `minecraft/versions/<node>/` 专属实现、网络协议分叉或平台专属 Mixin 时，默认以 `1.21.1 NeoForge` 为主测基线完成单端验收并如实注明 `1.20.1 Forge` 未做客户端手测；存在平台分叉时须双端对照。

只选择与改动相关的场景，至少考虑：

- 无输入、资源不足、输出阻塞、能量或流体不足。
- 方向变化、拆装、区块卸载与重载、存档保存与读取。
- 客户端与专用服务端分别启动；专用服务端不加载客户端类型。
- 可选集成：未安装目标模组与安装匹配版本两组启动。
- 资源包重载、GUI 缩放、JEI/EMI 显示与快捷键。

具体到机器、配方、流体、能源、网络与可选集成的勾选项写在对应 package 文档的验收章节里。

## 注意事项

- 使用隔离实例；EULA 由操作者自行处理；完整日志、截图与实例配置放 `work/<任务名>/`，公共记录只保留脱敏结论。
- 记录提交或源码状态、JDK、Minecraft 与加载器版本、GT6CE 构建、依赖模组及版本、配置差异。
- 每条场景写清前置条件与操作、预期、实际、判定和平台；判定使用“未验证 / 部分验证 / 验证通过 / 已知失败”。
- 正常保存退出世界后核查实例 `logs/latest.log`，确认无归因于本次改动的新增 `gt6ce` / `gregtech` `ERROR`、异常堆栈或 Mixin 告警。
- 结束时分别列出“执行且通过”“执行但失败或阻塞”“尚未执行”，不要由一个平台启动成功推出两个平台行为相同。
- 不用人工观察替代本可自动化的规则；能在 JUnit 或 GameTest 中覆盖的行为优先补自动测试。
- 不把编译成功、客户端画面正常或单个平台启动写成完整验收。
- 不通过关闭 Mixin、放宽权限或跳过可选集成启动来获得“通过”。

## 运行命令

运行客户端与专用服务端：

```bash
./gradlew :minecraft:1.20.1-forge:runClient
./gradlew :minecraft:1.21.1-neoforge:runClient
./gradlew :minecraft:1.20.1-forge:runServer -PserverDirectory=../../../work/server-forge
./gradlew :minecraft:1.21.1-neoforge:runServer -PserverDirectory=../../../work/server-neoforge
```

Forge 默认实例在节点内 `run/`，NeoForge 客户端/服务端在 `run-client/`、`run-server/`。都属于本机数据，不提交存档或配置。

`-PserverDirectory` 由 Gradle 按节点项目目录解析；要放到仓库根 `work/` 时使用上面的 `../../../work/...`。

可选集成运行时开关（均通过 `-P<name>=true|false` 覆盖）：默认开启 `-PjeiRuntime=true`、`-PjadeRuntime=true`、`-PguidemeRuntime=true`，默认关闭 `-PemiRuntime=false`、`-PkubejsRuntime=false`（例如纯 EMI 启动用 `-PjeiRuntime=false -PemiRuntime=true`，验证无可选模组启动时将对应项设为 `false`）。具体依赖见 [Forge 配置](../../../../gradle/platform-forge.gradle)与 [NeoForge 配置](../../../../gradle/platform-neoforge.gradle)；加载依赖不代表集成已通过验证，且默认 `:test` 与 `runGameTestServer` 依赖默认开启的 JEI / Jade / GuideME。

`-PdirectCoreClasspath=true`、`-PdirectCoreResources=true` 是本地运行优化；常规打包验收保持默认配置。`directCoreResources` 跳过 core 的 `processResources`，贴图以源码原样加载，`iCCP`、`pHYs` 等元数据块仍然存在，`IDAT` 块过滤也不生效：本地看到的画面不能代表发行包，资源相关验收仍需按默认配置重新打包一次。

修改 GUI 模板、别名、图标引用或 PNG 时，先做静态预览：

```bash
python tools/gui/preview.py
python tools/gui/preview.py --output work/gui-preview
```

依赖、参数、输出与预览边界见[工具说明](../../../../tools/gui/README.md)。
