package com.dove.fragilealliance;

import com.dove.fragilealliance.api.TeamAllocationPreview;
import com.dove.fragilealliance.api.TeamAllocationResult;
import com.dove.fragilealliance.api.TeamAllocationService;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;

public class TeamManager implements TeamAllocationService {

    private final FragileAlliance plugin;
    private boolean teamEnabled;
    private int teamSpawnRadius;
    private final Map<Player, TeamColor> playerTeam = new HashMap<>();
    private final Map<TeamColor, List<Player>> teams = new HashMap<>();
    private final Map<TeamColor, Location> teamSpawns = new HashMap<>();
    private final Map<TeamColor, List<Location>> spawnMarkers = new HashMap<>();
    private BukkitTask spawnParticleTask;
    private Scoreboard scoreboard;
    private Team defaultTeam;

    private final Map<TeamColor, Team> traitorLurkingTeams = new HashMap<>();
    private Team exposedTraitorTeam;
    private PartyManager partyManager;
    private final NamespacedKey teamArmorLockKey;
    private final NamespacedKey teamArmorColorKey;
    private String lastAssignFailureReason;

    public enum TeamColor {
        RED(ChatColor.RED, Color.RED, Material.RED_WOOL, "team.red"),
        BLUE(ChatColor.BLUE, Color.BLUE, Material.BLUE_WOOL, "team.blue"),
        GREEN(ChatColor.GREEN, Color.GREEN, Material.GREEN_WOOL, "team.green"),
        YELLOW(ChatColor.YELLOW, Color.YELLOW, Material.YELLOW_WOOL, "team.yellow");

        public final ChatColor chatColor;
        public final Color armorColor;
        public final Material woolMaterial;
        public final String displayName;

        TeamColor(ChatColor chatColor, Color armorColor, Material woolMaterial, String displayName) {
            this.chatColor = chatColor;
            this.armorColor = armorColor;
            this.woolMaterial = woolMaterial;
            this.displayName = displayName;
        }
    }

    public TeamManager(FragileAlliance plugin) {
        this.plugin = plugin;
        this.teamEnabled = plugin.getConfig().getBoolean("team-enabled", true);
        this.teamSpawnRadius = plugin.getConfig().getInt("team-spawn-radius", 1);
        this.scoreboard = Bukkit.getScoreboardManager().getNewScoreboard();
        this.teamArmorLockKey = new NamespacedKey(plugin, "team_armor_locked");
        this.teamArmorColorKey = new NamespacedKey(plugin, "team_armor_color");

        defaultTeam = scoreboard.registerNewTeam("default");
        defaultTeam.setColor(ChatColor.WHITE);
        defaultTeam.setPrefix("");

        for (TeamColor color : TeamColor.values()) {
            Team team = scoreboard.registerNewTeam(color.name());
            team.setAllowFriendlyFire(false);
            team.setCanSeeFriendlyInvisibles(true);
            team.setColor(color.chatColor);
            team.setPrefix(color.chatColor + "[" + plugin.getLanguageManager().get(color.displayName) + "] ");
        }

        for (TeamColor color : TeamColor.values()) {
            Team lurkingTeam = scoreboard.registerNewTeam("LURKING_" + color.name());
            lurkingTeam.setAllowFriendlyFire(true);
            lurkingTeam.setCanSeeFriendlyInvisibles(true);
            lurkingTeam.setColor(color.chatColor);
            lurkingTeam.setPrefix(color.chatColor + "[" + plugin.getLanguageManager().get(color.displayName) + "] ");
            traitorLurkingTeams.put(color, lurkingTeam);
        }

        exposedTraitorTeam = scoreboard.registerNewTeam("EXPOSED_TRAITOR");
        exposedTraitorTeam.setAllowFriendlyFire(true);
        exposedTraitorTeam.setCanSeeFriendlyInvisibles(true);
        exposedTraitorTeam.setColor(ChatColor.GRAY);
        exposedTraitorTeam.setPrefix(plugin.getLanguageManager().get("team.traitor.prefix"));

        loadTeamSpawnsFromConfig();
    }

