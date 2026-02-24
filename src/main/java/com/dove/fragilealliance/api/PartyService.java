package com.dove.fragilealliance.api;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface PartyService {
    boolean createParty(UUID owner, String partyName);
    boolean joinParty(UUID player, String partyName);
    boolean leaveParty(UUID player);
    boolean kickMember(UUID owner, UUID target);
    boolean transferOwner(UUID owner, UUID newOwner);

    String getPartyName(UUID player);
    UUID getPartyOwner(String partyName);
    Set<UUID> getPartyMembers(String partyName);
    Map<String, List<UUID>> getAllParties();
}

