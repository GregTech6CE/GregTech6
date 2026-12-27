# gametest：GameTest 运行时测试

## 验证方式

GameTest 在真实 Minecraft 世界中验证运行时行为：配方加载、`RecipeManager` 查找、合成网格匹配与产出、`RecipeMap` 注册与删除、机器 tick 与状态、多方块成形、管道/线缆网络与能力交互等。它补足 JUnit 无法覆盖的游戏对象、注册表与资源加载；不依赖真实 Minecraft 服务器或注册表的纯规则与可 Mock 逻辑应优先写成 [junit](junit.md) 的 `*Test.java` 单元测试，不要为纯逻辑启动 GameTest 服务器。

GameTest 不接入 `check` 或 CI，只在本地通过两个节点的 `runGameTestServer` 运行。修改配方加载、匹配、产出与重载，方块实体、机器 tick、输入消耗、输出阻塞与能量状态，多方块成形与结构追踪，管道/线缆调度，或基础方块交互时执行。

## 验证原理

### 位置

- 共享测试：`minecraft/src/test`，由 Stonecutter 生成到两个节点的 `test` source set。其中 `*Tests.java`（含 `@GameTestHolder`）由 `runGameTestServer` 执行，`*Test.java`（不含 `gregtech.gametest` 包与 GameTest 注解）由 `:minecraft:<node>:test` 的 JUnit 5 + Mockito 运行。
- 版本专属测试：`minecraft/versions/<node>/src/test`，仅用于加载器 API 差异（例如 `1.21.1-neoforge` 的组件与旧数据迁移回归）。
- GameTest 测试类：`gregtech.gametest`（及少量业务包）下按场景拆分，覆盖配方、引擎契约、多方块、物品管道及线缆/流体调度等运行时回归。
- 案例表：`minecraft/src/test/resources/gregtech/gametest/crafting-issue-cases.tsv`。
- 结构模板：`minecraft/src/test/templates/test_empty.nbt`。

### 运行时覆盖与边界

`ItemFilterTests` 覆盖幽灵槽逐槽切换精确匹配与仅匹配物品类型、菜单同步、旧档模式推断和拆放后的状态保留。用药水、不同材质的工具和带数据的物品检查侧面转运、白名单对物流倾倒的预留及流体匹配边界；材料形态过滤器只接受可识别的样品，不支持逐槽切换。

`FilterCoverTests` 检查物品筛选与取回覆盖板按物品类型匹配、同种样品重复点击不改写、异种样品直接覆写、工具交互优先，以及取回时保留实物的耐久和附加数据。旧档用例载入带耐久和旧通配标志的黑名单样品，验证软锤清空后仍为黑名单、撬棍拆下能与新配置的覆盖板堆叠，且直接破坏主机也得到相同配置。

`FilterCoverTests` 用上下各接一只储罐的罐装机，对照侧面能力模拟与通电后的自动吸排。过滤器拒绝时，机器和相邻储罐的水量都不能变；关闭自动收发不应封住侧面能力，盖板也不限制内部无面访问。

其中 `brokenHostsDropDetachedCovers` 统计破坏位置周围两格内的同类掉落物。Forge 复用测试世界时可能读到上轮残留实体。遇到计数异常，保留现场，用新的 `-PgameTestDirectory` 原样重跑，再对照两次的实体位置、年龄和数量。

`MachineRecipeExecutionTests.cachedRecipePortsFollowTheWorldFaceNotTheMachine` 在离心机上缓存物品、流体和控制视图，转向、触发卸载与恢复回调、原位换机后重用旧句柄，检查访问权和实际扣量。回调不代替真实跨区块卸载。同组用例检查焦炉续火和停机读档灭灯、聚变欠费与部分交付；直接驱动成型位不替代真实结构验收。

`RecipeProcessorJobStateTests` 还覆盖旧焦炉双槽、低温塔现行槽罐键、药水槽顺序、缺项清空和超过 `int` 的带数据流体重读。`FluidToolAccessTests` 检查燃料机缺失罐的重读和反应堆工具句柄暂停。`MachineRuntimeTests` 检查 SDK 空跟踪包误用、组件区改名与重读结果、储罐缓存端口和工具视图、蒸汽机在线重读面配置和工作台覆盖板边界。`ControllerLifecycleTests` 检查避雷针与刷怪抑制场在原生卸载、回载和移除时的行为；`MultiblockPortApiTests` 检查部件和通用桥暂停后的控制句柄。`RecipeDisplayTests` 对照真实菜单槽、检查副本和长量流体差量；`MultiblockDeclarationTests` 对照注册、放置、读档和无世界预览的结构与端口。

