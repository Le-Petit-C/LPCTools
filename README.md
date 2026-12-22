# LPCTools

[![Modrinth Downloads](https://img.shields.io/modrinth/dt/lpctools?logo=modrinth&label=downloads)](https://modrinth.com/mod/lpctools)
[![Modrinth Version](https://img.shields.io/modrinth/v/lpctools?label=version)](https://modrinth.com/mod/lpctools)
[![License](https://img.shields.io/badge/license-LGPL--3.0-blue)](LICENSE)

> 一个客户端 Fabric 模组：一组可选、可开关的工具、微调和一个轻量可视化脚本系统，
> 面向**技术生存**、**大规模建造 / 挖掘 / 排水**，以及**物品与材料物流**。

![Config Screen](https://cdn.modrinth.com/data/mogwUCSX/images/fa136ef2272037291b6af27e69e868a9090babca.png)

所有功能默认关闭，每个工具都有自己的入口、开关和热键，统一在游戏内配置界面里管理
（默认 `Z` + `C` 打开，也可以从 Mod Menu 进入）。客户端模组，服务端不需要安装任何东西。

## 环境要求

| | |
|---|---|
| Minecraft | 26.3 |
| Fabric Loader | 0.19.5（已测试） |
| Fabric API | 必需 |
| Malilib | 必需 |
| Java | 25+ |
| 环境 | 仅客户端 |

可选联动：

- **[MiniHUD](https://modrinth.com/mod/minihud)** —— 提供区域形状，用于各工具的工作范围限制。
- **[Litematica](https://modrinth.com/mod/litematica)** —— 提供投影与其渲染范围（同样的范围限制）、
  Tiling Tool 的选区角点，以及材料收集器的材料清单。
- **[Tweakeroo](https://modrinth.com/mod/tweakeroo)** —— `LPCfy Tweakeroo List` 会把部分列表
  改写成 LPCTools 自己的可编辑配置样式。
- **[Mod Menu](https://modrinth.com/mod/modmenu)** —— 配置界面入口。
- **[LPCCarpetAddition](https://github.com/Le-Petit-C/LPCCarpetAddition)** —— 当其 `/qsetblock`
  与 `/qtp` 命令可用时，对应功能会优先使用它们，避免刷屏。

## 功能概览

**工具**（每个都可独立开关、配热键）：

| 工具 | 说明 |
|---|---|
| Filling Assistant | 从背包取方块自动填坑，寻路判断是否会堵住自己的路 |
| Liquid Cleaner | 自动放方块清理流体，支持只处理水源、外扩一层 |
| Slight X-Ray | 高亮暴露于空气或刚被破坏方块旁的矿物 |
| FakeFill | 找出完全封闭的非固体连通块并填成固体方块，消除反矿透空气区带来的不可见面 |
| Auto Grindstone | 擦除不需要的附魔，可限定附魔表与等级上限 |
| Spawn Proofer | 用指定方块覆盖可生成点，关闭刷怪 |
| Spawn Information | 以 MiniHUD 风格显示可刷怪位置 |
| Break Restriction | 限制自身挖掘范围与方块白/黑名单 |
| Tiling Tool | 按选区方块平铺一片区域 |
| Furnace Maintainer | 维护熔炉组，清理炉内阻塞物 |
| Moss Borer | 用苔藓快速打洞 |
| Auto Reconnect | 自动重连，退避延迟 `(i + n·l)·pⁿ` 秒 |
| Entity Highlight | 高亮指定实体类型 |
| Leak Preventer | 高亮挖掉后会漏液的方块 |
| Bedrock Breaker | 基岩破坏辅助 |
| Litematica Material Collector | 按投影材料清单自动从容器取料 |
| Trade Reroller | 重掷并锁定图书管理员的附魔书交易 |
| Sign Fraction Helper | 把选定数值写进告示牌首行，支持迭代与倍乘 |
| Elytra Bounce | 落地自动起跳滑翔，保持飞行姿态 |

完整的逐项说明与全部可配置项见 [Modrinth 页面](https://modrinth.com/mod/lpctools)。

**微调（Tweaks）**：方块交互增强、方块破坏冷却的三个独立改动、附魔等级显示修复、
音符盒告示牌、移除音高钳制、穿透实体 / 方块瞄准、视线传送、复制悬停物品为 give 指令
（把容器界面里光标悬停的那一格物品复制成带完整组件的指令）、自由挂机（释放鼠标但不打开界面，
游戏照常运行）等。

**可视化脚本**：由触发器和操作列表组成的脚本系统，在游戏内编辑器里搭建，存为
`LPCScripts/` 下的 JSON。支持控制流（If / While / For / Break / Continue）、局部与静态变量，
以及方块、物品、实体、数学等取值器。

## 从源码构建

需要 JDK 25。Minecraft 26.3 由 Loom 自动拉取。

```bash
./gradlew build
```

产物在 `build/libs/`。开发环境运行用 `./gradlew runClient`。

## 项目结构

```
src/client/java/lpctools/
├── tools/         各个工具的实现
├── tweaks/        游戏机制的微调
├── script/        可视化脚本系统
├── generic/       通用基础设施
│   ├── ChunkedTaskInstance   按区块的任务调度器：分帧预算、就近优先、取消语义
│   └── UpdateTimer           每帧更新时间预算（毫秒；盈余不结转，欠债结转）
├── lpcfymasaapi/  基于 Malilib 的配置界面与注册框架
└── util/          工具类与数据结构
```

## 配置与数据

- 主配置：与 Malilib 的其他配置放在一起，文件名为 `lpctools-LPCConfig.json`
- 脚本：`LPCScripts/` 目录下的独立 JSON 文件

## 许可

项目主体使用 **LGPL-3.0**。

本项目使用了 [Nayuki](https://www.nayuki.io) 的
[AvlTreeList](https://www.nayuki.io/res/avl-tree-list/AvlTreeList.java)（MIT 许可），
许可说明保留在 `java/lpctools/util/data/AvlTreeList.java` 中。

## 链接

- [Modrinth](https://modrinth.com/mod/lpctools) —— 下载与完整文档
- [Issues](https://github.com/Le-Petit-C/LPCTools/issues) —— 问题反馈
