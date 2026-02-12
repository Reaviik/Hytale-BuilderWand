package com.infinity.nexus.builderwand.util;

import com.hypixel.hytale.math.vector.Vector3i;
import com.infinity.nexus.builderwand.BuilderWand;

import java.util.HashMap;
import java.util.Map;

public class PlayerSymmetryConfig {
    private final Map<String, Vector3i> playerPositionMap = new HashMap<>();
    private final Map<String, Integer> playerMultiplierMap = new HashMap<>();


    public Vector3i getPlayerPosition(String playerUuid) {
        return playerPositionMap.get(playerUuid);
    }

    public void setPlayerPosition(String playerUuid, Vector3i position) {
        if (position == null) {
            playerPositionMap.remove(playerUuid);
        } else {
            playerPositionMap.put(playerUuid, position);
        }
    }

    public boolean hasPlayerPosition(String playerUuid) {
        return playerPositionMap.containsKey(playerUuid);
    }

    public void clearPlayerPosition(String playerUuid) {
        playerPositionMap.remove(playerUuid);
    }

    public int getPlayerMultiplier(String playerUuid) {
        return playerMultiplierMap.getOrDefault(playerUuid, 1);
    }

    public void setPlayerMultiplier(String playerUuid, int multiplier) {
        if (multiplier <= 0) {
            playerMultiplierMap.remove(playerUuid);
        } else {
            playerMultiplierMap.put(playerUuid, Math.min(multiplier, BuilderWand.getInstance().getConfig().getMaxSymmetryMultiplier()));
        }
    }

    public boolean hasPlayerMultiplier(String playerUuid) {
        return playerMultiplierMap.containsKey(playerUuid);
    }

    public void clearPlayerMultiplier(String playerUuid) {
        playerMultiplierMap.remove(playerUuid);
    }

    public void clearPlayerConfig(String playerUuid) {
        playerPositionMap.remove(playerUuid);
        playerMultiplierMap.remove(playerUuid);
    }


    public Vector3i[] calculateSymmetryPositions(Vector3i originalPos, String playerUuid) {
        Vector3i center = getPlayerPosition(playerUuid);
        int multiplier = getPlayerMultiplier(playerUuid);

        if (center == null || multiplier <= 1) {
            return new Vector3i[]{originalPos};
        }

        int deltaX = originalPos.x - center.x;
        int deltaZ = originalPos.z - center.z;

        int distance = Math.abs(deltaX) + Math.abs(deltaZ);
        if (distance > BuilderWand.getInstance().getConfig().getMaxSymmetryMultiplier()) {
            return new Vector3i[]{originalPos};
        }

        Vector3i[] positions = new Vector3i[multiplier];

        for (int i = 0; i < multiplier; i++) {
            int mult = i + 1;
            int mirroredX = center.x - (deltaX * mult);
            int mirroredZ = center.z - (deltaZ * mult);

            positions[i] = new Vector3i(mirroredX, originalPos.y, mirroredZ);
        }

        return positions;
    }


    public boolean isWithinSymmetryRange(Vector3i position, String playerUuid) {
        Vector3i center = getPlayerPosition(playerUuid);
        if (center == null) return false;

        int deltaX = Math.abs(position.x - center.x);
        int deltaZ = Math.abs(position.z - center.z);

        return (deltaX + deltaZ) <= BuilderWand.getInstance().getConfig().getMaxSymmetryRange();
    }

    public Map<String, Vector3i> getAllPlayerPositions() {
        return new HashMap<>(playerPositionMap);
    }

    public Map<String, Integer> getAllPlayerMultipliers() {
        return new HashMap<>(playerMultiplierMap);
    }

    public static int getMaxDistance() {
        return BuilderWand.getInstance().getConfig().getMaxSymmetryRange();
    }

    public int getMaxMultiplier() {
        return BuilderWand.getInstance().getConfig().getMaxSymmetryMultiplier();
    }
}