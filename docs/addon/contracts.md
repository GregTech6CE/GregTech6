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

## 机器、多方块与行为

核心入口：[AddonMachineContributor](../../api/common/src/main/java/gregtech/api/addon/machine/AddonMachineContributor.java)、[MachineTuningContributor](../../api/common/src/main/java/gregtech/api/addon/machine/MachineTuningContributor.java)、[api.multiblock](../../api/common/src/main/java/gregtech/api/multiblock)、[BehaviorMachineContributor](../../api/minecraft/src/main/java/gregtech/api/addon/platform/BehaviorMachineContributor.java)、[LayoutPartContributor](../../api/minecraft/src/main/java/gregtech/api/addon/platform/LayoutPartContributor.java)、[BehaviorMachineClient](../../api/minecraft/src/main/java/gregtech/api/addon/platform/BehaviorMachineClient.java)、[LayoutPartClient](../../api/minecraft/src/main/java/gregtech/api/addon/platform/LayoutPartClient.java)。

- **声明式优先**：配方表、配方机、燃料机、多方块、部件、管道与压缩气罐优先通过纯数据声明交由宿主统一注册，严禁在声明阶段手工注册方块/方块实体/菜单或扫描世界。只有宿主内置处理器无法表达的状态机才进入 `BehaviorMachine` / `LayoutPart` 行为工厂，且 `machineTypes()` / `partNames()` 必须完整覆盖对应声明集合。
- **内置机器调参**：`MachineTuningContributor` 仅覆盖内置机器变体（`machineName + tier`），在启动期重建规格且不写入存档；多个附属对同一字段提交不同值会直接启动失败，不可用于附属自有机器或运行期动态改参。
- **显式多方块绑定**：通过 `controller.withStructure(layout)` 提交多方块；多个主控可复用同一个 `StructureLayout` 模板对象，宿主会为每个绑定按主控 `machineType` 生成独立布局副本，不注册模板名称别名。
- **约束与端口权限**：
  - `StructurePattern.count` 只校验字符层图展开结果，`StructureConstraint`（`exactly` / `sameBlock`）校验世界实际匹配结果，二者不可互代。
  - `StructurePorts` 只能在 `StructureRole` 权限内收紧面（相对主控的 `MachineFace`）、槽位与资源过滤，不能让纯壁板获得传输能力或把主控输入槽变为输出槽。
  - 主动输出与被管道抽取共用同一套端口限制，行为机多方块发能（`emitFromPorts` / `emitTo`）同样受部件角色与面约束；缓存能力每次访问都会复验成型状态与规则，结构失效或重载后立即作废。
- **行为上下文与生命周期**：
  - 每个已放置方块实体独立持有一个 `MachineBehavior` / `PartBehavior` 实例；`MachineBehaviorContext` 与 `PartContext` 仅在当前回调内有效，严禁缓存或跨线程访问。
  - 行为上下文的内部库存/流体写入绕过自动化侧准入；对外自动化过滤必须通过行为准入回调声明。
  - `onStructureFormed` / `onStructureBroken` 是服务端状态边沿回调，区块卸载也会触发失效，**严禁当作拆机掉落或退款事件**。
  - `StructureAccess.cells()` 返回最近一次成功匹配的只读快照，不触发世界重扫；行为机与部件客户端视图只暴露预先声明的 `clientState` / `field` 键，客户端回调不可做服务端权威判断。
- **预览、开窗与界面资源**：GuideME 多方块指南与建筑之杖共享同一份编译布局；已成型且归属唯一的有效部件支持在 8 格服务端距离内打开主控界面。自定义机器背景模板遵循 [GUI 模板指南](../development/gui-templates.md)（客户端资源机制，不属于公共 API）。

## 互操作与查询

