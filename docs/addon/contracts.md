# 附属契约与边界

本页只记录单个类 Javadoc 之外的**跨类交互规则、阶段门禁与安全边界**；具体方法签名、构造参数与字段校验以 `api/` 源码及 `-javadoc.jar` 为准。

返回 [Java 附属开发指南](README.md)。

## 材料与世界生成

核心入口：[AddonMaterialContributor](../../api/common/src/main/java/gregtech/api/addon/material/AddonMaterialContributor.java)、[MaterialRegistrar](../../api/common/src/main/java/gregtech/api/addon/material/MaterialRegistrar.java)、[GregTechMaterials](../../api/common/src/main/java/gregtech/api/material/GregTechMaterials.java)、[Material](../../api/common/src/main/java/gregtech/api/material/Material.java)、[MaterialCatalog](../../api/common/src/main/java/gregtech/api/material/MaterialCatalog.java)、[api.addon.worldgen](../../api/common/src/main/java/gregtech/api/addon/worldgen)。系统整体设计见 [材料系统设计](../decisions/material-system/README.md)。

- **阶段门禁**：纯声明在材料开放期收集。`materialInfo` 收到的注册器在第一个 `link()` 回调前关闭，保留引用也不能继续注册。`link()` 阶段起可调用 `GregTechMaterials.resolve(name)` 解析规范名与别名；材料初始化进入 `READY` 后才可读取不可变目录 `GregTechMaterials.catalog()`，未就绪调用会直接抛错。
- **独立服务**：材料、坩埚反应和矿物生成分别通过 `AddonMaterialContributor`、`AddonCrucibleContributor` 和 `AddonWorldgenContributor` 收集。每种服务同一附属只能提交一次，允许只提供其中一种。宿主先校验所有服务的 `addonId()`，再按 ID 升序执行声明回调。同一 ID 按材料、坩埚、世界生成的顺序收集。所有 `link()` 结束后解析反应和矿物引用。即便由同一个类实现多个接口，也要分别声明服务，不能假设共享实例。
- **基础形态**：通过 `MaterialDeclaration.Builder` 的 `dust()`、`metal()`、`ores()`、`gas()` 或 `liquid()` 声明。宿主在安装定义时确定这些形态，`link()` 中修改内部材料属性不会派生物品、方块或流体。
- **所有权与命名空间隔离**：自定义 tag、替代组、过程键与 property key 必须使用自身 addon ID 作为命名空间。附属可给已有材料附加本命名空间的描述性 tag，但不可覆盖已有材料的基础定义，也不能借此篡改其他材料的形态、属性或加工能力；重名、跨所有者冲突、未知引用、同 key 异类型与包含环都在启动期失败，不依赖加载顺序解决。
- **查询单个材料**时，在 `link()` 中用 `GregTechMaterials.resolve(name)` 获取规范键。进入 `READY` 后，`GregTechMaterials.find("Fe")` 与 `GregTechMaterials.find(new MaterialKey("Iron"))` 返回同一个只读材料对象。字符串支持别名，键按规范名查找，未知材料返回空。跨阶段存储标识用 `MaterialKey`。
- **加工查询**统一从 `Material` 读取。`process(key)` 对缺失键和多值键返回空，`processes(key)` 保留声明顺序，`processes(key, form)` 还会匹配不限制形态的规则。只有具备规则的键才出现在 `processKeys()` 中。特殊工艺的全局声明通过 `catalog.specialProcesses()` 枚举，按 ID 使用 `catalog.specialProcess(id)`。
- **形态查询**分两个阶段。`material.forms()` 仅列出物品形态，`material.formRules()` 包含物品、方块和流体的定义规则，`catalog().formBindings()` 在平台注册与标签裁决后暴露实际物品/方块/流体绑定（含显式统一化物品）。分类 tag 只表达描述关系，不自动派生形态、燃料、回收或分解能力；替代组只供显式声明组匹配的消费者使用。
- **只读范围**：目录冻结成员、规则和形态集合。`MaterialMetadata` 只接收已知不可变的标量和键，特殊工艺的封闭值类型复制集合且元素不可变。自定义 `MaterialProcessRule<T>` 没有统一的复制协议，宿主只校验类型并保存值引用。提供方应在注册前复制可变成员，注册后提供方与读取方都不得修改值或其嵌套对象，否则其他读取方可能看到未经过发布流程的变化。
- **加工与分解权威**：新代码统一通过 `materialInfo(MaterialRegistrar)` 注册元数据、分组、分解与特殊工艺。`MaterialProcessKeys.DECOMPOSITION` 是离心/电解分解路线的唯一类型化权威；`SpecialProcessMethod` 的试剂与产物按已发布实际形态解析，必需产物无法解析时整行拒绝，同时存在物品与流体形态时须显式限定试剂形态避免数量单位歧义。
- **矿物与基岩矿生成**：大矿脉、散矿与基岩矿均通过 `AddonWorldgenContributor` 提交，支持现代绝对高度（`HeightCoordinates.ABSOLUTE`）、大矿脉宿主岩石偏好（`hostRocks`）与自定义维度基岩矿（`BedrockOreDeclaration`）。宿主内置数据包只为部分标准维度挂载生成特性（主世界/下界/末地大矿脉与散矿、主世界/下界基岩矿）；向未内置挂载的目标维度（含自定义维度）投放时，附属必须自行通过目标加载器的 biome modifier 挂载对应的 `gt6ce:gt_ore_veins`、`gt6ce:gt_small_ores` 或 `gt6ce:gt_bedrock_ores` placed feature，否则声明不会生效。