`AnvilAutomationTests` 对照不同活塞引擎和锅炉，`EnergyNodeCapabilityLifecycleTests` 检查转换器的 GT 与 FE 入口及失效。`MultiblockDeclarationTests` 比较后轴受阻时的结算，`LargeCrucibleCavityTests` 检查未成型大坩埚散热与拒绝进料。`MoldDropTests` 和 `MoldMultiCavityTests` 通过实际能力检查模具的浇铸、取件及 Jade 空罐隐藏。`MoldDropTests` 还验证卸载和熔毁后旧浇口不能继续浇铸或熔毁同位替换物。

`CrucibleFluidTests` 对照水瓶的物品能力、手持倒罐和罐装机选方。坩埚只保存材料量，指定抽取时不能从请求复制附加数据；用普通水、流动水和按量抽取核对实际扣量。`ToolRotationTests` 通过附属配方接口注册双工件配方，比较通用扣料、手锤和动力锤在镜像摆放时保留的工件。

`ManualToolRecipeFamilyTests` 与 `ElectricToolRecipeFamilyTests` 覆盖动态工作台配方家族在真实注册表下的精确焦点查询、瞬态原版配方构造（供 `+` 填格与 AE2 合成样板编码）、展开工具催化剂的可用性与余料绑定、紧凑 `DISPLAY_ONLY` 同步轮播摘要以及原生代表样本隐藏范围；实际 EMI/JEI 渲染、轮播相位、工具提示排版与 AE2 终端交互仍需游戏内确认。

物品管道的 `ItemPipeRoutingTests` 覆盖最近出口饱和后续搜、逐路径带宽、库存更换与提前唤醒、含水状态和普通盖板不重建、取回器与 I/O 失效、拆管恢复及卸载回调保护。夹具使用竖直柱避免相邻测试互相连接；卸载用例只验证回调使快照失效，真实跨区块卸载与重新加载仍需游戏内确认。

管道与料斗的放置连接由 `PipePlacementTests` 走真实 `BlockItem` 放置路径检查：管道对着物品/流体容器放下时接上点击面，料斗与队列料斗喷口对着管道放下时接上该管道面。玩家手持放置的手感、手臂朝向与潜行表现仍需游戏内确认。

`TransportSchedulingTests.addonEnergyPortCanPowerNativeWire` 用只依赖公开能源 API 的附属端口，检查 GT 对端口的注入与抽取，以及端口经 GT 电线给充电工作台中的电池供电。未连接面拒收，模拟不扣能，实际传输只扣一次并计入线损。`TransportSchedulingTests.unsupportedEnergyIsRejectedBeforeTransfer` 检查未知和 `null` 能源类型在注入、抽取时均返回 `0`，不进入存储逻辑。

多方块回归通过 `StructureApiTestAddon` 从公共 SPI 声明配方机、燃料发电机和结构部件，不直接调用内部注册器。测试的 `gt6ce_api_test` 命名空间只存在于 test source set，GameTest 本身仍使用 `gt6ce` 命名空间。`MultiblockStructureApiTests` 检查实际候选数量、同一标签内换方块时的失效、重复层匹配及拆除后的部件归属释放；不代替客户端预览或全部原版机器业务功能验收。

上述生命周期用例还检查固定和重复层部件的 `design`：成型时应用，失效时恢复，修复及拆除后不残留；更新包必须携带同一编号。这只验证服务端状态和同步负载，实际贴图切换、渲染层及 Jade 的 Shift 展开仍需客户端验收。

端口用例使用真实代理壁板的 Forge/NeoForge 能力调用，检查四个水平朝向、重复层、输入输出面、槽位选择、物品 ID/流体标签过滤、无方向调用限制、模拟不消耗、流体不混合，以及拆除和布局重载后缓存能力的权限变化。另检查所有通用配方主控对 `FLUID_INPUT`、`FLUID_IO`、`ITEM_IO` 的接入，验证越界槽位和未知资源配置会被拒绝。

