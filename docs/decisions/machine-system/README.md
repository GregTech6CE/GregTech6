# 主库机器的组合机制

**方块实体持有状态，按需组合组件。** 主动机器在 `tickServer` 中显式调用组件，组件不单独订阅 tick。被动端口不注册 ticker，线网和管道由网络调度。

本文描述主模组内部的组合 API。[浸泡盆示例](../../../minecraft/src/addonSample/java/example/addon/SoakingBasin.java)展示了装配方式，内置机器仍使用原有工厂和基类。附属开发者请先看[机器接入选择](../../addon/README.md#机器接入选择)。

## 构造与生命周期

- **构造**：放置、读档和无世界预览共用 [MachineDefinition](../../../minecraft/src/main/java/gregtech/content/multiblock/MachineDefinition.java)。`create` 注入规格并校验声明，方块自带规格时用 `fixed` 包装工厂。最外层工厂通过 `finish` 调用 `seal()` 冻结端口。父构造器不调用可覆写的工艺方法，读档不重建库存。
- **挂接**：[MachineBlockEntity](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/MachineBlockEntity.java) 在加载或放置后首次访问时挂接。区块卸载和 `setRemoved` 暂停访问，只有 `onLoad` 能恢复。确认换块才永久关闭旧句柄并结算掉落。
- **访问**：组件通过 `PartContext` 查询宿主并报告变更。[运行时](../../../minecraft/src/main/java/gregtech/engine/machine/runtime/DefaultMachineRuntime.java) 按生命周期、线程及读写状态判断能否访问。挂接、外部调度、缓存端口提交、批量通知前和可能换块的外部回调后，须核对区块与实体身份，不能强制加载区块。
- **世界调度**：外部调度器通过 `networkStep` 独立合并变更。暂停或移除时撤销排队与索引。

## 主库内部组件

| 职责 | 组件与规则 |
| --- | --- |
| 库存与输送 | `MachineInventory` 持有 `MachineItemStore` 和 `MachineTanks`。加工、菜单、工具和 `MachinePorts` 共用槽罐。对外提供物品快照；长量罐按实际消耗扣减，不能把 `int` 匹配快照写回。 |
| 结构与控制 | `StructureLink` 负责[结构绑定](../../architecture/packages/engine.md#多方块运行时)。`ControlPanel` 区分启停、可工作、运行、加工和完成。盖板读完上一 tick 的完成位后才能清零。 |
| 发电与热机 | `FuelCycle` 结算燃料批次，`GeneratedEnergy` 按实收包数扣减缓存。`HeatBuffer` 管理热量。 |

## 端口与能源

[ProtocolSlot](../../../minecraft/src/main/java/gregtech/content/blockentity/machine/ProtocolSlot.java) 优先使用实体直接实现的接口，否则按世界面查询宿主的固定槽。控制统一通过公开的 `MachineControl.find` 查询，由宿主实现 `MachineControl.Provider` 按面选择视图。接电设备通过 `WithMachineEnergy` 保留 `EnergyBlock` 接口，供附属识别。

物品、流体和 FE 端口可缓存视图，不能缓存权限。每次访问都要检查宿主、朝向、盖板和结构绑定，`MachinePorts` 默认不开放 `null` 面，仅保留旧式手动投料的机型显式选择 `Access.UNSIDED`。结构角色与菜单独立授权。默认组件盖板由能力外层过滤，构造端口时传 `null`，不重复过滤。裸处理器由 `NativeMachinePorts` 包装；已有逐次校验的视图用 `exposeGuardedItems` 或 `exposeGuardedFluids`。

## 存档与观察

- `writeMachine/readMachine` 按机型读写扁平键。全量重读期间禁止端口访问，读完再通知原生能力缓存。
- `SAVE` 标记保存，`INVENTORY` 包含保存及库存通知，`TRACKING` 通知跟踪客户端。最外层批次合并通知，权限变化立即生效。`FLAT` 默认发送完整更新，`FLAT_LOCAL` 不发送本地存档字段，仅多方块主控同步 `gt.formed_sync`。局部更新不能当全量存档读取。
- `RecipeMenuHost` 定义菜单访问真实槽的接口，服务端须校验实体身份、距离和权限。`RecipeObservation` 通过 `RecipeInspection` 提供只读快照，不能触发结构扫描或开工。
