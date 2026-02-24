package com.dove.fragilealliance.api;

import com.dove.fragilealliance.TeamManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TeamAllocationPreview {
    private final boolean success;
    private final String reason;
    private final int teamCount;
    private final Map<TeamManager.TeamColor, List<UUID>> teams;
    private final List<UUID> spectators;
    private final List<String> conflicts;

    public TeamAllocationPreview(boolean success,
                                 String reason,
                                 int teamCount,
                                 Map<TeamManager.TeamColor, List<UUID>> teams,
                                 List<UUID> spectators,
                                 List<String> conflicts) {
        this.success = success;
        this.reason = reason;
        this.teamCount = teamCount;

        Map<TeamManager.TeamColor, List<UUID>> copy = new EnumMap<>(TeamManager.TeamColor.class);
        for (Map.Entry<TeamManager.TeamColor, List<UUID>> entry : teams.entrySet()) {
            copy.put(entry.getKey(), Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        this.teams = Collections.unmodifiableMap(copy);
        this.spectators = Collections.unmodifiableList(new ArrayList<>(spectators));
        this.conflicts = Collections.unmodifiableList(new ArrayList<>(conflicts));
    }

    public boolean isSuccess() {
        return success;
    }

    public String getReason() {
        return reason;
    }

    public int getTeamCount() {
        return teamCount;
    }

    public Map<TeamManager.TeamColor, List<UUID>> getTeams() {
        return teams;
    }

    public List<UUID> getSpectators() {
        return spectators;
    }

    public List<String> getConflicts() {
        return conflicts;
    }
}

