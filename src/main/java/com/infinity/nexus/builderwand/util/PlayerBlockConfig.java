package com.infinity.nexus.builderwand.util;

import java.util.*;

public class PlayerBlockConfig {
    private final Map<String, List<String>> playerBlockMap = new HashMap<>();

    public List<String> getPlayerBlocks(String playerUuid) {
        return playerBlockMap.getOrDefault(playerUuid, new ArrayList<>());
    }


    public void addPlayerBlock(String playerUuid, String blockId) {
        List<String> blocks = playerBlockMap.computeIfAbsent(playerUuid, k -> new ArrayList<>());

        if (!blocks.contains(blockId)) {
            blocks.add(blockId);
        }
    }

    public void setPlayerBlocks(String playerUuid, List<String> blockIds) {
        if (blockIds == null || blockIds.isEmpty()) {
            playerBlockMap.remove(playerUuid);
        } else {
            Set<String> uniqueBlocks = new LinkedHashSet<>(blockIds);
            playerBlockMap.put(playerUuid, new ArrayList<>(uniqueBlocks));
        }
    }

    public void clearPlayerBlocks(String playerUuid) {
        playerBlockMap.remove(playerUuid);
    }
}