`MultiblockPortApiTests` 使用声明式机器检查单方块配方加工、耗能条件部件对大型配方机的启停限制，以及燃料涡轮消耗柴油后从结构输出口发能时的面限制、实际扣减与拒绝后守恒。其中 `conditionPartGatesRecipeProcessing` 还核对条件部件的服务端更新包：绑定时带有主控位置和部件角色，解绑后不再携带这两项。客户端交互仍需实机验收。

主动输出回归检查四朝向、槽位与过滤交集、模拟后实际扣减和拆除后的停传。诊断回归从公开入口检查数量差额、材料不一致、可选方块、重复层、占用主控和未加载区块，并确认查询不改变归属、不加载区块。客户端放大镜排版及全部内置机器生产行为仍需游戏内验收。

`MultiblockStructureApiTests.partsOpenTheControllerMenuAndInvalidateWithTheStructure` 经真实服务端右键入口检查端口、普通方块和重复层部件开窗，以及潜行、液体容器、距离和拆除后的失效。大型结构还需确认距离超过主控八格时，部件开窗保持有效并使用主控真实库存；客户端画面和工具、覆盖板的完整操作链仍需游戏内验收。

端口回归同时覆盖关闭闸门、面输出到空气的物品守恒，以及同流体多个输出槽的背压。菜单回归检查主方块和部件一致的 8 格边界。

### 配方回归案例表

材料领域的运行时回归已不再依赖 `MaterialBaselineTests` 和一次性 TSV 快照。材料成分、回收与分解的纯规则由 JUnit 覆盖；资源重载、JEI／EMI 配方显示与双平台客户端行为仍按[游戏内人工验收](manual-ingame.md)执行。材料契约见[材料系统设计](../../../decisions/material-system/README.md)。

`MaterialReloadTests` 通过两次真实资源重载检查所有材料和别名仍指向原对象、物品注册键集合不变、特殊工艺和浸泡槽配方不累积以及印记代次更新，并注入失败检查基线恢复和旧印记保留。

`SpecialProcessRecipeTests` 检查特殊工艺的已发布流体绑定与不限形态试剂、缺失产物拒绝、王水配方完整发布和唯一归属、过硫酸盐四种投料组合与试剂／水标签收敛、洗矿／造纸／切割机／烘干与蒸馏的 `gt6ce:any_water` / `gt6ce:undistilled_water` 运行时匹配以及 IC2 冷却液的蒸馏水与未蒸馏水区分、汞浴浸洗与汞相／钛铁熔炼行，以及竹／橡胶木／处理木粉的造纸候选输入。`MachineRecipeExecutionTests` 另以离心机实体流体能力覆盖 100,000 mB 水同位素标签进液扩容、启动与消耗回归。

- `SpecialProcessRecipeTests` 还检查浸洗与木板候选、木粒产量与用胶量、木台阶石化不能混投、两种批量的泡沫颜色，以及面板染液的查找、展示成员和移除。检查注册表时区分已移除的私有路径和保留的石粉、面板标签。
- `RecipeMapRegistrationTests` 检查空候选和缺失标签 ID 在构造时被拒绝、合法未绑定标签可保留，以及仅流体分组和混合输入行中的普通物品槽按物品标识移除。`MaterialTagConvergenceTests` 用数据包重载验证通用形态标签对造纸候选的影响。
- `CraftingRecipeIssueSmokeTests` 检查压印原料不发布全局模具标签，铁系小块可用而铜系不可用，砖块和木棍可用，长杆需要两个独立原料槽。`CraftingAlternativeTests` 进一步检查双槽原料的同族约束和形态转换的可合成范围。
- `RecipeInputSourceTests` 检查发动机、长距离传输设备和活塞保留原配方 ID，槽内候选生效且旧分组停止发布。材料单位来源页与挤压机模具、液化炉回收配方的可用输入按实际查询结果对照。
- `MaterialTagConvergenceTests` 检查气态砹和熔融砹的独立注册、误生成父标签的移除、通用储存块的单一可逆形态，以及 GT 工具与原版采集等级的分离。外部钢杆在初次加载、标签重载增删时，对照挤压机钢板配方和查看器来源列表。`SpecialProcessRecipeTests` 另对照王水配方检查目标和试剂标签。