核心入口：[api.energy](../../api/common/src/main/java/gregtech/api/energy)、[api.signal](../../api/common/src/main/java/gregtech/api/signal)、[api.sensor](../../api/common/src/main/java/gregtech/api/sensor)、[api.crop](../../api/common/src/main/java/gregtech/api/crop)、[api.transport](../../api/minecraft/src/main/java/gregtech/api/transport)、[MachineControl](../../api/minecraft/src/main/java/gregtech/api/platform/machine/MachineControl.java)、[api.addon.recipe](../../api/common/src/main/java/gregtech/api/addon/recipe)、[api.addon.platform](../../api/minecraft/src/main/java/gregtech/api/addon/platform)。

- **Opt-in 互操作**：附属自有方块、方块实体与传感器通过上述公开协议接入 GT 能源网络、GT 信号、温度/进度/重量/压力传感、管道连接、机器控制与作物扫描，不要继承或伪造宿主内部实现类。管道连接接口返回 `false` 仅关闭自动连接，不阻止玩家用扳手手动连管。
- **控制面边界**：`MachineControl.Provider` 仅向覆盖板、中继器与放大镜暴露声明的能力位与只读状态，不隐含完整 GT6 检测器细分状态；未实现该接口的普通方块不会被宿主包装为可控机器。
- **自定义数据包配方接入 overlay**：
  1. 在模组构造阶段调用 `MachineRecipeDocumentTypes.register(...)` 注册自定义文档类型。使用附属自己的命名空间，避开保留的 `gt6ce`、`gregtech6` 和 `minecraft`。注册窗口在 `GregTechAddons.dispatchRecipesReady` 开始时关闭。文档类型只负责将 `Map<String, Object>` 树转为追加或移除文档，不可访问世界或执行注册。API 不内置 JSON 解析器。
  2. 附属自有配方类实现 `MachineRecipeDocumentProvider`，宿主会在配方重载时按与内置类型相同的应用顺序、优先级与校验规则合并进机器配方表。字段语义见 [机器配方数据包](../modpack/machine-recipes.md)。
- **运行期查询与诊断**：
  - `AddonItems`、`AddonFluids`、`AddonTools`、`AddonRecipes` 与 `GregTechMaterials.catalog()` 均要求宿主对应服务已就绪。
  - `AddonRecipes.RecipeMap#addDynamic` 固定以中立优先级 `0` 运行，并只接收分离快照；动态配方必须返回具体批次，不能返回材料单位规则（材料级规则使用 `RecipeMap#addMaterial`）。
  - 在逻辑服务端主线程按需调用 `AddonStructures.diagnose` 和 `AddonStructures.notifyChanged`。两者都不会强制加载区块。诊断会重新扫描结构，避免每 tick 调用。
  - `diagnose` 返回空列表表示本次扫描未发现问题。目标或主控所在区块未加载时返回 `StructureProblem.Unloaded`。找不到可诊断的主控或在客户端调用时返回 `StructureProblem.Unavailable`。

### 配方输入候选

`AddonRecipes.Line.itemChoices()` 和 `fluidChoices()` 按从零开始的槽号返回只读映射，覆盖单标签和局部候选。`itemTags()` 和 `fluidTags()` 只返回完全由一个标签定义的槽。修改方法的替换范围见[迁移说明](migration.md#1180-配方候选输入迁移)。

- `InputChoices<T>` 按传入顺序保存直接成员 `values` 和标签引用 `tags` 的快照。`members(registry)` 使用当前注册表展开并去重，重载后应重新查询。可以引用尚未绑定的标签。两组不能同时为空，成员不能是 `null`、`Items.AIR` 或 `Fluids.EMPTY`，标签和标签 ID 也不能为空。
- 一个槽只选一种物品或流体。同一种可从多个栈或储罐凑足用量。分组须绑定到已有的非空输入槽，物品槽不能同时声明材料单位规则。
- 局部候选的代表栈提供数量，不自动加入候选，也不推导催化剂或空容器限制。要保留投入物，显式使用 `Line.Builder.keptInputs(...)` 或 `keptFluidInputs(...)`。单物品标签沿用原有的代表栈催化剂和空容器判断。
- 材料砧的两个工件必须分占左右两侧，允许镜像摆放。保留标记按配方输入编号而非砧面位置解释：`keptInputs(1)` 要求第二件输入在场，手锤和动力锤加工后都将它留在原位。