例如，材料就绪后可以按别名查找铁，再从同一个对象读取描述标签、物品形态和熔炼规则。

```java
var iron = GregTechMaterials.find("Fe").orElseThrow();
var tags = iron.tags();
var forms = iron.forms();
var smelting = iron.process(MaterialProcessKeys.SMELTING);
```

需要生成配方时，等平台完成绑定后再查 `GregTechMaterials.formBindings().find(iron.key())`。标签重载后应重新获取绑定集合。

## 机器与多方块

核心入口：[AddonMachineContributor](../../api/common/src/main/java/gregtech/api/addon/machine/AddonMachineContributor.java)、[MachineTuningContributor](../../api/common/src/main/java/gregtech/api/addon/machine/MachineTuningContributor.java)、[LayoutPart](../../api/common/src/main/java/gregtech/api/addon/machine/LayoutPart.java)、[api.multiblock](../../api/common/src/main/java/gregtech/api/multiblock)。

- **机器声明**：通过 `recipeTables()` 提交配方表和燃料表，通过 `addonMachines()` 提交 [RecipeMachine](../../api/common/src/main/java/gregtech/api/addon/recipe/RecipeMachine.java)（标准加工或换皮）和 [FuelGenerator](../../api/common/src/main/java/gregtech/api/addon/machine/FuelGenerator.java)（标准燃料发电）。宿主负责注册和运行。声明阶段只返回数据，不注册方块、方块实体或菜单，也不扫描世界。
- **独立机器**：需要自定义加工逻辑、tick、库存、存档、菜单或渲染时，附属通过加载器自行注册和实现机器，按需接入[互操作协议](#互操作与查询)或嵌入[自有机器运行时](#自有机器运行时试验)。声明式机器不提供行为注入。
- **内置机器调参**：`MachineTuningContributor` 仅覆盖内置机器变体（`machineName + tier`），在启动期重建规格且不写入存档；多个附属对同一字段提交不同值会直接启动失败，不可用于附属自有机器或运行期动态改参。
- **显式多方块绑定**：配方机选择 `largeRecipe()`，燃料发电机选择 `multi()`，构建后通过 `controller.withStructure(layout)` 提交。多个主控可复用同一个 `StructureLayout` 模板对象，宿主会为每个绑定按主控 `machineType` 生成独立布局副本，不注册模板名称别名。
- **结构部件**：`layoutParts()` 可提交普通外壳或耗能条件部件。后者须同时声明 `energyInput(input)` 和 `condition(perTick)`，指定输入面、包大小范围和容量。条件部件每 tick 从自己的缓冲扣能，不依赖主控是否运行。大型配方机要求所有条件部件均满足供能条件才能加工。
- **约束与端口权限**：
  - `StructurePattern.count` 只校验字符层图展开结果，`StructureConstraint`（`exactly` / `sameBlock`）校验世界实际匹配结果，二者不可互代。
  - `StructurePorts` 只能在 `StructureRole` 权限内收紧面（相对主控的 `MachineFace`）、槽位与资源过滤，不能让纯壁板获得传输能力或把主控输入槽变为输出槽。
  - 主动输出与被管道抽取共用同一套端口限制。缓存能力每次访问都会复验成型状态与规则，不能在结构失效或重载后沿用旧权限。
- **预览、开窗与界面资源**：GuideME 多方块指南与建筑之杖共享同一份编译布局；已成型且归属唯一的有效部件支持在 8 格服务端距离内打开主控界面。自定义机器背景模板遵循 [GUI 模板指南](../development/gui-templates.md)（客户端资源机制，不属于公共 API）。

### 自有机器运行时（试验）

入口：[Machines](../../api/minecraft/src/main/java/gregtech/api/platform/machine/Machines.java) · [MachineRuntime](../../api/minecraft/src/main/java/gregtech/api/platform/machine/MachineRuntime.java) · [自有 BE 编译示例](../../api/minecraft/src/test/java/gregtech/api/contracts/MachineConsumerTest.java)。使用同一源码版本的 SDK 和主模组；这不是向已有 GT 机器注入行为的 SPI。

1. 在自己的 BE 中私有持有 `Machines.open(this, effects)`。普通组件直接构造，依赖用字段或构造参数传入。只有需要独立存档或跟踪分区的 `StoredPart` / `TrackedPart` 才用 `parts().add` 登记，每个工厂返回本机的新对象。用 `parts().expose` 公开受限协议；同一协议的多个来源由一个解析器按世界面路由，`null` 面不自动授权。最外层工厂在构造完成后调用 `seal()`。
2. 如有分区存档，先 `load`，再在实体已是当前位置有效实例时 `attach()`；新放置可直接接入。宿主自己绑定 ticker，调用 `serverTick(level, step)`。组件没有自动挂接、卸载或 tick。区块暂离传 `detach(UNLOAD)`，真正替换传 `detach(REMOVE)`；掉落由宿主另行处理。世界订阅在宿主原生回调中显式建立和解除；即使能力失效回调抛错，也要完成清理和原生卸载。
3. `port` 只负责取得视图。缓存的视图每次读取重验 `PartContext.canRead()`，模拟与执行都重验 `canMutate()` 及本机权限。前者允许客户端显示，后者限当前已加载宿主的服务端线程。宿主用 `runtime.context()` 获取相同上下文。调整端口规则后立即 `invalidatePorts()`，监听器可能同步查询。能力注册和 Java 接口身份仍由宿主提供。
4. 实现 `MachineEffects` 对接存档、比较器、同步和原生缓存。`changed` 在服务端步骤和嵌套的 `context.batch(() -> ...)` 内合并到最外层退出，其他时候即时提交；`INVENTORY` 隐含 `SAVE`，`TRACKING` 独立。菜单与红石更新由宿主按需处理。不可写时 `batch` 不执行，异常不回滚业务写入。世界回调后须重新检查宿主；不可在步骤、批处理、通知或状态读写回调中重新挂接或重载。
5. 完整存档只操作 [`gt.machine` 分区](../decisions/machine-system/runtime.md#4-存档随物数据同步分别设计)。`seal` 时固定根版本与各 `StoredPart.storageVersion()`（默认均为 1）。读档先按根版本迁移组件键，再在独立子区逐级执行 `migrate`，每步写出完整的下一版，最后按装配顺序原地 `load`。宿主也实现 `StoredPart` 时最后读写 `body`，可做跨组件校验。缺失分区以空输入调用 `load`，不跑分区迁移。版本未知、组件键无法识别、数据非法都拒绝加载。运行中失败保留或恢复上次有效快照；首次读取或恢复失败时保留原区并关闭访问。`isQuarantined()` 为真时禁止结算掉落，修正完整快照后重新读取、接入。成功的在线服务端重读先失效端口，再回调一次 `afterReload()`，供宿主刷新必要观察者。
6. 用 `MachineStates.reader(tag, lookup)` / `writer(tag, lookup)` 适配原生 NBT。1.21.1 使用物品时必须传原生回调的注册表查询对象（含重读前快照），1.20.1 可传 `null`；不涉及物品时可用单参数入口。`putItem/getItem` 将原生单件数据与完整正 `int` 数量分开，不可无损恢复时拒绝读取，空栈写为显式空子区。不承诺跨平台交换物品存档。`putFluidType/getFluidType` 只处理非空流体注册名，不包含数量或附加数据。客户端更新只走 `writeTracking/readTracking` 与 `TrackedPart` 的 `gt.tracking` 分区，省略的组件保持不变。即使没有跟踪组件，`writeTracking` 也写入空的 `gt.tracking`，以区别于合法的新机空存档。所有状态读写都不可重入，期间端口关闭。

**需要判断读档结果时**，用 `loadWithResult(reader)` 代替 `load(reader)`，不要连续调用两次。`MachineRuntime.LoadResult` 的 `APPLIED` 表示已应用，`REJECTED` 表示输入无效但原状态已保留或恢复，`QUARANTINED` 表示已隔离。若状态已提交，端口失效或 `afterReload()` 却抛出运行时异常，两个入口都会关闭访问并抛出 `MachineRuntime.ReloadNotificationException`。此时监听器可能已看到新值，不能按解码失败处理。修正监听器后，对仍有效的实体重新 `attach()` 并主动刷新派生观察者，不自动重放读档或 `afterReload()`。

**修改组件存档键**：在最外层工厂用以下调用**代替** `seal()`，传入该机从第 1 版开始的完整 [MachineMigration](../../api/minecraft/src/main/java/gregtech/api/platform/machine/MachineMigration.java) 列表。下面的机器在第 2 版将 `example:input` 改为当前键 `FEED.id()`：

```java
entity.machine.seal(List.of(new MachineMigration(1, Map.of("example:input", FEED.id()))));
```

每步升一版，可同时改多个键，但旧键与新键不能重叠或多对一。冻结时检查步骤连续且最终指向本机已装配的存档组件。旧档若已含该步的新键也拒绝，不合并、不覆盖。缺失的旧键不创建数据。迁移不修改输入 NBT；下次保存只写当前版本和新键。这里只处理存档身份，不重写分区内容、端口或跟踪包。

**无附加数据的流体**：[PlainFluidTank](../../api/minecraft/src/main/java/gregtech/api/platform/machine/PlainFluidTank.java) 持有单种流体与 `long` mB 数量；容量始终来自构造参数，旧存档超额时仍可排出，未降到额定值以下不能续灌。[PlainFluidPort.route](../../api/minecraft/src/main/java/gregtech/api/platform/machine/PlainFluidPort.java) 分开配置输入与输出，每次按当前世界面规则选罐，拒绝无面查询。只允许本机已注册的源流体；单次传输与 `contents()` 数量限 `int`，总量看 `amount()`。`fill` 返回实际接受量而非余量；`TransferMode.SIMULATE` 不预留额度或触发通知。适配原生能力时，带 NBT 或组件的流体必须在转成 `AddonFluidStack` **之前**拒绝。示例（在构造器装配期，`feed` 和 `water` 为私有字段）：

```java
var parts = machine.parts();
feed = parts.add(FEED, c -> PlainFluidTank.create(c, 16_000));
water = parts.add(WATER, c -> PlainFluidTank.create(c, 4_000));
parts.expose(FLUID, PlainFluidPort.route(machine.context(),
        face -> face == Direction.UP ? feed : face == Direction.NORTH ? water : null,
        face -> face == Direction.DOWN ? feed : null));
```

## 互操作与查询

核心入口：[api.energy](../../api/common/src/main/java/gregtech/api/energy)、[api.signal](../../api/common/src/main/java/gregtech/api/signal)、[api.sensor](../../api/common/src/main/java/gregtech/api/sensor)、[api.crop](../../api/common/src/main/java/gregtech/api/crop)、[api.transport](../../api/minecraft/src/main/java/gregtech/api/transport)、[MachineControl](../../api/minecraft/src/main/java/gregtech/api/platform/machine/MachineControl.java)、[api.addon.recipe](../../api/common/src/main/java/gregtech/api/addon/recipe)、[api.addon.platform](../../api/minecraft/src/main/java/gregtech/api/addon/platform)。

- **Opt-in 互操作**：附属自有方块、方块实体与传感器通过上述公开协议接入 GT 能源网络、GT 信号、温度/进度/重量/压力传感、管道连接、机器控制与作物扫描，不要继承或伪造宿主内部实现类。管道连接接口返回 `false` 仅关闭自动连接，不阻止玩家用扳手手动连管。
- **能源类型**：`EnergyType.of("Custom")` 允许使用自定义名称，但不会向 GT 注册新类型。配方机的主、副能源输入、耗能条件部件的输入和燃料发电机的输出只接受内置能源类型；宿主会拒绝使用未知类型的声明。大型配方机主控按面区分主、副输入及各自额定范围。同种能源的输入面不能重叠；旧式无面请求优先副口，结构的 `ENERGY_INPUT` 则明确进入主口。
- **能源传输**：附属自有方块实体实现 [EnergyBlock](../../api/minecraft/src/main/java/gregtech/api/addon/platform/EnergyBlock.java) 声明能源类型与输入输出面。向 GT 机器或线缆供能时，调用目标的 `doEnergyInjection`，传入**接收方的面**，按实际接受的包数扣能。模拟不预留容量；`null` 面表示无方向调用，电线要求指定已连接的面。
  - 平台服务绑定后，[AddonEnergy](../../api/minecraft/src/main/java/gregtech/api/addon/platform/AddonEnergy.java) 的 `inject`、`extract` 和 `EnergyBlock` 的默认注入、抽取在能源类型未知或为 `null` 时返回 `0`，不调用存储逻辑。
  - 对内置能源，`AddonEnergy` 调用 GT 原生端点自身的传输入口；对附属端点，按默认能量包规则判断是否调用 `doInject` 或 `doExtract`。附属若自行覆写注入或抽取入口，直接调用该入口时由覆写实现负责校验。
- **信号**：GT 信号源和接收端分别实现 `GtSignalSource` 与 `GtSignalReceiver`。
- **控制面边界**：`MachineControl.Provider` 仅向覆盖板、中继器与放大镜暴露声明的能力位与只读状态，不隐含完整 GT6 检测器细分状态；未实现该接口的普通方块不会被宿主包装为可控机器。
- **自定义数据包配方接入 overlay**：
  1. 在模组构造阶段调用 `MachineRecipeDocumentTypes.register(...)` 注册自定义文档类型。使用附属自己的命名空间，避开保留的 `gt6ce`、`gregtech6` 和 `minecraft`。注册窗口在 `GregTechAddons.dispatchRecipesReady` 开始时关闭。文档类型只负责将 `Map<String, Object>` 树转为追加或移除文档，不可访问世界或执行注册。API 不内置 JSON 解析器。
  2. 附属自有配方类实现 `MachineRecipeDocumentProvider`，宿主会在配方重载时按与内置类型相同的应用顺序、优先级与校验规则合并进机器配方表。字段语义见 [机器配方数据包](../modpack/machine-recipes.md)。
- **运行期查询与诊断**：
  - `AddonItems`、`AddonFluids`、`AddonTools`、`AddonRecipes` 与 `GregTechMaterials.catalog()` 均要求宿主对应服务已就绪。
  - `AddonFluids` 与 `AddonRecipes` 统一使用版本中立不可变值对象 `AddonFluidStack`（不暴露加载器原生 `FluidStack`）；`null`、`Fluids.EMPTY` 或非正数量均归一化为 `AddonFluidStack.EMPTY`。
  - `AddonRecipes.RecipeMap#addDynamic` 固定以中立优先级 `0` 运行，并只接收分离物品快照与不可变流体列表；动态配方必须返回具体批次，不能返回材料单位规则（材料级规则使用 `RecipeMap#addMaterial`）。
  - 在逻辑服务端主线程按需调用 `AddonStructures.diagnose` 和 `AddonStructures.notifyChanged`。两者都不会强制加载区块。诊断会重新扫描结构，避免每 tick 调用。
  - `diagnose` 返回空列表表示本次扫描未发现问题。目标或主控所在区块未加载时返回 `StructureProblem.Unloaded`。找不到可诊断的主控或在客户端调用时返回 `StructureProblem.Unavailable`。

### 配方输入候选

`AddonRecipes.Line.itemChoices()` 和 `fluidChoices()` 按从零开始的槽号返回只读映射，覆盖单标签和局部候选。`itemTags()` 和 `fluidTags()` 只返回完全由一个标签定义的槽。修改方法的替换范围见[迁移说明](migration.md#1180-配方候选输入迁移)。

- `InputChoices<T>` 按传入顺序保存直接成员 `values` 和标签引用 `tags` 的快照。`members(registry)` 使用当前注册表展开并去重，重载后应重新查询。可以引用尚未绑定的标签。两组不能同时为空，成员不能是 `null`、`Items.AIR` 或 `Fluids.EMPTY`，标签和标签 ID 也不能为空。
- 一个槽只选一种物品或流体。同一种可从多个栈或储罐凑足用量。分组须绑定到已有的非空输入槽，物品槽不能同时声明材料单位规则。
- 局部候选的代表栈提供数量，不自动加入候选，也不推导催化剂或空容器限制。要保留投入物，显式使用 `Line.Builder.keptInputs(...)` 或 `keptFluidInputs(...)`。单物品标签沿用原有的代表栈催化剂和空容器判断。
- 材料砧的两个工件必须分占左右两侧，允许镜像摆放。保留标记按配方输入编号而非砧面位置解释：`keptInputs(1)` 要求第二件输入在场，手锤和动力锤加工后都将它留在原位。