    public void setTeamEnabled(boolean enabled) {
        this.teamEnabled = enabled;
        plugin.getConfig().set("team-enabled", enabled);
        plugin.saveConfig();
        if (!enabled) clearAllTeams();
    }

    public boolean isTeamEnabled() {
        return teamEnabled;
    }

    public void setTeamSpawnRadius(int radius) {
        this.teamSpawnRadius = radius;
        plugin.getConfig().set("team-spawn-radius", radius);
        plugin.saveConfig();
    }

    public int getTeamSpawnRadius() {
        return teamSpawnRadius;
    }

    public void setPartyManager(PartyManager partyManager) {
        this.partyManager = partyManager;
    }

    public String getLastAssignFailureReason() {
        return lastAssignFailureReason;
    }

    private int calculateTeamCount(int totalPlayers) {
        if (totalPlayers < 2) return 0;
        if (totalPlayers == 2) return 2;
        if (totalPlayers == 3) return 2;
        if (totalPlayers <= 8) return 2;
        if (totalPlayers <= 12) return 3;
        return 4;
    }

    private static class Group {
        final List<UUID> members;
        final boolean party;
        final String partyName;

        Group(List<UUID> members, boolean party, String partyName) {
            this.members = members;
            this.party = party;
            this.partyName = partyName;
        }

        int size() {
            return members.size();
        }
    }

    private static class AllocationWork {
        int teamCount;
        final Map<TeamColor, List<UUID>> teams = new EnumMap<>(TeamColor.class);
        final List<UUID> spectators = new ArrayList<>();
        final List<String> conflicts = new ArrayList<>();
        boolean success;
        String reason;
    }

