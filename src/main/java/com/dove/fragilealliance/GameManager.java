package com.dove.fragilealliance;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.GameRule;

import java.io.File;
import java.io.IOException;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class GameManager {

    private final FragileAlliance plugin;
    private final TeamManager teamManager;
    private GamePhase currentPhase = GamePhase.LOBBY;
    private Player ascender;
    private int ascenderHealth;
    private int protectionChances;
    private double protectionRadius;

    private int dayDuration;
    private int duskDuration;
    private int nightDuration;
    private int ascendWinTime;
    private int trapPlatformDisappearTime;
    private int ascendPlatformDisappearTime;

    private int ascendSlowHeight;
    private double ascendStopPercent;
    private int ascendHealthDamageInterval;
    private double ascendHealthDamageAmount;

    private int traitorGlowInterval;
    private int blackmarketRespawnInterval;
    private int deathmatchDuration;

    private String dayWeather;
    private String duskWeather;
    private String nightWeather;

    private long ascendStartTime;
    private int ascendStepCount;
    private BukkitTask ascendTask;
    private BukkitTask checkTask;
    private BukkitTask haloTask;
    private BukkitTask portalParticleTask;
    private BukkitTask winTask;
    private BukkitTask healthDamageTask;

    private BukkitTask survivalCheckTask;

    private Location protectionCenter;
    private Set<Location> protectionBlocks = new HashSet<>();
    private Map<Location, Material> originalBlocks = new HashMap<>();
    private BukkitTask protectionParticleTask;

    private boolean triggerModeEnabled;
    private boolean keepPlatforms;
    private final boolean platformAreaFallbackEnabled;
    private final boolean platformAutorepairEnabled;

    private final List<Area> platformAreas = new ArrayList<>();
    private final List<Area> triggerAreas = new ArrayList<>();

    private int ascendingPlatformIndex = -1;
    private final Set<Location> currentPlatformBlocks = new HashSet<>();
    private final Map<Location, BlockData> currentPlatformBlockData = new HashMap<>();
    private final Set<Integer> inactiveTrapPlatforms = new HashSet<>();
    private double ascenderHeightOffset = 0;
    private float ascenderOriginalWalkSpeed = 0.2f;
    private float ascenderOriginalFlySpeed = 0.1f;

    private boolean mustStandOnPlatformMessageShown;

    private Location protectAreaMin;
    private Location protectAreaMax;
    private Map<Location, Material> protectedBlocks = new HashMap<>();
    private String lastProtectionRestoreReason = "not-attempted";
    private File protectDataFile;
    private YamlConfiguration protectData;

    private boolean disableNaturalSpawning;
    private boolean originalMobSpawning;
    private Boolean originalDaylightCycle;
    private Boolean originalNaturalRegeneration;
    private int originalSpawnProtectionRadius;
    private Location originalWorldSpawnLocation;
    private boolean worldSpawnRelocatedForMatch;
    private boolean spawnProtectionOverridden;
    private int lastForcedSpawnProtectionRadius = -1;
    private GamePhase lastForcedSpawnProtectionPhase = null;
    private long lastSpawnProtectionWarnAtMillis = 0L;
    private boolean suppressNonOccludingBlockDrops;

    private Map<Location, BlockData> platformOriginalBlocks = new HashMap<>();
    private final List<Map<Location, BlockData>> platformOriginalBlocksByIndex = new ArrayList<>();
    private final boolean[] platformHasSolidBlocks = new boolean[6];
    private BukkitTask trapDisappearTask;
    private File platformDataFile;
    private YamlConfiguration platformData;

    private BukkitTask platformDisplayTask;
    private BukkitTask blackMarketDisplayTask;
    private BukkitTask teamSpawnDisplayTask;
    private BukkitTask protectAreaDisplayTask;

    private boolean protectionBlessUsed = false;
    private boolean ascenderKilledByProtectionDepletion = false;
    private TraitorManager traitorManager;

    private enum PlatformReadyState {
        READY_FROM_DATA,
        REPAIRED_FROM_WORLD,
        UNUSABLE_EMPTY_AREA,
        OUTSIDE_AREA
    }

    public enum PlatformAreaSaveResult {
        SUCCESS,
        NO_CORE_BLOCKS,
        INVALID_AREA
    }

    public static class Area {
        public Location min;
        public Location max;
        public Area(Location min, Location max) {
            this.min = min.clone();
            this.max = max.clone();
        }
        public boolean isSet() {
            return min != null && max != null;
        }
        public boolean contains(Location loc) {
            if (min == null || max == null) return false;
            if (!loc.getWorld().equals(min.getWorld())) return false;
            int x = loc.getBlockX();
            int y = loc.getBlockY();
            int z = loc.getBlockZ();
            int minX = Math.min(min.getBlockX(), max.getBlockX());
            int minY = Math.min(min.getBlockY(), max.getBlockY());
            int minZ = Math.min(min.getBlockZ(), max.getBlockZ());
            int maxX = Math.max(min.getBlockX(), max.getBlockX());
            int maxY = Math.max(min.getBlockY(), max.getBlockY());
            int maxZ = Math.max(min.getBlockZ(), max.getBlockZ());
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
        public boolean containsFoot(Location footLoc) {
            if (min == null || max == null) return false;
            if (!footLoc.getWorld().equals(min.getWorld())) return false;
            int x = footLoc.getBlockX();
            int y = footLoc.getBlockY();
            int z = footLoc.getBlockZ();
            int minX = Math.min(min.getBlockX(), max.getBlockX());
            int minY = Math.min(min.getBlockY(), max.getBlockY());
            int minZ = Math.min(min.getBlockZ(), max.getBlockZ());
            int maxX = Math.max(min.getBlockX(), max.getBlockX());
            int maxY = Math.max(min.getBlockY(), max.getBlockY());
            int maxZ = Math.max(min.getBlockZ(), max.getBlockZ());
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ && (y - 1) >= minY && (y - 1) <= maxY;
        }
    }

    public GameManager(FragileAlliance plugin, TeamManager teamManager) {
        this.plugin = plugin;
        this.teamManager = teamManager;
        this.ascenderHealth = plugin.getConfig().getInt("ascender-health", 2);
        this.protectionChances = plugin.getConfig().getInt("protection-chances", 3);
        this.protectionRadius = plugin.getConfig().getDouble("protection-radius", 10);
        this.dayDuration = plugin.getConfig().getInt("day-duration", 180);
        this.duskDuration = plugin.getConfig().getInt("dusk-duration", 30);
        this.nightDuration = plugin.getConfig().getInt("night-duration", 300);
        this.ascendWinTime = plugin.getConfig().getInt("ascend-win-time", 100);
        this.trapPlatformDisappearTime = plugin.getConfig().getInt("trap-platform-disappear-time", 10);
        this.ascendPlatformDisappearTime = plugin.getConfig().getInt("ascend-platform-disappear-time", 5);

        this.ascendSlowHeight = plugin.getConfig().getInt("ascend-slow-height", 20);
        this.ascendStopPercent = plugin.getConfig().getDouble("ascend-stop-percent", 0.1);
        this.ascendHealthDamageInterval = plugin.getConfig().getInt("ascend-health-damage-interval", 6);
        this.ascendHealthDamageAmount = plugin.getConfig().getDouble("ascend-health-damage-amount", 0.5);

        this.traitorGlowInterval = plugin.getConfig().getInt("traitor-glow-interval", 5);
        this.blackmarketRespawnInterval = plugin.getConfig().getInt("blackmarket-respawn-interval", 60);
        this.deathmatchDuration = plugin.getConfig().getInt("deathmatch-duration", 120);

        this.dayWeather = plugin.getConfig().getString("weather.day", "sun");
        this.duskWeather = plugin.getConfig().getString("weather.dusk", "sun");
        this.nightWeather = plugin.getConfig().getString("weather.night", "sun");

        for (int i = 0; i < 6; i++) {
            platformAreas.add(null);
            triggerAreas.add(null);
            platformOriginalBlocksByIndex.add(new HashMap<>());
        }

        this.triggerModeEnabled = plugin.getConfig().getBoolean("trigger-mode-enabled", false);
        this.keepPlatforms = plugin.getConfig().getBoolean("keep-platforms", true);
        this.disableNaturalSpawning = plugin.getConfig().getBoolean("disable-natural-spawning", true);
        this.platformAreaFallbackEnabled = plugin.getConfig().getBoolean("platform-area-fallback-enabled", true);
        this.platformAutorepairEnabled = plugin.getConfig().getBoolean("platform-autorepair-enabled", true);

        loadAllAreas();
        this.mustStandOnPlatformMessageShown = false;

        protectDataFile = new File(plugin.getDataFolder(), "protect_data.yml");
        protectData = YamlConfiguration.loadConfiguration(protectDataFile);
        loadProtectedArea();

        platformDataFile = new File(plugin.getDataFolder(), "platform_data.yml");
        platformData = YamlConfiguration.loadConfiguration(platformDataFile);
        loadPlatformData();

        this.protectionBlessUsed = false;
        initializeDaylightCycleLock();
        initializeNaturalRegenerationControl();
        initializeSpawnProtectionControl();
    }

    public TeamManager getTeamManager() {
        return teamManager;
    }

    public void setTraitorManager(TraitorManager traitorManager) {
        this.traitorManager = traitorManager;
    }

    public TraitorManager getTraitorManager() {
        return traitorManager;
    }

    public boolean getProtectionBlessUsed() {
        return protectionBlessUsed;
    }

    public void setProtectionBlessUsed(boolean used) {
        this.protectionBlessUsed = used;
    }

    public void addProtectionChance(int amount) {
        this.protectionChances += amount;
    }

    public void markAscenderKilledByProtectionDepletion() {
        this.ascenderKilledByProtectionDepletion = true;
    }

    public boolean consumeAscenderKilledByProtectionDepletion() {
        boolean flagged = ascenderKilledByProtectionDepletion;
        ascenderKilledByProtectionDepletion = false;
        return flagged;
    }

    public int getBlackmarketRespawnInterval() {
        return blackmarketRespawnInterval;
    }

    public void platformDestroyed() {
        if (ascender != null) {
            ascender.setHealth(0);
        }
        forceDeathmatch();
    }

    public boolean isOnAscendPlatform(Player player) {
        Location foot = player.getLocation().getBlock().getLocation();
        return currentPlatformBlocks.contains(foot);
    }

    public boolean isOnAscendPlatform(Location loc) {
        return currentPlatformBlocks.contains(loc.getBlock().getLocation());
    }

    public boolean isInCurrentAscendPlatformArea(Location loc) {
        if (loc == null || ascendingPlatformIndex < 0 || ascendingPlatformIndex >= 6) {
            return false;
        }
        Area area = platformAreas.get(ascendingPlatformIndex);
        return area != null && area.isSet() && area.contains(loc.getBlock().getLocation());
    }

    public Area getPlatformArea(int index) {
        return platformAreas.get(index);
    }

    public Area getTriggerArea(int index) {
        return triggerAreas.get(index);
    }

    public Location getProtectAreaMin() {
        return protectAreaMin;
    }

    public Location getProtectAreaMax() {
        return protectAreaMax;
    }

    private void loadAllAreas() {
        for (int i = 0; i < 6; i++) {
            loadPlatformArea(i);
            loadTriggerArea(i);
        }
    }

    private void loadPlatformArea(int index) {
        String base = "platform-areas." + index;
        if (plugin.getConfig().contains(base + ".min-x")) {
            World world = Bukkit.getWorlds().get(0);
            double minX = plugin.getConfig().getDouble(base + ".min-x");
            double minY = plugin.getConfig().getDouble(base + ".min-y");
            double minZ = plugin.getConfig().getDouble(base + ".min-z");
            double maxX = plugin.getConfig().getDouble(base + ".max-x");
            double maxY = plugin.getConfig().getDouble(base + ".max-y");
            double maxZ = plugin.getConfig().getDouble(base + ".max-z");
            Location min = new Location(world, minX, minY, minZ);
            Location max = new Location(world, maxX, maxY, maxZ);
            platformAreas.set(index, new Area(min, max));
        }
    }

    private void loadTriggerArea(int index) {
        String base = "trigger-areas." + index;
        if (plugin.getConfig().contains(base + ".min-x")) {
            World world = Bukkit.getWorlds().get(0);
            double minX = plugin.getConfig().getDouble(base + ".min-x");
            double minY = plugin.getConfig().getDouble(base + ".min-y");
            double minZ = plugin.getConfig().getDouble(base + ".min-z");
            double maxX = plugin.getConfig().getDouble(base + ".max-x");
            double maxY = plugin.getConfig().getDouble(base + ".max-y");
            double maxZ = plugin.getConfig().getDouble(base + ".max-z");
            Location min = new Location(world, minX, minY, minZ);
            Location max = new Location(world, maxX, maxY, maxZ);
            triggerAreas.set(index, new Area(min, max));
        }
    }

    public PlatformAreaSaveResult savePlatformArea(int index, Location min, Location max) {
        if (index < 0 || index >= platformAreas.size() || min == null || max == null
                || min.getWorld() == null || max.getWorld() == null
                || !min.getWorld().equals(max.getWorld())) {
            return PlatformAreaSaveResult.INVALID_AREA;
        }
        if (!containsPlatformCoreBlocks(min, max)) {
            return PlatformAreaSaveResult.NO_CORE_BLOCKS;
        }

        Area area = new Area(min, max);
        platformAreas.set(index, area);
        String base = "platform-areas." + index;
        plugin.getConfig().set(base + ".min-x", min.getX());
        plugin.getConfig().set(base + ".min-y", min.getY());
        plugin.getConfig().set(base + ".min-z", min.getZ());
        plugin.getConfig().set(base + ".max-x", max.getX());
        plugin.getConfig().set(base + ".max-y", max.getY());
        plugin.getConfig().set(base + ".max-z", max.getZ());
        plugin.saveConfig();
        scanAndSavePlatformArea(index);
        return PlatformAreaSaveResult.SUCCESS;
    }

    private boolean containsPlatformCoreBlocks(Location min, Location max) {
        World world = min.getWorld();
        int minX = Math.min(min.getBlockX(), max.getBlockX());
        int minY = Math.min(min.getBlockY(), max.getBlockY());
        int minZ = Math.min(min.getBlockZ(), max.getBlockZ());
        int maxX = Math.max(min.getBlockX(), max.getBlockX());
        int maxY = Math.max(min.getBlockY(), max.getBlockY());
        int maxZ = Math.max(min.getBlockZ(), max.getBlockZ());

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (isPlatformCoreBlock(world.getBlockAt(x, y, z).getType())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public void scanAndSavePlatformArea(int index) {
        Area area = platformAreas.get(index);
        if (area == null || !area.isSet()) return;
        platformOriginalBlocksByIndex.get(index).clear();
        World world = area.min.getWorld();
        int minX = Math.min(area.min.getBlockX(), area.max.getBlockX());
        int minY = Math.min(area.min.getBlockY(), area.max.getBlockY());
        int minZ = Math.min(area.min.getBlockZ(), area.max.getBlockZ());
        int maxX = Math.max(area.min.getBlockX(), area.max.getBlockX());
        int maxY = Math.max(area.min.getBlockY(), area.max.getBlockY());
        int maxZ = Math.max(area.min.getBlockZ(), area.max.getBlockZ());
        Map<Location, BlockData> perPlatform = platformOriginalBlocksByIndex.get(index);
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Location loc = new Location(world, x, y, z);
                    perPlatform.put(loc.clone(), loc.getBlock().getBlockData().clone());
                }
            }
        }
        updatePlatformSolidCache(index);
        rebuildPlatformOriginalBlocksCache();
        savePlatformDataByIndex(index);
            plugin.getLogger().info(plugin.getLanguageManager().get("log.platform.saved", index, perPlatform.size()));
    }

    public void removePlatformArea(int index) {
        if (index >= 0 && index < 6) {
            platformAreas.set(index, null);
            platformOriginalBlocksByIndex.get(index).clear();
            platformHasSolidBlocks[index] = false;
            rebuildPlatformOriginalBlocksCache();
            String base = "platform-areas." + index;
            plugin.getConfig().set(base, null);
            platformData.set("platforms." + index, null);
            try {
                platformData.save(platformDataFile);
            } catch (IOException e) {
                plugin.getLogger().warning(plugin.getLanguageManager().get("error.save-platform-data", e.getMessage()));
            }
            plugin.saveConfig();
        }
    }

    public void saveTriggerArea(int index, Location min, Location max) {
        Area area = new Area(min, max);
        triggerAreas.set(index, area);
        String base = "trigger-areas." + index;
        plugin.getConfig().set(base + ".min-x", min.getX());
        plugin.getConfig().set(base + ".min-y", min.getY());
        plugin.getConfig().set(base + ".min-z", min.getZ());
        plugin.getConfig().set(base + ".max-x", max.getX());
        plugin.getConfig().set(base + ".max-y", max.getY());
        plugin.getConfig().set(base + ".max-z", max.getZ());
        plugin.saveConfig();
    }

    public void removeTriggerArea(int index) {
        if (index >= 0 && index < 6) {
            triggerAreas.set(index, null);
            String base = "trigger-areas." + index;
            plugin.getConfig().set(base, null);
            plugin.saveConfig();
        }
    }

    public boolean isPlatformAreaSet(int index) {
        return index >= 0 && index < platformAreas.size() && platformAreas.get(index) != null && platformAreas.get(index).isSet();
    }

    public boolean isTriggerAreaSet(int index) {
        return index >= 0 && index < triggerAreas.size() && triggerAreas.get(index) != null && triggerAreas.get(index).isSet();
    }

    public void setTriggerModeEnabled(boolean enabled) {
        this.triggerModeEnabled = enabled;
        plugin.getConfig().set("trigger-mode-enabled", enabled);
        plugin.saveConfig();
    }

    public boolean isTriggerModeEnabled() {
        return triggerModeEnabled;
    }

    public void setKeepPlatforms(boolean keep) {
        this.keepPlatforms = keep;
        plugin.getConfig().set("keep-platforms", keep);
        plugin.saveConfig();
    }

    public boolean isKeepPlatforms() {
        return keepPlatforms;
    }

    public void setDisableNaturalSpawning(boolean disable) {
        this.disableNaturalSpawning = disable;
        plugin.getConfig().set("disable-natural-spawning", disable);
        plugin.saveConfig();

        World world = Bukkit.getWorlds().get(0);
        if (world != null) {
            if (disable) {
                world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
                plugin.getLogger().info(plugin.getLanguageManager().get("log.spawning.disabled"));
            } else {
                world.setGameRule(GameRule.DO_MOB_SPAWNING, true);
                plugin.getLogger().info(plugin.getLanguageManager().get("log.spawning.enabled"));
            }
        }
    }

    public boolean isDisableNaturalSpawning() {
        return disableNaturalSpawning;
    }

    private void initializeDaylightCycleLock() {
        World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        if (world == null) {
            return;
        }
        if (originalDaylightCycle == null) {
            originalDaylightCycle = world.getGameRuleValue(GameRule.DO_DAYLIGHT_CYCLE);
        }
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        plugin.getLogger().info(plugin.getLanguageManager().get("time.lock.enabled"));
    }

    private void enforceDaylightCycleLock(World world) {
        if (world == null) return;
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
    }

    public void restoreDaylightCycleRule() {
        World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        if (world == null || originalDaylightCycle == null) {
            return;
        }
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, originalDaylightCycle);
        plugin.getLogger().info(plugin.getLanguageManager().get("time.lock.restored", originalDaylightCycle));
    }

    private void initializeNaturalRegenerationControl() {
        World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        if (world == null) {
            return;
        }
        if (originalNaturalRegeneration == null) {
            originalNaturalRegeneration = world.getGameRuleValue(GameRule.NATURAL_REGENERATION);
        }
    }

    private void enableNaturalRegenerationForMatch(World world) {
        if (world == null) {
            return;
        }
        if (originalNaturalRegeneration == null) {
            originalNaturalRegeneration = world.getGameRuleValue(GameRule.NATURAL_REGENERATION);
        }
        world.setGameRule(GameRule.NATURAL_REGENERATION, true);
    }

    public void restoreNaturalRegenerationRule() {
        World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        if (world == null || originalNaturalRegeneration == null) {
            return;
        }
        world.setGameRule(GameRule.NATURAL_REGENERATION, originalNaturalRegeneration);
    }

    private void enforceNaturalRegenerationEnabledDuringMatch() {
        if (currentPhase == GamePhase.LOBBY) {
            return;
        }
        World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        if (world == null) {
            return;
        }
        Boolean enabled = world.getGameRuleValue(GameRule.NATURAL_REGENERATION);
        if (enabled == null || !enabled) {
            enableNaturalRegenerationForMatch(world);
        }
    }

    private void initializeSpawnProtectionControl() {
        try {
            originalSpawnProtectionRadius = Bukkit.getSpawnRadius();
            spawnProtectionOverridden = false;
            World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
            if (world != null) {
                originalWorldSpawnLocation = world.getSpawnLocation().clone();
            }
            worldSpawnRelocatedForMatch = false;
        } catch (Exception e) {
            originalSpawnProtectionRadius = 0;
            spawnProtectionOverridden = false;
            worldSpawnRelocatedForMatch = false;
            plugin.getLogger().warning("Failed to read initial spawn protection radius: " + e.getMessage());
        }
    }

    public void disableSpawnProtectionForGame() {
        try {
            World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
            if (!spawnProtectionOverridden) {
                originalSpawnProtectionRadius = Bukkit.getSpawnRadius();
            }
            ensureWorldSpawnBackup(world);
            if (Bukkit.getSpawnRadius() != 0) {
                Bukkit.setSpawnRadius(0);
            }
            int radiusAfterForce = Bukkit.getSpawnRadius();
            if (radiusAfterForce != 0) {
                applySpawnProtectionFallback(world, radiusAfterForce);
            }
            spawnProtectionOverridden = true;
            lastForcedSpawnProtectionRadius = -1;
            lastForcedSpawnProtectionPhase = null;
            lastSpawnProtectionWarnAtMillis = 0L;
            plugin.getLogger().info(plugin.getLanguageManager().get("log.spawn-protection.disabled", originalSpawnProtectionRadius));
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to disable spawn protection for game: " + e.getMessage());
        }
    }

    public void restoreSpawnProtectionRadius() {
        if (!spawnProtectionOverridden) {
            return;
        }
        try {
            restoreWorldSpawnLocation();
            if (Bukkit.getSpawnRadius() != originalSpawnProtectionRadius) {
                Bukkit.setSpawnRadius(originalSpawnProtectionRadius);
            }
            plugin.getLogger().info(plugin.getLanguageManager().get("log.spawn-protection.restored", originalSpawnProtectionRadius));
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to restore spawn protection radius: " + e.getMessage());
        } finally {
            spawnProtectionOverridden = false;
            lastForcedSpawnProtectionRadius = -1;
            lastForcedSpawnProtectionPhase = null;
            lastSpawnProtectionWarnAtMillis = 0L;
        }
    }

    private void enforceSpawnProtectionDisabledDuringMatch() {
        if (currentPhase == GamePhase.LOBBY) {
            return;
        }
        try {
            World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
            int currentRadius = Bukkit.getSpawnRadius();
            if (currentRadius != 0) {
                Bukkit.setSpawnRadius(0);
                int radiusAfterForce = Bukkit.getSpawnRadius();
                if (radiusAfterForce != 0) {
                    applySpawnProtectionFallback(world, radiusAfterForce);
                }
                if (shouldLogSpawnProtectionWarning(currentRadius)) {
                    plugin.getLogger().warning("Spawn protection radius was " + currentRadius
                            + " during " + currentPhase
                            + ", attempted to force 0 (current now: " + radiusAfterForce
                            + "). Another plugin/server setting may be overriding it.");
                }
            } else {
                lastForcedSpawnProtectionRadius = -1;
                lastForcedSpawnProtectionPhase = null;
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to enforce spawn protection radius during game: " + e.getMessage());
        }
    }

    private boolean shouldLogSpawnProtectionWarning(int currentRadius) {
        long now = System.currentTimeMillis();
        boolean changed = currentRadius != lastForcedSpawnProtectionRadius
                || currentPhase != lastForcedSpawnProtectionPhase;
        boolean cooldownPassed = now - lastSpawnProtectionWarnAtMillis >= 30_000L;
        if (changed || cooldownPassed) {
            lastForcedSpawnProtectionRadius = currentRadius;
            lastForcedSpawnProtectionPhase = currentPhase;
            lastSpawnProtectionWarnAtMillis = now;
            return true;
        }
        return false;
    }

    private void ensureWorldSpawnBackup(World world) {
        if (world == null) {
            return;
        }
        if (originalWorldSpawnLocation == null
                || originalWorldSpawnLocation.getWorld() == null
                || !originalWorldSpawnLocation.getWorld().equals(world)) {
            originalWorldSpawnLocation = world.getSpawnLocation().clone();
        }
    }

    private void applySpawnProtectionFallback(World world, int effectiveRadius) {
        if (world == null || effectiveRadius <= 0) {
            return;
        }
        ensureWorldSpawnBackup(world);
        if (worldSpawnRelocatedForMatch) {
            return;
        }

        Location fallback = computeSpawnFallbackLocation(world);
        world.setSpawnLocation(fallback.getBlockX(), fallback.getBlockY(), fallback.getBlockZ());
        worldSpawnRelocatedForMatch = true;
        plugin.getLogger().warning("Spawn protection radius remains " + effectiveRadius
                + " during match; moved world spawn to "
                + fallback.getBlockX() + "," + fallback.getBlockY() + "," + fallback.getBlockZ()
                + " as fallback.");
    }

    private Location computeSpawnFallbackLocation(World world) {
        Location base = originalWorldSpawnLocation != null
                && originalWorldSpawnLocation.getWorld() != null
                && originalWorldSpawnLocation.getWorld().equals(world)
                ? originalWorldSpawnLocation
                : world.getSpawnLocation();

        int targetX = base.getBlockX() + 100000;
        int targetZ = base.getBlockZ() + 100000;

        WorldBorder border = world.getWorldBorder();
        if (border != null) {
            Location center = border.getCenter();
            double half = Math.max(32.0, border.getSize() / 2.0 - 16.0);
            double minX = center.getX() - half;
            double maxX = center.getX() + half;
            double minZ = center.getZ() - half;
            double maxZ = center.getZ() + half;
            targetX = (int) Math.max(minX, Math.min(maxX, targetX));
            targetZ = (int) Math.max(minZ, Math.min(maxZ, targetZ));
        }

        int minY = world.getMinHeight() + 1;
        int maxY = world.getMaxHeight() - 1;
        int y = world.getHighestBlockYAt(targetX, targetZ) + 1;
        if (y < minY) y = minY;
        if (y > maxY) y = maxY;
        return new Location(world, targetX, y, targetZ);
    }

    private void restoreWorldSpawnLocation() {
        if (!worldSpawnRelocatedForMatch || originalWorldSpawnLocation == null || originalWorldSpawnLocation.getWorld() == null) {
            return;
        }
        World world = originalWorldSpawnLocation.getWorld();
        world.setSpawnLocation(
                originalWorldSpawnLocation.getBlockX(),
                originalWorldSpawnLocation.getBlockY(),
                originalWorldSpawnLocation.getBlockZ()
        );
        worldSpawnRelocatedForMatch = false;
    }

    public boolean shouldSuppressNonOccludingBlockDrops() {
        return suppressNonOccludingBlockDrops;
    }

    public boolean isInAnyPlatformArea(Player player) {
        if (currentPhase != GamePhase.LOBBY && currentPhase != GamePhase.NIGHT) {
            return false;
        }
        return findPlatformIndexByArea(player.getLocation().getBlock().getLocation(), true) >= 0;
    }

    public boolean isInsideAnyPlatformArea(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return false;
        }
        Location blockLoc = loc.getBlock().getLocation();
        for (Area area : platformAreas) {
            if (area != null && area.isSet() && area.contains(blockLoc)) {
                return true;
            }
        }
        return false;
    }

    public boolean isPlatformCoreBlock(Material material) {
        return material == Material.OBSIDIAN || material == Material.CRYING_OBSIDIAN;
    }

    public int getPlatformIndexAt(Location footLoc) {
        if (currentPhase != GamePhase.LOBBY && currentPhase != GamePhase.NIGHT) {
            return -1;
        }
        return findPlatformIndexByArea(footLoc, false);
    }

    private int findPlatformIndexByArea(Location footLoc, boolean activeOnly) {
        if (footLoc == null) return -1;
        for (int i = 0; i < 6; i++) {
            Area area = platformAreas.get(i);
            if (area == null || !area.isSet() || !area.containsFoot(footLoc)) {
                continue;
            }
            if (activeOnly && !isTrapActivePlatformIndex(i)) {
                continue;
            }
            return i;
        }
        return -1;
    }

    public boolean isInTrapPlatformArea(Player player) {
        if (ascender == null || ascendingPlatformIndex < 0) return false;
        int idx = getPlatformIndexAt(player.getLocation().getBlock().getLocation());
        return idx >= 0 && isTrapActivePlatformIndex(idx);
    }

    public void loadProtectedArea() {
        protectAreaMin = null;
        protectAreaMax = null;
        protectData = protectDataFile.exists()
                ? YamlConfiguration.loadConfiguration(protectDataFile)
                : new YamlConfiguration();
        World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        if (world == null) {
            plugin.getLogger().warning("Cannot load protection area: world is unavailable.");
            return;
        }

        if (plugin.getConfig().contains("protect-area.min-x")) {
            double minX = plugin.getConfig().getDouble("protect-area.min-x");
            double minY = plugin.getConfig().getDouble("protect-area.min-y");
            double minZ = plugin.getConfig().getDouble("protect-area.min-z");
            double maxX = plugin.getConfig().getDouble("protect-area.max-x");
            double maxY = plugin.getConfig().getDouble("protect-area.max-y");
            double maxZ = plugin.getConfig().getDouble("protect-area.max-z");
            protectAreaMin = new Location(world, minX, minY, minZ);
            protectAreaMax = new Location(world, maxX, maxY, maxZ);
        }

        protectedBlocks.clear();
        int validEntries = 0;
        int invalidEntries = 0;
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        if (protectData.contains("blocks")) {
            List<String> blockList = protectData.getStringList("blocks");
            for (String s : blockList) {
                String[] parts = s.split(",", 4);
                if (parts.length < 4) {
                    invalidEntries++;
                    continue;
                }
                try {
                    int x = Integer.parseInt(parts[0]);
                    int y = Integer.parseInt(parts[1]);
                    int z = Integer.parseInt(parts[2]);
                    Material mat = Material.matchMaterial(parts[3]);
                    if (mat == null) {
                        invalidEntries++;
                        continue;
                    }
                    Location loc = new Location(world, x, y, z);
                    protectedBlocks.put(loc, mat);
                    validEntries++;

                    if (x < minX) minX = x;
                    if (y < minY) minY = y;
                    if (z < minZ) minZ = z;
                    if (x > maxX) maxX = x;
                    if (y > maxY) maxY = y;
                    if (z > maxZ) maxZ = z;
                } catch (Exception ex) {
                    invalidEntries++;
                }
            }
        }

        boolean hasConfiguredArea = protectAreaMin != null && protectAreaMax != null;

        if (hasConfiguredArea && validEntries == 0) {
            int rebuilt = rebuildProtectionSnapshotFromArea();
            if (rebuilt > 0) {
                validEntries = rebuilt;
                plugin.getLogger().warning("Protection snapshot was empty or invalid, rebuilt from configured area with " + rebuilt + " blocks.");
            }
        }

        if (!hasConfiguredArea && validEntries > 0) {
            protectAreaMin = new Location(world, minX, minY, minZ);
            protectAreaMax = new Location(world, maxX, maxY, maxZ);
            plugin.getConfig().set("protect-area.min-x", protectAreaMin.getX());
            plugin.getConfig().set("protect-area.min-y", protectAreaMin.getY());
            plugin.getConfig().set("protect-area.min-z", protectAreaMin.getZ());
            plugin.getConfig().set("protect-area.max-x", protectAreaMax.getX());
            plugin.getConfig().set("protect-area.max-y", protectAreaMax.getY());
            plugin.getConfig().set("protect-area.max-z", protectAreaMax.getZ());
            plugin.saveConfig();
            plugin.getLogger().warning("protect-area missing in config, derived area from protect_data.yml blocks.");
        }

        if (validEntries > 0) {
            plugin.getLogger().info(plugin.getLanguageManager().get("log.protection.loaded", validEntries));
        } else {
            plugin.getLogger().warning("Protection area data unavailable: no valid snapshot blocks.");
        }

        if (invalidEntries > 0) {
            plugin.getLogger().warning("Ignored " + invalidEntries + " invalid protect_data entries.");
        }
    }

    private int rebuildProtectionSnapshotFromArea() {
        if (protectAreaMin == null || protectAreaMax == null || protectAreaMin.getWorld() == null) {
            return 0;
        }

        List<String> blockList = new ArrayList<>();
        World world = protectAreaMin.getWorld();
        int minX = Math.min(protectAreaMin.getBlockX(), protectAreaMax.getBlockX());
        int minY = Math.min(protectAreaMin.getBlockY(), protectAreaMax.getBlockY());
        int minZ = Math.min(protectAreaMin.getBlockZ(), protectAreaMax.getBlockZ());
        int maxX = Math.max(protectAreaMin.getBlockX(), protectAreaMax.getBlockX());
        int maxY = Math.max(protectAreaMin.getBlockY(), protectAreaMax.getBlockY());
        int maxZ = Math.max(protectAreaMin.getBlockZ(), protectAreaMax.getBlockZ());

        protectedBlocks.clear();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Location loc = new Location(world, x, y, z);
                    Material mat = loc.getBlock().getType();
                    blockList.add(x + "," + y + "," + z + "," + mat.name());
                    protectedBlocks.put(loc, mat);
                }
            }
        }

        protectData.set("blocks", blockList);
        try {
            protectData.save(protectDataFile);
        } catch (IOException e) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("error.save-protect-data", e.getMessage()));
        }

        return protectedBlocks.size();
    }

    public void saveProtectArea(Location min, Location max) {
        protectAreaMin = min.clone();
        protectAreaMax = max.clone();

        plugin.getConfig().set("protect-area.min-x", protectAreaMin.getX());
        plugin.getConfig().set("protect-area.min-y", protectAreaMin.getY());
        plugin.getConfig().set("protect-area.min-z", protectAreaMin.getZ());
        plugin.getConfig().set("protect-area.max-x", protectAreaMax.getX());
        plugin.getConfig().set("protect-area.max-y", protectAreaMax.getY());
        plugin.getConfig().set("protect-area.max-z", protectAreaMax.getZ());
        plugin.saveConfig();

        List<String> blockList = new ArrayList<>();
        World world = protectAreaMin.getWorld();
        int minX = Math.min(protectAreaMin.getBlockX(), protectAreaMax.getBlockX());
        int minY = Math.min(protectAreaMin.getBlockY(), protectAreaMax.getBlockY());
        int minZ = Math.min(protectAreaMin.getBlockZ(), protectAreaMax.getBlockZ());
        int maxX = Math.max(protectAreaMin.getBlockX(), protectAreaMax.getBlockX());
        int maxY = Math.max(protectAreaMin.getBlockY(), protectAreaMax.getBlockY());
        int maxZ = Math.max(protectAreaMin.getBlockZ(), protectAreaMax.getBlockZ());

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Location loc = new Location(world, x, y, z);
                    blockList.add(x + "," + y + "," + z + "," + loc.getBlock().getType().name());
                }
            }
        }

        protectData.set("blocks", blockList);
        try {
            protectData.save(protectDataFile);
        } catch (IOException e) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("error.save-protect-data", e.getMessage()));
        }

        protectedBlocks.clear();
        for (String s : blockList) {
            String[] parts = s.split(",");
            int x = Integer.parseInt(parts[0]);
            int y = Integer.parseInt(parts[1]);
            int z = Integer.parseInt(parts[2]);
            Material mat = Material.getMaterial(parts[3]);
            Location loc = new Location(world, x, y, z);
            protectedBlocks.put(loc, mat);
        }
        plugin.getLogger().info(plugin.getLanguageManager().get("log.protection.scanned", protectedBlocks.size()));
    }

    public void removeProtectArea() {
        protectAreaMin = null;
        protectAreaMax = null;
        plugin.getConfig().set("protect-area", null);
        plugin.saveConfig();
        protectData.set("blocks", null);
        try {
            protectData.save(protectDataFile);
        } catch (IOException e) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("error.save-protect-data", e.getMessage()));
        }
        protectedBlocks.clear();
        plugin.getLogger().info(plugin.getLanguageManager().get("log.protection.deleted"));
    }

    public int restoreProtectedArea() {
        lastProtectionRestoreReason = "not-attempted";

        if (protectedBlocks.isEmpty()) {
            loadProtectedArea();
        }
        if (protectedBlocks.isEmpty() && protectAreaMin != null && protectAreaMax != null) {
            int rebuilt = rebuildProtectionSnapshotFromArea();
            if (rebuilt > 0) {
                plugin.getLogger().warning("Protection snapshot missing at restore time, rebuilt from configured area.");
            }
        }

        if (protectedBlocks.isEmpty()) {
            if (protectAreaMin == null || protectAreaMax == null) {
                lastProtectionRestoreReason = "no-area-and-no-snapshot";
            } else {
                lastProtectionRestoreReason = "snapshot-empty-or-invalid";
            }
            plugin.getLogger().warning("Protection area restore skipped: " + lastProtectionRestoreReason);
            return 0;
        }

        int restoredCount = 0;
        int invalidEntries = 0;
        for (Map.Entry<Location, Material> entry : protectedBlocks.entrySet()) {
            Location loc = entry.getKey();
            Material original = entry.getValue();
            if (loc == null || loc.getWorld() == null || original == null) {
                invalidEntries++;
                continue;
            }
            Block block = loc.getBlock();
            if (block.getType() != original) {
                block.setType(original, false);
                restoredCount++;
            }
        }

        if (invalidEntries > 0) {
            plugin.getLogger().warning("Protection restore ignored " + invalidEntries + " invalid entries.");
        }

        if (restoredCount > 0) {
            lastProtectionRestoreReason = "restored";
        } else {
            lastProtectionRestoreReason = "already-synced";
        }
        plugin.getLogger().info(plugin.getLanguageManager().get("log.protection.restored") + ", changed: " + restoredCount + ", reason: " + lastProtectionRestoreReason);
        return restoredCount;
    }

    private void loadPlatformData() {
        platformOriginalBlocks.clear();
        World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        if (world == null) return;
        int totalBlocks = 0;
        for (int i = 0; i < 6; i++) {
            loadPlatformDataByIndex(i, world);
            int count = platformOriginalBlocksByIndex.get(i).size();
            if (count > 0) {
                plugin.getLogger().info("Platform " + i + " loaded " + count + " blocks");
                totalBlocks += count;
            }
        }
        for (Map<Location, BlockData> perPlatform : platformOriginalBlocksByIndex) {
            for (Map.Entry<Location, BlockData> e : perPlatform.entrySet()) {
                if (!e.getValue().getMaterial().isAir()) {
                    platformOriginalBlocks.put(e.getKey(), e.getValue());
                }
            }
        }
        plugin.getLogger().info(plugin.getLanguageManager().get("log.platform.data-loaded") + ", total: " + totalBlocks + " blocks");
    }

    private void loadPlatformDataByIndex(int index, World world) {
        String path = "platforms." + index + ".blocks";
        Map<Location, BlockData> perPlatform = platformOriginalBlocksByIndex.get(index);
        perPlatform.clear();
        if (!platformData.contains(path)) {
            platformHasSolidBlocks[index] = false;
            return;
        }
        List<String> blockList = platformData.getStringList(path);
        for (String s : blockList) {
            String[] parts = s.split(",", 4);
            try {
                int x = Integer.parseInt(parts[0]);
                int y = Integer.parseInt(parts[1]);
                int z = Integer.parseInt(parts[2]);
                String dataString = parts[3];
                Location loc = new Location(world, x, y, z);
                BlockData data;
                try {
                    data = Bukkit.createBlockData(dataString);
                } catch (IllegalArgumentException e) {
                    Material mat = Material.getMaterial(dataString);
                    data = mat != null && mat.isBlock() ? mat.createBlockData() : null;
                }
                if (data != null) {
                    perPlatform.put(loc, data);
                }
            } catch (Exception e) {
                plugin.getLogger().warning(plugin.getLanguageManager().get("log.platform.data-parse-failed", s));
            }
        }
        updatePlatformSolidCache(index);
    }

    private void savePlatformDataByIndex(int index) {
        Map<Location, BlockData> perPlatform = platformOriginalBlocksByIndex.get(index);
        List<String> blockList = new ArrayList<>();
        for (Map.Entry<Location, BlockData> entry : perPlatform.entrySet()) {
            Location loc = entry.getKey();
            blockList.add(loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ() + "," + entry.getValue().getAsString());
        }
        platformData.set("platforms." + index + ".blocks", blockList);
        try {
            platformData.save(platformDataFile);
        } catch (IOException e) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("log.platform.data-save-failed", e.getMessage()));
        }
    }

    private void savePlatformData() {
        for (int i = 0; i < 6; i++) {
            savePlatformDataByIndex(i);
        }
    }

    private void rebuildPlatformOriginalBlocksCache() {
        platformOriginalBlocks.clear();
        for (Map<Location, BlockData> perPlatform : platformOriginalBlocksByIndex) {
            for (Map.Entry<Location, BlockData> entry : perPlatform.entrySet()) {
                BlockData data = entry.getValue();
                if (data != null && !data.getMaterial().isAir()) {
                    platformOriginalBlocks.put(entry.getKey(), data);
                }
            }
        }
    }

    private Map<Location, BlockData> scanWorldBlocksForArea(int index) {
        Map<Location, BlockData> scanned = new HashMap<>();
        if (index < 0 || index >= 6) return scanned;
        Area area = platformAreas.get(index);
        if (area == null || !area.isSet() || area.min.getWorld() == null) {
            return scanned;
        }

        World world = area.min.getWorld();
        int minX = Math.min(area.min.getBlockX(), area.max.getBlockX());
        int minY = Math.min(area.min.getBlockY(), area.max.getBlockY());
        int minZ = Math.min(area.min.getBlockZ(), area.max.getBlockZ());
        int maxX = Math.max(area.min.getBlockX(), area.max.getBlockX());
        int maxY = Math.max(area.min.getBlockY(), area.max.getBlockY());
        int maxZ = Math.max(area.min.getBlockZ(), area.max.getBlockZ());

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Location loc = new Location(world, x, y, z);
                    BlockData data = loc.getBlock().getBlockData().clone();
                    if (!data.getMaterial().isAir()) {
                        scanned.put(loc.clone(), data);
                    }
                }
            }
        }
        return scanned;
    }

    private PlatformReadyState ensurePlatformReady(int index, boolean persist) {
        if (index < 0 || index >= 6) return PlatformReadyState.OUTSIDE_AREA;
        Area area = platformAreas.get(index);
        if (area == null || !area.isSet()) return PlatformReadyState.OUTSIDE_AREA;
        if (hasSolidPlatformData(index)) return PlatformReadyState.READY_FROM_DATA;
        if (!platformAreaFallbackEnabled) return PlatformReadyState.UNUSABLE_EMPTY_AREA;

        try {
            Map<Location, BlockData> repaired = scanWorldBlocksForArea(index);
            if (repaired.isEmpty()) {
                plugin.getLogger().warning(plugin.getLanguageManager().get("platform.repair.failed-empty", index));
                return PlatformReadyState.UNUSABLE_EMPTY_AREA;
            }

            Map<Location, BlockData> perPlatform = platformOriginalBlocksByIndex.get(index);
            perPlatform.clear();
            perPlatform.putAll(repaired);
            refreshPlatformSolidCache(index);
            rebuildPlatformOriginalBlocksCache();

            boolean persisted = persist && platformAutorepairEnabled;
            if (persisted) {
                savePlatformDataByIndex(index);
            }
            plugin.getLogger().info(plugin.getLanguageManager().get("platform.repair.success", index, repaired.size(), persisted));
            return PlatformReadyState.REPAIRED_FROM_WORLD;
        } catch (Exception e) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("platform.repair.failed-error", index, e.getMessage()));
            return PlatformReadyState.UNUSABLE_EMPTY_AREA;
        }
    }

    private void preparePlatformsForNight() {
        for (int i = 0; i < 6; i++) {
            ensurePlatformReady(i, true);
        }
    }

    private void updatePlatformSolidCache(int index) {
        if (index < 0 || index >= 6) return;
        boolean hasSolid = false;
        for (BlockData data : platformOriginalBlocksByIndex.get(index).values()) {
            if (data != null && !data.getMaterial().isAir()) {
                hasSolid = true;
                break;
            }
        }
        platformHasSolidBlocks[index] = hasSolid;
    }

    private void refreshPlatformSolidCache(int index) {
        updatePlatformSolidCache(index);
    }

    private boolean hasSolidPlatformData(int index) {
        return index >= 0 && index < 6 && platformHasSolidBlocks[index];
    }

    private boolean isTrapActivePlatformIndex(int index) {
        if (index < 0 || index >= 6) return false;
        if (ascender == null || ascendingPlatformIndex < 0) {
            return true;
        }
        if (index == ascendingPlatformIndex) {
            return false;
        }
        return !inactiveTrapPlatforms.contains(index);
    }

    private void scanPlatformAreas() {
        platformOriginalBlocks.clear();
        for (int i = 0; i < 6; i++) {
            platformOriginalBlocksByIndex.get(i).clear();
            platformHasSolidBlocks[i] = false;
        }
        for (int i = 0; i < 6; i++) {
            Area area = platformAreas.get(i);
            if (area == null || !area.isSet()) continue;
            World world = area.min.getWorld();
            int minX = Math.min(area.min.getBlockX(), area.max.getBlockX());
            int minY = Math.min(area.min.getBlockY(), area.max.getBlockY());
            int minZ = Math.min(area.min.getBlockZ(), area.max.getBlockZ());
            int maxX = Math.max(area.min.getBlockX(), area.max.getBlockX());
            int maxY = Math.max(area.min.getBlockY(), area.max.getBlockY());
            int maxZ = Math.max(area.min.getBlockZ(), area.max.getBlockZ());
            Map<Location, BlockData> perPlatform = platformOriginalBlocksByIndex.get(i);
            for (int x = minX; x <= maxX; x++) {
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        Location loc = new Location(world, x, y, z);
                        BlockData data = loc.getBlock().getBlockData().clone();
                        perPlatform.put(loc.clone(), data);
                        if (!data.getMaterial().isAir()) {
                            platformOriginalBlocks.put(loc.clone(), data);
                        }
                    }
                }
            }
            updatePlatformSolidCache(i);
        }
        plugin.getLogger().info(plugin.getLanguageManager().get("log.platform.blocks-scanned", platformOriginalBlocks.size()));
        savePlatformData();
    }

    private void hidePlatformAreas() {
        for (int i = 0; i < 6; i++) {
            for (Location loc : platformOriginalBlocksByIndex.get(i).keySet()) {
                if (loc.getWorld() != null) {
                    Block block = loc.getBlock();
                    block.setType(Material.AIR, false);
                }
            }
        }
        plugin.getLogger().info(plugin.getLanguageManager().get("log.platform.hidden"));
    }

    private void showPlatformAreas() {
        int totalPlaced = 0;
        for (int i = 0; i < 6; i++) {
            if (!hasSolidPlatformData(i)) {
                continue;
            }
            int count = platformOriginalBlocksByIndex.get(i).size();
            if (count > 0) {
                plugin.getLogger().info("Showing platform " + i + " with " + count + " blocks");
            }
            for (Map.Entry<Location, BlockData> entry : platformOriginalBlocksByIndex.get(i).entrySet()) {
                Location loc = entry.getKey();
                if (loc.getWorld() != null) {
                    Block block = loc.getBlock();
                    BlockData data = entry.getValue();
                    if (!data.getMaterial().isAir()) {
                        block.setBlockData(data.clone(), false);
                        totalPlaced++;
                    }
                }
            }
            updatePlatformSolidCache(i);
        }
        plugin.getLogger().info(plugin.getLanguageManager().get("log.platform.placed") + ", total: " + totalPlaced + " blocks");
    }

    private void drawAreaParticles(World world, Area area, Particle.DustOptions color) {
        int minX = Math.min(area.min.getBlockX(), area.max.getBlockX());
        int minY = Math.min(area.min.getBlockY(), area.max.getBlockY());
        int minZ = Math.min(area.min.getBlockZ(), area.max.getBlockZ());
        int maxX = Math.max(area.min.getBlockX(), area.max.getBlockX()) + 1;
        int maxY = Math.max(area.min.getBlockY(), area.max.getBlockY()) + 1;
        int maxZ = Math.max(area.min.getBlockZ(), area.max.getBlockZ()) + 1;

        double step = 0.5;

        for (double x = minX; x <= maxX; x += step) {
            world.spawnParticle(Particle.REDSTONE, x, minY, minZ, 0, color);
            world.spawnParticle(Particle.REDSTONE, x, minY, maxZ, 0, color);
            world.spawnParticle(Particle.REDSTONE, x, maxY, minZ, 0, color);
            world.spawnParticle(Particle.REDSTONE, x, maxY, maxZ, 0, color);
        }
        for (double y = minY; y <= maxY; y += step) {
            world.spawnParticle(Particle.REDSTONE, minX, y, minZ, 0, color);
            world.spawnParticle(Particle.REDSTONE, minX, y, maxZ, 0, color);
            world.spawnParticle(Particle.REDSTONE, maxX, y, minZ, 0, color);
            world.spawnParticle(Particle.REDSTONE, maxX, y, maxZ, 0, color);
        }
        for (double z = minZ; z <= maxZ; z += step) {
            world.spawnParticle(Particle.REDSTONE, minX, minY, z, 0, color);
            world.spawnParticle(Particle.REDSTONE, minX, maxY, z, 0, color);
            world.spawnParticle(Particle.REDSTONE, maxX, minY, z, 0, color);
            world.spawnParticle(Particle.REDSTONE, maxX, maxY, z, 0, color);
        }
    }

    public void showPlatformAreasWithParticles() {
        if (platformDisplayTask != null) {
            platformDisplayTask.cancel();
        }
        platformDisplayTask = new BukkitRunnable() {
            final Particle.DustOptions red = new Particle.DustOptions(Color.fromRGB(255, 0, 0), 1.2f);
            final Particle.DustOptions blue = new Particle.DustOptions(Color.fromRGB(0, 100, 255), 1.2f);
            @Override
            public void run() {
                World world = Bukkit.getWorlds().get(0);
                for (int i = 0; i < 6; i++) {
                    Area area = platformAreas.get(i);
                    if (area == null || !area.isSet()) continue;
                    drawAreaParticles(world, area, red);
                }
                if (triggerModeEnabled) {
                    for (int i = 0; i < 6; i++) {
                        Area area = triggerAreas.get(i);
                        if (area == null || !area.isSet()) continue;
                        drawAreaParticles(world, area, blue);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 10L);
    }

    public void showBlackMarketAreas(List<BlackMarketManager.Area> areas) {
        if (blackMarketDisplayTask != null) {
            blackMarketDisplayTask.cancel();
        }
        if (areas == null || areas.isEmpty()) {
            plugin.getLogger().info(plugin.getLanguageManager().get("log.blackmarket.no-areas"));
            return;
        }
        blackMarketDisplayTask = new BukkitRunnable() {
            final Particle.DustOptions purple = new Particle.DustOptions(Color.fromRGB(128, 0, 128), 1.2f);
            @Override
            public void run() {
                World world = Bukkit.getWorlds().get(0);
                for (BlackMarketManager.Area a : areas) {
                    if (a.min == null || a.max == null) continue;
                    int minX = Math.min(a.min.getBlockX(), a.max.getBlockX());
                    int minY = Math.min(a.min.getBlockY(), a.max.getBlockY());
                    int minZ = Math.min(a.min.getBlockZ(), a.max.getBlockZ());
                    int maxX = Math.max(a.min.getBlockX(), a.max.getBlockX()) + 1;
                    int maxY = Math.max(a.min.getBlockY(), a.max.getBlockY()) + 1;
                    int maxZ = Math.max(a.min.getBlockZ(), a.max.getBlockZ()) + 1;

                    double step = 0.5;
                    for (double x = minX; x <= maxX; x += step) {
                        world.spawnParticle(Particle.REDSTONE, x, minY, minZ, 0, purple);
                        world.spawnParticle(Particle.REDSTONE, x, minY, maxZ, 0, purple);
                        world.spawnParticle(Particle.REDSTONE, x, maxY, minZ, 0, purple);
                        world.spawnParticle(Particle.REDSTONE, x, maxY, maxZ, 0, purple);
                    }
                    for (double y = minY; y <= maxY; y += step) {
                        world.spawnParticle(Particle.REDSTONE, minX, y, minZ, 0, purple);
                        world.spawnParticle(Particle.REDSTONE, minX, y, maxZ, 0, purple);
                        world.spawnParticle(Particle.REDSTONE, maxX, y, minZ, 0, purple);
                        world.spawnParticle(Particle.REDSTONE, maxX, y, maxZ, 0, purple);
                    }
                    for (double z = minZ; z <= maxZ; z += step) {
                        world.spawnParticle(Particle.REDSTONE, minX, minY, z, 0, purple);
                        world.spawnParticle(Particle.REDSTONE, minX, maxY, z, 0, purple);
                        world.spawnParticle(Particle.REDSTONE, maxX, minY, z, 0, purple);
                        world.spawnParticle(Particle.REDSTONE, maxX, maxY, z, 0, purple);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 10L);
    }

    public void hideBlackMarketDisplay() {
        if (blackMarketDisplayTask != null) {
            blackMarketDisplayTask.cancel();
            blackMarketDisplayTask = null;
        }
    }

    public void showTeamSpawnAreas() {
        if (teamSpawnDisplayTask != null) {
            teamSpawnDisplayTask.cancel();
        }
        teamSpawnDisplayTask = new BukkitRunnable() {
            final double step = 0.3;
            @Override
            public void run() {
                World world = Bukkit.getWorlds().get(0);
                for (TeamManager.TeamColor color : TeamManager.TeamColor.values()) {
                    Location center = teamManager.getTeamSpawn(color);
                    if (center == null) continue;
                    int r = teamManager.getTeamSpawnRadius();
                    int minX = center.getBlockX() - r;
                    int maxX = center.getBlockX() + r + 1;
                    int minZ = center.getBlockZ() - r;
                    int maxZ = center.getBlockZ() + r + 1;
                    int y = world.getHighestBlockYAt(center) + 1;
                    Particle.DustOptions dust = new Particle.DustOptions(color.armorColor, 1.0f);
                    for (double x = minX; x <= maxX; x += step) {
                        world.spawnParticle(Particle.REDSTONE, x, y, minZ, 0, dust);
                        world.spawnParticle(Particle.REDSTONE, x, y, maxZ, 0, dust);
                    }
                    for (double z = minZ; z <= maxZ; z += step) {
                        world.spawnParticle(Particle.REDSTONE, minX, y, z, 0, dust);
                        world.spawnParticle(Particle.REDSTONE, maxX, y, z, 0, dust);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 10L);
    }

    public void showProtectAreaWithParticles() {
        if (protectAreaDisplayTask != null) {
            protectAreaDisplayTask.cancel();
        }
        if (protectAreaMin == null || protectAreaMax == null
                || protectAreaMin.getWorld() == null || protectAreaMax.getWorld() == null) {
            return;
        }

        protectAreaDisplayTask = new BukkitRunnable() {
            final Particle.DustOptions green = new Particle.DustOptions(Color.fromRGB(0, 220, 120), 1.2f);

            @Override
            public void run() {
                if (protectAreaMin == null || protectAreaMax == null
                        || protectAreaMin.getWorld() == null || protectAreaMax.getWorld() == null) {
                    cancel();
                    protectAreaDisplayTask = null;
                    return;
                }
                World world = protectAreaMin.getWorld();
                drawAreaParticles(world, new Area(protectAreaMin, protectAreaMax), green);
            }
        }.runTaskTimer(plugin, 0L, 10L);
    }

    public void hideTeamSpawnDisplay() {
        if (teamSpawnDisplayTask != null) {
            teamSpawnDisplayTask.cancel();
            teamSpawnDisplayTask = null;
        }
    }

    public void hideProtectAreaDisplay() {
        if (protectAreaDisplayTask != null) {
            protectAreaDisplayTask.cancel();
            protectAreaDisplayTask = null;
        }
    }

    public void hidePlatformDisplay() {
        if (platformDisplayTask != null) {
            platformDisplayTask.cancel();
            platformDisplayTask = null;
        }
    }

    public boolean isPlatformDisplayRunning() {
        return platformDisplayTask != null;
    }

    public boolean isProtectAreaDisplayRunning() {
        return protectAreaDisplayTask != null;
    }

    public int getTraitorGlowInterval() {
        return traitorGlowInterval;
    }

    public int getDeathmatchDuration() {
        return deathmatchDuration;
    }

    private void startSurvivalCheck() {
        if (survivalCheckTask != null) {
            survivalCheckTask.cancel();
        }
        survivalCheckTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (currentPhase == GamePhase.LOBBY) return;
                enforceSpawnProtectionDisabledDuringMatch();
                enforceNaturalRegenerationEnabledDuringMatch();
                checkVictory();
            }
        }.runTaskTimer(plugin, 40L, 40L);
    }

    private List<String> collectStartValidationErrors() {
        List<String> errors = new ArrayList<>();

        if (teamManager.isTeamEnabled()) {
            for (TeamManager.TeamColor color : TeamManager.TeamColor.values()) {
                if (teamManager.getTeamSpawn(color) == null) {
                    String warning = plugin.getLanguageManager().get("team.no-spawn-warning", color.name());
                    plugin.getLogger().warning(warning);
                    errors.add(warning);
                }
            }
        }

        if (!plugin.isSpawnSet()) {
            errors.add(plugin.getLanguageManager().get("command.error.no-spawn-set"));
        }
        if (!plugin.isRespawnSet()) {
            errors.add(plugin.getLanguageManager().get("command.error.no-respawn-set"));
        }

        for (int i = 0; i < 6; i++) {
            if (!isPlatformAreaSet(i)) {
                errors.add(plugin.getLanguageManager().get("command.error.no-platform-area", i));
            }
        }

        if (triggerModeEnabled) {
            for (int i = 0; i < 6; i++) {
                if (!isTriggerAreaSet(i)) {
                    errors.add(plugin.getLanguageManager().get("command.error.no-trigger-area", i));
                }
            }
        }

        BlackMarketManager blackMarketManager = plugin.getBlackMarketManager();
        if (blackMarketManager == null || blackMarketManager.getAreas().isEmpty()) {
            errors.add(plugin.getLanguageManager().get("command.error.no-blackmarket-areas"));
        }

        if (protectAreaMin == null || protectAreaMax == null) {
            errors.add(plugin.getLanguageManager().get("command.error.no-protect-area"));
        }

        return errors;
    }

    public void checkVictory() {
        if (currentPhase == GamePhase.LOBBY) return;

        if (currentPhase == GamePhase.DEATHMATCH) {
            Player lastAlive = null;
            int aliveCount = 0;
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getGameMode() == GameMode.SURVIVAL) {
                    aliveCount++;
                    lastAlive = p;
                }
            }
            if (aliveCount == 1 && lastAlive != null) {
                Bukkit.broadcastMessage(plugin.getLanguageManager().get("victory.last-player", lastAlive.getName()));
                resetGame();
            } else if (aliveCount == 0) {
                Bukkit.broadcastMessage(plugin.getLanguageManager().get("victory.all-dead"));
                resetGame();
            }
        } else {
            if (teamManager.isTeamEnabled()) {
                Set<TeamManager.TeamColor> aliveTeams = new HashSet<>();
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getGameMode() == GameMode.SURVIVAL) {
                        TeamManager.TeamColor color = teamManager.getPlayerTeam(p);
                        if (color != null) {
                            aliveTeams.add(color);
                        }
                    }
                }
                if (aliveTeams.size() == 1) {
                    TeamManager.TeamColor winner = aliveTeams.iterator().next();
                    Bukkit.broadcastMessage(plugin.getLanguageManager().get("victory.team", winner.chatColor + winner.name()));
                    resetGame();
                } else if (aliveTeams.size() == 0) {
                    Bukkit.broadcastMessage(plugin.getLanguageManager().get("victory.all-dead"));
                    resetGame();
                }
            } else {
                Player lastAlive = null;
                int aliveCount = 0;
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getGameMode() == GameMode.SURVIVAL) {
                        aliveCount++;
                        lastAlive = p;
                    }
                }
                if (aliveCount == 1 && lastAlive != null) {
                    Bukkit.broadcastMessage(plugin.getLanguageManager().get("victory.last-player", lastAlive.getName()));
                    resetGame();
                } else if (aliveCount == 0) {
                    Bukkit.broadcastMessage(plugin.getLanguageManager().get("victory.all-dead"));
                    resetGame();
                }
            }
        }
    }

    public void setBlockAndRecord(Location loc, Material newType) {
        Block block = loc.getBlock();
        Material oldType = block.getType();
        if (oldType != newType) {
            originalBlocks.putIfAbsent(loc.clone(), oldType);
            block.setType(newType, false);
        }
    }

    public void setBlockAndRecord(Location loc, BlockData data) {
        Block block = loc.getBlock();
        BlockData oldData = block.getBlockData().clone();
        Material oldType = oldData.getMaterial();
        if (!oldData.matches(data)) {
            originalBlocks.putIfAbsent(loc.clone(), oldType);
            block.setBlockData(data, false);
        }
    }

    public void restoreBlock(Location loc) {
        Material original = originalBlocks.remove(loc);
        if (original != null) {
            Block block = loc.getBlock();
            block.setType(original, false);
        } else {
            Block block = loc.getBlock();
            block.setType(Material.AIR, false);
        }
    }

    private void restoreAllBlocks() {
        for (Map.Entry<Location, Material> entry : originalBlocks.entrySet()) {
            Location loc = entry.getKey();
            if (loc.getWorld() != null) {
                Block block = loc.getBlock();
                block.setType(entry.getValue(), false);
            }
        }
        originalBlocks.clear();
    }

    private void clearPlayerInventory(Player player) {
        player.getInventory().clear();
        player.getInventory().setHelmet(null);
        player.getInventory().setChestplate(null);
        player.getInventory().setLeggings(null);
        player.getInventory().setBoots(null);
    }

    public void resetPlayerState(Player player) {
        plugin.getLogger().info(plugin.getLanguageManager().get("log.player.reset", player.getName()));
        player.setGlowing(false);
        player.setAllowFlight(false);
        player.setFlying(false);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        player.setMaxHealth(20.0);
        player.setHealth(20.0);
        player.setFoodLevel(20);
        player.setSaturation(20.0f);
        player.setWalkSpeed(0.2f);
        player.setFlySpeed(0.1f);
        clearPlayerInventory(player);
        player.setGameMode(GameMode.SURVIVAL);
    }

    public void resetGame() {
        suppressNonOccludingBlockDrops = true;
        try {
            ascenderKilledByProtectionDepletion = false;
            restoreSpawnProtectionRadius();
            hidePlatformDisplay();
            hideBlackMarketDisplay();
            hideTeamSpawnDisplay();
            hideProtectAreaDisplay();
            plugin.getBlackMarketManager().clearForLobby();
            Bukkit.getScheduler().cancelTasks(plugin);
            clearAscender();
            clearProtectionArea();
            teamManager.clearTeamSpawnMarkers();
            teamManager.clearAllTeams();
            teamManager.resetAllToRegularTeams();
            removeAllPlatforms();
            restoreAllBlocks();
            setPhase(GamePhase.LOBBY);
            this.protectionChances = plugin.getConfig().getInt("protection-chances", 3);
            resetAllPlayersHealthAndInventory();
            World world = Bukkit.getWorlds().get(0);
            world.setStorm(false);
            world.setThundering(false);
            ascendingPlatformIndex = -1;
            mustStandOnPlatformMessageShown = false;
            int restoredAfterReset = restoreProtectedArea();
            if (restoredAfterReset == 0 && !"already-synced".equals(lastProtectionRestoreReason)) {
                plugin.getLogger().warning("Protection restore during resetGame changed 0 blocks, reason: " + lastProtectionRestoreReason);
            }

            world.setGameRule(GameRule.DO_MOB_SPAWNING, originalMobSpawning);
            restoreNaturalRegenerationRule();
            plugin.getLogger().info(plugin.getLanguageManager().get("log.game.end", originalMobSpawning));

            protectionBlessUsed = false;
            if (traitorManager != null) traitorManager.clearAll();

            plugin.getLogger().info(plugin.getLanguageManager().get("log.game.reset"));
        } finally {
            suppressNonOccludingBlockDrops = false;
        }
    }

    private void resetAllPlayersHealthAndInventory() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.setMaxHealth(20.0);
            player.setHealth(20.0);
            player.setFoodLevel(20);
            player.setSaturation(20.0f);
            player.setWalkSpeed(0.2f);
            player.setFlySpeed(0.1f);
            clearPlayerInventory(player);
            player.setGameMode(GameMode.SURVIVAL);
        }
    }

    private void restoreLobbyFoodState() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.setFoodLevel(20);
            player.setSaturation(20.0f);
        }
    }

    public void setProtectionRadius(double radius) {
        this.protectionRadius = radius;
        plugin.getConfig().set("protection-radius", radius);
        plugin.saveConfig();
    }

    public double getProtectionRadius() {
        return protectionRadius;
    }

    public void setAscendWinTime(int seconds) {
        this.ascendWinTime = seconds;
        plugin.getConfig().set("ascend-win-time", seconds);
        plugin.saveConfig();
    }

    public void setTrapPlatformDisappearTime(int seconds) {
        this.trapPlatformDisappearTime = seconds;
        plugin.getConfig().set("trap-platform-disappear-time", seconds);
        plugin.saveConfig();
    }

    public void setAscendPlatformDisappearTime(int seconds) {
        this.ascendPlatformDisappearTime = seconds;
        plugin.getConfig().set("ascend-platform-disappear-time", seconds);
        plugin.saveConfig();
    }

    public void setAscendSlowHeight(int height) {
        this.ascendSlowHeight = height;
        plugin.getConfig().set("ascend-slow-height", height);
        plugin.saveConfig();
    }

    public void setAscendStopPercent(double percent) {
        this.ascendStopPercent = percent;
        plugin.getConfig().set("ascend-stop-percent", percent);
        plugin.saveConfig();
    }

    public void setAscendHealthDamageInterval(int interval) {
        this.ascendHealthDamageInterval = interval;
        plugin.getConfig().set("ascend-health-damage-interval", interval);
        plugin.saveConfig();
    }

    public void setAscendHealthDamageAmount(double amount) {
        this.ascendHealthDamageAmount = amount;
        plugin.getConfig().set("ascend-health-damage-amount", amount);
        plugin.saveConfig();
    }

    public void setPhaseWeather(String phase, String weather) {
        switch (phase.toLowerCase()) {
            case "day":
                dayWeather = weather;
                plugin.getConfig().set("weather.day", weather);
                break;
            case "dusk":
                duskWeather = weather;
                plugin.getConfig().set("weather.dusk", weather);
                break;
            case "night":
                nightWeather = weather;
                plugin.getConfig().set("weather.night", weather);
                break;
            default:
                return;
        }
        plugin.saveConfig();
    }

    private void applyWeather(String weather) {
        World world = Bukkit.getWorlds().get(0);
        switch (weather.toLowerCase()) {
            case "sun":
                world.setStorm(false);
                world.setThundering(false);
                break;
            case "rain":
                world.setStorm(true);
                world.setThundering(false);
                break;
            case "thunder":
                world.setStorm(true);
                world.setThundering(true);
                break;
        }
    }

    public void setDayDuration(int seconds) {
        this.dayDuration = seconds;
        plugin.getConfig().set("day-duration", seconds);
        plugin.saveConfig();
    }

    public void setDuskDuration(int seconds) {
        this.duskDuration = seconds;
        plugin.getConfig().set("dusk-duration", seconds);
        plugin.saveConfig();
    }

    public void setNightDuration(int seconds) {
        this.nightDuration = seconds;
        plugin.getConfig().set("night-duration", seconds);
        plugin.saveConfig();
    }

    public boolean startGame() {
        if (currentPhase != GamePhase.LOBBY) {
            plugin.getLogger().info(plugin.getLanguageManager().get("log.game.already-running"));
            return false;
        }

        List<String> validationErrors = collectStartValidationErrors();
        if (!validationErrors.isEmpty()) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                for (String validationError : validationErrors) {
                    p.sendMessage(validationError);
                }
            }
            return false;
        }

        resetGame();

        if (teamManager.isTeamEnabled()) {
            if (!teamManager.assignRandomTeams()) {
                String reason = teamManager.getLastAssignFailureReason();
                if (reason == null || reason.isEmpty()) {
                    reason = plugin.getLanguageManager().get("team.min-players");
                }
                for (Player p : Bukkit.getOnlinePlayers()) {
                    p.sendMessage(reason);
                }
                return false;
            }
        }

        int restoredBeforeStart = restoreProtectedArea();
        if (restoredBeforeStart == 0 && !"already-synced".equals(lastProtectionRestoreReason)) {
            plugin.getLogger().warning("Protection restore before startGame changed 0 blocks, reason: " + lastProtectionRestoreReason);
        }
        disableSpawnProtectionForGame();
        hidePlatformAreas();

        World world = Bukkit.getWorlds().get(0);
        originalMobSpawning = world.getGameRuleValue(GameRule.DO_MOB_SPAWNING);
        if (disableNaturalSpawning) {
            world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        } else {
            world.setGameRule(GameRule.DO_MOB_SPAWNING, true);
        }
        enableNaturalRegenerationForMatch(world);
        plugin.getLogger().info(plugin.getLanguageManager().get("log.spawning.game-start", !disableNaturalSpawning, originalMobSpawning));

        setPhase(GamePhase.DAY);

        new BukkitRunnable() {
            @Override
            public void run() {
                if (currentPhase == GamePhase.DAY) {
                    setPhase(GamePhase.DUSK);
                    new BukkitRunnable() {
                        @Override
                        public void run() {
                            if (currentPhase == GamePhase.DUSK) {
                                for (Player p : Bukkit.getOnlinePlayers()) {
                                    TeamManager.TeamColor color = teamManager.getPlayerTeam(p);
                                    if (color != null) {
                                        if (!teamManager.isInTeamSpawn(p, color)) {
                                            p.setHealth(0);
                                            p.sendMessage(plugin.getLanguageManager().get("reset.player"));
                                        }
                                    } else {
                                        p.sendMessage(plugin.getLanguageManager().get("dusk.no-team"));
                                        p.setHealth(0);
                                    }
                                }
                                setPhase(GamePhase.NIGHT);
                            }
                        }
                    }.runTaskLater(plugin, duskDuration * 20L);
                }
            }
        }.runTaskLater(plugin, dayDuration * 20L);

        return true;
    }

    private void setPhase(GamePhase newPhase) {
        this.currentPhase = newPhase;
        World world = Bukkit.getWorlds().get(0);
        if (world != null) {
            enforceDaylightCycleLock(world);
            switch (newPhase) {
                case DAY:
                    world.setTime(1000L);
                    applyWeather(dayWeather);
                    broadcastToSurvival(plugin.getLanguageManager().get("day.start"));
                    removeAllPlatforms();
                    hidePlatformAreas();
                    plugin.getBlackMarketManager().refreshNPC();
                    break;
                case DUSK:
                    world.setTime(12000L);
                    applyWeather(duskWeather);
                    teamManager.generateTeamSpawnMarkers();
                    broadcastToSurvival(plugin.getLanguageManager().get("dusk.start", formatTime(duskDuration)));
                    removeAllPlatforms();
                    hidePlatformAreas();

                    new BukkitRunnable() {
                        int count = 0;
                        @Override
                        public void run() {
                            if (currentPhase != GamePhase.DUSK) {
                                cancel();
                                return;
                            }
                            count++;
                            int remaining = duskDuration - count;
                            broadcastToSurvival(plugin.getLanguageManager().get("dusk.remaining", remaining));
                            for (Player p : Bukkit.getOnlinePlayers()) {
                                if (p.getGameMode() != GameMode.SURVIVAL) continue;
                                TeamManager.TeamColor color = teamManager.getPlayerTeam(p);
                                if (color != null && !teamManager.isInTeamSpawn(p, color)) {
                                    p.sendMessage(plugin.getLanguageManager().get("dusk.not-in-spawn"));
                                }
                            }
                            if (count >= duskDuration) cancel();
                        }
                    }.runTaskTimer(plugin, 20L, 20L);
                    break;
                case NIGHT:
                    world.setTime(18000L);
                    applyWeather(nightWeather);
                    teamManager.clearTeamSpawnMarkers();
                    broadcastToSurvival(plugin.getLanguageManager().get("night.start"));
                    inactiveTrapPlatforms.clear();
                    preparePlatformsForNight();
                    showPlatformAreas();
                    break;
                case DEATHMATCH:
                    world.setTime(18000L);
                    applyWeather("sun");
                    teamManager.clearTeamSpawnMarkers();
                    teamManager.removeLockedTeamArmorFromAllPlayers();
                    teamManager.clearAllTeamsWithoutArmorChanges();
                    broadcastToSurvival(plugin.getLanguageManager().get("deathmatch.start"));
                    if (!keepPlatforms) removeAllPlatforms();
                    hidePlatformAreas();
                    break;
                case LOBBY:
                    world.setTime(1000L);
                    applyWeather("sun");
                    teamManager.clearTeamSpawnMarkers();
                    broadcastToSurvival(plugin.getLanguageManager().get("lobby.start"));
                    removeAllPlatforms();
                    hidePlatformAreas();
                    restoreLobbyFoodState();
                    break;
            }
        }

        if (newPhase != GamePhase.LOBBY) {
            enforceSpawnProtectionDisabledDuringMatch();
            enforceNaturalRegenerationEnabledDuringMatch();
            startSurvivalCheck();
        } else {
            if (survivalCheckTask != null) {
                survivalCheckTask.cancel();
                survivalCheckTask = null;
            }
        }

        plugin.getLogger().info(plugin.getLanguageManager().get("log.game.phase-change", newPhase));
    }

    private void broadcastToSurvival(String message) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getGameMode() == GameMode.SURVIVAL) {
                p.sendMessage(message);
            }
        }
    }

    private void removeAllPlatforms() {
        for (int i = 0; i < 6; i++) {
            for (Location loc : platformOriginalBlocksByIndex.get(i).keySet()) {
                if (loc.getWorld() != null) {
                    Block block = loc.getBlock();
                    block.setType(Material.AIR, false);
                }
            }
        }
        currentPlatformBlocks.clear();
        currentPlatformBlockData.clear();
        inactiveTrapPlatforms.clear();

        ascendingPlatformIndex = -1;
        plugin.getLogger().info(plugin.getLanguageManager().get("log.platform.cleared"));
    }

    private String formatTime(int seconds) {
        if (seconds <= 0) return "0s";
        long sec = seconds;
        long min = sec / 60;
        long hour = min / 60;
        long day = hour / 24;
        long year = day / 365;
        long century = year / 100;

        if (century > 0) return century + "c" + (year % 100 > 0 ? " " + (year % 100) + "y" : "");
        if (year > 0) return year + "y" + (day % 365 > 0 ? " " + (day % 365) + "d" : "");
        if (day > 0) return day + "d" + (hour % 24 > 0 ? " " + (hour % 24) + "h" : "");
        if (hour > 0) return hour + "h" + (min % 60 > 0 ? " " + (min % 60) + "m" : "");
        if (min > 0) return min + "m" + (sec % 60 > 0 ? " " + (sec % 60) + "s" : "");
        return sec + "s";
    }

    public GamePhase getCurrentPhase() {
        return currentPhase;
    }

    public Location getProtectionCenter() {
        return protectionCenter;
    }

    public int getProtectionChances() {
        return protectionChances;
    }

    public void handleProtectionLeave(Player leaver) {
        if (ascender == null) return;

        double newHealth = ascender.getHealth() / 2;
        if (newHealth < 1) newHealth = 1;
        ascender.setHealth(newHealth);

        protectionChances--;

        if (protectionChances == 0) {
            Bukkit.broadcastMessage(plugin.getLanguageManager().get("protection.chances-depleted"));
        } else if (protectionChances < 0) {
            protectionChances = 0;
        } else {
            Bukkit.broadcastMessage(plugin.getLanguageManager().get("protection.leaver-broadcast", protectionChances));
        }
    }

    private void cleanUpResidualObsidian(Location start) {
        Location check = start.clone().subtract(0, 1, 0);
        while (check.getY() > 0 && check.getBlock().getType() == Material.OBSIDIAN) {
            check.getBlock().setType(Material.AIR, false);
            check.subtract(0, 1, 0);
        }
    }

    public boolean tryAscend(Player player) {
        if (currentPhase != GamePhase.NIGHT || ascender != null) return false;

        Location footLoc = player.getLocation().getBlock().getLocation();
        int platformIndex = findPlatformIndexByArea(footLoc, false);
        if (platformIndex == -1) {
            if (!mustStandOnPlatformMessageShown) {
                player.sendMessage(plugin.getLanguageManager().get("ascend.must-stand-platform"));
                mustStandOnPlatformMessageShown = true;
            }
            return false;
        }

        PlatformReadyState readyState = ensurePlatformReady(platformIndex, true);
        if (readyState == PlatformReadyState.UNUSABLE_EMPTY_AREA) {
            player.sendMessage(plugin.getLanguageManager().get("ascend.platform-unavailable"));
            return false;
        }

        if (triggerModeEnabled) {
            Area trigger = triggerAreas.get(platformIndex);
            if (trigger == null || !trigger.containsFoot(footLoc)) {
                if (!mustStandOnPlatformMessageShown) {
                    player.sendMessage(plugin.getLanguageManager().get("ascend.must-stand-trigger"));
                    mustStandOnPlatformMessageShown = true;
                }
                return false;
            }
        }

        currentPlatformBlocks.clear();
        currentPlatformBlockData.clear();
        ascendingPlatformIndex = platformIndex;
        inactiveTrapPlatforms.clear();
        Area platformArea = platformAreas.get(platformIndex);
        World world = platformArea.min.getWorld();
        int minX = Math.min(platformArea.min.getBlockX(), platformArea.max.getBlockX());
        int minY = Math.min(platformArea.min.getBlockY(), platformArea.max.getBlockY());
        int minZ = Math.min(platformArea.min.getBlockZ(), platformArea.max.getBlockZ());
        int maxX = Math.max(platformArea.min.getBlockX(), platformArea.max.getBlockX());
        int maxY = Math.max(platformArea.min.getBlockY(), platformArea.max.getBlockY());
        int maxZ = Math.max(platformArea.min.getBlockZ(), platformArea.max.getBlockZ());

        List<Map.Entry<Location, BlockData>> solidBlocks = new ArrayList<>();
        List<Map.Entry<Location, BlockData>> nonSolidBlocks = new ArrayList<>();

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Location loc = new Location(world, x, y, z);
                    if (!loc.getBlock().getType().isAir()) {
                        BlockData data = loc.getBlock().getBlockData().clone();
                        if (data.getMaterial().isSolid()) {
                            solidBlocks.add(new AbstractMap.SimpleEntry<>(loc.clone(), data));
                        } else {
                            nonSolidBlocks.add(new AbstractMap.SimpleEntry<>(loc.clone(), data));
                        }
                    }
                }
            }
        }

        for (Map.Entry<Location, BlockData> entry : solidBlocks) {
            currentPlatformBlocks.add(entry.getKey());
            currentPlatformBlockData.put(entry.getKey(), entry.getValue());
        }
        for (Map.Entry<Location, BlockData> entry : nonSolidBlocks) {
            currentPlatformBlocks.add(entry.getKey());
            currentPlatformBlockData.put(entry.getKey(), entry.getValue());
        }

        if (currentPlatformBlocks.isEmpty()) {
            player.sendMessage(plugin.getLanguageManager().get("ascend.platform-unavailable"));
            return false;
        }

        int highestSolidY = Integer.MIN_VALUE;
        for (Location loc : currentPlatformBlocks) {
            BlockData data = currentPlatformBlockData.get(loc);
            if (data != null && data.getMaterial().isSolid() && loc.getBlockY() > highestSolidY) {
                highestSolidY = loc.getBlockY();
            }
        }
        if (highestSolidY == Integer.MIN_VALUE) {
            for (Location loc : currentPlatformBlocks) {
                if (loc.getBlockY() > highestSolidY) {
                    highestSolidY = loc.getBlockY();
                }
            }
        }

        this.ascender = player;
        this.ascendStartTime = System.currentTimeMillis();
        this.ascendStepCount = 0;
        this.ascenderOriginalWalkSpeed = player.getWalkSpeed();
        this.ascenderOriginalFlySpeed = player.getFlySpeed();

        Location playerLoc = player.getLocation();
        double platformSurfaceY = highestSolidY + 1.0;
        ascenderHeightOffset = playerLoc.getY() - platformSurfaceY;
        if (ascenderHeightOffset < 0) ascenderHeightOffset = 0;

        Location ascenderStartPos = new Location(world, playerLoc.getX(), platformSurfaceY + 1, playerLoc.getZ(), playerLoc.getYaw(), playerLoc.getPitch());
        player.teleport(ascenderStartPos);

        player.sendMessage(plugin.getLanguageManager().get("ascend.message.fake"));
        player.sendMessage(plugin.getLanguageManager().get("ascend.message.laugh"));
        player.addPotionEffect(new PotionEffect(PotionEffectType.CONFUSION, 60, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_DIGGING, 60, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 60, 0));

        double targetMax = ascenderHealth * 2.0;
        double startMax = 20.0;
        player.setMaxHealth(startMax);
        player.setHealth(startMax);

        healthDamageTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (ascender == null || !ascender.isOnline() || ascender.isDead()) {
                    cancel();
                    return;
                }
                double currentHealth = ascender.getHealth();
                double currentMax = ascender.getMaxHealth();
                if (currentMax <= targetMax) {
                    ascender.sendMessage(plugin.getLanguageManager().get("ascend.message.final"));
                    cancel();
                    return;
                }
                double decrease = ascendHealthDamageAmount * 2.0;
                double newMax = Math.max(targetMax, currentMax - decrease);
                double newHealth = Math.max(targetMax, currentHealth - decrease);
                ascender.setMaxHealth(newMax);
                ascender.setHealth(newHealth);
            }
        }.runTaskTimer(plugin, 0L, ascendHealthDamageInterval);

        player.setGlowing(true);
        player.setWalkSpeed(0f);
        player.setAllowFlight(true);
        player.setFlySpeed(0f);
        player.setFlying(true);

        portalParticleTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (ascender == null || currentPlatformBlocks.isEmpty()) {
                    cancel();
                    return;
                }
                for (Location loc : currentPlatformBlocks) {
                    World w = loc.getWorld();
                    if (w != null) {
                        w.spawnParticle(Particle.PORTAL, loc.clone().add(0.5, 0.5, 0.5), 5, 0.2, 0.2, 0.2, 0.05);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 2L);

        new BukkitRunnable() {
            int ticks = 0;
            @Override
            public void run() {
                if (ascender == null || !ascender.isOnline()) {
                    cancel();
                    return;
                }
                Location center = ascender.getLocation().add(0, 1, 0);
                World world = center.getWorld();
                for (int i = 0; i < 3; i++) {
                    double angle = Math.random() * 2 * Math.PI;
                    double radius = 1.5;
                    world.spawnParticle(Particle.SPELL_MOB,
                            center.getX() + radius * Math.cos(angle),
                            center.getY() + Math.random() * 2,
                            center.getZ() + radius * Math.sin(angle),
                            0, 0.5, 0.5, 0.5, 1);
                }
                ticks++;
                if (ticks >= 40) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);

        haloTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (ascender == null || !ascender.isOnline()) {
                    cancel();
                    return;
                }
                Location head = ascender.getLocation().add(0, 2.2, 0);
                World w = head.getWorld();
                for (int i = 0; i < 12; i++) {
                    double angle = (i / 12.0) * 2 * Math.PI;
                    w.spawnParticle(Particle.END_ROD,
                            head.getX() + 1.2 * Math.cos(angle),
                            head.getY(),
                            head.getZ() + 1.2 * Math.sin(angle),
                            0, 0, 0, 0, 1);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);

        generateProtectionArea();
        startProtectionParticles();

        ascendTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (ascender == null || !ascender.isOnline() || currentPlatformBlocks.isEmpty()) {
                    cancel();
                    return;
                }
                long elapsed = System.currentTimeMillis() - ascendStartTime;
                double remaining = ascendWinTime - elapsed / 1000.0;
                if (remaining <= ascendWinTime * ascendStopPercent) return;

                {
                    List<Map.Entry<Location, BlockData>> solidBlocks = new ArrayList<>();
                    List<Map.Entry<Location, BlockData>> nonSolidBlocks = new ArrayList<>();

                    for (Location oldLoc : currentPlatformBlocks) {
                        BlockData data = currentPlatformBlockData.get(oldLoc);
                        Location newLoc = oldLoc.clone().add(0, 1, 0);
                        if (data.getMaterial().isSolid()) {
                            solidBlocks.add(new AbstractMap.SimpleEntry<>(newLoc, data));
                        } else {
                            nonSolidBlocks.add(new AbstractMap.SimpleEntry<>(newLoc, data));
                        }
                    }

                    for (Location oldLoc : currentPlatformBlocks) {
                        setBlockAndRecord(oldLoc, Material.AIR);
                    }

                    for (Map.Entry<Location, BlockData> entry : solidBlocks) {
                        setBlockAndRecord(entry.getKey(), entry.getValue());
                    }

                    for (Map.Entry<Location, BlockData> entry : nonSolidBlocks) {
                        setBlockAndRecord(entry.getKey(), entry.getValue());
                    }

                    Set<Location> newBlocks = new HashSet<>();
                    Map<Location, BlockData> newBlockData = new HashMap<>();
                    for (Map.Entry<Location, BlockData> entry : solidBlocks) {
                        newBlocks.add(entry.getKey());
                        newBlockData.put(entry.getKey(), entry.getValue());
                    }
                    for (Map.Entry<Location, BlockData> entry : nonSolidBlocks) {
                        newBlocks.add(entry.getKey());
                        newBlockData.put(entry.getKey(), entry.getValue());
                    }
                    currentPlatformBlocks.clear();
                    currentPlatformBlocks.addAll(newBlocks);
                    currentPlatformBlockData.clear();
                    currentPlatformBlockData.putAll(newBlockData);
                    ascendStepCount++;

                    if (!newBlocks.isEmpty()) {
                        double avgX = 0, avgY = 0, avgZ = 0;
                        for (Location loc : newBlocks) {
                            avgX += loc.getX();
                            avgY += loc.getY();
                            avgZ += loc.getZ();
                        }
                        avgX /= newBlocks.size();
                        avgY /= newBlocks.size();
                        avgZ /= newBlocks.size();
                        
                        int newHighestSolidY = Integer.MIN_VALUE;
                        for (Location loc : newBlocks) {
                            BlockData data = newBlockData.get(loc);
                            if (data != null && data.getMaterial().isSolid() && loc.getBlockY() > newHighestSolidY) {
                                newHighestSolidY = loc.getBlockY();
                            }
                        }
                        
                        double newPlatformSurfaceY = newHighestSolidY + 1.0;
                        double ascenderY = newPlatformSurfaceY + ascenderHeightOffset + 1.0;
                        
                        Location center = new Location(newBlocks.iterator().next().getWorld(), avgX + 0.5, ascenderY, avgZ + 0.5);
                        center.setYaw(ascender.getLocation().getYaw());
                        center.setPitch(ascender.getLocation().getPitch());
                        ascender.teleport(center);
                        ascender.setFallDistance(0);
                        ascender.setFlying(true);
                    }
                }
            }
        }.runTaskTimer(plugin, 20L, 20L);

        checkTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (ascender == null || !ascender.isOnline() || currentPlatformBlocks.isEmpty()) {
                    cancel();
                    return;
                }
                boolean onPlatform = false;
                Location playerLoc = ascender.getLocation();
                
                int highestSolidY = Integer.MIN_VALUE;
                for (Location block : currentPlatformBlocks) {
                    BlockData data = currentPlatformBlockData.get(block);
                    if (data != null && data.getMaterial().isSolid() && block.getBlockY() > highestSolidY) {
                        highestSolidY = block.getBlockY();
                    }
                }
                
                double platformSurfaceY = highestSolidY + 1.0;
                double expectedY = platformSurfaceY + ascenderHeightOffset + 1.0;
                
                for (Location block : currentPlatformBlocks) {
                    if (Math.abs(playerLoc.getX() - (block.getX() + 0.5)) < 1.5 &&
                            Math.abs(playerLoc.getY() - expectedY) < 2.0 &&
                            Math.abs(playerLoc.getZ() - (block.getZ() + 0.5)) < 1.5) {
                        onPlatform = true;
                        break;
                    }
                }
                if (!onPlatform) {
                    if (!currentPlatformBlocks.isEmpty()) {
                        double avgX = 0, avgZ = 0;
                        for (Location loc : currentPlatformBlocks) {
                            avgX += loc.getX();
                            avgZ += loc.getZ();
                        }
                        avgX /= currentPlatformBlocks.size();
                        avgZ /= currentPlatformBlocks.size();
                        
                        Location center = new Location(currentPlatformBlocks.iterator().next().getWorld(), avgX + 0.5, expectedY, avgZ + 0.5);
                        center.setYaw(ascender.getLocation().getYaw());
                        center.setPitch(ascender.getLocation().getPitch());
                        ascender.teleport(center);
                        ascender.setFlying(true);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 5L);

        winTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (ascender != null && ascender.isOnline()) {
                    TeamManager.TeamColor winner = teamManager.getPlayerTeam(ascender);
                    if (winner != null) {
                        Bukkit.broadcastMessage(plugin.getLanguageManager().get("ascend.win", winner.chatColor + winner.name()));
                        scheduleAscendPlatformDisappear();
                    }
                }
            }
        }.runTaskLater(plugin, ascendWinTime * 20L);

        scheduleTrapPlatformDisappearAreaMode();

        plugin.getLogger().info(plugin.getLanguageManager().get("log.ascender.become", player.getName()));
        return true;
    }

    private void scheduleAscendPlatformDisappear() {
        new BukkitRunnable() {
            @Override
            public void run() {
                if (currentPhase == GamePhase.LOBBY) return;
                
                new BukkitRunnable() {
                    int particleTicks = 0;
                    @Override
                    public void run() {
                        if (currentPhase == GamePhase.LOBBY) {
                            cancel();
                            return;
                        }
                        for (Location loc : currentPlatformBlocks) {
                            World w = loc.getWorld();
                            if (w != null) {
                                w.spawnParticle(Particle.EXPLOSION_NORMAL,
                                        loc.getX() + 0.5, loc.getY() + 0.5, loc.getZ() + 0.5,
                                        1, 0.3, 0.3, 0.3, 0);
                            }
                        }
                        if (++particleTicks >= 60) cancel();
                    }
                }.runTaskTimer(plugin, 0L, 1L);
                
                new BukkitRunnable() {
                    @Override
                    public void run() {
                        if (currentPhase == GamePhase.LOBBY) return;
                        for (Location loc : currentPlatformBlocks) {
                            if (loc.getWorld() != null) {
                                Block block = loc.getBlock();
                                block.setType(Material.AIR, false);
                            }
                        }
                        currentPlatformBlocks.clear();
                        currentPlatformBlockData.clear();
                        plugin.getLogger().info(plugin.getLanguageManager().get("log.platform.ascend-disappeared"));
                        resetGame();
                    }
                }.runTaskLater(plugin, 60L);
            }
        }.runTaskLater(plugin, ascendPlatformDisappearTime * 20L);
    }

    private void clearTrapPlatformsForAscender() {
        if (ascendingPlatformIndex < 0) return;
        for (int i = 0; i < 6; i++) {
            if (i == ascendingPlatformIndex) continue;
            for (Location loc : platformOriginalBlocksByIndex.get(i).keySet()) {
                if (loc.getWorld() != null) {
                    Block block = loc.getBlock();
                    block.setType(Material.AIR, false);
                }
            }
        }
        plugin.getLogger().info("Cleared trap platforms after ascender started");
    }

    public Player getAscender() {
        return ascender;
    }

    private void scheduleTrapPlatformDisappearAreaMode() {
        if (ascendingPlatformIndex < 0) return;
        if (trapDisappearTask != null) trapDisappearTask.cancel();
        int delayTicks = (trapPlatformDisappearTime - 3) * 20;
        if (delayTicks < 0) delayTicks = 0;
        trapDisappearTask = new BukkitRunnable() {
            @Override
            public void run() {
                trapDisappearTask = null;
                if (ascender == null || currentPhase != GamePhase.NIGHT) return;
                new BukkitRunnable() {
                    int particleTicks = 0;
                    @Override
                    public void run() {
                        if (ascender == null || currentPhase != GamePhase.NIGHT) {
                            cancel();
                            return;
                        }
                        for (int i = 0; i < 6; i++) {
                            if (i == ascendingPlatformIndex) continue;
                            Map<Location, BlockData> perPlatform = platformOriginalBlocksByIndex.get(i);
                            World world = null;
                            for (Map.Entry<Location, BlockData> entry : perPlatform.entrySet()) {
                                Location loc = entry.getKey();
                                if (loc.getWorld() == null) continue;
                                if (world == null) world = loc.getWorld();
                                Block block = loc.getBlock();
                                if (!block.getType().isAir()) {
                                    world.spawnParticle(Particle.EXPLOSION_NORMAL,
                                            loc.getX() + 0.5, loc.getY() + 0.5, loc.getZ() + 0.5,
                                            1, 0.3, 0.3, 0.3, 0);
                                }
                            }
                        }
                        if (++particleTicks >= 60) cancel();
                    }
                }.runTaskTimer(plugin, 0L, 1L);
                new BukkitRunnable() {
                    @Override
                    public void run() {
                        if (ascender == null || currentPhase != GamePhase.NIGHT) return;
                        for (int i = 0; i < 6; i++) {
                            if (i == ascendingPlatformIndex) continue;
                            inactiveTrapPlatforms.add(i);
                            for (Map.Entry<Location, BlockData> entry : platformOriginalBlocksByIndex.get(i).entrySet()) {
                                Location loc = entry.getKey();
                                if (loc.getWorld() != null) {
                                    Block block = loc.getBlock();
                                    if (!block.getType().isAir()) {
                                        block.setType(Material.AIR, false);
                                    }
                                }
                            }
                        }
                        plugin.getLogger().info(plugin.getLanguageManager().get("log.platform.area-trap-disappeared"));
                    }
                }.runTaskLater(plugin, 60L);
            }
        }.runTaskLater(plugin, delayTicks);
    }

    private void generateProtectionArea() {
        clearProtectionArea();
        if (ascender == null || currentPlatformBlocks.isEmpty()) return;

        int platformMinY = Integer.MAX_VALUE;
        for (Location loc : currentPlatformBlocks) {
            if (loc.getBlockY() < platformMinY) platformMinY = loc.getBlockY();
        }

        double avgX = 0, avgY = 0, avgZ = 0;
        for (Location loc : currentPlatformBlocks) {
            avgX += loc.getX();
            avgY += loc.getY();
            avgZ += loc.getZ();
        }
        avgX /= currentPlatformBlocks.size();
        avgY /= currentPlatformBlocks.size();
        avgZ /= currentPlatformBlocks.size();

        Location center = new Location(currentPlatformBlocks.iterator().next().getWorld(), avgX, avgY, avgZ);
        int centerY = platformMinY - 1;
        while (centerY > 0 && center.getWorld().getBlockAt(center.getBlockX(), centerY, center.getBlockZ()).isPassable()) {
            centerY--;
        }
        if (centerY <= 0) {
            protectionCenter = null;
            return;
        }
        center.setY(centerY);
        protectionCenter = center.clone();

        int r = (int) protectionRadius;
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                if (x * x + z * z <= r * r) {
                    int groundY = platformMinY - 1;
                    while (groundY > 0 && center.getWorld().getBlockAt(center.getBlockX() + x, groundY, center.getBlockZ() + z).isPassable()) {
                        groundY--;
                    }
                    if (groundY <= 0) continue;
                    Location loc = new Location(center.getWorld(), center.getBlockX() + x, groundY, center.getBlockZ() + z);
                    boolean inPlatform = false;
                    for (Location block : currentPlatformBlocks) {
                        if (block.getBlockX() == loc.getBlockX() && block.getBlockY() == loc.getBlockY() && block.getBlockZ() == loc.getBlockZ()) {
                            inPlatform = true;
                            break;
                        }
                    }
                    if (inPlatform) continue;
                    Block b = loc.getBlock();
                    if (!b.isPassable() && b.getType() != Material.OBSIDIAN) {
                        setBlockAndRecord(loc, Material.GREEN_TERRACOTTA);
                        protectionBlocks.add(loc.clone());
                    }
                }
            }
        }
    }

    private void startProtectionParticles() {
        if (protectionParticleTask != null) {
            protectionParticleTask.cancel();
        }
        if (protectionCenter == null) return;
        protectionParticleTask = new BukkitRunnable() {
            final Particle.DustOptions green = new Particle.DustOptions(Color.fromRGB(0, 255, 0), 1.0f);
            final int points = 20;
            @Override
            public void run() {
                if (protectionCenter == null || ascender == null || currentPhase != GamePhase.NIGHT) {
                    cancel();
                    protectionParticleTask = null;
                    return;
                }
                World world = protectionCenter.getWorld();
                double radius = protectionRadius;
                double y = protectionCenter.getY() + 1.0;
                for (int i = 0; i < points; i++) {
                    double angle = 2 * Math.PI * i / points;
                    double x = protectionCenter.getX() + radius * Math.cos(angle);
                    double z = protectionCenter.getZ() + radius * Math.sin(angle);
                    world.spawnParticle(Particle.REDSTONE, x, y, z, 0, green);
                }
            }
        }.runTaskTimer(plugin, 0L, 10L);
    }

    private void clearProtectionArea() {
        for (Location loc : protectionBlocks) {
            if (originalBlocks.containsKey(loc)) {
                restoreBlock(loc);
            } else {
                Block block = loc.getBlock();
                block.setType(Material.AIR, false);
            }
        }
        protectionBlocks.clear();
        if (protectionParticleTask != null) {
            protectionParticleTask.cancel();
            protectionParticleTask = null;
        }
        protectionCenter = null;
    }

    private void clearAscender() {
        ascenderKilledByProtectionDepletion = false;
        if (ascendTask != null) {
            ascendTask.cancel();
            ascendTask = null;
        }
        if (checkTask != null) {
            checkTask.cancel();
            checkTask = null;
        }
        if (haloTask != null) {
            haloTask.cancel();
            haloTask = null;
        }
        if (portalParticleTask != null) {
            portalParticleTask.cancel();
            portalParticleTask = null;
        }
        if (winTask != null) {
            winTask.cancel();
            winTask = null;
        }
        if (healthDamageTask != null) {
            healthDamageTask.cancel();
            healthDamageTask = null;
        }
        if (trapDisappearTask != null) {
            trapDisappearTask.cancel();
            trapDisappearTask = null;
        }
        if (protectionParticleTask != null) {
            protectionParticleTask.cancel();
            protectionParticleTask = null;
        }
        if (ascender != null) {
            ascender.setGlowing(false);
            ascender.setWalkSpeed(ascenderOriginalWalkSpeed);
            ascender.setAllowFlight(false);
            ascender.setFlySpeed(ascenderOriginalFlySpeed);
            ascender.setFlying(false);
            ascender.removePotionEffect(PotionEffectType.DAMAGE_RESISTANCE);
            ascender = null;
        }
        currentPlatformBlocks.clear();
        currentPlatformBlockData.clear();
        inactiveTrapPlatforms.clear();
        ascendingPlatformIndex = -1;
    }

    public void forceDeathmatch() {
        clearAscender();
        clearProtectionArea();
        teamManager.clearTeamSpawnMarkers();
        teamManager.removeLockedTeamArmorFromAllPlayers();
        teamManager.clearAllTeamsWithoutArmorChanges();
        teamManager.setDeathmatchMode();
        for (int i = 0; i < 6; i++) {
            for (Map.Entry<Location, BlockData> entry : platformOriginalBlocksByIndex.get(i).entrySet()) {
                Location loc = entry.getKey();
                if (loc.getWorld() != null) {
                    Block block = loc.getBlock();
                    block.setBlockData(entry.getValue().clone(), false);
                }
            }
        }
        setPhase(GamePhase.DEATHMATCH);
        plugin.getLogger().info(plugin.getLanguageManager().get("log.deathmatch.entered"));
    }

    public void forceEnd() {
        resetGame();
        plugin.getLogger().info(plugin.getLanguageManager().get("log.game.force-end"));
    }
}

