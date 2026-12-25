# Stonecutter 预处理语法与活动节点

## `//?` 写法规范

```java
//? if >=1.21.1 {
/*        return handler.serializeNBT(lookup);
*///?} else {
        return handler.serializeNBT();
//?}
```

- **结构完整与括号对称**：分支保持完整语法片段，两侧 `{`/`}` 净增量一致；单侧差异直接写 `//? if <1.21.1 { ... //?}` 或 `//? if >=1.21.1 { ... //?}`。
- **导入与注解位置**：条件 `import` 置于类 Javadoc 之前；类级注解的 `//?` 紧贴类声明之前。
- **非活动分支注释**：活动节点为 `1.20.1-forge`，非活动 `>=1.21.1` 分支整体包裹在 `/* ... *///?}` 中；分支内注释使用 `//`，避免内嵌 `*/` 截断块注释。
- **不做 Java 文本替换**：除资源 JSON 的 `forge:composite` ↔ `neoforge:composite` 外，不对 Java 源码启用字符串替换。

## vcsVersion 与 active

| 配置 | 位置 | 当前值 | 含义 |
| --- | --- | --- | --- |
| `vcsVersion` | [settings.gradle](../../../settings.gradle) | `1.20.1-forge` | 版本控制中保留的分支形态 |
| `stonecutter.active` | [minecraft/stonecutter.gradle](../../../minecraft/stonecutter.gradle)、[api/minecraft/stonecutter.gradle](../../../api/minecraft/stonecutter.gradle) | `1.20.1-forge` | 当前编译与生成的活动节点 |

日常开发保持两者均为 `1.20.1-forge`；确需临时切换活动节点时，提交前必须恢复为 `1.20.1-forge` 并核对无意外改写。
