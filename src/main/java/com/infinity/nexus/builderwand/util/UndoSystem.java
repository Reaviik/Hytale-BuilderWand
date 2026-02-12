package com.infinity.nexus.builderwand.util;

import com.hypixel.hytale.math.vector.Vector3i;
import com.infinity.nexus.builderwand.BuilderWand;

import java.util.*;

public class UndoSystem {
    private final Map<String, LinkedList<UndoAction>> playerUndoMap = new HashMap<>();

    public void addAction(String playerUuid, UndoAction action) {
        LinkedList<UndoAction> actions = playerUndoMap.computeIfAbsent(playerUuid, k -> new LinkedList<>());

        int size = BuilderWand.getInstance().getConfig().getGlobalUndoHistory();

        if (actions.size() >= size) {
            actions.removeFirst();
        }

        actions.addLast(action);
    }


    public UndoAction popLastAction(String playerUuid) {
        LinkedList<UndoAction> actions = playerUndoMap.get(playerUuid);
        if (actions == null || actions.isEmpty()) {
            return null;
        }
        return actions.removeLast();
    }

    public int getUndoCount(String playerUuid) {
        LinkedList<UndoAction> actions = playerUndoMap.get(playerUuid);
        return actions != null ? actions.size() : 0;
    }

    public static class UndoAction {
        private final List<Vector3i> positions;
        public UndoAction(String blockId, List<Vector3i> positions) {
            this.positions = new ArrayList<>(positions);
        }

        public List<Vector3i> getPositions() {
            return positions;
        }
    }

    public static class ReplacerUndoAction extends UndoAction {
        private final String originalBlock;
        private final String replacementBlock;

        public ReplacerUndoAction(String originalBlock, String replacementBlock, List<Vector3i> positions) {
            super(replacementBlock, positions);
            this.originalBlock = originalBlock;
            this.replacementBlock = replacementBlock;
        }

        public String getOriginalBlock() {
            return originalBlock;
        }

        public String getReplacementBlock() {
            return replacementBlock;
        }
    }
}