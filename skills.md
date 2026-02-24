# FragileAlliance Development Skills / 开发规范

## Purpose / 目的
### 中文
本文件用于约束本仓库的开发习惯，降低玩法回归风险，确保配置兼容与 API 稳定。

### English
This file defines development conventions for this repository, focusing on gameplay safety, config compatibility, and API stability.

## Architecture Snapshot / 架构速览
### 中文
1. 主类：`com.dove.fragilealliance.FragileAlliance`
2. 核心流程：`com.dove.fragilealliance.GameManager`
3. 事件监听：`GameListener`、`BlockBreakListener`、`SnowballListener`
4. 暗市：`BlackMarketManager`、`BlackMarketItem`
5. 队伍/组队：`TeamManager`、`PartyManager`
6. 对外 API：`com.dove.fragilealliance.api`

### English
1. Entry: `com.dove.fragilealliance.FragileAlliance`
2. Core flow: `com.dove.fragilealliance.GameManager`
3. Listeners: `GameListener`, `BlockBreakListener`, `SnowballListener`
4. Black market: `BlackMarketManager`, `BlackMarketItem`
5. Team/party: `TeamManager`, `PartyManager`
6. Public API: `com.dove.fragilealliance.api`

## Repo Rules / 仓库规则
### 中文
1. 阶段行为必须可预测：`LOBBY`、`DAY`、`DUSK`、`NIGHT`、`DEATHMATCH`
2. 阶段规则优先单点实现，并在周期任务中做一致性校验
3. 文案优先走语言文件，不在 Java 中硬编码
4. 暗市名称/描述唯一来源是 `blackmarket_items.yml`
5. 禁止无边界地“反取消事件”，必须限定条件与范围

### English
1. Keep behavior deterministic across phases: `LOBBY`, `DAY`, `DUSK`, `NIGHT`, `DEATHMATCH`
2. Implement phase rules in one place and re-check with periodic tasks if needed
3. Prefer language keys over Java hardcoded text
4. Black market names/lore must come from `blackmarket_items.yml`
5. Avoid broad event un-canceling; scope it tightly

## Change Checklist / 改动检查清单
### 中文
1. 尽量保持配置键向后兼容
2. 新增兜底逻辑必须配套“恢复/回滚”流程
3. 改动死亡逻辑时同时验证 `onEntityDamage` 与 `PlayerDeathEvent`
4. 复核观战切换、重生、传送一致性
5. 每次改动后执行：`mvn -DskipTests package`

### English
1. Keep config key backward compatibility whenever possible
2. Any new fallback needs matching restore/reset logic
3. For death-flow changes, validate both `onEntityDamage` and `PlayerDeathEvent`
4. Re-check spectator switch, respawn, and teleport consistency
5. Run: `mvn -DskipTests package`

## API Stability / API 稳定性
### 中文
以下接口变更需要非常谨慎，尽量保持源码兼容：
1. `PartyService`
2. `TeamAllocationService`

若行为语义有变化，同步更新 `USAGE.md` 的 API 示例。

### English
Treat these interfaces as stable and keep source compatibility:
1. `PartyService`
2. `TeamAllocationService`

If behavior semantics change, update API examples in `USAGE.md` in the same change set.

## Debug Paths / 常见排查入口
### 中文
1. 出生点保护问题：
`GameManager.disableSpawnProtectionForGame()`  
`GameManager.enforceSpawnProtectionDisabledDuringMatch()`  
`BlockBreakListener` 出生点保护兜底逻辑
2. 飞升者死亡/复活问题：
`GameListener.onPlayerMove(...)` 保护次数耗尽分支  
`GameListener.onPlayerDeath(...)` 自动复活分支  
`GameManager.forceDeathmatch()`
3. 暗市问题：
`BlackMarketManager.loadItems()`  
`BlackMarketManager.spawnNPC()`  
`blackmarket_items.yml` 字段校验

### English
1. Spawn-protection issues:
`GameManager.disableSpawnProtectionForGame()`  
`GameManager.enforceSpawnProtectionDisabledDuringMatch()`  
`BlockBreakListener` spawn-protection fallback logic
2. Ascender death/respawn issues:
`GameListener.onPlayerMove(...)` depleted-protection branch  
`GameListener.onPlayerDeath(...)` auto-respawn branch  
`GameManager.forceDeathmatch()`
3. Black market issues:
`BlackMarketManager.loadItems()`  
`BlackMarketManager.spawnNPC()`  
`blackmarket_items.yml` field validation

## Release Notes Template / 发布说明模板
### 中文
1. 行为变化摘要
2. 配置兼容说明
3. 命令/API 变更
4. 迁移注意事项
5. 构建验证结果（`mvn -DskipTests package`）

### English
1. Behavior change summary
2. Config compatibility notes
3. Command/API changes
4. Migration notes
5. Build verification output (`mvn -DskipTests package`)