材料测试附属还重复请求已有朱砂粉，验证碎解机仍发布三个源产物槽；特殊工艺用 `Fe` 和 `casingSmall` 检查规范化后的形态绑定与配方发布。

`MaterialProcessingRecipeTests` 分别验证非矿材料不注册原矿和碎矿、钢原矿破碎、鱼肉与兽肉研磨，以及烟熏炉和高炉的配方分流。烟熏炉将生兽肉粉制成熟兽肉粉（`dust`），将生鱼肉粉制成熟鱼肉（`ingot`），高炉必须拒绝这两种输入。木擀面杖与木瓶子箱配方检查钢叶、炙热钢叶不能充当木材。`SpecialProcessRecipeTests` 验证 8 种木材的杆和长杆水切割产物，造纸候选输入必须接受指定木粉并排除石化木、钢叶和炙热钢叶。

针对性回归用数据表维护，不为每个 issue 新建测试类、namespace 或结构模板。GameTest 表是运行时权威，只保留 R 级运行时行；静态源检查由 core 的 `crafting-issue-static-cases.tsv` 维护。

引擎契约不属于某个配方 issue，例如 `RecipeMap` 的注册、删除与碰撞判定，直接放在 `minecraft/src/test` 的独立测试类里，参考 `RecipeMapRegistrationTests`。

#### 全量表

`minecraft/src/test/resources/gregtech/gametest/crafting-issue-cases.tsv`。每行一个 issue 回归案例，同一 issue 可以有多行。单输入形态转换中，单 variant 在任意槽匹配；多 variant 按完整网格的槽位序号（从 0 开始，行优先）取模选择输出（见 `setup`）；多放物品的网格不匹配。多物品配方由 pattern/相对位置区分输出，不适用这条规则。

表头：

| 列 | 用途 |
| --- | --- |
| `issue` | issue 编号；失败信息和覆盖检查使用。 |
| `recipe` | 配方 id 或 `prefix:<path>`。 |
| `level` | 断言级别；当前固定为 `R`。 |
| `expected_type` | 期望的 recipe serializer id。 |
| `expected_pattern` | 保留列；R 行留空。 |
| `result_item` | 期望的结果物品 id。 |
| `result_count` | 期望的结果数量。 |
| `setup` | 网格构造动作。 |
| `notes` | 自由文本，测试不解析。 |

空单元格写 `-`。

**`issue`**

填 issue 编号（如 `176`）。每个 issue 至少一行；失败信息会带上 `#issue recipe`。新增一个此前未覆盖的 issue 编号时，要同步更新测试类的 `RUNTIME_ISSUES`；给已有 issue 追加行只需改表。

**`recipe`**

- 精确 id：如 `minecraft:paper`、`gt6ce:tool_blocks/sap_bag`。
- `prefix:<path>`：同前缀的配方族，如 `prefix:hand_material/craft/rotor/`。测试只扫描 `gt6ce` 命名空间，按 `RecipeManager` 迭代顺序取第一个 serializer 和 ingredients 都匹配的配方；需要稳定选择时写精确 id。适合一个 issue 对应整族材料变体、表里只放代表行的情况。
- 位置敏感的多物品配方：写精确 recipe id；同一组输入的不同相对位置是不同 recipe。

**`level`**

当前只使用 `R`：构造网格，断言 `matches` 和 `assemble`，使用 `recipe`、`expected_type`、`setup`、`result_item`、`result_count`。静态形状、tag 成员和存在性检查不在本表维护。

**`expected_type`**

填 `BuiltInRegistries.RECIPE_SERIALIZER` 的 key，如 `gt6ce:tool_shaped`、`minecraft:crafting_shapeless`、`gt6ce:tool_repair`。留空时测试跳过 serializer 检查，R 案例应填写。

**`expected_pattern`**

保留列，R 行留空。

**`result_item`**

期望的结果物品 id，如 `minecraft:stick`、`gt6ce:sap_bag`。R 行的形态转换可以留空：此时只断言结果非空和 `result_count`。

**`result_count`**

期望的结果数量，如 `9`、`36`、`4`。不需要断言时留空；`reject@` 用法留空。

**`setup`**

