# 物品形态数据包

本页说明如何为已注册的物品指定一种工艺身份，或阻止从统一化与标签推断身份。普通标签配方仍按标签成员匹配；形态声明不注册新物品，也不授予 GT 原生方块行为、回收重量或无损替代资格。

## 给外部矿石指定转换方式

Forge 和 NeoForge 都读取 `data/<数据包命名空间>/gt6ce_forms/<物品命名空间>/<物品路径>.json`。例如，物品 `sample:ores/iron` 对应 `data/example/gt6ce_forms/sample/ores/iron.json`：

```json
{
  "bind": {
    "form": "ore",
    "primary": "Iron",
    "roles": { "gt6ce:host": { "id": "gt6ce:stone" } }
  }
}
```

仅属于 `#c:ores/iron` 或 `#forge:ores/iron` 不足以判定矿种，GT 不据此接管第三方转换配方。若上例确为普通石底铁矿，则明确绑定后可按普通矿转换为 1 份 GT 原矿。若确为富集矿，把**同一文件**替换成：

```json
{ "bind": { "form": "oreDense", "primary": "Iron" } }
```

富集矿对应 2 份原矿。小矿用 `oreSmall`，与 `ore` 一样必须带 `gt6ce:host`；宿主值必须是[宿主目录](../../minecraft/src/main/java/gregtech/content/block/OreHostStone.java)中的规范 ID，例如 `gt6ce:gravel`。不能把小矿、沉积物或基岩底矿视作普通石底矿，也不要使用 `oreVanillastone` 等加工前缀代替宿主。

## 其他部件与排除

- 形态名和主材料名必须可解析，例如 `{"bind":{"form":"stick","primary":"Steel"}}`。只贴 GT 自有杆、碎岩等标签的物品若要参与精确匹配，改用这种声明，或使用[附属 SPI](../addon/contracts.md#物品形态绑定)。
- `roles` 可省略，默认空。角色键为带命名空间的 ID，角色值二选一：`{"material":"Iron"}` 引用材料，`{"id":"gt6ce:stone"}` 引用目录 ID。部件按角色匹配，不合并同材部件。例如镶玉镐头的铁底座：

```json
{
  "bind": {
    "form": "toolHeadPickaxeGem",
    "primary": "Jade",
    "roles": { "gt6ce:base": { "material": "Iron" } }
  }
}
```

- 只想阻断低优先级声明时，将整个文件写成 `{"exclude":true}`。排除不会从标签中移除物品。
- 每个文件只允许一条 `bind` 或 `exclude`。不接受额外字段、重复键和未知材料。物品 ID、形态名、材料名、角色键和目录 ID 各不超过 256 个 ASCII 字符，每件物品最多 32 个角色。需要按栈态改变角色时使用附属 SPI。

## 重载与冲突

在服务端安装并执行 `/reload`。同资源路径按数据包优先级覆盖；不同资源路径指向同一物品时，相同声明合并，不同声明冲突。冲突或目标明确但文件无效时，日志给出来源、目标与原因，该物品本代不回退到低优先级身份。移除文件并重载可重新参与裁决。

优先级为代码显式声明（含原生和附属）> 数据包 > 统一化 > 一对一通用标签发现。数据包不能覆盖代码显式声明。客户端接收[服务端裁决](../architecture/packages/runtime.md#材料形态同步与查看器刷新)，无需另装客户端资源包。
