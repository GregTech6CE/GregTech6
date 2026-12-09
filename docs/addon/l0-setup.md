# L0：工程、发现与生命周期

本页用于配置附属依赖、注册附属身份并选择 SPI；声明内容前先确认这些启动约束。

返回[附属编写指南](README.md)。

## API 版本

当前分支使用 API `1.13.0`，版本独立于模组版本，以 [api/common/build.gradle](../../api/common/build.gradle) 为准。`GregTechAddons.apiVersion()`、`API_VERSION`、`apiMajor()`、`apiMinor()` 与 `GregTechAddon.Context.apiVersion()` 已自 `1.12.0` 起标记为 `@Deprecated(forRemoval = true)`；附属应通过加载器依赖范围和配套 SDK 固定版本，不再按运行时整数版本号分支。从旧版升级时，按[旧入口迁移](compatibility.md#旧入口迁移)更新代码，并使用匹配目标加载器和运行时构建的 SDK 重新编译附属。

宿主专用的 `StructureGrid` 与 `RecipeMapSpec` 不属于附属契约：它们分别位于 `gregtech.content.multiblock` 与 `gregtech.content.recipe`，编码内置多方块几何和配方表，附属不应依赖。

公共 API 的契约检查、SDK 与平台检查见[验证与验收](../development/validation/README.md)。移动到 API 包的可变模型或内部辅助类不自动获得长期兼容保证。

## 附属身份与生命周期

`GregTechAddon.id()` 必须返回附属自己的加载器 mod ID，而不是 `gt6ce`、`gregtech6` 或 `minecraft`。附属在模组构造阶段调用 `GregTechAddons.register(addon)`，宿主在所有材料、物品链接和内置机器配方就绪后调用一次 `onRecipesReady(Context)`。

生命周期约束：

- 同一附属 ID 只能注册一次；重复 ID、生命周期关闭后的迟注册和重复 dispatch 会明确报错。
- `dispatchRecipesReady` 开始后不能继续注册附属或自定义配方文档类型；附属不调用平台负责的 dispatch 方法。
- 回调失败会把生命周期置为 `FAILED`；已经执行完的附属不会回滚。
- 生产代码没有 reset 入口。需要全新生命周期的测试使用独立 JVM；测试 hook 不是附属可用的启动开关。
- `onRecipesReady` 适合添加或查询已经就绪的配方、材料和目录；需要早期纯数据声明的材料或机器仍通过 L1 的贡献接口提交。

## 八个 `ServiceLoader` 扩展点

除 `GregTechAddon` 的显式注册外，宿主通过 Java `ServiceLoader` 收集下列 SPI。provider 必须提供对应接口要求的 `addonId()`；资源文件放在附属 JAR 的 `META-INF/services/` 下。

| SPI | 服务文件 | 作用与提交时机 |
| --- | --- | --- |
| `AddonMaterialContributor` | `META-INF/services/gregtech.api.addon.material.AddonMaterialContributor` | 材料开放期收集纯声明；`link()` 在内置材料链接后执行 |
| `AddonMachineContributor` | `META-INF/services/gregtech.api.addon.machine.AddonMachineContributor` | 材料初始化后、机器和管道注册前收集配方表、机器、布局与部件声明 |
| `MachineTuningContributor` | `META-INF/services/gregtech.api.addon.machine.MachineTuningContributor` | 在内置机器目录变成运行时规格前，提交内置机器的显式参数覆盖 |
| `BehaviorMachineContributor` | `META-INF/services/gregtech.api.addon.platform.BehaviorMachineContributor` | 平台侧为行为机类型提供工厂；每个已放置方块实体创建一次实例 |
| `LayoutPartContributor` | `META-INF/services/gregtech.api.addon.platform.LayoutPartContributor` | 平台侧为功能部件提供工厂；每个已放置方块实体创建一次实例 |
| `AddonSensorContributor` | `META-INF/services/gregtech.api.addon.platform.AddonSensorContributor` | 在方块注册前提交自定义传感器种类；宿主注册传感器方块和方块物品 |
| `BehaviorMachineClient` | `META-INF/services/gregtech.api.addon.platform.BehaviorMachineClient` | 仅在客户端收集行为机菜单屏幕和附加渲染器 |
| `LayoutPartClient` | `META-INF/services/gregtech.api.addon.platform.LayoutPartClient` | 仅在客户端收集功能部件附加渲染器 |

`GregTechAddon` 不是 `ServiceLoader` 接口；它必须在模组构造阶段显式注册。`AddonPlatform.Services`、`AddonLoader.Services`、`AddonRuntime.Services` 和 `MaterialInfoTool.Host` 是宿主实现契约，不是可供附属替换的 SPI。

provider 的覆盖声明必须完整。`BehaviorMachineContributor.machineTypes()` 要覆盖该附属声明的全部行为机类型，`LayoutPartContributor.partNames()` 要覆盖需要行为的全部功能部件；缺失会在创建对应方块实体时失败。客户端 provider 只在实际客户端入口加载，不能把客户端类型泄漏到公共 API 或服务端通用代码。

## 名称、身份和注册边界

宿主会校验 addon ID、机器类型、配方表名、资源路径和纹理路径。材料名、前缀名、世界生成名和管道后缀不能与同域已有条目冲突。机器类型和方块实体 ID 也不要占用内置机器名称。

[L1 的贡献接口](l1-declarations.md)用于把纯声明交给宿主注册，不用于手工注册方块、方块实体、菜单或网络包。需要附属自己的普通内容时使用目标加载器的注册系统；需要和 GT 机器或传输系统互通时，再实现 [L4 的接口](l4-interop.md)。

下一步：[L1 声明式内容](l1-declarations.md)；只写数据包时可直接读 [L3 数据包与 KubeJS](l3-data-and-scripts.md)。
