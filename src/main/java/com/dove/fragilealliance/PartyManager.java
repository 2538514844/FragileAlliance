package com.dove.fragilealliance;

import com.dove.fragilealliance.api.PartyService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PartyManager implements PartyService {

    public static class Party {
        private final String name;
        private UUID owner;
        private final LinkedHashSet<UUID> members = new LinkedHashSet<>();

        public Party(String name, UUID owner) {
            this.name = name;
            this.owner = owner;
            this.members.add(owner);
        }

        public String getName() {
            return name;
        }

        public UUID getOwner() {
            return owner;
        }

        public void setOwner(UUID owner) {
            this.owner = owner;
        }

        public Set<UUID> getMembers() {
            return Collections.unmodifiableSet(members);
        }

        private boolean addMember(UUID uuid) {
            return members.add(uuid);
        }

        private boolean removeMember(UUID uuid) {
            return members.remove(uuid);
        }

        public int size() {
            return members.size();
        }
    }

    private final Map<String, Party> partiesByNormalizedName = new HashMap<>();
    private final Map<UUID, String> playerToNormalizedParty = new HashMap<>();

    private String normalize(String partyName) {
        return partyName == null ? "" : partyName.trim().toLowerCase();
    }

    public Party getPartyByPlayer(UUID player) {
        String normalized = playerToNormalizedParty.get(player);
        return normalized == null ? null : partiesByNormalizedName.get(normalized);
    }

    public Party getParty(String partyName) {
        return partiesByNormalizedName.get(normalize(partyName));
    }

    @Override
    public boolean createParty(UUID owner, String partyName) {
        String normalized = normalize(partyName);
        if (normalized.isEmpty()) return false;
        if (playerToNormalizedParty.containsKey(owner)) return false;
        if (partiesByNormalizedName.containsKey(normalized)) return false;

        Party party = new Party(partyName.trim(), owner);
        partiesByNormalizedName.put(normalized, party);
        playerToNormalizedParty.put(owner, normalized);
        return true;
    }

    @Override
    public boolean joinParty(UUID player, String partyName) {
        String normalized = normalize(partyName);
        Party party = partiesByNormalizedName.get(normalized);
        if (party == null) return false;
        if (playerToNormalizedParty.containsKey(player)) return false;
        if (party.size() >= 4) return false;

        if (!party.addMember(player)) return false;
        playerToNormalizedParty.put(player, normalized);
        return true;
    }

    @Override
    public boolean leaveParty(UUID player) {
        Party party = getPartyByPlayer(player);
        if (party == null) return false;

        String normalized = normalize(party.getName());
        party.removeMember(player);
        playerToNormalizedParty.remove(player);

        if (party.size() == 0) {
            partiesByNormalizedName.remove(normalized);
            return true;
        }

        if (player.equals(party.getOwner())) {
            UUID nextOwner = party.getMembers().iterator().next();
            party.setOwner(nextOwner);
        }
        return true;
    }

    @Override
    public boolean kickMember(UUID owner, UUID target) {
        Party party = getPartyByPlayer(owner);
        if (party == null) return false;
        if (!owner.equals(party.getOwner())) return false;
        if (owner.equals(target)) return false;
        if (!party.getMembers().contains(target)) return false;

        String normalized = normalize(party.getName());
        party.removeMember(target);
        playerToNormalizedParty.remove(target);
        if (party.size() == 0) {
            partiesByNormalizedName.remove(normalized);
        }
        return true;
    }

    @Override
    public boolean transferOwner(UUID owner, UUID newOwner) {
        Party party = getPartyByPlayer(owner);
        if (party == null) return false;
        if (!owner.equals(party.getOwner())) return false;
        if (owner.equals(newOwner)) return false;
        if (!party.getMembers().contains(newOwner)) return false;

        party.setOwner(newOwner);
        return true;
    }

    @Override
    public String getPartyName(UUID player) {
        Party party = getPartyByPlayer(player);
        return party == null ? null : party.getName();
    }

    @Override
    public UUID getPartyOwner(String partyName) {
        Party party = getParty(partyName);
        return party == null ? null : party.getOwner();
    }

    @Override
    public Set<UUID> getPartyMembers(String partyName) {
        Party party = getParty(partyName);
        return party == null ? Collections.emptySet() : party.getMembers();
    }

    @Override
    public Map<String, List<UUID>> getAllParties() {
        Map<String, List<UUID>> out = new HashMap<>();
        for (Party party : partiesByNormalizedName.values()) {
            out.put(party.getName(), new ArrayList<>(party.getMembers()));
        }
        return out;
    }

    public void clear() {
        partiesByNormalizedName.clear();
        playerToNormalizedParty.clear();
    }
}

