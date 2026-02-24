package com.dove.fragilealliance.api;

import com.dove.fragilealliance.TeamManager;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TeamAllocationResult extends TeamAllocationPreview {
    public TeamAllocationResult(boolean success,
                                String reason,
                                int teamCount,
                                Map<TeamManager.TeamColor, List<UUID>> teams,
                                List<UUID> spectators,
                                List<String> conflicts) {
        super(success, reason, teamCount, teams, spectators, conflicts);
    }
}

