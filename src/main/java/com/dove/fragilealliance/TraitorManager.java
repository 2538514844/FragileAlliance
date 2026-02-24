package com.dove.fragilealliance;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class TraitorManager {

    private final FragileAlliance plugin;
    private final GameManager gameManager;
    private final TeamManager teamManager;
    private final Set<UUID> traitors = new HashSet<>();
    private final Map<UUID, TeamManager.TeamColor> originalColors = new HashMap<>();
    private final Map<UUID, Boolean> exposed = new HashMap<>();
    private final Map<UUID, BukkitTask> glowTasks = new HashMap<>();
    private final NamespacedKey manuscriptKey;

    public TraitorManager(FragileAlliance plugin, GameManager gameManager, TeamManager teamManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
        this.teamManager = teamManager;
        this.manuscriptKey = new NamespacedKey(plugin, "fragile_traitor_manuscript");
    }

    public boolean isTraitor(Player player) {
        return player != null && traitors.contains(player.getUniqueId());
    }

    public boolean isExposed(Player player) {
        return player != null && exposed.getOrDefault(player.getUniqueId(), false);
    }

    public TeamManager.TeamColor getOriginalColor(Player player) {
        if (player == null) return null;
        return originalColors.get(player.getUniqueId());
    }

    public boolean hasTraitorFromOriginalTeam(TeamManager.TeamColor color) {
        if (color == null) return false;
        return originalColors.containsValue(color);
    }

    public boolean isFromOriginalTeam(Player attacker, Player traitor) {
        if (attacker == null || traitor == null) return false;
        TeamManager.TeamColor originalColor = originalColors.get(traitor.getUniqueId());
        if (originalColor == null) return false;
        return originalColor.equals(teamManager.getPlayerTeam(attacker));
    }

    public void becomeTraitor(Player player, TeamManager.TeamColor originalColor) {
        if (player == null || originalColor == null) return;
        UUID uuid = player.getUniqueId();
        traitors.add(uuid);
        originalColors.put(uuid, originalColor);
        exposed.put(uuid, false);
        teamManager.setPlayerAsLurkingTraitor(player, originalColor);
        checkGlow(player);
    }

    public void exposeTraitor(Player player) {
        if (player == null) return;
        UUID uuid = player.getUniqueId();
        if (!traitors.contains(uuid) || exposed.getOrDefault(uuid, false)) return;

        exposed.put(uuid, true);
        teamManager.setPlayerAsExposedTraitor(player);
        startPermanentGlow(player);
    }

    public ItemStack createTraitorManuscript(ItemStack base) {
        ItemStack manuscript = (base == null || base.getType().isAir()) ? new ItemStack(Material.DIAMOND_PICKAXE) : base.clone();
        ItemMeta meta = manuscript.getItemMeta();
        if (meta == null) return manuscript;

        meta.setDisplayName(plugin.getLanguageManager().get("traitor.manuscript.name"));
        meta.setLore(Arrays.asList(
                plugin.getLanguageManager().get("traitor.manuscript.lore.1"),
                plugin.getLanguageManager().get("traitor.manuscript.lore.2")
        ));
        meta.getPersistentDataContainer().set(manuscriptKey, PersistentDataType.BYTE, (byte) 1);
        manuscript.setItemMeta(meta);
        return manuscript;
    }

    public boolean isTraitorManuscript(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        Byte tag = meta.getPersistentDataContainer().get(manuscriptKey, PersistentDataType.BYTE);
        return tag != null && tag == (byte) 1;
    }

    public boolean isHoldingTraitorManuscript(Player player) {
        if (player == null) return false;
        return isTraitorManuscript(player.getInventory().getItemInMainHand());
    }

    public void checkGlow(Player player) {
        if (player == null) return;
        UUID uuid = player.getUniqueId();
        if (!traitors.contains(uuid)) return;

        if (exposed.getOrDefault(uuid, false)) {
            return;
        }

        if (isHoldingTraitorManuscript(player)) {
            startLurkingManuscriptGlow(player);
        } else {
            stopGlowTask(player);
        }
    }

    private void startLurkingManuscriptGlow(Player player) {
        UUID uuid = player.getUniqueId();
        stopGlowTask(player);
        BukkitTask task = new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline() || !traitors.contains(uuid) || exposed.getOrDefault(uuid, false) ||
                        !isHoldingTraitorManuscript(player)) {
                    cancel();
                    glowTasks.remove(uuid);
                    return;
                }
                player.setGlowing(true);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) {
                        player.setGlowing(false);
                    }
                }, 20L);
            }
        }.runTaskTimer(plugin, 0L, 5 * 20L);
        glowTasks.put(uuid, task);
    }

    private void startPermanentGlow(Player player) {
        UUID uuid = player.getUniqueId();
        stopGlowTask(player);
        BukkitTask task = new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline() || !traitors.contains(uuid) || !exposed.getOrDefault(uuid, false)) {
                    cancel();
                    glowTasks.remove(uuid);
                    return;
                }
                player.setGlowing(true);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) {
                        player.setGlowing(false);
                    }
                }, 10L);
            }
        }.runTaskTimer(plugin, 0L, 5 * 20L);
        glowTasks.put(uuid, task);
    }

    private void stopGlowTask(Player player) {
        UUID uuid = player.getUniqueId();
        BukkitTask task = glowTasks.remove(uuid);
        if (task != null) {
            task.cancel();
            player.setGlowing(false);
        }
    }

    public void onPlayerDeath(Player player) {
        if (player == null) return;
        stopGlowTask(player);
    }

    public void clearAll() {
        for (BukkitTask task : glowTasks.values()) {
            task.cancel();
        }
        glowTasks.clear();
        traitors.clear();
        originalColors.clear();
        exposed.clear();
    }
}

