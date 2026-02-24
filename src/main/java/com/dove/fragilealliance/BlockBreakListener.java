package com.dove.fragilealliance;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;

public class BlockBreakListener implements Listener {

    private final FragileAlliance plugin;
    private final GameManager gameManager;
    private final TraitorManager traitorManager;

    public BlockBreakListener(FragileAlliance plugin, GameManager gameManager, TraitorManager traitorManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
        this.traitorManager = traitorManager;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        if (gameManager.getCurrentPhase() == GamePhase.LOBBY) {
            return;
        }
        releaseServerSpawnProtection(event, player, block.getLocation());

        boolean inPlatformScope = gameManager.isInsideAnyPlatformArea(block.getLocation())
                || gameManager.isOnAscendPlatform(block.getLocation());

        boolean canTriggerDeathmatch = inPlatformScope
                && gameManager.getCurrentPhase() == GamePhase.NIGHT
                && traitorManager.isTraitor(player)
                && traitorManager.isHoldingTraitorManuscript(player)
                && gameManager.isPlatformCoreBlock(block.getType());

        if (canTriggerDeathmatch) {
            if (event.isCancelled()) {
                block.setType(org.bukkit.Material.AIR, false);
            }
            gameManager.platformDestroyed();
            player.sendMessage(plugin.getLanguageManager().get("traitor.break.triggered"));
            return;
        }

        if (!inPlatformScope) {
            return;
        }

        if (!canTriggerDeathmatch) {
            event.setCancelled(true);
            player.sendMessage(plugin.getLanguageManager().get("platform.break.protected"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (gameManager.getCurrentPhase() == GamePhase.LOBBY) {
            return;
        }
        releaseServerSpawnProtection(event, event.getPlayer(), event.getBlockPlaced().getLocation());
    }

    // Fallback for servers/plugins that keep resetting spawn-protection > 0 during match.
    private void releaseServerSpawnProtection(Cancellable event, Player player, Location location) {
        if (!event.isCancelled()) {
            return;
        }
        if (player == null || location == null || location.getWorld() == null) {
            return;
        }
        if (player.getGameMode() != GameMode.SURVIVAL) {
            return;
        }

        int spawnRadius = Bukkit.getSpawnRadius();
        if (spawnRadius <= 0) {
            return;
        }

        World world = location.getWorld();
        Location spawn = world.getSpawnLocation();
        int dx = Math.abs(location.getBlockX() - spawn.getBlockX());
        int dz = Math.abs(location.getBlockZ() - spawn.getBlockZ());
        if (dx <= spawnRadius && dz <= spawnRadius) {
            event.setCancelled(false);
        }
    }
}