| setup | 含义 |
| --- | --- |
| `fill` | 按配方自身的 ingredients 填网格；shaped 按 width×height pattern（多物品相对位置由 pattern 决定），shapeless 用 3×3 网格按列表顺序填入。 |
| `one@<slot>/<W>x<H>` | 仅用于单输入形态转换；在 `<W>×<H>` 网格的第 `<slot>` 槽放一个物品，物品取自配方的第一个可用 ingredient。例如 `one@4/3x3` 是 3×3 中心。 |
| `reject@<slot>[,<slot>]/<W>x<H>` | 仅用于单输入形态转换；把同一物品放入列出的多个槽，断言配方不匹配。例如 `reject@0,1/2x2`。 |

多 variant 形态转换的 `one@` 槽位要按 GT6 源数据的取模规则选择输出：例如 `blockIngot → ingot` 与 `blockIngot → chunkGt` 在槽位序号为偶数/奇数时切换。这里的序号是完整网格从 0 开始、按行优先的槽位序号：2×2 为 0–3，3×3 为 0–8。

多物品配方（例如工具与电路的不同相对位置）不适用这条取模规则；它们由 pattern/相对位置区分输出。此类案例写精确 recipe id，用 `fill` 按该配方的 pattern 填格，不要用 `one@`/`reject@`。当前 `setup` 只支持单输入的 `one@`/`reject@` 和按 pattern 的 `fill`；需要任意多物品槽位排布时，先扩展 `setup`。

**`notes`**

自由文本，记录该行针对的 issue 行为；测试不读取。

### 结构模板

GameTest 只保留一份 canonical 模板 `minecraft/src/test/templates/test_empty.nbt`，空场地范围为 6×5×5，供测试代码自行搭建方块。由 `minecraft/build.gradle` 的 `processTestResources` 按节点映射到 `data/gt6ce/structures`（1.20.1）或 `data/gt6ce/structure`（1.21.1）。

不要把 NBT 放进 `gradle/`、`src/main/resources` 或每个版本节点各复制一份；单 namespace `gt6ce` 配单模板即可。复杂结构可以在测试代码中用 `setBlock` 和 helper 搭建，只有确实需要复用的复杂布局才增加模板。

### 维护规则

- 所有 `src/test` 默认常驻；不要恢复测试目录的 ignore 规则。
- 修改结构模板尺寸后重跑所有既有 GameTest。
- GameTest 保持单 namespace `gt6ce`、单结构模板；测试类保持少量，用例优先用数据表扩展。
- 不新增 per-issue JavaExec 任务；不为每个 issue 建类、namespace 或 NBT。
- 平台脚本只保留 `gameTestServer` 所需的最小接线，不改现有 mods 注入。
- 生产 `jar`/`distributionJar` 不得包含测试类、NBT 或 TSV。
- GameTest 类（`*Tests.java`）与 `META-INF/services/*` 测试 SPI 夹具不得引入 `org.junit.*` 或 `org.mockito.*`；JUnit 单元测试（`*Test.java`）不得携带 `@GameTestHolder`、`@EventBusSubscriber` 或 `@Mod`。
- 共享测试放 `minecraft/src/test`；只有 loader API 差异才放版本节点。

## 注意事项

- 两个节点分别运行；只运行一个节点时，明确写出未覆盖节点。
- 首次运行会下载游戏资源；EULA 由运行环境处理，不把 `eula.txt` 提交到仓库。
- 不放宽断言或跳过用例来绕过失败。
- 核对游戏日志中实际执行和通过的测试数；加载器在启动失败后也可能返回零退出码，不能只看 Gradle 的 `BUILD SUCCESSFUL`。
- 运行目录与堆参数按需指定，完整输出放 `work/<任务名>/`。

## 运行命令

```bash
./gradlew :minecraft:1.20.1-forge:runGameTestServer
./gradlew :minecraft:1.21.1-neoforge:runGameTestServer

# 指定堆与运行目录
./gradlew :minecraft:1.20.1-forge:runGameTestServer -PgameTestHeap=4g -PgameTestDirectory=../../../work/gametest-forge
./gradlew :minecraft:1.21.1-neoforge:runGameTestServer -PgameTestHeap=4g -PgameTestDirectory=../../../work/gametest-neoforge
```

`-PgameTestDirectory` 由 Gradle 按节点项目目录解析；要放到仓库根 `work/` 时使用上面的 `../../../work/...`。
