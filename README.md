# FragileAlliance

中文 | English  
[中文说明](#中文说明) | [English Guide](#english-guide)

---

## 中文说明

### 项目简介

`FragileAlliance` 是一个基于 Spigot/Paper 的 Minecraft 小游戏插件。  
核心玩法围绕「飞升者 vs 其他玩家」展开，包含队伍、小队、暗市、叛徒、保护区、多阶段流程等机制。

### 功能概览

- 多阶段流程：`LOBBY -> DAY -> DUSK -> NIGHT -> DEATHMATCH`
- 队伍系统（红/蓝/绿/黄）和自动分队
- 小队系统（最多 4 人），尽量保持同队分配
- 6 组平台区域与触发区域（索引 `0-5`）
- 保护区与保护次数机制
- 暗市 NPC 交易（叛徒、雪球、保护祝福）
- 叛徒机制（隐藏/暴露状态 + 专属道具）
- 中英文语言切换与热重载
- 管理员选区工具和区域粒子可视化

### 环境要求

- Java 17
- Maven 3.8+
- Spigot/Paper `1.20.x`

### 构建

```bash
mvn clean package
```

构建产物：

- `target/fragile-alliance-1.0.0.jar`

### 安装

1. 将 JAR 放到服务端 `plugins/` 目录。
2. 启动服务器一次，生成默认配置文件。
3. 进行首轮地图与区域配置（见下方）。

### 快速配置（首次）

1. 设置出生点与复活点
- `/fragile setspawn`
- `/fragile setrespawn`

2. 如果启用队伍，设置队伍出生点
- `/fragile team spawn RED`
- `/fragile team spawn BLUE`
- `/fragile team spawn GREEN`
- `/fragile team spawn YELLOW`

3. 使用选区工具（铁锄）
- `/fragile wand`
- 左键点 1，右键点 2

4. 设置平台区域（必须）
- `/fragile setplatformarea <0-5> save`

5. 可选：启用并设置触发区域
- `/fragile settriggermode on`
- `/fragile settriggerarea <0-5> save`

6. 设置保护区与暗市区域
- `/fragile setprotectarea save`
- `/fragile blackmarket addarea`

7. 启动游戏
- `/fragile start`

### 命令

#### 玩家命令

| 命令 | 说明 |
|---|---|
| `/hub` | 传送到复活点（大厅或旁观者可用） |
| `/party <name>` | 创建小队 |
| `/party add <name>` | 加入小队 |
| `/party kick <player>` | 队长踢人 |
| `/party owner <player>` | 转让队长 |
| `/testalliance` | 插件测试命令 |

#### 管理命令（`/fragile ...`，权限 `fragile.admin`）

| 命令 | 说明 |
|---|---|
| `help [page]` | 查看帮助 |
| `start` | 开始游戏 |
| `forcedm` | 强制进入死斗 |
| `forceend` | 强制结束并重置 |
| `language <zh\|en>` | 切换语言 |
| `reloadlang` | 重载语言文件 |
| `setspawn` / `setrespawn` | 设置出生/复活点 |
| `setduration <day\|dusk\|night> <seconds>` | 设置阶段时长 |
| `setweather <day\|dusk\|night> <sun\|rain\|thunder>` | 设置阶段天气 |
| `setprotectradius <radius>` | 设置保护区半径 |
| `setteamspawnradius <radius>` | 设置队伍出生区半径 |
| `setascendtime <seconds>` | 设置飞升胜利时间 |
| `settrapdisappear <seconds>` | 设置陷阱平台消失时间 |
| `setascenddisappear <seconds>` | 设置飞升平台消失时间 |
| `setdamageinterval <ticks>` | 设置飞升者扣血间隔 |
| `setdamageamount <hearts>` | 设置飞升者扣血量 |
| `wand [clear]` | 获取/清空选区 |
| `settriggermode [on\|off]` | 触发区模式开关 |
| `setplatformarea <index> save` | 保存平台区域 |
| `settriggerarea <index> save` | 保存触发区域 |
| `setprotectarea save` | 保存保护区域 |
| `removeplatformarea <index>` | 删除平台区域 |
| `removetriggerarea <index>` | 删除触发区域 |
| `removeprotectarea` | 删除保护区域 |
| `showplatforms` / `hideplatforms` | 显示/隐藏平台区域可视化 |
| `showblackmarket` | 显示暗市区域 |
| `showteamspawns` | 显示队伍出生区边框 |
| `showprotectarea` | 显示保护区边框 |
| `hidedisplays` | 隐藏全部可视化显示 |
| `setkeepplatforms [on\|off]` | 死斗阶段是否保留平台 |
| `setspawning [on\|off]` | 是否禁用自然刷怪 |
| `team on/off` | 开关队伍系统 |
| `team set <color>` | 强制设置玩家队伍 |
| `team spawn <color>` | 设置指定队伍出生点 |
| `removeteamspawn <color>` | 删除指定队伍出生点 |
| `blackmarket settype <EntityType>` | 设置暗市 NPC 类型 |
| `blackmarket addarea` | 添加暗市区域（使用选区） |
| `blackmarket removearea <index>` | 删除暗市区域 |
| `blackmarket listareas` | 列出暗市区域 |
| `removeblackmarketarea <index>` | 删除暗市区域（别名命令） |

### 权限

| 权限节点 | 默认 | 说明 |
|---|---|---|
| `fragile.admin` | `op` | 管理命令权限 |

### 关键配置项（`config.yml`）

| 键 | 默认值 | 说明 |
|---|---|---|
| `day-duration` | `180` | 白天时长（秒） |
| `dusk-duration` | `30` | 黄昏时长（秒） |
| `night-duration` | `300` | 夜晚时长（秒） |
| `deathmatch-duration` | `120` | 死斗时长（秒） |
| `protection-radius` | `10` | 保护区半径 |
| `protection-chances` | `3` | 保护次数 |
| `team-enabled` | `true` | 队伍系统开关 |
| `team-spawn-radius` | `1` | 队伍出生点半径 |
| `ascend-win-time` | `100` | 飞升胜利时长（秒） |
| `trap-platform-disappear-time` | `10` | 陷阱平台消失延迟（秒） |
| `ascend-health-damage-interval` | `6` | 飞升者扣血间隔（ticks） |
| `ascend-health-damage-amount` | `0.5` | 飞升者每次扣血（心） |
| `trigger-mode-enabled` | `false` | 是否启用触发区域判断 |
| `snowball-damage` | `0.5` | 雪球伤害（心） |
| `snowball-knockback` | `1.0` | 雪球击退倍率 |
| `blackmarket-respawn-interval` | `60` | 暗市刷新间隔（秒） |
| `platform-area-fallback-enabled` | `true` | 平台数据缺失时按区域回退 |
| `platform-autorepair-enabled` | `true` | 回退后自动修复平台数据 |

### 运行时数据文件

- `config.yml`
- `lang_zh.lang`
- `lang_en.lang`
- `blackmarket_items.yml`
- `protect_data.yml`（自动生成）
- `platform_data.yml`（自动生成）

### 对接 API（可选）

插件注册了 Bukkit Services，可供其他插件调用：

- `PartyService`
- `TeamAllocationService`

### 备注

- `plugin.yml` 中声明了 `/hello`，但当前版本未实现该命令逻辑。
- 当语言文件或黑市物品文件损坏/缺失时，插件会尝试自动修复。

---

## English Guide

### Overview

`FragileAlliance` is a Spigot/Paper mini-game plugin for Minecraft.  
The core gameplay is built around an "Ascender vs everyone else" match flow, with teams, parties, black market trading, traitor mechanics, protection zones, and multiple game phases.

### Features

- Multi-phase flow: `LOBBY -> DAY -> DUSK -> NIGHT -> DEATHMATCH`
- Team system (RED/BLUE/GREEN/YELLOW) with auto assignment
- Party system (up to 4 players) with party-aware balancing
- 6 platform/trigger area slots (`0-5`)
- Protection zone and protection chance mechanics
- Black Market NPC trading (traitor, snowballs, protection blessing)
- Traitor system (lurking/exposed states + special item)
- Bilingual language files (Chinese/English) with reload support
- Admin selection tool and particle-based area visualization

### Requirements

- Java 17
- Maven 3.8+
- Spigot/Paper `1.20.x`

### Build

```bash
mvn clean package
```

Output:

- `target/fragile-alliance-1.0.0.jar`

### Installation

1. Put the JAR into your server's `plugins/` directory.
2. Start the server once to generate default configs.
3. Configure map points/areas for first run (see below).

### First-Time Setup

1. Set spawn and respawn:
- `/fragile setspawn`
- `/fragile setrespawn`

2. If team mode is enabled, set team spawns:
- `/fragile team spawn RED`
- `/fragile team spawn BLUE`
- `/fragile team spawn GREEN`
- `/fragile team spawn YELLOW`

3. Use the selection wand (iron hoe):
- `/fragile wand`
- Left click for point 1, right click for point 2

4. Set platform areas (required):
- `/fragile setplatformarea <0-5> save`

5. Optional trigger areas:
- `/fragile settriggermode on`
- `/fragile settriggerarea <0-5> save`

6. Set protection and black market areas:
- `/fragile setprotectarea save`
- `/fragile blackmarket addarea`

7. Start the game:
- `/fragile start`

### Commands

#### Player Commands

| Command | Description |
|---|---|
| `/hub` | Teleport to respawn (lobby or spectator-allowed states) |
| `/party <name>` | Create a party |
| `/party add <name>` | Join a party |
| `/party kick <player>` | Party owner kicks a member |
| `/party owner <player>` | Transfer party ownership |
| `/testalliance` | Plugin health check command |

#### Admin Commands (`/fragile ...`, permission: `fragile.admin`)

| Command | Description |
|---|---|
| `help [page]` | Show help |
| `start` | Start game |
| `forcedm` | Force deathmatch |
| `forceend` | Force end and reset |
| `language <zh\|en>` | Switch language |
| `reloadlang` | Reload language file |
| `setspawn` / `setrespawn` | Set spawn/respawn |
| `setduration <day\|dusk\|night> <seconds>` | Set phase duration |
| `setweather <day\|dusk\|night> <sun\|rain\|thunder>` | Set phase weather |
| `setprotectradius <radius>` | Set protection radius |
| `setteamspawnradius <radius>` | Set team spawn radius |
| `setascendtime <seconds>` | Set ascend win time |
| `settrapdisappear <seconds>` | Set trap platform disappear time |
| `setascenddisappear <seconds>` | Set ascend platform disappear time |
| `setdamageinterval <ticks>` | Set ascender HP drain interval |
| `setdamageamount <hearts>` | Set ascender HP drain amount |
| `wand [clear]` | Get/clear selection wand |
| `settriggermode [on\|off]` | Toggle trigger mode |
| `setplatformarea <index> save` | Save platform area |
| `settriggerarea <index> save` | Save trigger area |
| `setprotectarea save` | Save protection area |
| `removeplatformarea <index>` | Remove platform area |
| `removetriggerarea <index>` | Remove trigger area |
| `removeprotectarea` | Remove protection area |
| `showplatforms` / `hideplatforms` | Show/hide platform visualizer |
| `showblackmarket` | Show black market areas |
| `showteamspawns` | Show team spawn borders |
| `showprotectarea` | Show protection border |
| `hidedisplays` | Hide all visual displays |
| `setkeepplatforms [on\|off]` | Keep platforms in deathmatch |
| `setspawning [on\|off]` | Toggle natural mob spawning disable |
| `team on/off` | Enable/disable team mode |
| `team set <color>` | Force set player team |
| `team spawn <color>` | Set team spawn |
| `removeteamspawn <color>` | Remove team spawn |
| `blackmarket settype <EntityType>` | Set black market NPC type |
| `blackmarket addarea` | Add black market area (via wand) |
| `blackmarket removearea <index>` | Remove black market area |
| `blackmarket listareas` | List black market areas |
| `removeblackmarketarea <index>` | Remove black market area (alias) |

### Permission

| Node | Default | Description |
|---|---|---|
| `fragile.admin` | `op` | Access to admin commands |

### Key Configs (`config.yml`)

| Key | Default | Description |
|---|---|---|
| `day-duration` | `180` | Day phase seconds |
| `dusk-duration` | `30` | Dusk phase seconds |
| `night-duration` | `300` | Night phase seconds |
| `deathmatch-duration` | `120` | Deathmatch seconds |
| `protection-radius` | `10` | Protection zone radius |
| `protection-chances` | `3` | Protection chances |
| `team-enabled` | `true` | Team system toggle |
| `team-spawn-radius` | `1` | Team spawn radius |
| `ascend-win-time` | `100` | Ascend win time (seconds) |
| `trap-platform-disappear-time` | `10` | Trap disappear delay (seconds) |
| `ascend-health-damage-interval` | `6` | Ascender drain interval (ticks) |
| `ascend-health-damage-amount` | `0.5` | Ascender drain amount (hearts) |
| `trigger-mode-enabled` | `false` | Require trigger area for ascend |
| `snowball-damage` | `0.5` | Snowball damage (hearts) |
| `snowball-knockback` | `1.0` | Snowball knockback multiplier |
| `blackmarket-respawn-interval` | `60` | Black market refresh interval |
| `platform-area-fallback-enabled` | `true` | Area fallback when platform data is missing |
| `platform-autorepair-enabled` | `true` | Auto-repair platform data after fallback |

### Runtime Data Files

- `config.yml`
- `lang_zh.lang`
- `lang_en.lang`
- `blackmarket_items.yml`
- `protect_data.yml` (auto-generated)
- `platform_data.yml` (auto-generated)

### API (Optional Integration)

Registered Bukkit services:

- `PartyService`
- `TeamAllocationService`

### Notes

- `/hello` exists in `plugin.yml`, but is not implemented in current code.
- The plugin attempts self-repair when language/blackmarket files are missing or invalid.
