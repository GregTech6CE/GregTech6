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

### 物品形态绑定

`MaterialRegistrar.registerForm` 只请求生成资格。要给**已有物品**声明身份，在两端附属 JAR 的 `META-INF/services/gregtech.api.addon.platform.AddonFormContributor` 写入实现类的全限定名。每个附属只提供一个实现，宿主按 `addonId()` 排序，在并行 common setup 的工作线程上、物品注册后和形态冻结前调用。注册器只在该回调内可用，不要从 `onRecipesReady` 迟注册。代码声明非法或同级冲突导致启动失败。

示例：假设 `ExampleItems.COPPER_WIRE` 和 `ExampleItems.IRON_ORE` 是附属已注册的 `Item`，`ExampleItems.readHost(stack)` 返回宿主路径，损坏时返回 `null`。

```java
import gregtech.api.addon.platform.AddonFormContributor;
import gregtech.api.addon.platform.FormRegistrar;
import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialForm;
import java.util.Map;

public final class ExampleForms implements AddonFormContributor {
    @Override public String addonId() { return "example"; }

    @Override public void register(FormRegistrar forms) {
        forms.bind(ExampleItems.COPPER_WIRE,
                new MaterialForm(new FormKey("wireGt01"), new MaterialKey("Copper"), Map.of()));
        var host = new DataKey("gt6ce", "host");
        var ore = new MaterialForm(new FormKey("ore"), new MaterialKey("Iron"),
                Map.of(host, new MaterialForm.IdRef(new DataKey("gt6ce", "stone"))));
        forms.bindDynamic(ExampleItems.IRON_ORE, ore, stack -> {
            String id = ExampleItems.readHost(stack);
            return id == null ? null : Map.of(host, new MaterialForm.IdRef(new DataKey("gt6ce", id)));
        });
    }
}
```

`bindDynamic` 只允许读取声明的结构角色，不能改变形态、主材料、角色键集或值的类型。提取器收到独立栈副本，应可并发、确定性执行，不查询世界、其他绑定或物理成分。返回 `null` 或无效角色时，栈查询无结果，不回退到基型。宿主 ID 和静态数据包声明的规则一致，见[物品形态数据包](../modpack/item-forms.md)。

冻结后可通过 `AddonItems.formOf(item)` 查询目录基型，通过 `AddonItems.formOf(stack)` 读取栈态身份；改名、受损或显式 Empty 不会抹掉身份。`AddonItems.usableFormOf(stack)` 还排除受损与 Empty，但不保证可消耗、等量替换或回收。`AddonItems.isNative(item)` 只看原生登记来源，附属显式绑定也不变成原生实现。物理成分仍查 `AddonItems.composition(stack)`；其前缀字段是兼容投影，不能用来推断身份。重载后重新查询，不按物品缓存动态角色。

## 机器与多方块

核心入口：[AddonMachineContributor](../../api/common/src/main/java/gregtech/api/addon/machine/AddonMachineContributor.java)、[MachineTuningContributor](../../api/common/src/main/java/gregtech/api/addon/machine/MachineTuningContributor.java)、[LayoutPart](../../api/common/src/main/java/gregtech/api/addon/machine/LayoutPart.java)、[api.multiblock](../../api/common/src/main/java/gregtech/api/multiblock)。

