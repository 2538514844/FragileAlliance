package com.dove.fragilealliance;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class GameListener implements Listener {

    private final FragileAlliance plugin;
    private final GameManager gameManager;
    private final TeamManager teamManager;
    private final Set<Player> playersInProtection = new HashSet<>();
    private final Map<Player, BukkitTask> lightningTasks = new HashMap<>();
    private final Map<Player, String> lastAreaMessage = new HashMap<>();

    public GameListener(FragileAlliance plugin, GameManager gameManager, TeamManager teamManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
        this.teamManager = teamManager;
    }

    @EventHandler
    public void onPlayerItemHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        gameManager.getTraitorManager().checkGlow(player);
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player.getInventory().getItemInMainHand().getType() == Material.IRON_HOE) {
            event.setCancelled(true);
            player.sendMessage(plugin.getLanguageManager().get("command.wand.cannot-break"));
        }
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (player.getInventory().getItemInMainHand().getType() != Material.IRON_HOE) return;

        event.setCancelled(true);

        FragileAlliance.WandSelection sel = plugin.getWandSelection(player);
        if (sel == null) {
            sel = new FragileAlliance.WandSelection();
            plugin.setWandSelection(player, sel);
        }

        Location loc = event.getClickedBlock() != null ? event.getClickedBlock().getLocation() : player.getLocation();
        loc = loc.getBlock().getLocation();

        if (event.getAction() == Action.LEFT_CLICK_BLOCK || event.getAction() == Action.LEFT_CLICK_AIR) {
            if (sel.pos1 != null && sel.pos1.equals(loc)) return;
            sel.pos1 = loc.clone();
            player.sendMessage(plugin.getLanguageManager().get("command.wand.pos1.format", loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK || event.getAction() == Action.RIGHT_CLICK_AIR) {
            if (sel.pos2 != null && sel.pos2.equals(loc)) return;
            sel.pos2 = loc.clone();
            player.sendMessage(plugin.getLanguageManager().get("command.wand.pos2.format", loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));
        }

        if (sel.pos1 != null && sel.pos2 != null) {
            startSelectionParticles(player, sel);
        }
    }

    private void startSelectionParticles(Player player, FragileAlliance.WandSelection sel) {
        plugin.cancelSelectionParticleTask(player.getUniqueId());

        BukkitTask task = new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline() || sel.pos1 == null || sel.pos2 == null) {
                    cancel();
                    plugin.removeWandSelection(player);
                    return;
                }
                int minX = Math.min(sel.pos1.getBlockX(), sel.pos2.getBlockX());
                int minY = Math.min(sel.pos1.getBlockY(), sel.pos2.getBlockY());
                int minZ = Math.min(sel.pos1.getBlockZ(), sel.pos2.getBlockZ());
                int maxX = Math.max(sel.pos1.getBlockX(), sel.pos2.getBlockX());
                int maxY = Math.max(sel.pos1.getBlockY(), sel.pos2.getBlockY());
                int maxZ = Math.max(sel.pos1.getBlockZ(), sel.pos2.getBlockZ());

                World world = sel.pos1.getWorld();
                Particle.DustOptions blue = new Particle.DustOptions(Color.fromRGB(0, 100, 255), 1.5f);
                double step = 0.3;
                double eps = step / 2.0;

                for (double x = minX; x <= maxX + 1 + eps; x += step) {
                    world.spawnParticle(Particle.REDSTONE, x, minY, minZ, 0, blue);
                    world.spawnParticle(Particle.REDSTONE, x, minY, maxZ + 1, 0, blue);
                    world.spawnParticle(Particle.REDSTONE, x, maxY + 1, minZ, 0, blue);
                    world.spawnParticle(Particle.REDSTONE, x, maxY + 1, maxZ + 1, 0, blue);
                }
                for (double y = minY; y <= maxY + 1 + eps; y += step) {
                    world.spawnParticle(Particle.REDSTONE, minX, y, minZ, 0, blue);
                    world.spawnParticle(Particle.REDSTONE, minX, y, maxZ + 1, 0, blue);
                    world.spawnParticle(Particle.REDSTONE, maxX + 1, y, minZ, 0, blue);
                    world.spawnParticle(Particle.REDSTONE, maxX + 1, y, maxZ + 1, 0, blue);
                }
                for (double z = minZ; z <= maxZ + 1 + eps; z += step) {
                    world.spawnParticle(Particle.REDSTONE, minX, minY, z, 0, blue);
                    world.spawnParticle(Particle.REDSTONE, minX, maxY + 1, z, 0, blue);
                    world.spawnParticle(Particle.REDSTONE, maxX + 1, minY, z, 0, blue);
                    world.spawnParticle(Particle.REDSTONE, maxX + 1, maxY + 1, z, 0, blue);
                }
            }
        }.runTaskTimer(plugin, 0L, 10L);
        plugin.setSelectionParticleTask(player.getUniqueId(), task);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        plugin.removeWandSelection(event.getPlayer());
        playersInProtection.remove(event.getPlayer());
        lastAreaMessage.remove(event.getPlayer());
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.getLogger().info(plugin.getLanguageManager().get("log.player.join", player.getName(), gameManager.getCurrentPhase()));

        Location spawn = plugin.getSpawnLocation();
        player.teleport(spawn);

        if (gameManager.getCurrentPhase() != GamePhase.LOBBY) {
            player.setGameMode(GameMode.SPECTATOR);
            player.setAllowFlight(true);
            player.setFlying(true);
            player.getInventory().clear();
            player.getInventory().setHelmet(null);
            player.getInventory().setChestplate(null);
            player.getInventory().setLeggings(null);
            player.getInventory().setBoots(null);
            plugin.getLogger().info(plugin.getLanguageManager().get("log.player.join-spectator"));
        } else {
            gameManager.resetPlayerState(player);
            plugin.getLogger().info(plugin.getLanguageManager().get("log.player.join-survival"));
        }
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        plugin.getLogger().info(plugin.getLanguageManager().get("log.player.respawn", player.getName()));

        setPlayerAsSpectator(player);

        Location respawn = plugin.getRespawnLocation();
        event.setRespawnLocation(respawn);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && player.getGameMode() == GameMode.SPECTATOR) {
                player.teleport(respawn);
                player.setFallDistance(0);
                player.setAllowFlight(true);
                player.setFlying(true);
            }
        }, 1L);
    }

    @EventHandler
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) return;
        Player player = (Player) event.getEntity();
        GamePhase phase = gameManager.getCurrentPhase();

        if (phase == GamePhase.LOBBY) {
            event.setCancelled(true);
            return;
        }

        if (player.getGameMode() == GameMode.SPECTATOR) {
            event.setCancelled(true);
            return;
        }

        if (phase == GamePhase.NIGHT && player.equals(gameManager.getAscender())) {
            Player protector = findActiveProtector(player);
            if (protector != null) {
                event.setCancelled(true);
                double reflectedDamage = event.getFinalDamage() * 3.0;
                double protectorHealth = protector.getHealth() - reflectedDamage;
                if (protectorHealth <= 0) {
                    protector.setHealth(0);
                } else {
                    protector.setHealth(Math.max(0.5, protectorHealth));
                }
                return;
            }
        }

        if (event instanceof EntityDamageByEntityEvent) {
            Player damager = resolvePlayerDamager((EntityDamageByEntityEvent) event);
            if (damager != null && !damager.equals(player) && phase != GamePhase.NIGHT) {
                event.setCancelled(true);
                return;
            }

            TraitorManager traitorManager = gameManager.getTraitorManager();
            if (damager != null && traitorManager != null && traitorManager.isTraitor(player) && !traitorManager.isExposed(player)) {
                boolean hitByOriginalTeam = traitorManager.isFromOriginalTeam(damager, player);
                boolean holdingManuscript = traitorManager.isHoldingTraitorManuscript(player);
                if (hitByOriginalTeam || holdingManuscript) {
                    traitorManager.exposeTraitor(player);
                }
            }
        }

        if (event.isCancelled()) {
            return;
        }

        double finalHealth = player.getHealth() - event.getFinalDamage();
        if (finalHealth <= 0) {
            event.setCancelled(true);
            handlePlayerDeath(player, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onEntityRegainHealth(EntityRegainHealthEvent event) {
        if (!(event.getEntity() instanceof Player)) return;
        if (gameManager.getCurrentPhase() == GamePhase.NIGHT
                && event.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onItemSpawn(ItemSpawnEvent event) {
        if (teamManager.isLockedTeamArmor(event.getEntity().getItemStack())) {
            event.setCancelled(true);
            return;
        }

        if (gameManager.shouldSuppressNonOccludingBlockDrops()) {
            Material type = event.getEntity().getItemStack().getType();
            if (type.isBlock() && !type.isOccluding()) {
                event.setCancelled(true);
            }
            return;
        }

        if (gameManager.getCurrentPhase() == GamePhase.LOBBY) {
            Material type = event.getEntity().getItemStack().getType();
            if (type.isBlock() && !type.isOccluding()) {
                event.setCancelled(true);
            }
            return;
        }

        if (gameManager.getCurrentPhase() != GamePhase.NIGHT || gameManager.getAscender() == null) {
            return;
        }
        if (!gameManager.isInCurrentAscendPlatformArea(event.getLocation())) {
            return;
        }

        Material type = event.getEntity().getItemStack().getType();
        if (type.isBlock() && !type.isOccluding()) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player)) return;
        if (gameManager.getCurrentPhase() != GamePhase.LOBBY) return;

        Player player = (Player) event.getEntity();
        event.setCancelled(true);
        player.setFoodLevel(20);
        player.setSaturation(20.0f);
    }

    private boolean isArmorProtectionActive(Player player) {
        return player.getGameMode() == GameMode.SURVIVAL && gameManager.getCurrentPhase() != GamePhase.LOBBY;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        if (!isArmorProtectionActive(player)) return;

        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();
        boolean lockedCurrent = teamManager.isLockedTeamArmor(current);
        boolean lockedCursor = teamManager.isLockedTeamArmor(cursor);

        if (event.getSlotType() == org.bukkit.event.inventory.InventoryType.SlotType.ARMOR && (lockedCurrent || lockedCursor)) {
            event.setCancelled(true);
            return;
        }
        if (event.isShiftClick() && lockedCurrent) {
            event.setCancelled(true);
            return;
        }
        if ((event.getClick() == ClickType.DROP || event.getClick() == ClickType.CONTROL_DROP) && lockedCurrent) {
            event.setCancelled(true);
            return;
        }
        if (event.getClick() == ClickType.NUMBER_KEY) {
            int hotbarSlot = event.getHotbarButton();
            ItemStack hotbarItem = hotbarSlot >= 0 ? player.getInventory().getItem(hotbarSlot) : null;
            if (teamManager.isLockedTeamArmor(hotbarItem) || lockedCurrent) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        if (!isArmorProtectionActive(player)) return;

        for (ItemStack item : event.getNewItems().values()) {
            if (teamManager.isLockedTeamArmor(item)) {
                event.setCancelled(true);
                return;
            }
        }

        for (int rawSlot : event.getRawSlots()) {
            if (event.getView().getSlotType(rawSlot) == org.bukkit.event.inventory.InventoryType.SlotType.ARMOR) {
                ItemStack current = event.getView().getItem(rawSlot);
                if (teamManager.isLockedTeamArmor(current)) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (!isArmorProtectionActive(event.getPlayer())) return;
        if (teamManager.isLockedTeamArmor(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        if (!isArmorProtectionActive(event.getPlayer())) return;
        if (teamManager.isLockedTeamArmor(event.getMainHandItem()) || teamManager.isLockedTeamArmor(event.getOffHandItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerItemDamage(PlayerItemDamageEvent event) {
        if (!isArmorProtectionActive(event.getPlayer())) return;
        if (teamManager.isLockedTeamArmor(event.getItem())) {
            event.setCancelled(true);
        }
    }

    private Player findActiveProtector(Player ascender) {
        Location center = gameManager.getProtectionCenter();
        if (center == null) return null;
        double radius = gameManager.getProtectionRadius();
        double radiusSquared = radius * radius;
        for (Player candidate : Bukkit.getOnlinePlayers()) {
            if (candidate.equals(ascender)) continue;
            if (candidate.getGameMode() != GameMode.SURVIVAL) continue;
            if (candidate.isDead()) continue;
            if (!teamManager.areTeammates(candidate, ascender)) continue;
            if (candidate.getLocation().distanceSquared(center) > radiusSquared) continue;
            return candidate;
        }
        return null;
    }

    private Player resolvePlayerDamager(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player) {
            return (Player) event.getDamager();
        }
        if (event.getDamager() instanceof Projectile) {
            Projectile proj = (Projectile) event.getDamager();
            if (proj.getShooter() instanceof Player) {
                return (Player) proj.getShooter();
            }
        }
        return null;
    }

    private void handlePlayerDeath(Player player, EntityDamageEvent event) {
        BukkitTask task = lightningTasks.remove(player);
        if (task != null) task.cancel();
        playersInProtection.remove(player);

        plugin.getTraitorManager().onPlayerDeath(player);

        if (gameManager.getCurrentPhase() == GamePhase.LOBBY) {
            resetPlayerToSurvival(player);
            return;
        }

        setPlayerAsSpectator(player);

        if (player.equals(gameManager.getAscender())) {
            Player killer = null;
            if (event instanceof EntityDamageByEntityEvent) {
                EntityDamageByEntityEvent edbe = (EntityDamageByEntityEvent) event;
                if (edbe.getDamager() instanceof Player) {
                    killer = (Player) edbe.getDamager();
                } else if (edbe.getDamager() instanceof Projectile) {
                    Projectile proj = (Projectile) edbe.getDamager();
                    if (proj.getShooter() instanceof Player) {
                        killer = (Player) proj.getShooter();
                    }
                }
            }
            if (killer != null) {
                TeamManager.TeamColor winnerColor = teamManager.getPlayerTeam(killer);
                if (winnerColor != null) {
                    Bukkit.broadcastMessage(plugin.getLanguageManager().get("ascend.death.killed.format", winnerColor.chatColor + killer.getName(), winnerColor.chatColor + winnerColor.name()));
                } else {
                    Bukkit.broadcastMessage(plugin.getLanguageManager().get("ascend.death.no-winner"));
                    gameManager.forceDeathmatch();
                    return;
                }
            } else {
                Bukkit.broadcastMessage(plugin.getLanguageManager().get("ascend.death.accidental"));
                gameManager.forceDeathmatch();
                return;
            }
            gameManager.resetGame();
        }

        gameManager.checkVictory();
    }

    private void resetPlayerToSurvival(Player player) {
        player.setHealth(player.getMaxHealth());
        player.setFoodLevel(20);
        player.setSaturation(5);
        player.getInventory().clear();
        player.getInventory().setHelmet(null);
        player.getInventory().setChestplate(null);
        player.getInventory().setLeggings(null);
        player.getInventory().setBoots(null);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }

        player.setGameMode(GameMode.SURVIVAL);
        player.setAllowFlight(false);
        player.setFlying(false);

        Location respawn = plugin.getRespawnLocation();
        player.teleport(respawn);
        player.setFallDistance(0);
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        event.setDeathMessage(null);
        Player player = event.getEntity();
        plugin.getLogger().info(plugin.getLanguageManager().get("log.player.death", player.getName()));
        playersInProtection.remove(player);

        event.getDrops().removeIf(teamManager::isLockedTeamArmor);

        BukkitTask task = lightningTasks.remove(player);
        if (task != null) task.cancel();

        plugin.getTraitorManager().onPlayerDeath(player);

        if (player.equals(gameManager.getAscender())) {
            boolean ascenderKilledByProtectionDepletion = gameManager.consumeAscenderKilledByProtectionDepletion();
            Bukkit.broadcastMessage(plugin.getLanguageManager().get("ascend.death.accidental"));
            gameManager.forceDeathmatch();
            if (ascenderKilledByProtectionDepletion) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) {
                        player.spigot().respawn();
                    }
                }, 1L);
            }
            return;
        }

        gameManager.checkVictory();

        if (gameManager.getCurrentPhase() == GamePhase.LOBBY) {
            event.getDrops().clear();
            event.setDroppedExp(0);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    resetPlayerToSurvival(player);
                }
            }, 1L);
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.spigot().respawn();
                }
            }, 1L);
        }
    }

    private void setPlayerAsSpectator(Player player) {
        player.setHealth(player.getMaxHealth());
        player.setFoodLevel(20);
        player.setSaturation(5);
        player.getInventory().clear();
        player.getInventory().setHelmet(null);
        player.getInventory().setChestplate(null);
        player.getInventory().setLeggings(null);
        player.getInventory().setBoots(null);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }

        player.setGameMode(GameMode.SPECTATOR);
        player.setAllowFlight(true);
        player.setFlying(true);

        Location respawn = plugin.getRespawnLocation();
        player.teleport(respawn);
        player.setFallDistance(0);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && player.getGameMode() == GameMode.SPECTATOR) {
                player.setAllowFlight(true);
                player.setFlying(true);
            }
        }, 1L);

        plugin.getLogger().info(plugin.getLanguageManager().get("log.player.spectator", player.getName()));
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        GamePhase phase = gameManager.getCurrentPhase();

        if (phase == GamePhase.LOBBY && player.getGameMode() == GameMode.SPECTATOR) {
            player.setGameMode(GameMode.SURVIVAL);
            plugin.getLogger().info(plugin.getLanguageManager().get("log.player.move-lobby", player.getName()));
            return;
        }
        if (phase != GamePhase.LOBBY && player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.SPECTATOR) {
            player.setGameMode(GameMode.SPECTATOR);
            plugin.getLogger().info(plugin.getLanguageManager().get("log.player.move-nonlobby", player.getName()));
            return;
        }

        if (player.getGameMode() == GameMode.SPECTATOR) return;

        if (phase == GamePhase.NIGHT && player.equals(gameManager.getAscender()) && event.getTo() != null) {
            Location from = event.getFrom();
            Location to = event.getTo();
            double dx = to.getX() - from.getX();
            double dz = to.getZ() - from.getZ();
            double dy = Math.abs(to.getY() - from.getY());
            if ((dx * dx + dz * dz) > 0 && (dx * dx + dz * dz) < 1.0 && dy < 0.3) {
                Location locked = to.clone();
                locked.setX(from.getX());
                locked.setZ(from.getZ());
                event.setTo(locked);
            }
        }

        boolean showPlatformDisplay = gameManager.isPlatformDisplayRunning();
        boolean showProtectDisplay = gameManager.isProtectAreaDisplayRunning();
        if (showPlatformDisplay || showProtectDisplay) {
            Location foot = player.getLocation().getBlock().getLocation();
            List<String> areas = new ArrayList<>();
            String platformLabel = plugin.getLanguageManager().get("area.platform");
            String triggerLabel = plugin.getLanguageManager().get("area.trigger");
            String protectionLabel = plugin.getLanguageManager().get("area.protection");

            if (showPlatformDisplay) {
                for (int i = 0; i < 6; i++) {
                    GameManager.Area area = gameManager.getPlatformArea(i);
                    if (area != null && area.containsFoot(foot)) {
                        areas.add(platformLabel + " " + i);
                    }
                }
                if (gameManager.isTriggerModeEnabled()) {
                    for (int i = 0; i < 6; i++) {
                        GameManager.Area area = gameManager.getTriggerArea(i);
                        if (area != null && area.containsFoot(foot)) {
                            areas.add(triggerLabel + " " + i);
                        }
                    }
                }
            }

            Location protectMin = gameManager.getProtectAreaMin();
            Location protectMax = gameManager.getProtectAreaMax();
            if ((showProtectDisplay || showPlatformDisplay) && protectMin != null && protectMax != null) {
                int x = foot.getBlockX();
                int y = foot.getBlockY();
                int z = foot.getBlockZ();
                int minX = Math.min(protectMin.getBlockX(), protectMax.getBlockX());
                int minY = Math.min(protectMin.getBlockY(), protectMax.getBlockY());
                int minZ = Math.min(protectMin.getBlockZ(), protectMax.getBlockZ());
                int maxX = Math.max(protectMin.getBlockX(), protectMax.getBlockX());
                int maxY = Math.max(protectMin.getBlockY(), protectMax.getBlockY());
                int maxZ = Math.max(protectMin.getBlockZ(), protectMax.getBlockZ());
                if (x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ) {
                    areas.add(protectionLabel);
                }
            }

            String msg = areas.isEmpty()
                    ? null
                    : plugin.getLanguageManager().get("area.location.format", String.join(", ", areas));
            String last = lastAreaMessage.get(player);
            if (msg == null) {
                if (last != null) {
                    lastAreaMessage.remove(player);
                }
            } else {
                if (!msg.equals(last)) {
                    player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(msg));
                    lastAreaMessage.put(player, msg);
                }
            }
        }

        if (phase == GamePhase.NIGHT) {
            Player ascender = gameManager.getAscender();

            boolean inTrapPlatformArea = gameManager.isInTrapPlatformArea(player);
            boolean inAnyPlatformArea = gameManager.isInAnyPlatformArea(player);

            if (ascender != null && (inTrapPlatformArea || (inAnyPlatformArea && !gameManager.isOnAscendPlatform(player)))) {
                BukkitTask task = lightningTasks.remove(player);
                if (task != null) task.cancel();
                if (!player.equals(ascender)) {
                    player.setHealth(0);
                    player.sendMessage(plugin.getLanguageManager().get("trap.platform.death"));
                }
                return;
            } else {
                BukkitTask task = lightningTasks.remove(player);
                if (task != null) task.cancel();
            }

            if (ascender == null) {
                if (inTrapPlatformArea || inAnyPlatformArea) {
                    gameManager.tryAscend(player);
                }
                return;
            }

            if (ascender != null && teamManager.areTeammates(player, ascender) && !player.equals(ascender)) {
                Location center = gameManager.getProtectionCenter();
                double radius = gameManager.getProtectionRadius();
                if (center == null) return;

                boolean inZone = player.getLocation().distanceSquared(center) <= radius * radius;
                boolean wasInZone = playersInProtection.contains(player);

                if (gameManager.getProtectionChances() > 0) {
                    if (inZone && !wasInZone) {
                        playersInProtection.add(player);
                        player.sendMessage(plugin.getLanguageManager().get("protection.enter"));
                    } else if (!inZone && wasInZone) {
                        playersInProtection.remove(player);
                        boolean wasKnockedBack = player.getNoDamageTicks() > 0 && player.getLastDamage() > 0;
                        if (wasKnockedBack) {
                            player.sendMessage(plugin.getLanguageManager().get("protection.knockback"));
                        } else {
                            player.sendMessage(plugin.getLanguageManager().get("protection.leave"));
                        }
                        gameManager.handleProtectionLeave(player);
                    }
                } else {
                    if (inZone && !wasInZone) {
                        gameManager.markAscenderKilledByProtectionDepletion();
                        ascender.setHealth(0);
                        for (Player p : Bukkit.getOnlinePlayers()) {
                            if (teamManager.areTeammates(p, ascender)) {
                                p.sendMessage(plugin.getLanguageManager().get("protection.lightning"));
                            }
                        }
                        BukkitTask chaseTask = lightningTasks.get(player);
                        if (chaseTask != null) chaseTask.cancel();
                        chaseTask = new BukkitRunnable() {
                            @Override
                            public void run() {
                                if (!player.isOnline() || player.getGameMode() != GameMode.SURVIVAL || player.isDead()) {
                                    cancel();
                                    lightningTasks.remove(player);
                                    gameManager.forceDeathmatch();
                                    return;
                                }
                                player.getWorld().strikeLightning(player.getLocation());
                            }
                        }.runTaskTimer(plugin, 0L, 20L);
                        lightningTasks.put(player, chaseTask);
                        return;
                    }
                    if (inZone) {
                        playersInProtection.add(player);
                    } else {
                        playersInProtection.remove(player);
                    }
                }
            }
        }
    }
}

