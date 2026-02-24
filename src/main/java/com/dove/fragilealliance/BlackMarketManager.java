package com.dove.fragilealliance;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

public class BlackMarketManager implements Listener {

    private static final String NPC_TAG = "fragile_blackmarket_npc";
    private static final DateTimeFormatter BACKUP_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final FragileAlliance plugin;
    private final GameManager gameManager;
    private LivingEntity npc;
    private BukkitTask refreshTask;
    private final List<Player> traders = new ArrayList<>();
    private EntityType npcType;
    private final List<Area> areas = new ArrayList<>();

    private File itemsFile;
    private YamlConfiguration itemsConfig;
    private List<BlackMarketItem> items = new ArrayList<>();
    private int guiSize;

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
        public Location getRandomLocation() {
            if (min == null || max == null) return null;
            World world = min.getWorld();
            int minX = Math.min(min.getBlockX(), max.getBlockX());
            int minY = Math.min(min.getBlockY(), max.getBlockY());
            int minZ = Math.min(min.getBlockZ(), max.getBlockZ());
            int maxX = Math.max(min.getBlockX(), max.getBlockX());
            int maxY = Math.max(min.getBlockY(), max.getBlockY());
            int maxZ = Math.max(min.getBlockZ(), max.getBlockZ());
            Random rand = new Random();
            int x = minX + rand.nextInt(maxX - minX + 1);
            int z = minZ + rand.nextInt(maxZ - minZ + 1);
            int y = world.getHighestBlockYAt(x, z) + 1;
            return new Location(world, x + 0.5, y, z + 0.5);
        }
    }

    public BlackMarketManager(FragileAlliance plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
        loadConfig();
        loadItems();
        cleanupStaleNpcs();
        startRefreshTask();
    }

    private void loadConfig() {
        FileConfiguration config = plugin.getConfig();
        String typeName = config.getString("blackmarket-npc-type", "VILLAGER").toUpperCase();
        try {
            npcType = EntityType.valueOf(typeName);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.invalid-type", typeName));
            npcType = EntityType.VILLAGER;
        }

        areas.clear();
        if (config.contains("blackmarket-areas")) {
            List<String> areaList = config.getStringList("blackmarket-areas");
            for (String s : areaList) {
                String[] parts = s.split(";");
                if (parts.length != 2) continue;
                Location min = parseLocation(parts[0]);
                Location max = parseLocation(parts[1]);
                if (min != null && max != null) {
                    areas.add(new Area(min, max));
                }
            }
        }
        plugin.getLogger().info(plugin.getLanguageManager().get("log.blackmarket.areas-loaded", areas.size()));

        guiSize = config.getInt("blackmarket-gui-size", 9);
        if (guiSize % 9 != 0 || guiSize < 9 || guiSize > 54) {
            guiSize = 9;
        }
    }

    private void saveConfig() {
        FileConfiguration config = plugin.getConfig();
        config.set("blackmarket-npc-type", npcType.name());

        List<String> areaList = new ArrayList<>();
        for (Area area : areas) {
            areaList.add(serializeLocation(area.min) + ";" + serializeLocation(area.max));
        }
        config.set("blackmarket-areas", areaList);
        plugin.saveConfig();
    }

    private void loadItems() {
        itemsFile = new File(plugin.getDataFolder(), "blackmarket_items.yml");
        ensureItemsFileExists();

        itemsConfig = loadYamlStrict(itemsFile);
        if (itemsConfig == null || isItemsSectionEmpty(itemsConfig)) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.items-invalid-rebuilding", itemsFile.getName()));
            if (rebuildItemsFileFromTemplate()) {
                itemsConfig = loadYamlStrict(itemsFile);
            } else {
                plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.items-rebuild-failed", itemsFile.getName()));
            }
        }

        if (itemsConfig != null && migrateItemsLocalization(itemsConfig, itemsFile)) {
            itemsConfig = loadYamlStrict(itemsFile);
        }

        parseItems();
        if (items.isEmpty()) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.items-empty-rebuilding", itemsFile.getName()));
            if (!rebuildItemsFileFromTemplate()) {
                plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.items-rebuild-failed", itemsFile.getName()));
                plugin.getLogger().info(plugin.getLanguageManager().get("log.blackmarket.items-loaded", items.size()));
                return;
            }
            itemsConfig = loadYamlStrict(itemsFile);
            if (itemsConfig != null && migrateItemsLocalization(itemsConfig, itemsFile)) {
                itemsConfig = loadYamlStrict(itemsFile);
            }
            parseItems();
        }

        plugin.getLogger().info(plugin.getLanguageManager().get("log.blackmarket.items-loaded", items.size()));
    }

    private void ensureItemsFileExists() {
        if (itemsFile.exists()) {
            return;
        }
        if (!copyBundledItems(itemsFile)) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.items-rebuild-failed", itemsFile.getName()));
        }
    }

    private boolean rebuildItemsFileFromTemplate() {
        return copyBundledItems(itemsFile);
    }

    private boolean copyBundledItems(File target) {
        try (InputStream in = plugin.getResource("blackmarket_items.yml")) {
            if (in == null) {
                plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.items-template-missing"));
                return false;
            }
            File parent = target.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            Files.copy(in, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().info(plugin.getLanguageManager().get("log.blackmarket.items-template-copied", target.getName()));
            return true;
        } catch (IOException e) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.items-template-copy-failed", e.getMessage()));
            return false;
        }
    }

    private YamlConfiguration loadYamlStrict(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        try {
            String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(content);
            return yaml;
        } catch (Exception e) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.items-parse-failed", file.getName(), e.getMessage()));
            return null;
        }
    }

    private boolean isItemsSectionEmpty(YamlConfiguration yaml) {
        ConfigurationSection section = yaml.getConfigurationSection("items");
        return section == null || section.getKeys(false).isEmpty();
    }

    private void parseItems() {
        items.clear();
        if (itemsConfig == null) {
            return;
        }
        ConfigurationSection itemsSection = itemsConfig.getConfigurationSection("items");
        if (itemsSection == null) {
            return;
        }
        for (String key : itemsSection.getKeys(false)) {
            ConfigurationSection itemSection = itemsSection.getConfigurationSection(key);
            if (itemSection == null) {
                continue;
            }
            try {
                BlackMarketItem item = new BlackMarketItem(itemSection);
                items.add(item);
            } catch (Exception e) {
                plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.items-invalid-entry", key, e.getMessage()));
            }
        }
    }

    private boolean migrateItemsLocalization(YamlConfiguration yaml, File file) {
        ConfigurationSection itemsSection = yaml.getConfigurationSection("items");
        if (itemsSection == null) {
            return false;
        }

        boolean changed = false;
        for (String key : itemsSection.getKeys(false)) {
            ConfigurationSection item = itemsSection.getConfigurationSection(key);
            if (item == null) {
                continue;
            }
            if (migrateSingleItemLocalization(item)) {
                changed = true;
            }
        }

        if (!changed) {
            return false;
        }

        String backupName = backupItemsFile(file);
        try {
            Files.writeString(file.toPath(), yaml.saveToString(), StandardCharsets.UTF_8);
            if (backupName != null) {
                plugin.getLogger().info(plugin.getLanguageManager().get("log.blackmarket.items-migration-backup", backupName));
            }
            plugin.getLogger().info(plugin.getLanguageManager().get("log.blackmarket.items-migrated", file.getName()));
            return true;
        } catch (IOException e) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.items-migrate-save-failed", e.getMessage()));
            return false;
        }
    }

    private boolean migrateSingleItemLocalization(ConfigurationSection item) {
        boolean changed = false;

        String legacyName = item.getString("name");
        String nameZh = item.getString("name.zh");
        String nameEn = item.getString("name.en");

        if (isBlank(nameZh)) {
            String fallback = firstNonBlank(legacyName, nameEn);
            if (!isBlank(fallback)) {
                item.set("name.zh", fallback);
                changed = true;
            }
        }
        if (isBlank(nameEn)) {
            String fallback = firstNonBlank(legacyName, nameZh);
            if (!isBlank(fallback)) {
                item.set("name.en", fallback);
                changed = true;
            }
        }

        List<String> legacyLore = item.getStringList("lore");
        List<String> loreZh = item.getStringList("lore.zh");
        List<String> loreEn = item.getStringList("lore.en");

        if (loreZh.isEmpty()) {
            List<String> fallback = firstNonEmpty(legacyLore, loreEn);
            if (!fallback.isEmpty()) {
                item.set("lore.zh", fallback);
                changed = true;
            }
        }
        if (loreEn.isEmpty()) {
            List<String> fallback = firstNonEmpty(legacyLore, loreZh);
            if (!fallback.isEmpty()) {
                item.set("lore.en", fallback);
                changed = true;
            }
        }

        return changed;
    }

    private String backupItemsFile(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        String timestamp = BACKUP_TIMESTAMP.format(LocalDateTime.now());
        File backupFile = new File(file.getParentFile(), file.getName() + ".bak." + timestamp);
        try {
            Files.copy(file.toPath(), backupFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return backupFile.getName();
        } catch (IOException e) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.items-backup-failed", file.getName(), e.getMessage()));
            return null;
        }
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (!isBlank(value)) {
                return value;
            }
        }
        return null;
    }

    private List<String> firstNonEmpty(List<String>... lists) {
        for (List<String> list : lists) {
            if (list != null && !list.isEmpty()) {
                return list;
            }
        }
        return new ArrayList<>();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private void startRefreshTask() {
        if (refreshTask != null) {
            refreshTask.cancel();
        }
        long interval = gameManager.getBlackmarketRespawnInterval() * 20L;
        refreshTask = new BukkitRunnable() {
            @Override
            public void run() {
                plugin.getLogger().info(plugin.getLanguageManager().get("log.blackmarket.refresh", gameManager.getCurrentPhase()));
                if (gameManager.getCurrentPhase() != GamePhase.LOBBY) {
                    spawnNPC();
                } else {
                    removeNpc();
                }
            }
        }.runTaskTimer(plugin, 100L, interval);
    }

    public void refreshNPC() {
        ensureRefreshTaskRunning();
        if (gameManager.getCurrentPhase() != GamePhase.LOBBY) {
            spawnNPC();
        }
    }

    public void clearForLobby() {
        removeNpc();
        traders.clear();
    }

    private void spawnNPC() {
        if (gameManager.getCurrentPhase() == GamePhase.LOBBY) {
            plugin.getLogger().info(plugin.getLanguageManager().get("log.blackmarket.lobby-no-spawn"));
            return;
        }

        if (areas.isEmpty()) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.spawn-skipped-no-areas"));
            removeNpc();
            return;
        }

        if (npc != null && !npc.isDead()) {
            npc.remove();
        }
        cleanupStaleNpcs();

        World world = Bukkit.getWorlds().get(0);
        Area area = areas.get(new Random().nextInt(areas.size()));
        Location loc = area.getRandomLocation();
        if (loc == null) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.location-failed"));
            return;
        }
        plugin.getLogger().info(plugin.getLanguageManager().get("log.blackmarket.spawn-area", loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));

        Class<? extends Entity> entityClass = npcType.getEntityClass();
        if (entityClass == null || !LivingEntity.class.isAssignableFrom(entityClass)) {
            plugin.getLogger().warning(plugin.getLanguageManager().get("log.blackmarket.invalid-entity", npcType.name()));
            npc = world.spawn(loc, Villager.class);
        } else {
            npc = world.spawn(loc, entityClass.asSubclass(LivingEntity.class));
        }

        npc.setCustomName(plugin.getLanguageManager().get("blackmarket.npc.name"));
        npc.setCustomNameVisible(true);
        npc.setAI(false);
        npc.setInvulnerable(true);
        npc.setSilent(true);
        npc.setCollidable(false);
        npc.setPersistent(false);
        npc.addScoreboardTag(NPC_TAG);

        plugin.getLogger().info(plugin.getLanguageManager().get("log.blackmarket.npc-spawned", loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), npcType.name()));
    }

    private void ensureRefreshTaskRunning() {
        if (refreshTask == null || refreshTask.isCancelled()) {
            startRefreshTask();
        }
    }

    private void removeNpc() {
        if (npc != null && !npc.isDead()) {
            npc.remove();
        }
        npc = null;
    }

    private void cleanupStaleNpcs() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (!(entity instanceof LivingEntity)) {
                    continue;
                }
                if (entity.getScoreboardTags().contains(NPC_TAG)) {
                    entity.remove();
                }
            }
        }
    }

    @EventHandler
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getRightClicked().equals(npc)) {
            event.setCancelled(true);
            Player player = event.getPlayer();
            openTradeGUI(player);
        }
    }

    private void openTradeGUI(Player player) {
        if (items.isEmpty()) {
            player.sendMessage(plugin.getLanguageManager().get("blackmarket.items-unavailable"));
            return;
        }
        Inventory inv = Bukkit.createInventory(new TradeHolder(), guiSize, plugin.getLanguageManager().get("blackmarket.gui.title"));
        String lang = plugin.getLanguageManager().getCurrentLang();

        for (BlackMarketItem item : items) {
            int slot = item.getSlot();
            if (slot >= 0 && slot < guiSize) {
                inv.setItem(slot, item.createItem(lang));
            }
        }

        player.openInventory(inv);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof TradeHolder)) return;
        event.setCancelled(true);

        Player player = (Player) event.getWhoClicked();
        int slot = event.getRawSlot();

        if (slot < 0 || slot >= guiSize) return;

        BlackMarketItem clickedItem = null;
        for (BlackMarketItem item : items) {
            if (item.getSlot() == slot) {
                clickedItem = item;
                break;
            }
        }
        if (clickedItem == null) return;

        long count = traders.stream().filter(p -> p.equals(player)).count();
        if (count >= 2) {
            player.sendMessage(plugin.getLanguageManager().get("blackmarket.trade.limit"));
            player.closeInventory();
            return;
        }

        String effect = clickedItem.getEffect();
        if ("traitor".equals(effect)) {
            TraitorManager traitorManager = gameManager.getTraitorManager();
            TeamManager teamManager = gameManager.getTeamManager();

            if (traitorManager.isTraitor(player)) {
                player.sendMessage(plugin.getLanguageManager().get("blackmarket.already-traitor"));
                return;
            }

            TeamManager.TeamColor buyerTeam = teamManager.getPlayerTeam(player);
            if (buyerTeam != null && traitorManager.hasTraitorFromOriginalTeam(buyerTeam)) {
                player.sendMessage(plugin.getLanguageManager().get("blackmarket.devil-reject"));
                return;
            }

            if (teamManager.isTeamEnabled() && buyerTeam != null) {
                int aliveTeamCount = collectAliveTeams().size();
                int aliveMembersInBuyerTeam = countAliveMembersInTeam(buyerTeam);
                if (aliveTeamCount == 2 && aliveMembersInBuyerTeam <= 1) {
                    player.sendMessage(plugin.getLanguageManager().get("blackmarket.devil-reject"));
                    return;
                }
            }
        }
        if ("protection".equals(effect) && gameManager.getProtectionBlessUsed()) {
            player.sendMessage(plugin.getLanguageManager().get("blackmarket.protection-bless-used"));
            return;
        }

        double currentHealth = player.getHealth();
        if ("traitor".equals(effect)) {
            double currentMaxHealth = player.getMaxHealth();
            double newMaxHealth = Math.max(2.0, currentMaxHealth * 0.5);
            player.setMaxHealth(newMaxHealth);
            if (currentHealth > newMaxHealth) {
                player.setHealth(newMaxHealth);
            }
        } else {
            int cost = (int) Math.ceil(currentHealth * clickedItem.getPrice() / 100.0);
            if (currentHealth - cost < 1) {
                player.sendMessage(plugin.getLanguageManager().get("blackmarket.health-insufficient"));
                return;
            }
            player.setHealth(currentHealth - cost);
        }

        traders.add(player);
        String lang = plugin.getLanguageManager().getCurrentLang();

        switch (effect) {
            case "traitor":
                player.getInventory().addItem(gameManager.getTraitorManager().createTraitorManuscript(clickedItem.createItem(lang)));
                TeamManager.TeamColor original = gameManager.getTeamManager().getPlayerTeam(player);
                if (original == null) original = TeamManager.TeamColor.RED;
                gameManager.getTraitorManager().becomeTraitor(player, original);
                player.sendMessage(plugin.getLanguageManager().get("blackmarket.become-traitor"));
                break;
            case "snowballs":
                player.getInventory().addItem(clickedItem.createItem(lang));
                player.sendMessage(plugin.getLanguageManager().get("blackmarket.get-snowballs"));
                break;
            case "protection":
                gameManager.addProtectionChance(1);
                gameManager.setProtectionBlessUsed(true);
                player.sendMessage(plugin.getLanguageManager().get("blackmarket.protection-bless"));
                break;
            case "command":
                break;
            default:
                player.sendMessage(plugin.getLanguageManager().get("blackmarket.unknown-effect"));
        }
        player.closeInventory();
    }

    private Set<TeamManager.TeamColor> collectAliveTeams() {
        Set<TeamManager.TeamColor> aliveTeams = new HashSet<>();
        TeamManager teamManager = gameManager.getTeamManager();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!isAliveSurvivalPlayer(online)) {
                continue;
            }
            TeamManager.TeamColor team = teamManager.getPlayerTeam(online);
            if (team != null) {
                aliveTeams.add(team);
            }
        }
        return aliveTeams;
    }

    private int countAliveMembersInTeam(TeamManager.TeamColor teamColor) {
        if (teamColor == null) {
            return 0;
        }
        int count = 0;
        TeamManager teamManager = gameManager.getTeamManager();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!isAliveSurvivalPlayer(online)) {
                continue;
            }
            TeamManager.TeamColor team = teamManager.getPlayerTeam(online);
            if (teamColor.equals(team)) {
                count++;
            }
        }
        return count;
    }

    private boolean isAliveSurvivalPlayer(Player player) {
        return player != null && player.isOnline() && !player.isDead() && player.getGameMode() == GameMode.SURVIVAL;
    }

    private static class TradeHolder implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    public void shutdown() {
        if (refreshTask != null) refreshTask.cancel();
        clearForLobby();
    }

    public List<Area> getAreas() {
        return areas;
    }

    public void addArea(Location min, Location max) {
        areas.add(new Area(min, max));
        saveConfig();
    }

    public void removeArea(int index) {
        if (index >= 0 && index < areas.size()) {
            areas.remove(index);
            saveConfig();
        }
    }

    public void setNpcType(EntityType type) {
        this.npcType = type;
        saveConfig();
        if (npc != null && !npc.isDead()) {
            npc.remove();
            spawnNPC();
        }
    }

    private String serializeLocation(Location loc) {
        return loc.getWorld().getName() + "," + loc.getX() + "," + loc.getY() + "," + loc.getZ();
    }

    private Location parseLocation(String s) {
        try {
            String[] parts = s.split(",");
            World w = Bukkit.getWorld(parts[0]);
            double x = Double.parseDouble(parts[1]);
            double y = Double.parseDouble(parts[2]);
            double z = Double.parseDouble(parts[3]);
            return new Location(w, x, y, z);
        } catch (Exception e) {
            return null;
        }
    }
}


