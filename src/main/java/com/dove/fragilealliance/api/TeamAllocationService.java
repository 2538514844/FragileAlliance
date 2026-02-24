package com.dove.fragilealliance.api;

import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.UUID;

public interface TeamAllocationService {
    TeamAllocationPreview previewAllocation(Collection<UUID> players);
    TeamAllocationResult applyAllocation(Collection<Player> players);
}