- **机器声明**：通过 `recipeTables()` 提交 [RecipeTable](../../api/common/src/main/java/gregtech/api/addon/recipe/RecipeTable.java) 配方表和燃料表，通过 `addonMachines()` 提交 [RecipeMachine](../../api/common/src/main/java/gregtech/api/addon/recipe/RecipeMachine.java)（标准加工或换皮）和 [FuelGenerator](../../api/common/src/main/java/gregtech/api/addon/machine/FuelGenerator.java)（标准燃料发电）。宿主负责注册和运行。声明阶段只返回数据，不注册方块、方块实体或菜单，也不扫描世界。
- **动态配方**：在 `onRecipesReady` 用 [AddonRecipes](../../api/minecraft/src/main/java/gregtech/api/addon/platform/AddonRecipes.java)`.map(name).addDynamic(provider)` 添加无状态查询。根据输入返回具体批次，不匹配时返回 `null`，不在查询中扣料或推进机器。**当前平台 API 的限制**：`addDynamic` 尚不能声明物品和流体准入条件或最小罐容量；它只影响查询，不会像主库内部的动态准入声明那样开放投料和注液。例如，空表仅注册耗水的动态配方时，`find` 能匹配水，机器的空罐却仍会拒绝注水。
- **独立机器**：需要自定义加工逻辑、tick、库存、存档、菜单或渲染时，附属通过加载器自行注册和实现机器，可只接[互操作协议](#互操作与查询)，也可[直接复用主库](#直接复用主库)。声明式机器不提供行为注入。
- **内置机器调参**：`MachineTuningContributor` 仅覆盖内置机器变体（`machineName + tier`），在启动期重建规格且不写入存档；多个附属对同一字段提交不同值会直接启动失败，不可用于附属自有机器或运行期动态改参。
- **显式多方块绑定**：配方机选择 `largeRecipe()`，燃料发电机选择 `multi()`，构建后通过 `controller.withStructure(layout)` 提交。多个主控可复用同一个 `StructureLayout` 模板对象，宿主会为每个绑定按主控 `machineType` 生成独立布局副本，不注册模板名称别名。
- **结构部件**：`layoutParts()` 可提交普通外壳或耗能条件部件。后者须同时声明 `energyInput(input)` 和 `condition(perTick)`，指定输入面、包大小范围和容量。条件部件每 tick 从自己的缓冲扣能，不依赖主控是否运行。大型配方机要求所有条件部件均满足供能条件才能加工。
- **约束与端口权限**：
  - `StructurePattern.count` 只校验字符层图展开结果，`StructureConstraint`（`exactly` / `sameBlock`）校验世界实际匹配结果，二者不可互代。
  - `StructurePorts` 只能在 `StructureRole` 权限内收紧面（相对主控的 `MachineFace`）、槽位与资源过滤，不能让纯壁板获得传输能力或把主控输入槽变为输出槽。
  - 主动输出与被管道抽取共用同一套端口限制。缓存能力每次访问都会复验成型状态与规则，不能在结构失效或重载后沿用旧权限。
- **预览、开窗与界面资源**：GuideME 多方块指南与建筑之杖共享同一份编译布局；已成型且归属唯一的有效部件支持在 8 格服务端距离内打开主控界面。自定义机器背景模板遵循 [GUI 模板指南](../development/gui-templates.md)（客户端资源机制，不属于公共 API）。

### 直接复用主库

这条路径使用[主模组开发包](README.md#主模组开发包)，不属于 SDK 契约。宿主装配和按面查询见 [MachineBlockEntityTest](../../minecraft/src/test/java/gregtech/engine/machine/runtime/MachineBlockEntityTest.java)。方块、实体类型、服务端 ticker 和开窗交互由附属注册。

- **构造**：继承 [MachineBlockEntity](../../minecraft/src/main/java/gregtech/content/blockentity/machine/MachineBlockEntity.java)，按[机器组合机制](../decisions/machine-system/README.md)在构造期装配组件。放置和读档使用同一工厂，最外层用 `MachineDefinition.finish` 或 `fixed` 冻结端口。
- **结构**：多方块实现 `TrackedMultiblock` 并调用 `installStructure(this)`。布局数据可以共享，`LayoutStructures.definition(this, ...)` 绑定当前主控的位置和朝向，不能跨实例复用。通过结构部件传输时还需实现 [MultiblockPortOwner](../../minecraft/src/main/java/gregtech/engine/multiblock/MultiblockPortOwner.java)，按角色提供端口。
- **加工与菜单**：在 `tickServer` 检查结构、条件部件和停机信号，按需调用 `MachineRecipeLine`。继承的盖板由宿主调度。菜单和自动化共用槽罐，产物槽禁止放入，快捷移入范围只包含输入槽。
- **存档与拆除**：在 `writeMachine/readMachine` 中保存和还原库存、作业及私有字段。区块卸载只暂停访问；换块时关闭旧端口并结算掉落。
- **加载器能力**：Forge 复用 [GTBlockEntity](../../minecraft/src/bridge/java/gregtech/bridge/blockentity/GTBlockEntity.java) 的能力查询。NeoForge 的 [NeoContent](../../minecraft/versions/1.21.1-neoforge/src/main/java/gregtech/platform/neoforge/registry/NeoContent.java) 只为 GT 登记的类型注册。附属自有机器继承 `GTBlockEntity` 时，在自己的 `RegisterCapabilitiesEvent` provider 中委托 `resolveItemCapability`、`resolveFluidCapability`、`resolveEnergyCapability` 即可自动继承覆盖板侧向门控与宿主移除守卫；若附属通过 `RegisterCapabilitiesEvent` 向已有 GT 宿主额外挂载独立的物品/流体 handler，不再由全局 Mixin 自动拦截，需在 provider 内显式检查 `side != null && be instanceof GTBlockEntity.SidedAccess access && access.filtersSide(side)` 并经 `access.filterItems` / `access.filterFluids` 包装，未显式接入时遵循 NeoForge 原生 provider 顺序。

## 互操作与查询

核心入口：[api.energy](../../api/common/src/main/java/gregtech/api/energy)、[api.signal](../../api/common/src/main/java/gregtech/api/signal)、[api.sensor](../../api/common/src/main/java/gregtech/api/sensor)、[api.crop](../../api/common/src/main/java/gregtech/api/crop)、[api.transport](../../api/minecraft/src/main/java/gregtech/api/transport)、[MachineControl](../../api/minecraft/src/main/java/gregtech/api/platform/machine/MachineControl.java)、[api.addon.recipe](../../api/common/src/main/java/gregtech/api/addon/recipe)、[api.addon.platform](../../api/minecraft/src/main/java/gregtech/api/addon/platform)。

- **Opt-in 互操作**：附属自有方块、方块实体与传感器通过上述公开协议接入 GT 能源网络、GT 信号、温度/进度/重量/压力传感、管道连接、机器控制与作物扫描，不要求继承 GT 基类，已有其他基类的实体也能使用。附属自己负责服务端 tick、库存、原生储罐、`Codec` 存档、同步和加载器能力，GT 不接管其生命周期。管道连接接口返回 `false` 仅关闭自动连接，不阻止玩家用扳手手动连管。
- **能源类型**：`EnergyType.of("Custom")` 允许使用自定义名称，但不会向 GT 注册新类型。配方机的主、副能源输入、耗能条件部件的输入和燃料发电机的输出只接受内置能源类型；宿主会拒绝使用未知类型的声明。大型配方机主控按面区分主、副输入及各自额定范围。同种能源的输入面不能重叠；旧式无面请求优先副口，结构的 `ENERGY_INPUT` 则明确进入主口。
- **能源传输**：附属自有方块实体实现 [EnergyBlock](../../api/minecraft/src/main/java/gregtech/api/addon/platform/EnergyBlock.java) 声明能源类型与输入输出面。向 GT 机器或线缆供能时，调用目标的 `doEnergyInjection`，传入**接收方的面**，按实际接受的包数扣能。模拟不预留容量；`null` 面表示无方向调用，电线要求指定已连接的面。
  - 平台服务绑定后，[AddonEnergy](../../api/minecraft/src/main/java/gregtech/api/addon/platform/AddonEnergy.java) 的 `inject`、`extract` 和 `EnergyBlock` 的默认注入、抽取在能源类型未知或为 `null` 时返回 `0`，不调用存储逻辑。
  - 对内置能源，`AddonEnergy` 调用 GT 原生端点自身的传输入口；对附属端点，按默认能量包规则判断是否调用 `doInject` 或 `doExtract`。附属若自行覆写注入或抽取入口，直接调用该入口时由覆写实现负责校验。
  - 返回包数不等于存入的能量。例如[标准配方机的结构输入](../decisions/machine-system/README.md#端口与能源)停机时拒收，开机时可能消耗欠压包而不增加储量。模拟只预测回执，不能据此扣能。
- **热量**：通过 `EnergyBlock` 声明 [EnergyType.HU](../../api/common/src/main/java/gregtech/api/energy/EnergyType.java) 的接收面、包规格和注入逻辑。GT 热源按面传输能量包，不会查询无方向的 [HeatHandler](../../api/common/src/main/java/gregtech/api/machine/HeatHandler.java)；仅实现后者不能从燃烧室或换热器接收热量。
- **信号**：GT 信号源和接收端分别实现 `GtSignalSource` 与 `GtSignalReceiver`。
- **控制面边界**：用 `MachineControl.Provider` 按世界面返回控制视图，拒绝访问的面返回 `null`。调用方用 `MachineControl.find` 查询当前实体，检查可用性和支持的操作再发出控制请求。进度和能量只读；不要从运行状态推断刚刚完成或可开工。
- **自定义数据包配方接入 overlay**：
  1. 在模组构造阶段调用 `MachineRecipeDocumentTypes.register(...)` 注册自定义文档类型。使用附属自己的命名空间，避开保留的 `gt6ce`、`gregtech6` 和 `minecraft`。注册窗口在 `GregTechAddons.dispatchRecipesReady` 开始时关闭。文档类型只负责将 `Map<String, Object>` 树转为追加或移除文档，不可访问世界或执行注册。API 不内置 JSON 解析器。
  2. 附属自有配方类实现 `MachineRecipeDocumentProvider`，宿主会在配方重载时按与内置类型相同的应用顺序、优先级与校验规则合并进机器配方表。字段语义见 [机器配方数据包](../modpack/machine-recipes.md)。
- **运行期查询与诊断**：
  - `AddonItems`、`AddonFluids`、`AddonTools`、`AddonRecipes` 与 `GregTechMaterials.catalog()` 均要求宿主对应服务已就绪。
  - `AddonFluids` 与 `AddonRecipes` 统一使用版本中立不可变值对象 `AddonFluidStack`（不暴露加载器原生 `FluidStack`）；`null`、`Fluids.EMPTY` 或非正数量均归一化为 `AddonFluidStack.EMPTY`。
  - 独立机器用 `AddonRecipes.map(name).find(items, fluids, needsOutputs, inputSlots, outputSlots)` 查询匹配行，未匹配时返回 `null`。查询不消费输入，附属负责实际扣料和交付。
  - `AddonRecipes.RecipeMap#addDynamic` 固定以中立优先级 `0` 运行，并只接收分离物品快照与不可变流体列表；动态配方必须返回具体批次，不能返回材料单位规则（材料级规则使用 `RecipeMap#addMaterial`）。
  - 在逻辑服务端主线程按需调用 `AddonStructures.diagnose` 和 `AddonStructures.notifyChanged`。两者都不会强制加载区块。诊断会重新扫描结构，避免每 tick 调用。
  - `diagnose` 返回空列表表示本次扫描未发现问题。目标或主控所在区块未加载时返回 `StructureProblem.Unloaded`。找不到可诊断的主控或在客户端调用时返回 `StructureProblem.Unavailable`。

### 配方输入候选

`AddonRecipes.Line.itemChoices()` 和 `fluidChoices()` 按从零开始的槽号返回只读映射，覆盖单标签和局部候选。`itemTags()` 和 `fluidTags()` 只返回完全由一个标签定义的槽。修改方法的替换范围见[迁移说明](migration.md#1180-配方候选输入迁移)。

- `InputChoices<T>` 按传入顺序保存直接成员 `values` 和标签引用 `tags` 的快照。`members(registry)` 使用当前注册表展开并去重，重载后应重新查询。可以引用尚未绑定的标签。两组不能同时为空，成员不能是 `null`、`Items.AIR` 或 `Fluids.EMPTY`，标签和标签 ID 也不能为空。
- 一个槽只选一种物品或流体。同一种可从多个栈或储罐凑足用量。分组须绑定到已有的非空输入槽，物品槽不能同时声明材料单位规则。
- 局部候选的代表栈提供数量，不自动加入候选，也不推导催化剂或空容器限制。要保留投入物，显式使用 `Line.Builder.keptInputs(...)` 或 `keptFluidInputs(...)`。单物品标签沿用原有的代表栈催化剂和空容器判断。
- 材料砧的两个工件必须分占左右两侧，允许镜像摆放。保留标记按配方输入编号而非砧面位置解释：`keptInputs(1)` 要求第二件输入在场，手锤和动力锤加工后都将它留在原位。
