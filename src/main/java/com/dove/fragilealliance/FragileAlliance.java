package com.dove.fragilealliance;

import com.dove.fragilealliance.api.PartyService;
import com.dove.fragilealliance.api.TeamAllocationService;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class FragileAlliance extends JavaPlugin implements TabCompleter {

    private GameManager gameManager;
    private TeamManager teamManager;
    private PartyManager partyManager;
    private BlackMarketManager blackMarketManager;
    private TraitorManager traitorManager;
    private LanguageManager languageManager;
    private Location spawnLocation;
    private Location respawnLocation;
    private boolean spawnSet;
    private boolean respawnSet;

    private static final int COMMANDS_PER_PAGE = 8;

    public static class WandSelection {
        public Location pos1;
        public Location pos2;
    }
    private final Map<UUID, WandSelection> wandSelections = new HashMap<>();
    private final Map<UUID, BukkitTask> selectionParticleTasks = new HashMap<>();

    private BukkitTask platformDisplayTask;

    public WandSelection getWandSelection(Player player) {
        return wandSelections.get(player.getUniqueId());
    }

    public void setWandSelection(Player player, WandSelection sel) {
        wandSelections.put(player.getUniqueId(), sel);
    }

    public void removeWandSelection(Player player) {
        wandSelections.remove(player.getUniqueId());
        cancelSelectionParticleTask(player.getUniqueId());
    }

    public void setSelectionParticleTask(UUID uuid, BukkitTask task) {
        BukkitTask old = selectionParticleTasks.put(uuid, task);
        if (old != null) old.cancel();
    }

    public void cancelSelectionParticleTask(UUID uuid) {
        BukkitTask task = selectionParticleTasks.remove(uuid);
        if (task != null) task.cancel();
    }

    public void setPlatformDisplayTask(BukkitTask task) {
        if (platformDisplayTask != null) platformDisplayTask.cancel();
        platformDisplayTask = task;
    }

    public void cancelPlatformDisplay() {
        if (platformDisplayTask != null) {
            platformDisplayTask.cancel();
            platformDisplayTask = null;
        }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();

        languageManager = new LanguageManager(this);
        partyManager = new PartyManager();
        teamManager = new TeamManager(this);
        teamManager.setPartyManager(partyManager);
        gameManager = new GameManager(this, teamManager);
        traitorManager = new TraitorManager(this, gameManager, teamManager);
        blackMarketManager = new BlackMarketManager(this, gameManager);

        gameManager.setTraitorManager(traitorManager);

        Bukkit.getServicesManager().register(PartyService.class, partyManager, this, ServicePriority.Normal);
        Bukkit.getServicesManager().register(TeamAllocationService.class, teamManager, this, ServicePriority.Normal);

        getServer().getPluginManager().registerEvents(new GameListener(this, gameManager, teamManager), this);
        getServer().getPluginManager().registerEvents(blackMarketManager, this);
        getServer().getPluginManager().registerEvents(new SnowballListener(this), this);
        getServer().getPluginManager().registerEvents(new BlockBreakListener(this, gameManager, traitorManager), this);

        loadSpawnLocations();

        getCommand("fragile").setTabCompleter(this);
        if (getCommand("party") != null) {
            getCommand("party").setTabCompleter(this);
        }

        getLogger().info(languageManager.get("loaded"));
    }

    @Override
    public void onDisable() {
        saveSpawnLocations();
        if (gameManager != null) {
            gameManager.restoreDaylightCycleRule();
            gameManager.restoreSpawnProtectionRadius();
        }
        if (blackMarketManager != null) blackMarketManager.shutdown();
        if (partyManager != null) partyManager.clear();
        Bukkit.getServicesManager().unregisterAll(this);
        getLogger().info(languageManager.get("disabled"));
    }

    private void loadSpawnLocations() {
        if (getConfig().contains("spawn-location")) {
            spawnLocation = parseLocation(getConfig().getString("spawn-location"));
            spawnSet = true;
        } else {
            World world = Bukkit.getWorlds().get(0);
            spawnLocation = world.getSpawnLocation().clone().add(0.5, 0, 0.5);
            spawnSet = false;
        }

        if (getConfig().contains("respawn-location")) {
            respawnLocation = parseLocation(getConfig().getString("respawn-location"));
            respawnSet = true;
        } else {
            World world = Bukkit.getWorlds().get(0);
            respawnLocation = world.getSpawnLocation().clone().add(0.5, 0, 0.5);
            respawnSet = false;
        }
    }

    private void saveSpawnLocations() {
        if (spawnLocation != null) {
            getConfig().set("spawn-location", serializeLocation(spawnLocation));
        }
        if (respawnLocation != null) {
            getConfig().set("respawn-location", serializeLocation(respawnLocation));
        }
        saveConfig();
    }

    public Location getSpawnLocation() {
        return spawnLocation.clone();
    }

    public void setSpawnLocation(Location loc) {
        this.spawnLocation = loc.clone();
        this.spawnSet = true;
        saveSpawnLocations();
    }

    public boolean isSpawnSet() {
        return spawnSet;
    }

    public Location getRespawnLocation() {
        return respawnLocation.clone();
    }

    public void setRespawnLocation(Location loc) {
        this.respawnLocation = loc.clone();
        this.respawnSet = true;
        saveSpawnLocations();
    }

    public boolean isRespawnSet() {
        return respawnSet;
    }

    private String serializeLocation(Location loc) {
        return loc.getWorld().getName() + "," + loc.getX() + "," + loc.getY() + "," + loc.getZ() + "," + loc.getYaw() + "," + loc.getPitch();
    }

    private Location parseLocation(String s) {
        try {
            String[] parts = s.split(",");
            World w = Bukkit.getWorld(parts[0]);
            double x = Double.parseDouble(parts[1]);
            double y = Double.parseDouble(parts[2]);
            double z = Double.parseDouble(parts[3]);
            float yaw = parts.length > 4 ? Float.parseFloat(parts[4]) : 0;
            float pitch = parts.length > 5 ? Float.parseFloat(parts[5]) : 0;
            return new Location(w, x, y, z, yaw, pitch);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("testalliance")) {
            sender.sendMessage(languageManager.get("plugin.test.ok"));
            return true;
        } else if (command.getName().equalsIgnoreCase("hub")) {
            if (!(sender instanceof Player)) {
                sender.sendMessage(languageManager.get("command.hub.player-only"));
                return true;
            }

            Player player = (Player) sender;
            boolean inLobby = gameManager.getCurrentPhase() == GamePhase.LOBBY;
            boolean spectatorOutsideLobby = !inLobby && player.getGameMode() == GameMode.SPECTATOR;
            if (!inLobby && !spectatorOutsideLobby) {
                player.sendMessage(languageManager.get("command.hub.denied"));
                return true;
            }

            Location target = getRespawnLocation();
            if (target == null || target.getWorld() == null) {
                player.sendMessage(languageManager.get("command.error.no-respawn-set"));
                return true;
            }

            player.teleport(target);
            player.setFallDistance(0);
            if (player.getGameMode() == GameMode.SPECTATOR) {
                player.setAllowFlight(true);
                player.setFlying(true);
            }
            player.sendMessage(languageManager.get("command.hub.success"));
            return true;
        } else if (command.getName().equalsIgnoreCase("party")) {
            if (!(sender instanceof Player)) {
                sender.sendMessage(languageManager.get("command.hub.player-only"));
                return true;
            }

            Player player = (Player) sender;
            UUID playerId = player.getUniqueId();

            if (args.length == 0) {
                player.sendMessage(languageManager.get("command.party.usage"));
                return true;
            }

            if (args[0].equalsIgnoreCase("add")) {
                if (args.length < 2) {
                    player.sendMessage(languageManager.get("command.party.usage"));
                    return true;
                }
                if (partyManager.getPartyName(playerId) != null) {
                    player.sendMessage(languageManager.get("party.error.already-in-party"));
                    return true;
                }

                String targetParty = args[1];
                PartyManager.Party targetPartyInfo = partyManager.getParty(targetParty);
                if (targetPartyInfo == null) {
                    player.sendMessage(languageManager.get("party.add.not-found"));
                    return true;
                }
                String targetPartyName = targetPartyInfo.getName();
                if (partyManager.getPartyMembers(targetPartyName).size() >= 4) {
                    player.sendMessage(languageManager.get("party.add.full"));
                    return true;
                }
                if (!partyManager.joinParty(playerId, targetPartyName)) {
                    player.sendMessage(languageManager.get("party.add.not-found"));
                    return true;
                }
                player.sendMessage(languageManager.get("party.add.success", targetPartyName));
                for (UUID memberId : partyManager.getPartyMembers(targetPartyName)) {
                    if (memberId.equals(playerId)) {
                        continue;
                    }
                    Player member = Bukkit.getPlayer(memberId);
                    if (member != null && member.isOnline()) {
                        member.sendMessage(languageManager.get("party.notify.member-joined", player.getName()));
                    }
                }
                return true;
            }

            if (args[0].equalsIgnoreCase("kick")) {
                if (args.length < 2) {
                    player.sendMessage(languageManager.get("command.party.usage"));
                    return true;
                }
                String partyName = partyManager.getPartyName(playerId);
                if (partyName == null) {
                    player.sendMessage(languageManager.get("party.error.not-in-party"));
                    return true;
                }
                UUID owner = partyManager.getPartyOwner(partyName);
                if (owner == null || !owner.equals(playerId)) {
                    player.sendMessage(languageManager.get("party.error.not-owner"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    player.sendMessage(languageManager.get("party.error.player-not-found"));
                    return true;
                }
                if (target.getUniqueId().equals(playerId)) {
                    player.sendMessage(languageManager.get("party.error.cannot-kick-self"));
                    return true;
                }
                if (!partyManager.getPartyMembers(partyName).contains(target.getUniqueId())) {
                    player.sendMessage(languageManager.get("party.error.target-not-in-party"));
                    return true;
                }
                if (!partyManager.kickMember(playerId, target.getUniqueId())) {
                    player.sendMessage(languageManager.get("party.error.target-not-in-party"));
                    return true;
                }
                player.sendMessage(languageManager.get("party.kick.success", target.getName()));
                target.sendMessage(languageManager.get("party.kick.target", player.getName()));
                for (UUID memberId : partyManager.getPartyMembers(partyName)) {
                    if (memberId.equals(playerId)) {
                        continue;
                    }
                    Player member = Bukkit.getPlayer(memberId);
                    if (member != null && member.isOnline()) {
                        member.sendMessage(languageManager.get("party.notify.member-left", target.getName()));
                    }
                }
                return true;
            }

            if (args[0].equalsIgnoreCase("owner")) {
                if (args.length < 2) {
                    player.sendMessage(languageManager.get("command.party.usage"));
                    return true;
                }
                String partyName = partyManager.getPartyName(playerId);
                if (partyName == null) {
                    player.sendMessage(languageManager.get("party.error.not-in-party"));
                    return true;
                }
                UUID owner = partyManager.getPartyOwner(partyName);
                if (owner == null || !owner.equals(playerId)) {
                    player.sendMessage(languageManager.get("party.error.not-owner"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    player.sendMessage(languageManager.get("party.error.player-not-found"));
                    return true;
                }
                if (target.getUniqueId().equals(playerId)) {
                    player.sendMessage(languageManager.get("party.error.cannot-transfer-self"));
                    return true;
                }
                if (!partyManager.getPartyMembers(partyName).contains(target.getUniqueId())) {
                    player.sendMessage(languageManager.get("party.error.target-not-in-party"));
                    return true;
                }
                if (!partyManager.transferOwner(playerId, target.getUniqueId())) {
                    player.sendMessage(languageManager.get("party.error.target-not-in-party"));
                    return true;
                }
                player.sendMessage(languageManager.get("party.owner.success", target.getName()));
                target.sendMessage(languageManager.get("party.owner.received", player.getName()));
                return true;
            }

            String newPartyName = args[0];
            if (partyManager.getPartyName(playerId) != null) {
                player.sendMessage(languageManager.get("party.error.already-in-party"));
                return true;
            }
            if (partyManager.getParty(newPartyName) != null) {
                player.sendMessage(languageManager.get("party.create.exists"));
                return true;
            }
            if (!partyManager.createParty(playerId, newPartyName)) {
                player.sendMessage(languageManager.get("party.create.exists"));
                return true;
            }
            player.sendMessage(languageManager.get("party.create.success", newPartyName));
            return true;
        } else if (command.getName().equalsIgnoreCase("fragile")) {
            if (!sender.hasPermission("fragile.admin")) {
                sender.sendMessage(languageManager.get("command.no-permission"));
                return true;
            }

            if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
                int page = 1;
                if (args.length >= 2) {
                    try {
                        page = Integer.parseInt(args[1]);
                        if (page < 1) page = 1;
                    } catch (NumberFormatException e) {
                        sender.sendMessage(languageManager.get("command.error.invalid-number"));
                        return true;
                    }
                }
                sendHelp(sender, page);
                return true;
            }

            if (args[0].equalsIgnoreCase("language")) {
                if (args.length < 2) {
                    sender.sendMessage(languageManager.get("command.language.current", languageManager.getCurrentLang()));
                    return true;
                }
                String lang = args[1].toLowerCase();
                if (!lang.equals("zh") && !lang.equals("en")) {
                    sender.sendMessage(languageManager.get("command.error.invalid-language"));
                    return true;
                }
                languageManager.setLanguage(lang);
                sender.sendMessage(languageManager.get("command.language.set", lang));
                return true;
            }

            if (args[0].equalsIgnoreCase("reloadlang")) {
                languageManager.reload();
                sender.sendMessage(languageManager.get("command.reloadlang.success"));
                return true;
            }

            if (args[0].equalsIgnoreCase("start")) {
                boolean started = gameManager.startGame();
                if (started) {
                    sender.sendMessage(languageManager.get("command.start.success"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("wand")) {
                if (args.length >= 2 && args[1].equalsIgnoreCase("clear")) {
                    if (!(sender instanceof Player)) {
                        sender.sendMessage(languageManager.get("command.error.only-player"));
                        return true;
                    }
                    Player p = (Player) sender;
                    removeWandSelection(p);
                    p.sendMessage(languageManager.get("command.wand.clear"));
                    return true;
                }
                if (!(sender instanceof Player)) {
                    sender.sendMessage(languageManager.get("command.error.only-player"));
                    return true;
                }
                Player p = (Player) sender;
                p.getInventory().addItem(new ItemStack(Material.IRON_HOE));
                removeWandSelection(p);
                p.sendMessage(languageManager.get("command.wand.got"));
                return true;
            } else if (args[0].equalsIgnoreCase("showplatforms")) {
                gameManager.showPlatformAreasWithParticles();
                sender.sendMessage(languageManager.get("command.showplatforms"));
                return true;
            } else if (args[0].equalsIgnoreCase("showblackmarket")) {
                if (blackMarketManager.getAreas().isEmpty()) {
                    sender.sendMessage(languageManager.get("command.error.no-blackmarket-areas"));
                } else {
                    gameManager.showBlackMarketAreas(blackMarketManager.getAreas());
                    sender.sendMessage(languageManager.get("command.showblackmarket"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("showteamspawns")) {
                gameManager.showTeamSpawnAreas();
                sender.sendMessage(languageManager.get("command.showteamspawns"));
                return true;
            } else if (args[0].equalsIgnoreCase("showprotectarea")) {
                if (gameManager.getProtectAreaMin() == null || gameManager.getProtectAreaMax() == null) {
                    sender.sendMessage(languageManager.get("command.error.no-protect-area"));
                    return true;
                }
                gameManager.showProtectAreaWithParticles();
                sender.sendMessage(languageManager.get("command.showprotectarea"));
                return true;
            } else if (args[0].equalsIgnoreCase("hidedisplays")) {
                gameManager.hidePlatformDisplay();
                gameManager.hideBlackMarketDisplay();
                gameManager.hideTeamSpawnDisplay();
                gameManager.hideProtectAreaDisplay();
                sender.sendMessage(languageManager.get("command.hidedisplays"));
                return true;
            } else if (args[0].equalsIgnoreCase("hideplatforms")) {
                gameManager.hidePlatformDisplay();
                sender.sendMessage(languageManager.get("command.hidedisplays"));
                return true;
            } else if (args[0].equalsIgnoreCase("forcedm")) {
                gameManager.forceDeathmatch();
                sender.sendMessage(languageManager.get("command.forcedm"));
                return true;
            } else if (args[0].equalsIgnoreCase("forceend")) {
                gameManager.forceEnd();
                sender.sendMessage(languageManager.get("command.forceend"));
                return true;
            } else if (args[0].equalsIgnoreCase("setduration")) {
                if (args.length != 3) {
                    sender.sendMessage(languageManager.get("command.error.invalid-phase"));
                    return true;
                }
                String phase = args[1].toLowerCase();
                int seconds;
                try {
                    seconds = Integer.parseInt(args[2]);
                    if (seconds <= 0) {
                        sender.sendMessage(languageManager.get("command.error.positive-number"));
                        return true;
                    }
                } catch (NumberFormatException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                    return true;
                }
                switch (phase) {
                    case "day":
                        gameManager.setDayDuration(seconds);
                        sender.sendMessage(languageManager.get("command.setduration.success", languageManager.get("status.day"), seconds));
                        break;
                    case "dusk":
                        gameManager.setDuskDuration(seconds);
                        sender.sendMessage(languageManager.get("command.setduration.success", languageManager.get("status.dusk"), seconds));
                        break;
                    case "night":
                        gameManager.setNightDuration(seconds);
                        sender.sendMessage(languageManager.get("command.setduration.success", languageManager.get("status.night"), seconds));
                        break;
                    default:
                        sender.sendMessage(languageManager.get("command.error.invalid-phase"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("setweather")) {
                if (args.length != 3) {
                    sender.sendMessage(languageManager.get("command.error.invalid-weather"));
                    return true;
                }
                String phase = args[1].toLowerCase();
                String weather = args[2].toLowerCase();
                if (!weather.equals("sun") && !weather.equals("rain") && !weather.equals("thunder")) {
                    sender.sendMessage(languageManager.get("command.error.invalid-weather"));
                    return true;
                }
                gameManager.setPhaseWeather(phase, weather);
                sender.sendMessage(languageManager.get("command.setweather.success", phase, weather));
                return true;
            } else if (args[0].equalsIgnoreCase("setprotectradius")) {
                if (args.length != 2) {
                    sender.sendMessage(languageManager.get("command.error.radius-positive"));
                    return true;
                }
                try {
                    double radius = Double.parseDouble(args[1]);
                    if (radius <= 0) {
                        sender.sendMessage(languageManager.get("command.error.radius-positive"));
                        return true;
                    }
                    gameManager.setProtectionRadius(radius);
                    sender.sendMessage(languageManager.get("command.setprotectradius.success", radius));
                } catch (NumberFormatException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("setteamspawnradius")) {
                if (args.length != 2) {
                    sender.sendMessage(languageManager.get("command.error.radius-positive"));
                    return true;
                }
                try {
                    int radius = Integer.parseInt(args[1]);
                    if (radius <= 0) {
                        sender.sendMessage(languageManager.get("command.error.radius-positive"));
                        return true;
                    }
                    teamManager.setTeamSpawnRadius(radius);
                    sender.sendMessage(languageManager.get("command.setteamspawnradius.success", radius));
                } catch (NumberFormatException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("setascendtime")) {
                if (args.length != 2) {
                    sender.sendMessage(languageManager.get("command.error.positive-number"));
                    return true;
                }
                try {
                    int seconds = Integer.parseInt(args[1]);
                    if (seconds <= 0) {
                        sender.sendMessage(languageManager.get("command.error.positive-number"));
                        return true;
                    }
                    gameManager.setAscendWinTime(seconds);
                    sender.sendMessage(languageManager.get("command.setascendtime.success", seconds));
                } catch (NumberFormatException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("settrapdisappear")) {
                if (args.length != 2) {
                    sender.sendMessage(languageManager.get("command.error.positive-number"));
                    return true;
                }
                try {
                    int seconds = Integer.parseInt(args[1]);
                    if (seconds < 0) {
                        sender.sendMessage(languageManager.get("command.error.positive-number"));
                        return true;
                    }
                    gameManager.setTrapPlatformDisappearTime(seconds);
                    sender.sendMessage(languageManager.get("command.settrapdisappear.success", seconds));
                } catch (NumberFormatException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("setascenddisappear")) {
                if (args.length != 2) {
                    sender.sendMessage(languageManager.get("command.error.positive-number"));
                    return true;
                }
                try {
                    int seconds = Integer.parseInt(args[1]);
                    if (seconds < 0) {
                        sender.sendMessage(languageManager.get("command.error.positive-number"));
                        return true;
                    }
                    gameManager.setAscendPlatformDisappearTime(seconds);
                    sender.sendMessage(languageManager.get("command.setascenddisappear.success", seconds));
                } catch (NumberFormatException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("setdamageinterval")) {
                if (args.length != 2) {
                    sender.sendMessage(languageManager.get("command.error.positive-number"));
                    return true;
                }
                try {
                    int ticks = Integer.parseInt(args[1]);
                    if (ticks <= 0) {
                        sender.sendMessage(languageManager.get("command.error.positive-number"));
                        return true;
                    }
                    gameManager.setAscendHealthDamageInterval(ticks);
                    sender.sendMessage(languageManager.get("command.setdamageinterval.success", ticks));
                } catch (NumberFormatException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("setdamageamount")) {
                if (args.length != 2) {
                    sender.sendMessage(languageManager.get("command.error.positive-number"));
                    return true;
                }
                try {
                    double hearts = Double.parseDouble(args[1]);
                    if (hearts < 0) {
                        sender.sendMessage(languageManager.get("command.error.positive-number"));
                        return true;
                    }
                    gameManager.setAscendHealthDamageAmount(hearts);
                    sender.sendMessage(languageManager.get("command.setdamageamount.success", hearts));
                } catch (NumberFormatException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("settriggermode")) {
                if (args.length == 1) {
                    boolean current = gameManager.isTriggerModeEnabled();
                    sender.sendMessage(languageManager.get("command.settriggermode.current", current ? languageManager.get("status.enabled") : languageManager.get("status.disabled")));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(languageManager.get("command.error.trigger-mode-required"));
                    return true;
                }
                boolean enabled = args[1].equalsIgnoreCase("on");
                gameManager.setTriggerModeEnabled(enabled);
                sender.sendMessage(languageManager.get("command.settriggermode.set", enabled ? languageManager.get("status.enabled") : languageManager.get("status.disabled")));
                return true;
            } else if (args[0].equalsIgnoreCase("setplatformarea")) {
                if (args.length < 2) {
                    sender.sendMessage(languageManager.get("command.error.index-out-of-range", 0, 5));
                    return true;
                }
                int index;
                try {
                    index = Integer.parseInt(args[1]);
                    if (index < 0 || index > 5) {
                        sender.sendMessage(languageManager.get("command.error.index-out-of-range", 0, 5));
                        return true;
                    }
                } catch (NumberFormatException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                    return true;
                }
                if (args.length >= 3 && args[2].equalsIgnoreCase("save")) {
                    if (gameManager.isPlatformAreaSet(index)) {
                        sender.sendMessage(languageManager.get("command.error.platform-area-exists", index));
                        return true;
                    }
                    if (!(sender instanceof Player)) {
                        sender.sendMessage(languageManager.get("command.error.only-player"));
                        return true;
                    }
                    Player p = (Player) sender;
                    WandSelection sel = getWandSelection(p);
                    if (sel == null || sel.pos1 == null || sel.pos2 == null) {
                        p.sendMessage(languageManager.get("command.error.wand-selection"));
                        return true;
                    }
                    Location min = new Location(sel.pos1.getWorld(),
                            Math.min(sel.pos1.getBlockX(), sel.pos2.getBlockX()),
                            Math.min(sel.pos1.getBlockY(), sel.pos2.getBlockY()),
                            Math.min(sel.pos1.getBlockZ(), sel.pos2.getBlockZ()));
                    Location max = new Location(sel.pos1.getWorld(),
                            Math.max(sel.pos1.getBlockX(), sel.pos2.getBlockX()),
                            Math.max(sel.pos1.getBlockY(), sel.pos2.getBlockY()),
                            Math.max(sel.pos1.getBlockZ(), sel.pos2.getBlockZ()));
                    GameManager.PlatformAreaSaveResult saveResult = gameManager.savePlatformArea(index, min, max);
                    if (saveResult == GameManager.PlatformAreaSaveResult.NO_CORE_BLOCKS) {
                        p.sendMessage(languageManager.get("command.error.platform-area-no-core"));
                        return true;
                    }
                    if (saveResult != GameManager.PlatformAreaSaveResult.SUCCESS) {
                        p.sendMessage(languageManager.get("command.error.platform-area-save-failed"));
                        return true;
                    }
                    removeWandSelection(p);
                    p.sendMessage(languageManager.get("command.setplatformarea.success", index));
                    return true;
                } else {
                    sender.sendMessage(languageManager.get("command.setplatformarea.save"));
                    return true;
                }
            } else if (args[0].equalsIgnoreCase("settriggerarea")) {
                if (!gameManager.isTriggerModeEnabled()) {
                    sender.sendMessage(languageManager.get("command.error.trigger-mode-required"));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(languageManager.get("command.error.index-out-of-range", 0, 5));
                    return true;
                }
                int index;
                try {
                    index = Integer.parseInt(args[1]);
                    if (index < 0 || index > 5) {
                        sender.sendMessage(languageManager.get("command.error.index-out-of-range", 0, 5));
                        return true;
                    }
                } catch (NumberFormatException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                    return true;
                }
                if (args.length >= 3 && args[2].equalsIgnoreCase("save")) {
                    if (gameManager.isTriggerAreaSet(index)) {
                        sender.sendMessage(languageManager.get("command.error.trigger-area-exists", index));
                        return true;
                    }
                    if (!(sender instanceof Player)) {
                        sender.sendMessage(languageManager.get("command.error.only-player"));
                        return true;
                    }
                    Player p = (Player) sender;
                    WandSelection sel = getWandSelection(p);
                    if (sel == null || sel.pos1 == null || sel.pos2 == null) {
                        p.sendMessage(languageManager.get("command.error.wand-selection"));
                        return true;
                    }
                    Location min = new Location(sel.pos1.getWorld(),
                            Math.min(sel.pos1.getBlockX(), sel.pos2.getBlockX()),
                            Math.min(sel.pos1.getBlockY(), sel.pos2.getBlockY()),
                            Math.min(sel.pos1.getBlockZ(), sel.pos2.getBlockZ()));
                    Location max = new Location(sel.pos1.getWorld(),
                            Math.max(sel.pos1.getBlockX(), sel.pos2.getBlockX()),
                            Math.max(sel.pos1.getBlockY(), sel.pos2.getBlockY()),
                            Math.max(sel.pos1.getBlockZ(), sel.pos2.getBlockZ()));
                    gameManager.saveTriggerArea(index, min, max);
                    removeWandSelection(p);
                    p.sendMessage(languageManager.get("command.settriggerarea.success", index));
                    return true;
                } else {
                    sender.sendMessage(languageManager.get("command.settriggerarea.save"));
                    return true;
                }
            } else if (args[0].equalsIgnoreCase("removeplatformarea")) {
                if (args.length < 2) {
                    sender.sendMessage(languageManager.get("command.error.index-out-of-range", 0, 5));
                    return true;
                }
                try {
                    int index = Integer.parseInt(args[1]);
                    if (index < 0 || index > 5) {
                        sender.sendMessage(languageManager.get("command.error.index-out-of-range", 0, 5));
                        return true;
                    }
                    gameManager.removePlatformArea(index);
                    sender.sendMessage(languageManager.get("command.removeplatformarea.success", index));
                } catch (NumberFormatException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("removetriggerarea")) {
                if (args.length < 2) {
                    sender.sendMessage(languageManager.get("command.error.index-out-of-range", 0, 5));
                    return true;
                }
                try {
                    int index = Integer.parseInt(args[1]);
                    if (index < 0 || index > 5) {
                        sender.sendMessage(languageManager.get("command.error.index-out-of-range", 0, 5));
                        return true;
                    }
                    gameManager.removeTriggerArea(index);
                    sender.sendMessage(languageManager.get("command.removetriggerarea.success", index));
                } catch (NumberFormatException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("removeprotectarea")) {
                gameManager.removeProtectArea();
                sender.sendMessage(languageManager.get("command.removeprotectarea.success"));
                return true;
            } else if (args[0].equalsIgnoreCase("removeblackmarketarea")) {
                if (args.length < 2) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                    return true;
                }
                try {
                    int index = Integer.parseInt(args[1]);
                    blackMarketManager.removeArea(index);
                    sender.sendMessage(languageManager.get("command.removeblackmarketarea.success", index));
                } catch (NumberFormatException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-number"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("removeteamspawn")) {
                if (args.length < 2) {
                    sender.sendMessage(languageManager.get("command.error.invalid-color"));
                    return true;
                }
                try {
                    TeamManager.TeamColor color = TeamManager.TeamColor.valueOf(args[1].toUpperCase());
                    teamManager.removeTeamSpawn(color);
                    sender.sendMessage(languageManager.get("command.removeteamspawn.success", color.name()));
                } catch (IllegalArgumentException e) {
                    sender.sendMessage(languageManager.get("command.error.invalid-color"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("setkeepplatforms")) {
                if (args.length == 1) {
                    boolean current = gameManager.isKeepPlatforms();
                    sender.sendMessage(languageManager.get("command.setkeepplatforms.current", current ? languageManager.get("status.enabled") : languageManager.get("status.disabled")));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(languageManager.get("command.setkeepplatforms.set", ""));
                    return true;
                }
                boolean keep = args[1].equalsIgnoreCase("on");
                gameManager.setKeepPlatforms(keep);
                sender.sendMessage(languageManager.get("command.setkeepplatforms.set", keep ? languageManager.get("status.enabled") : languageManager.get("status.disabled")));
                return true;
            } else if (args[0].equalsIgnoreCase("setspawning")) {
                if (args.length == 1) {
                    boolean current = gameManager.isDisableNaturalSpawning();
                    sender.sendMessage(languageManager.get("command.setspawning.current", current ? languageManager.get("status.enabled") : languageManager.get("status.disabled")));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(languageManager.get("command.setspawning.set", ""));
                    return true;
                }
                boolean disable = args[1].equalsIgnoreCase("on");
                gameManager.setDisableNaturalSpawning(disable);
                sender.sendMessage(languageManager.get("command.setspawning.set", disable ? languageManager.get("status.enabled") : languageManager.get("status.disabled")));
                return true;
            } else if (args[0].equalsIgnoreCase("setprotectarea")) {
                if (args.length >= 2 && args[1].equalsIgnoreCase("save")) {
                    if (gameManager.getProtectAreaMin() != null && gameManager.getProtectAreaMax() != null) {
                        sender.sendMessage(languageManager.get("command.error.protect-area-exists"));
                        return true;
                    }
                    if (!(sender instanceof Player)) {
                        sender.sendMessage(languageManager.get("command.error.only-player"));
                        return true;
                    }
                    Player p = (Player) sender;
                    WandSelection sel = getWandSelection(p);
                    if (sel == null || sel.pos1 == null || sel.pos2 == null) {
                        p.sendMessage(languageManager.get("command.error.wand-selection"));
                        return true;
                    }
                    Location min = new Location(sel.pos1.getWorld(),
                            Math.min(sel.pos1.getBlockX(), sel.pos2.getBlockX()),
                            Math.min(sel.pos1.getBlockY(), sel.pos2.getBlockY()),
                            Math.min(sel.pos1.getBlockZ(), sel.pos2.getBlockZ()));
                    Location max = new Location(sel.pos1.getWorld(),
                            Math.max(sel.pos1.getBlockX(), sel.pos2.getBlockX()),
                            Math.max(sel.pos1.getBlockY(), sel.pos2.getBlockY()),
                            Math.max(sel.pos1.getBlockZ(), sel.pos2.getBlockZ()));
                    gameManager.saveProtectArea(min, max);
                    removeWandSelection(p);
                    p.sendMessage(languageManager.get("command.setprotectarea.success"));
                    return true;
                } else {
                    sender.sendMessage(languageManager.get("command.setprotectarea.save"));
                    return true;
                }
            } else if (args[0].equalsIgnoreCase("team")) {
                if (args.length < 2) {
                    sender.sendMessage(languageManager.get("command.team.help"));
                    return true;
                }
                if (args[1].equalsIgnoreCase("on")) {
                    if (gameManager.getCurrentPhase() == GamePhase.NIGHT) {
                        sender.sendMessage(languageManager.get("command.error.no-permission"));
                        return true;
                    }
                    teamManager.setTeamEnabled(true);
                    sender.sendMessage(languageManager.get("command.team.on"));
                } else if (args[1].equalsIgnoreCase("off")) {
                    if (gameManager.getCurrentPhase() == GamePhase.NIGHT) {
                        sender.sendMessage(languageManager.get("command.error.no-permission"));
                        return true;
                    }
                    teamManager.setTeamEnabled(false);
                    sender.sendMessage(languageManager.get("command.team.off"));
                } else if (args[1].equalsIgnoreCase("set") && args.length == 3) {
                    if (!(sender instanceof Player)) {
                        sender.sendMessage(languageManager.get("command.error.only-player"));
                        return true;
                    }
                    Player p = (Player) sender;
                    String colorStr = args[2].toUpperCase();
                    try {
                        TeamManager.TeamColor color = TeamManager.TeamColor.valueOf(colorStr);
                        teamManager.forceSetTeam(p, color);
                        sender.sendMessage(languageManager.get("command.team.set", colorStr));
                    } catch (IllegalArgumentException e) {
                        sender.sendMessage(languageManager.get("command.error.invalid-color"));
                    }
                } else if (args[1].equalsIgnoreCase("spawn") && args.length == 3) {
                    if (!(sender instanceof Player)) {
                        sender.sendMessage(languageManager.get("command.error.only-player"));
                        return true;
                    }
                    Player p = (Player) sender;
                    String colorStr = args[2].toUpperCase();
                    try {
                        TeamManager.TeamColor color = TeamManager.TeamColor.valueOf(colorStr);
                        teamManager.setTeamSpawn(color, p.getLocation());
                        sender.sendMessage(languageManager.get("command.team.spawn", colorStr));
                    } catch (IllegalArgumentException e) {
                        sender.sendMessage(languageManager.get("command.error.invalid-color"));
                    }
                } else {
                    sender.sendMessage(languageManager.get("command.team.help"));
                }
                return true;
            } else if (args[0].equalsIgnoreCase("setspawn")) {
                if (!(sender instanceof Player)) {
                    sender.sendMessage(languageManager.get("command.error.only-player"));
                    return true;
                }
                Player p = (Player) sender;
                setSpawnLocation(p.getLocation());
                sender.sendMessage(languageManager.get("command.setspawn.success"));
                return true;
            } else if (args[0].equalsIgnoreCase("setrespawn")) {
                if (!(sender instanceof Player)) {
                    sender.sendMessage(languageManager.get("command.error.only-player"));
                    return true;
                }
                Player p = (Player) sender;
                setRespawnLocation(p.getLocation());
                sender.sendMessage(languageManager.get("command.setrespawn.success"));
                return true;
            } else if (args[0].equalsIgnoreCase("blackmarket")) {
                if (args.length < 2) {
                    sender.sendMessage(languageManager.get("command.blackmarket.help"));
                    return true;
                }
                if (args[1].equalsIgnoreCase("settype")) {
                    if (args.length < 3) {
                        sender.sendMessage(languageManager.get("command.blackmarket.settype"));
                        return true;
                    }
                    String typeName = args[2].toUpperCase();
                    try {
                        EntityType type = EntityType.valueOf(typeName);
                        blackMarketManager.setNpcType(type);
                        sender.sendMessage(languageManager.get("command.blackmarket.settype", typeName));
                    } catch (IllegalArgumentException e) {
                        sender.sendMessage(languageManager.get("command.error.invalid-color"));
                    }
                    return true;
                } else if (args[1].equalsIgnoreCase("addarea")) {
                    if (!(sender instanceof Player)) {
                        sender.sendMessage(languageManager.get("command.error.only-player"));
                        return true;
                    }
                    Player p = (Player) sender;
                    WandSelection sel = getWandSelection(p);
                    if (sel == null || sel.pos1 == null || sel.pos2 == null) {
                        p.sendMessage(languageManager.get("command.error.wand-selection"));
                        return true;
                    }
                    Location min = new Location(sel.pos1.getWorld(),
                            Math.min(sel.pos1.getBlockX(), sel.pos2.getBlockX()),
                            Math.min(sel.pos1.getBlockY(), sel.pos2.getBlockY()),
                            Math.min(sel.pos1.getBlockZ(), sel.pos2.getBlockZ()));
                    Location max = new Location(sel.pos1.getWorld(),
                            Math.max(sel.pos1.getBlockX(), sel.pos2.getBlockX()),
                            Math.max(sel.pos1.getBlockY(), sel.pos2.getBlockY()),
                            Math.max(sel.pos1.getBlockZ(), sel.pos2.getBlockZ()));
                    blackMarketManager.addArea(min, max);
                    removeWandSelection(p);
                    p.sendMessage(languageManager.get("command.blackmarket.addarea", blackMarketManager.getAreas().size()));
                    return true;
                } else if (args[1].equalsIgnoreCase("removearea")) {
                    if (args.length < 3) {
                        sender.sendMessage(languageManager.get("command.blackmarket.removearea"));
                        return true;
                    }
                    try {
                        int index = Integer.parseInt(args[2]);
                        blackMarketManager.removeArea(index);
                        sender.sendMessage(languageManager.get("command.blackmarket.removearea", index));
                    } catch (NumberFormatException e) {
                        sender.sendMessage(languageManager.get("command.error.invalid-number"));
                    } catch (IndexOutOfBoundsException e) {
                        sender.sendMessage(languageManager.get("command.error.index-out-of-range", 0, blackMarketManager.getAreas().size() - 1));
                    }
                    return true;
                } else if (args[1].equalsIgnoreCase("listareas")) {
                    List<BlackMarketManager.Area> areas = blackMarketManager.getAreas();
                    if (areas.isEmpty()) {
                        sender.sendMessage(languageManager.get("command.error.no-blackmarket-areas"));
                    } else {
                        sender.sendMessage(languageManager.get("command.blackmarket.listareas.header"));
                        for (int i = 0; i < areas.size(); i++) {
                            BlackMarketManager.Area a = areas.get(i);
                            sender.sendMessage(languageManager.get("command.blackmarket.listarea.line",
                                    i, a.min.getBlockX(), a.min.getBlockY(), a.min.getBlockZ(),
                                    a.max.getBlockX(), a.max.getBlockY(), a.max.getBlockZ()));
                        }
                    }
                    return true;
                } else {
                    sender.sendMessage(languageManager.get("command.blackmarket.help"));
                    return true;
                }
            } else {
                sendHelp(sender, 1);
                return true;
            }
        }
        return false;
    }

    private void sendHelp(CommandSender sender, int page) {
        List<String> lines = new ArrayList<>();
        lines.add(languageManager.get("command.help.header", page));
        lines.add(languageManager.get("command.usage.start") + " 搂7- " + languageManager.get("command.help.start"));
        lines.add(languageManager.get("command.usage.forcedm") + " 搂7- " + languageManager.get("command.help.forcedm"));
        lines.add(languageManager.get("command.usage.forceend") + " 搂7- " + languageManager.get("command.help.forceend"));
        lines.add(languageManager.get("command.usage.setduration") + " 搂7- " + languageManager.get("command.help.setduration"));
        lines.add(languageManager.get("command.usage.setweather") + " 搂7- " + languageManager.get("command.help.setweather"));
        lines.add(languageManager.get("command.usage.setprotectradius") + " 搂7- " + languageManager.get("command.help.setprotectradius"));
        lines.add(languageManager.get("command.usage.setteamspawnradius") + " 搂7- " + languageManager.get("command.help.setteamspawnradius"));
        lines.add(languageManager.get("command.usage.setascendtime") + " 搂7- " + languageManager.get("command.help.setascendtime"));
        lines.add(languageManager.get("command.usage.settrapdisappear") + " 搂7- " + languageManager.get("command.help.settrapdisappear"));
        lines.add(languageManager.get("command.usage.setascenddisappear") + " 搂7- " + languageManager.get("command.help.setascenddisappear"));
        lines.add(languageManager.get("command.usage.setdamageinterval") + " 搂7- " + languageManager.get("command.help.setdamageinterval"));
        lines.add(languageManager.get("command.usage.setdamageamount") + " 搂7- " + languageManager.get("command.help.setdamageamount"));
        lines.add(languageManager.get("command.usage.settriggermode") + " 搂7- " + languageManager.get("command.help.settriggermode"));
        lines.add(languageManager.get("command.usage.wand") + " 搂7- " + languageManager.get("command.help.wand"));
        lines.add(languageManager.get("command.usage.showplatforms") + " 搂7- " + languageManager.get("command.help.showplatforms"));
        lines.add(languageManager.get("command.usage.showblackmarket") + " 搂7- " + languageManager.get("command.help.showblackmarket"));
        lines.add(languageManager.get("command.usage.showteamspawns") + " 搂7- " + languageManager.get("command.help.showteamspawns"));
        lines.add(languageManager.get("command.usage.showprotectarea") + " 搂7- " + languageManager.get("command.help.showprotectarea"));
        lines.add(languageManager.get("command.usage.hideplatforms") + " 搂7- " + languageManager.get("command.help.hideplatforms"));
        lines.add(languageManager.get("command.usage.hidedisplays") + " 搂7- " + languageManager.get("command.help.hidedisplays"));
        lines.add(languageManager.get("command.usage.setplatformarea") + " 搂7- " + languageManager.get("command.help.setplatformarea"));
        lines.add(languageManager.get("command.usage.settriggerarea") + " 搂7- " + languageManager.get("command.help.settriggerarea"));
        lines.add(languageManager.get("command.usage.setprotectarea") + " 搂7- " + languageManager.get("command.help.setprotectarea"));
        lines.add(languageManager.get("command.usage.removeplatformarea") + " 搂7- " + languageManager.get("command.help.removeplatformarea"));
        lines.add(languageManager.get("command.usage.removetriggerarea") + " 搂7- " + languageManager.get("command.help.removetriggerarea"));
        lines.add(languageManager.get("command.usage.removeprotectarea") + " 搂7- " + languageManager.get("command.help.removeprotectarea"));
        lines.add(languageManager.get("command.usage.removeblackmarketarea") + " 搂7- " + languageManager.get("command.help.removeblackmarketarea"));
        lines.add(languageManager.get("command.usage.removeteamspawn") + " 搂7- " + languageManager.get("command.help.removeteamspawn"));
        lines.add(languageManager.get("command.usage.setkeepplatforms") + " 搂7- " + languageManager.get("command.help.setkeepplatforms"));
        lines.add(languageManager.get("command.usage.setspawning") + " 搂7- " + languageManager.get("command.help.setspawning"));
        lines.add(languageManager.get("command.usage.blackmarket") + " 搂7- " + languageManager.get("command.help.blackmarket"));
        // Show available team color names (localized) with their chat colors in the help usage
        String teamColors = Arrays.stream(TeamManager.TeamColor.values())
            .map(tc -> tc.chatColor + languageManager.get(tc.displayName))
            .collect(Collectors.joining("搂7/"));
        String usageTeam = languageManager.get("command.usage.team").replace("<color>", teamColors);
        lines.add(usageTeam + " 搂7- " + languageManager.get("command.help.team"));
        lines.add(languageManager.get("command.usage.setspawn") + " 搂7- " + languageManager.get("command.help.setspawn"));
        lines.add(languageManager.get("command.usage.setrespawn") + " 搂7- " + languageManager.get("command.help.setrespawn"));
        lines.add(languageManager.get("command.usage.language") + " 搂7- " + languageManager.get("command.help.language"));
        lines.add(languageManager.get("command.usage.reloadlang") + " 搂7- " + languageManager.get("command.help.reloadlang"));
        lines.add(languageManager.get("command.usage.help") + " 搂7- " + languageManager.get("command.help.help"));

        int totalPages = (lines.size() - 1 + COMMANDS_PER_PAGE - 1) / COMMANDS_PER_PAGE;
        if (page < 1) page = 1;
        if (page > totalPages) page = totalPages;

        int start = (page - 1) * COMMANDS_PER_PAGE + 1;
        int end = Math.min(start + COMMANDS_PER_PAGE - 1, lines.size() - 1);

        sender.sendMessage(lines.get(0));
        for (int i = start; i <= end; i++) {
            sender.sendMessage(lines.get(i));
        }
        sender.sendMessage(languageManager.get("command.help.footer", page, totalPages));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("party")) {
            if (!(sender instanceof Player)) return new ArrayList<>();
            Player player = (Player) sender;
            if (args.length == 1) {
                List<String> opts = new ArrayList<>(Arrays.asList("add", "kick", "owner"));
                opts.addAll(partyManager.getAllParties().keySet());
                return filter(opts, args[0]);
            }
            if (args.length == 2) {
                if (args[0].equalsIgnoreCase("add")) {
                    return filter(new ArrayList<>(partyManager.getAllParties().keySet()), args[1]);
                }
                if (args[0].equalsIgnoreCase("kick") || args[0].equalsIgnoreCase("owner")) {
                    String partyName = partyManager.getPartyName(player.getUniqueId());
                    if (partyName == null) return new ArrayList<>();
                    List<String> memberNames = new ArrayList<>();
                    for (UUID member : partyManager.getPartyMembers(partyName)) {
                        Player memberPlayer = Bukkit.getPlayer(member);
                        if (memberPlayer != null && memberPlayer.isOnline()) {
                            memberNames.add(memberPlayer.getName());
                        }
                    }
                    return filter(memberNames, args[1]);
                }
            }
            return new ArrayList<>();
        }

        if (!sender.hasPermission("fragile.admin")) return new ArrayList<>();

        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            List<String> subCommands = Arrays.asList(
                    "start", "forcedm", "forceend",
                    "setduration", "setweather", "setprotectradius", "setteamspawnradius",
                    "setascendtime", "settrapdisappear", "setascenddisappear", "setdamageinterval", "setdamageamount",
                    "settriggermode", "wand",
                    "showplatforms", "showblackmarket", "showteamspawns", "showprotectarea", "hideplatforms", "hidedisplays",
                    "setplatformarea", "settriggerarea", "setprotectarea",
                    "removeplatformarea", "removetriggerarea", "removeprotectarea",
                    "removeblackmarketarea", "removeteamspawn",
                    "setkeepplatforms", "setspawning", "blackmarket", "team", "setspawn", "setrespawn", "help", "language", "reloadlang"
            );
            return filter(subCommands, args[0]);
        } else if (args.length == 2) {
            switch (args[0].toLowerCase()) {
                case "setplatformarea":
                case "settriggerarea":
                case "removeplatformarea":
                case "removetriggerarea":
                case "removeblackmarketarea":
                    return filter(Arrays.asList("0", "1", "2", "3", "4", "5"), args[1]);
                case "removeteamspawn":
                    return filter(Arrays.asList("RED", "BLUE", "GREEN", "YELLOW"), args[1]);
                case "setduration":
                case "setweather":
                    return filter(Arrays.asList("day", "dusk", "night"), args[1]);
                case "settriggermode":
                case "setkeepplatforms":
                case "setspawning":
                    return filter(Arrays.asList("on", "off"), args[1]);
                case "wand":
                    return filter(Arrays.asList("clear"), args[1]);
                case "setprotectarea":
                    return filter(Arrays.asList("save"), args[1]);
                case "blackmarket":
                    return filter(Arrays.asList("settype", "addarea", "removearea", "listareas"), args[1]);
                case "team":
                    return filter(Arrays.asList("on", "off", "set", "spawn"), args[1]);
                case "language":
                    return filter(Arrays.asList("zh", "en"), args[1]);
                default:
                    return completions;
            }
        } else if (args.length == 3) {
            switch (args[0].toLowerCase()) {
                case "setplatformarea":
                case "settriggerarea":
                case "setprotectarea":
                    return filter(Arrays.asList("save"), args[2]);
                case "setduration":
                case "setweather":
                case "setprotectradius":
                case "setteamspawnradius":
                case "setascendtime":
                case "setareamode":
                case "settriggermode":
                case "setkeepplatforms":
                case "setspawning":
                    return completions;
                case "blackmarket":
                    if (args[1].equalsIgnoreCase("settype")) {
                        return Arrays.asList("VILLAGER", "ZOMBIE", "SKELETON", "PIG", "COW", "SHEEP", "HORSE", "CREEPER");
                    }
                    return completions;
                case "team":
                    if (args[1].equalsIgnoreCase("set") || args[1].equalsIgnoreCase("spawn")) {
                        return filter(Arrays.asList("RED", "BLUE", "GREEN", "YELLOW"), args[2]);
                    }
                    return completions;
                default:
                    return completions;
            }
        }

        return completions;
    }

    private List<String> filter(List<String> list, String input) {
        if (input == null || input.isEmpty()) {
            return list;
        }
        return list.stream()
                .filter(s -> s.toLowerCase().startsWith(input.toLowerCase()))
                .collect(Collectors.toList());
    }

    public GameManager getGameManager() {
        return gameManager;
    }

    public TeamManager getTeamManager() {
        return teamManager;
    }

    public PartyManager getPartyManager() {
        return partyManager;
    }

    public PartyService getPartyService() {
        return partyManager;
    }

    public TeamAllocationService getTeamAllocationService() {
        return teamManager;
    }

    public BlackMarketManager getBlackMarketManager() {
        return blackMarketManager;
    }

    public TraitorManager getTraitorManager() {
        return traitorManager;
    }

    public LanguageManager getLanguageManager() {
        return languageManager;
    }
}