    private boolean isBalanced(int[] sizes) {
        if (sizes.length <= 1) return true;
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int size : sizes) {
            if (size < min) min = size;
            if (size > max) max = size;
        }
        return max - min <= 1;
    }

    private boolean backtrackAssignGroups(List<Group> groups, int index, List<List<UUID>> teamMembers, int[] sizes) {
        if (index >= groups.size()) {
            return isBalanced(sizes);
        }
        Group group = groups.get(index);

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < sizes.length; i++) order.add(i);
        order.sort(Comparator.comparingInt(i -> sizes[i]));

        Set<Integer> triedSize = new HashSet<>();
        for (int teamIdx : order) {
            int currentSize = sizes[teamIdx];
            if (!triedSize.add(currentSize)) {
                continue;
            }
            if (currentSize + group.size() > 4) {
                continue;
            }

            sizes[teamIdx] += group.size();
            teamMembers.get(teamIdx).addAll(group.members);
            if (backtrackAssignGroups(groups, index + 1, teamMembers, sizes)) {
                return true;
            }
            for (int i = 0; i < group.size(); i++) {
                int last = teamMembers.get(teamIdx).size() - 1;
                teamMembers.get(teamIdx).remove(last);
            }
            sizes[teamIdx] -= group.size();
        }
        return false;
    }

    private AllocationWork tryAllocate(List<UUID> candidateOrder) {
        AllocationWork out = new AllocationWork();
        out.success = false;

        if (candidateOrder.size() < 2) {
            out.reason = plugin.getLanguageManager().get("team.min-players");
            return out;
        }

        final int MAX_PARTICIPANTS = 16;
        List<UUID> working = new ArrayList<>(candidateOrder);

        // Build party groups and solo groups.
        Set<UUID> grouped = new HashSet<>();
        List<Group> partyGroups = new ArrayList<>();
        List<Group> soloGroups = new ArrayList<>();
        for (UUID uuid : working) {
            if (grouped.contains(uuid)) continue;
            String partyName = partyManager == null ? null : partyManager.getPartyName(uuid);
            if (partyName != null) {
                Set<UUID> members = partyManager.getPartyMembers(partyName);
                List<UUID> inWorking = new ArrayList<>();
                for (UUID member : members) {
                    if (working.contains(member)) {
                        inWorking.add(member);
                    }
                }
                if (inWorking.isEmpty()) {
                    soloGroups.add(new Group(Collections.singletonList(uuid), false, null));
                    grouped.add(uuid);
                    continue;
                }
                if (inWorking.size() > 4) {
                    out.reason = plugin.getLanguageManager().get("party.assign.conflict");
                    out.conflicts.add(plugin.getLanguageManager().get("party.assign.conflict.detail", partyName, inWorking.size()));
                    return out;
                }
                partyGroups.add(new Group(inWorking, true, partyName));
                grouped.addAll(inWorking);
            } else {
                soloGroups.add(new Group(Collections.singletonList(uuid), false, null));
                grouped.add(uuid);
            }
        }

        List<UUID> demotedSolos = new ArrayList<>();
        List<Group> activePartyGroups = new ArrayList<>(partyGroups);
        List<Group> activeSoloGroups = new ArrayList<>(soloGroups);

        while (true) {
            int activeCount = 0;
            for (Group g : activePartyGroups) activeCount += g.size();
            for (Group g : activeSoloGroups) activeCount += g.size();

            while (activeCount > MAX_PARTICIPANTS) {
                if (activeSoloGroups.isEmpty()) {
                    out.reason = plugin.getLanguageManager().get("party.assign.conflict");
                    out.conflicts.add(plugin.getLanguageManager().get("party.assign.conflict.detail", "party-only", activeCount));
                    return out;
                }
                Group demoted = activeSoloGroups.remove(activeSoloGroups.size() - 1);
                demotedSolos.addAll(demoted.members);
                activeCount -= demoted.size();
            }

            if (activeCount < 2) {
                out.reason = plugin.getLanguageManager().get("team.min-players");
                return out;
            }

            int teamCount = calculateTeamCount(activeCount);
            out.teamCount = teamCount;

            List<Group> allGroups = new ArrayList<>();
            allGroups.addAll(activePartyGroups);
            allGroups.addAll(activeSoloGroups);
            allGroups.sort((a, b) -> Integer.compare(b.size(), a.size()));

            List<List<UUID>> teams = new ArrayList<>();
            int[] sizes = new int[teamCount];
            for (int i = 0; i < teamCount; i++) {
                teams.add(new ArrayList<>());
            }

            boolean ok = backtrackAssignGroups(allGroups, 0, teams, sizes);
            if (ok) {
                out.success = true;
                out.reason = null;
                out.spectators.addAll(demotedSolos);
                for (int i = 0; i < teamCount; i++) {
                    out.teams.put(TeamColor.values()[i], teams.get(i));
                }
                return out;
            }

            if (activeSoloGroups.isEmpty()) {
                out.reason = plugin.getLanguageManager().get("party.assign.conflict");
                for (Group g : activePartyGroups) {
                    out.conflicts.add(plugin.getLanguageManager().get("party.assign.conflict.detail", g.partyName, g.size()));
                }
                return out;
            }

            // Demote one solo at a time until allocation becomes feasible.
            Group demoted = activeSoloGroups.remove(activeSoloGroups.size() - 1);
            demotedSolos.addAll(demoted.members);
        }
    }

    @Override
    public TeamAllocationPreview previewAllocation(Collection<UUID> players) {
        AllocationWork allocation = tryAllocate(new ArrayList<>(players));
        return new TeamAllocationPreview(
                allocation.success,
                allocation.reason,
                allocation.teamCount,
                allocation.teams,
                allocation.spectators,
                allocation.conflicts
        );
    }

    @Override
    public TeamAllocationResult applyAllocation(Collection<Player> players) {
        List<Player> online = new ArrayList<>(players);
        Map<UUID, Player> playerMap = new HashMap<>();
        List<UUID> order = new ArrayList<>();
        for (Player p : online) {
            playerMap.put(p.getUniqueId(), p);
            order.add(p.getUniqueId());
        }

        AllocationWork allocation = tryAllocate(order);
        if (!allocation.success) {
            return new TeamAllocationResult(false, allocation.reason, allocation.teamCount, allocation.teams, allocation.spectators, allocation.conflicts);
        }

        clearAllTeams();
        for (Map.Entry<TeamColor, List<UUID>> entry : allocation.teams.entrySet()) {
            for (UUID uuid : entry.getValue()) {
                Player player = playerMap.get(uuid);
                if (player != null && player.isOnline()) {
                    setPlayerTeam(player, entry.getKey());
                }
            }
        }

        for (UUID uuid : allocation.spectators) {
            Player player = playerMap.get(uuid);
            if (player == null || !player.isOnline()) continue;
            player.setGameMode(GameMode.SPECTATOR);
            player.setAllowFlight(true);
            player.setFlying(true);
            player.getInventory().clear();
            player.getInventory().setHelmet(null);
            player.getInventory().setChestplate(null);
            player.getInventory().setLeggings(null);
            player.getInventory().setBoots(null);
            player.sendMessage(plugin.getLanguageManager().get("party.assign.solo-spectator"));
        }

        return new TeamAllocationResult(true, null, allocation.teamCount, allocation.teams, allocation.spectators, allocation.conflicts);
    }

    public boolean assignRandomTeams() {
        if (!teamEnabled) return true;
        List<Player> allPlayers = new ArrayList<>(Bukkit.getOnlinePlayers());
        Collections.shuffle(allPlayers);
        TeamAllocationResult result = applyAllocation(allPlayers);
        lastAssignFailureReason = result.getReason();
        return result.isSuccess();
    }

    public void setPlayerTeam(Player player, TeamColor color) {
        removePlayerFromAllTeams(player);

        playerTeam.put(player, color);
        teams.computeIfAbsent(color, k -> new ArrayList<>()).add(player);
        Team regularTeam = scoreboard.getTeam(color.name());
        if (regularTeam != null) {
            regularTeam.addEntry(player.getName());
        }
        player.setScoreboard(scoreboard);
        giveColoredArmor(player, color);
        player.sendMessage(plugin.getLanguageManager().get("team.join", color.chatColor + plugin.getLanguageManager().get(color.displayName)));
    }

    private void removePlayerFromAllTeams(Player player) {
        for (TeamColor color : TeamColor.values()) {
            Team team = scoreboard.getTeam(color.name());
            if (team != null && team.hasEntry(player.getName())) {
                team.removeEntry(player.getName());
            }
        }
        for (Team lurking : traitorLurkingTeams.values()) {
            if (lurking.hasEntry(player.getName())) {
                lurking.removeEntry(player.getName());
            }
        }
        if (exposedTraitorTeam.hasEntry(player.getName())) {
            exposedTraitorTeam.removeEntry(player.getName());
        }
        defaultTeam.removeEntry(player.getName());

        TeamColor old = playerTeam.remove(player);
        if (old != null) {
            List<Player> members = teams.get(old);
            if (members != null) {
                members.remove(player);
            }
        }
    }

    public void setPlayerAsLurkingTraitor(Player player, TeamColor originalColor) {
        removePlayerFromAllTeams(player);
        Team lurking = traitorLurkingTeams.get(originalColor);
        if (lurking != null) {
            lurking.addEntry(player.getName());
        }
        player.setScoreboard(scoreboard);
    }

    public void setPlayerAsExposedTraitor(Player player) {
        removePlayerFromAllTeams(player);
        exposedTraitorTeam.addEntry(player.getName());
        player.setScoreboard(scoreboard);
        giveExposedTraitorArmor(player);
    }

    public void resetAllToRegularTeams() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            TeamColor color = playerTeam.get(player);
            if (color != null) {
                removePlayerFromAllTeams(player);
                Team regularTeam = scoreboard.getTeam(color.name());
                if (regularTeam != null) {
                    regularTeam.addEntry(player.getName());
                }
            } else {
                defaultTeam.addEntry(player.getName());
            }
            player.setScoreboard(scoreboard);
        }
    }

    public void forceSetTeam(Player player, TeamColor color) {
        setPlayerTeam(player, color);
    }

    public TeamColor getPlayerTeam(Player player) {
        return playerTeam.get(player);
    }

    public List<Player> getTeamMembers(TeamColor color) {
        return teams.getOrDefault(color, Collections.emptyList());
    }

    public Set<TeamColor> getColors() {
        return teams.keySet();
    }

    public void clearAllTeams() {
        clearAllTeamsInternal(true);
    }

    public void clearAllTeamsWithoutArmorChanges() {
        clearAllTeamsInternal(false);
    }

    public void removeLockedTeamArmorFromAllPlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            removeLockedTeamArmor(player);
        }
    }

    private void removeLockedTeamArmor(Player player) {
        if (player == null) return;
        ItemStack helmet = player.getInventory().getHelmet();
        if (isLockedTeamArmor(helmet)) {
            player.getInventory().setHelmet(null);
        }
        ItemStack chestplate = player.getInventory().getChestplate();
        if (isLockedTeamArmor(chestplate)) {
            player.getInventory().setChestplate(null);
        }
        ItemStack leggings = player.getInventory().getLeggings();
        if (isLockedTeamArmor(leggings)) {
            player.getInventory().setLeggings(null);
        }
        ItemStack boots = player.getInventory().getBoots();
        if (isLockedTeamArmor(boots)) {
            player.getInventory().setBoots(null);
        }
    }

    private void clearAllTeamsInternal(boolean removeLockedArmor) {
        if (removeLockedArmor) {
            removeLockedTeamArmorFromAllPlayers();
        }
        for (TeamColor color : TeamColor.values()) {
            Team team = scoreboard.getTeam(color.name());
            if (team != null) {
                for (String entry : team.getEntries()) {
                    team.removeEntry(entry);
                }
            }
        }
        for (Team lurking : traitorLurkingTeams.values()) {
            for (String entry : lurking.getEntries()) {
                lurking.removeEntry(entry);
            }
        }
        for (String entry : exposedTraitorTeam.getEntries()) {
            exposedTraitorTeam.removeEntry(entry);
        }

        playerTeam.clear();
        teams.clear();
    }

    public void setDeathmatchMode() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            defaultTeam.addEntry(p.getName());
            p.setScoreboard(scoreboard);
        }
    }

    private void giveColoredArmor(Player player, TeamColor color) {
        player.getInventory().setHelmet(null);
        player.getInventory().setChestplate(null);
        player.getInventory().setLeggings(null);
        player.getInventory().setBoots(null);

        ItemStack helmet = createLockedArmor(Material.LEATHER_HELMET, color.armorColor, color.name());
        ItemStack chestplate = createLockedArmor(Material.LEATHER_CHESTPLATE, color.armorColor, color.name());

        player.getInventory().setHelmet(helmet);
        player.getInventory().setChestplate(chestplate);
    }

    private void giveExposedTraitorArmor(Player player) {
        player.getInventory().setHelmet(createLockedArmor(Material.LEATHER_HELMET, Color.GRAY, "GRAY"));
        player.getInventory().setChestplate(createLockedArmor(Material.LEATHER_CHESTPLATE, Color.GRAY, "GRAY"));
    }

    private ItemStack createLockedArmor(Material material, Color color, String colorTag) {
        ItemStack armor = new ItemStack(material);
        LeatherArmorMeta meta = (LeatherArmorMeta) armor.getItemMeta();
        if (meta == null) return armor;
        meta.setColor(color);
        markLockedArmor(meta, colorTag);
        armor.setItemMeta(meta);
        return armor;
    }

    private void markLockedArmor(ItemMeta meta, String colorTag) {
        meta.getPersistentDataContainer().set(teamArmorLockKey, PersistentDataType.BYTE, (byte) 1);
        meta.getPersistentDataContainer().set(teamArmorColorKey, PersistentDataType.STRING, colorTag);
    }

    public boolean isLockedTeamArmor(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        Byte lock = meta.getPersistentDataContainer().get(teamArmorLockKey, PersistentDataType.BYTE);
        return lock != null && lock == (byte) 1;
    }

    public void generateTeamSpawnMarkers() {
        if (!teamEnabled) return;
        clearTeamSpawnMarkers();
        World world = Bukkit.getWorlds().get(0);
        for (Map.Entry<TeamColor, Location> entry : teamSpawns.entrySet()) {
            TeamColor color = entry.getKey();
            Location center = entry.getValue().clone();
            center.setY(world.getHighestBlockYAt(center));
            List<Location> markers = new ArrayList<>();
            int r = teamSpawnRadius;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    Location loc = center.clone().add(dx, 0, dz);
                    loc.setY(world.getHighestBlockYAt(loc));
                    plugin.getGameManager().setBlockAndRecord(loc, color.woolMaterial);
                    markers.add(loc.clone());
                }
            }
            spawnMarkers.put(color, markers);
        }

        spawnParticleTask = new BukkitRunnable() {
            @Override
            public void run() {
                for (Map.Entry<TeamColor, List<Location>> entry : spawnMarkers.entrySet()) {
                    TeamColor color = entry.getKey();
                    for (Location loc : entry.getValue()) {
                        if (Math.random() < 0.2) {
                            World w = loc.getWorld();
                            if (w != null) {
                                Particle.DustOptions dust = new Particle.DustOptions(
                                        Color.fromRGB(color.armorColor.getRed(), color.armorColor.getGreen(), color.armorColor.getBlue()),
                                        1.0f
                                );
                                w.spawnParticle(Particle.REDSTONE, loc.clone().add(0.5, 1.0, 0.5), 0, dust);
                            }
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 5L);
    }

    public void clearTeamSpawnMarkers() {
        if (spawnParticleTask != null) {
            spawnParticleTask.cancel();
            spawnParticleTask = null;
        }
        for (List<Location> markers : spawnMarkers.values()) {
            for (Location loc : markers) {
                plugin.getGameManager().restoreBlock(loc);
            }
        }
        spawnMarkers.clear();
    }

    public void setTeamSpawn(TeamColor color, Location loc) {
        teamSpawns.put(color, loc.clone());
        saveTeamSpawnsToConfig();
    }

    public void removeTeamSpawn(TeamColor color) {
        teamSpawns.remove(color);
        saveTeamSpawnsToConfig();
    }

    public Location getTeamSpawn(TeamColor color) {
        return teamSpawns.get(color);
    }

    public boolean isInTeamSpawn(Player player, TeamColor color) {
        Location spawn = teamSpawns.get(color);
        if (spawn == null) return false;
        int sx = spawn.getBlockX();
        int sz = spawn.getBlockZ();
        int px = player.getLocation().getBlockX();
        int pz = player.getLocation().getBlockZ();
        return Math.abs(px - sx) <= teamSpawnRadius && Math.abs(pz - sz) <= teamSpawnRadius;
    }

    public boolean areTeammates(Player p1, Player p2) {
        if (!teamEnabled) return false;
        TeamColor c1 = playerTeam.get(p1);
        TeamColor c2 = playerTeam.get(p2);
        return c1 != null && c1.equals(c2);
    }

    private void saveTeamSpawnsToConfig() {
        plugin.getConfig().set("team-spawns", null);
        for (Map.Entry<TeamColor, Location> entry : teamSpawns.entrySet()) {
            plugin.getConfig().set("team-spawns." + entry.getKey().name(), serializeLocation(entry.getValue()));
        }
        plugin.saveConfig();
    }

    private void loadTeamSpawnsFromConfig() {
        if (!plugin.getConfig().contains("team-spawns")) return;
        for (TeamColor color : TeamColor.values()) {
            String path = "team-spawns." + color.name();
            if (plugin.getConfig().contains(path)) {
                Location loc = parseLocation(plugin.getConfig().getString(path));
                if (loc != null) teamSpawns.put(color, loc);
            }
        }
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
}

