# 版本与存档兼容

本目录维护 GT6CE 自身的版本演进、存档/跨版本边界、加载器下界与向后兼容垫片台账。外部模组相关的兼容、联动与材料归属统一维护于 `docs/integration/`。

## 目录

- [存档、旧版兼容与加载器版本策略](save-and-version.md)：存档兼容周期边界、跨 MC 版本边界、既有垫片方针、加载器/协议/配置下界及留档规则。
- [注册表别名与方块迁移](registry-aliases-shims.md)：双端石材/水体/木材别名，以及重置前无色建筑方块、灌木与蜂巢迁移。
- [跨版本 NBT 与 DFU 读取垫片](nbt-and-dfu-shims.md)：`1.20.1 → 1.21.1` 物品/流体/储罐 DFU 升级与旧格式 NBT 读取。
- [方块实体、机器与存储迁移垫片](block-entities-shims.md)：粉尘漏斗、磁力/蒸汽节点、多腔模具及容器/管道/流体泉/锅炉兜底。
- [物品、工具、覆盖板与蓝图迁移垫片](items-and-recipes-shims.md)：旧电动工具模块化迁移、旧筛选/取回覆盖板归一化、旧列表格式蓝图读取与早期核燃料棒保留项。

## 垫片登记规范

源码中凡新增旧格式读取、注册表别名、双写或迁移垫片，须同步登记到本目录对应 `*-shims.md`（零散条目可先记入下方[其他垫片](#其他垫片)，较大专项可直接新建 `<topic>-shims.md` 并加入上方目录）。超过登记的最多兼容版本时直接移除对应代码、测试与条目。

```markdown
### <标题>

- 范围：<涉及的机制、类或文件>
- 内容：<兼容的来源版本、旧格式或迁移行为>
- 意见：最多兼容至 `<版本>`。<如有清理注意事项一并补充>
```

## 其他垫片

当前暂无未归类条目。

## 非旧存档垫片（防误删）

以下实现承担现行运行期、资源包、世界生成、平台适配或构建职责，不在旧存档垫片淘汰范围内：

- `GTLegacyEnergyDevices`：现行共享注册类（`POWER_CELLS`、`MAGIC_FIELD_ABSORBER`），仅类名含 `Legacy`。
- `WorldgenHeights.legacyHeight` / `overworldHeight`：原版 GT6（1.7.10）Y 坐标向现代高度区间的投影函数。
- `NbtCompat.computeSavedData` 与 `ToolAttributeCompat`：MC `1.20.1` 与 `1.21.1` 平台原生 API 差异桥接。
- `LegacyPartDesignModels`：第三方客户端资源包旧贴图路径兼容（仅资源重载时触发）。
- `MaterialTagPack` 保留旧方块标签、`UsbDataMedia` 缺失 `tier` 默认值 `0`、`FuelTurbineBlockEntity` 无输出口布局默认输出：通用标签与运行期兜底。
- Forge `1.20.1` 联机帧长/登录载荷上限 Mixin（`LoginQueryPayloadMixin`、`PacketFrameDecoderMixin`、`PacketFrameEncoderMixin`）与双端 `GTMixinConfigPlugin`（双端均避让 `ferritecore`、`jecharacters`、`modernfix`，按需门控可选模组 Mixin；Forge 侧另避让 `packetfixer` / `xlpackets`）。
- 构建期工具链配置（`disableRecompilation = false`、`neoFormRuntimeExternalTools`、`-Xshare:off` + `-javaagent:byte-buddy-agent`）。
