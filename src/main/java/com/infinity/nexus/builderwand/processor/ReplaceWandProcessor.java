package com.infinity.nexus.builderwand.processor;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.infinity.nexus.builderwand.BuilderWand;
import com.infinity.nexus.builderwand.config.BuilderWandConfig;
import com.infinity.nexus.builderwand.util.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ReplaceWandProcessor {
    public static final Map<Ref<EntityStore>, ReplacePreviewCache> playerCache = new ConcurrentHashMap<>();

    public ReplaceWandProcessor(Player player, World world, Store<EntityStore> store, Ref<EntityStore> ref) {

        ItemStack heldStack = player.getInventory().getItemInHand();

        if (heldStack == null || !heldStack.getItemId().startsWith("Infinity_Nexus_BuildersWands_ReplaceWand")) {
            playerCache.remove(ref);
            return;
        }

        UUIDComponent uuidComp = store.getComponent(ref, UUIDComponent.getComponentType());
        if (uuidComp == null) {
            return;
        }

        BuilderWandConfig config = BuilderWand.getInstance().getConfig();
        if (config == null) {
            return;
        }

        WandMathUtils.WandTarget target = WandMathUtils.getWandTarget(player, store, ref);
        if (target == null) {
            playerCache.remove(ref);
            return;
        }

        Logger.debug("ReplaceWand: Player %s targeting block at %s", player.getDisplayName(), target.blockPos());

        BlockType targetBlockType = WandMathUtils.getBlockType(
                world,
                target.blockPos().x,
                target.blockPos().y,
                target.blockPos().z);

        if (targetBlockType == null) {
            playerCache.remove(ref);
            return;
        }

        String blockToReplace = targetBlockType.getId();

        // Verificar blacklist - bloco que será substituído
        if (config.isBlockBlacklistedForReplaceWand(blockToReplace)) {
            Logger.debug("ReplaceWand: Block %s is blacklisted and cannot be replaced", blockToReplace);
            playerCache.remove(ref);
            return;
        }

        String uuid = uuidComp.getUuid().toString();
        List<String> replacementBlocks = BuilderWand.getInstance().getPlayerBlockConfig().getPlayerBlocks(uuid);

        if (replacementBlocks.isEmpty()) {
            Logger.debug("ReplaceWand: No replacement blocks configured for player");
            playerCache.remove(ref);
            return;
        }

        String replacementBlockId = null;
        boolean isCreative = player.getGameMode() == GameMode.Creative;

        for (String blockId : replacementBlocks) {
            if (config.isBlockBlacklistedForReplaceWand(blockId)) {
                Logger.debug("ReplaceWand: Replacement block %s is blacklisted and cannot be used", blockId);
                continue;
            }

            if (isCreative) {
                replacementBlockId = blockId;
                break;
            }

            int available = InventoryUtils.countItems(player.getInventory(), blockId);
            if (available > 0) {
                replacementBlockId = blockId;
                break;
            }
        }

        if (replacementBlockId == null) {
            Logger.debug("ReplaceWand: No valid replacement blocks found");
            playerCache.remove(ref);
            return;
        }

        int maxRange = config.getReplaceWandMaxRange();
        int maxBlocks = config.getReplaceWandMaxBlocks();

        int availableReplacementBlocks = isCreative ? Integer.MAX_VALUE
                : InventoryUtils.countItems(player.getInventory(), replacementBlockId);

        if (!isCreative && availableReplacementBlocks <= 0) {
            playerCache.remove(ref);
            return;
        }

        maxBlocks = Math.min(maxBlocks, availableReplacementBlocks);

        List<Vector3i> blocksToReplace;
        ReplacePreviewCache cache = playerCache.get(ref);
        if (cache != null && cache.matches(target.blockPos(), blockToReplace, replacementBlockId)) {
            blocksToReplace = cache.blocksToReplace();
        } else {
            blocksToReplace = findBlocksToReplace(world, target.blockPos(), blockToReplace, maxRange, maxBlocks);
            playerCache.put(ref, new ReplacePreviewCache(target.blockPos(), blockToReplace, replacementBlockId, blocksToReplace));
        }

        if (blocksToReplace.isEmpty()) {
            return;
        }

        List<Vector3d> particlePoints = WandMathUtils.generateParticlePoints(blocksToReplace, 150);
        SpawnParticles.spawnReplacerParticles(particlePoints, store, ref, player);
    }

    /**
     * Valida e prepara operação de substituição
     */
    public static ReplaceResult prepareReplacement(Player player, World world, Store<EntityStore> store, Ref<EntityStore> ref) {
        BuilderWandConfig config = BuilderWand.getInstance().getConfig();
        UUIDComponent uuidComp = store.getComponent(ref, UUIDComponent.getComponentType());

        if (uuidComp == null) {
            return ReplaceResult.failure(ReplaceResult.ErrorType.INVALID_PLAYER);
        }

        WandMathUtils.WandTarget target = WandMathUtils.getWandTarget(player, store, ref);
        if (target == null) {
            return ReplaceResult.failure(ReplaceResult.ErrorType.NO_TARGET);
        }

        BlockType targetBlockType = WandMathUtils.getBlockType(
                world, target.blockPos().x, target.blockPos().y, target.blockPos().z);

        if (targetBlockType == null) {
            return ReplaceResult.failure(ReplaceResult.ErrorType.INVALID_BLOCK);
        }

        String blockToReplace = targetBlockType.getId();

        // Verificar blacklist - bloco que será substituído
        if (config.isBlockBlacklistedForReplaceWand(blockToReplace)) {
            Logger.debug("ReplaceWand: Block %s is blacklisted and cannot be replaced", blockToReplace);
            return ReplaceResult.failure(ReplaceResult.ErrorType.BLOCK_BLACKLISTED, blockToReplace);
        }

        String uuid = uuidComp.getUuid().toString();
        List<String> replacementBlocks = BuilderWand.getInstance().getPlayerBlockConfig().getPlayerBlocks(uuid);

        if (replacementBlocks.isEmpty()) {
            return ReplaceResult.failure(ReplaceResult.ErrorType.NO_BLOCKS_CONFIGURED);
        }

        String replacementBlockId = null;
        boolean isCreative = player.getGameMode() == GameMode.Creative;

        for (String blockId : replacementBlocks) {
            if (blockId.equals(blockToReplace)) continue;

            if (config.isBlockBlacklistedForReplaceWand(blockId)) {
                Logger.debug("ReplaceWand: Replacement block %s is blacklisted and cannot be used", blockId);
                continue;
            }

            if (isCreative) {
                replacementBlockId = blockId;
                break;
            }

            int available = InventoryUtils.countItems(player.getInventory(), blockId);
            if (available > 0) {
                replacementBlockId = blockId;
                break;
            }
        }

        if (replacementBlockId == null) {
            return ReplaceResult.failure(ReplaceResult.ErrorType.NO_VALID_REPLACEMENT);
        }

        int maxRange = config.getReplaceWandMaxRange();
        int maxBlocks = config.getReplaceWandMaxBlocks();

        int availableReplacementBlocks = isCreative ? Integer.MAX_VALUE
                : InventoryUtils.countItems(player.getInventory(), replacementBlockId);

        if (!isCreative && availableReplacementBlocks <= 0) {
            return ReplaceResult.failure(ReplaceResult.ErrorType.NO_ITEMS_INVENTORY);
        }

        maxBlocks = Math.min(maxBlocks, availableReplacementBlocks);

        List<Vector3i> blocksToReplace = findBlocksToReplace(world, target.blockPos(),
                blockToReplace, maxRange, maxBlocks);

        return ReplaceResult.success(blockToReplace, replacementBlockId, blocksToReplace,
                maxBlocks, availableReplacementBlocks, isCreative, target.blockPos());
    }

    /**
     * Executa a substituição física dos blocos
     */
    public static int performReplacement(World world, List<Vector3i> positions,
                                         String replacementBlockId, PlayerRef ref, int maxBlocks) {
        int replaced = 0;

        for (Vector3i pos : positions) {
            if (replaced >= maxBlocks) break;

            if(!CanPlaceOrClaim.canPlayerBuildAt(ref, world, pos)){
                continue;
            }

            try {
                world.breakBlock(pos.x, pos.y, pos.z, 0);

                if (SetBlock.setBlockAt(world, pos, replacementBlockId, ref)) {
                    replaced++;
                }
            } catch (Exception e) {
                Logger.error("Error replacing block at " + pos, e);
            }
        }

        return replaced;
    }

    private static List<Vector3i> findBlocksToReplace(World world, Vector3i center,
                                                      String blockId, int maxRange, int maxBlocks) {
        List<Vector3i> positions = new ArrayList<>();
        Queue<Vector3i> queue = new LinkedList<>();
        Set<Vector3i> visited = new HashSet<>();

        queue.add(center);
        visited.add(center);

        while (!queue.isEmpty() && positions.size() < maxBlocks) {
            Vector3i current = queue.poll();

            BlockType type = WandMathUtils.getBlockType(world, current.x, current.y, current.z);
            if (type != null && type.getId().equals(blockId)) {
                positions.add(current);

                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dy == 0 && dz == 0) continue;

                            Vector3i neighbor = new Vector3i(current.x + dx, current.y + dy, current.z + dz);

                            if (Math.abs(neighbor.x - center.x) <= maxRange &&
                                    Math.abs(neighbor.y - center.y) <= maxRange &&
                                    Math.abs(neighbor.z - center.z) <= maxRange) {

                                if (!visited.contains(neighbor)) {
                                    visited.add(neighbor);
                                    queue.add(neighbor);
                                }
                            }
                        }
                    }
                }
            }
        }

        Logger.debug("ReplaceWand Processor BFS: Found %d connected preview blocks", positions.size());
        return positions;
    }


    public static void invalidatePlayerCache(Ref<EntityStore> playerRef) {
        playerCache.remove(playerRef);
    }

    /**
     * Resultado da preparação da substituição
     */
    public static class ReplaceResult {
        private final boolean success;
        private final String blockToReplace;
        private final String replacementBlockId;
        private final List<Vector3i> positions;
        private final int maxBlocks;
        private final int availableBlocks;
        private final boolean isCreative;
        private final Vector3i origin;
        private final ErrorType errorType;
        private final String errorBlock;

        public enum ErrorType {
            SUCCESS,
            INVALID_PLAYER,
            NO_TARGET,
            INVALID_BLOCK,
            BLOCK_BLACKLISTED,
            NO_BLOCKS_CONFIGURED,
            NO_VALID_REPLACEMENT,
            NO_ITEMS_INVENTORY,
            NO_BLOCKS_FOUND
        }

        private ReplaceResult(boolean success, String blockToReplace, String replacementBlockId,
                              List<Vector3i> positions, int maxBlocks, int availableBlocks,
                              boolean isCreative, Vector3i origin, ErrorType errorType, String errorBlock) {
            this.success = success;
            this.blockToReplace = blockToReplace;
            this.replacementBlockId = replacementBlockId;
            this.positions = positions;
            this.maxBlocks = maxBlocks;
            this.availableBlocks = availableBlocks;
            this.isCreative = isCreative;
            this.origin = origin;
            this.errorType = errorType;
            this.errorBlock = errorBlock;
        }

        public static ReplaceResult success(String blockToReplace, String replacementBlockId,
                                            List<Vector3i> positions, int maxBlocks,
                                            int availableBlocks, boolean isCreative, Vector3i origin) {
            return new ReplaceResult(true, blockToReplace, replacementBlockId, positions,
                    maxBlocks, availableBlocks, isCreative, origin, ErrorType.SUCCESS, null);
        }

        public static ReplaceResult failure(ErrorType errorType) {
            return new ReplaceResult(false, null, null, null, 0, 0, false, null, errorType, null);
        }

        public static ReplaceResult failure(ErrorType errorType, String errorBlock) {
            return new ReplaceResult(false, errorBlock, null, null, 0, 0, false, null, errorType, errorBlock);
        }

        // Getters
        public boolean isSuccess() { return success; }
        public String getBlockToReplace() { return blockToReplace; }
        public String getReplacementBlockId() { return replacementBlockId; }
        public List<Vector3i> getPositions() { return positions; }
        public int getMaxBlocks() { return maxBlocks; }
        public int getAvailableBlocks() { return availableBlocks; }
        public boolean isCreative() { return isCreative; }
        public Vector3i getOrigin() { return origin; }
        public ErrorType getErrorType() { return errorType; }
        public String getErrorBlock() { return errorBlock; }
    }

    private record ReplacePreviewCache(Vector3i center, String blockToReplace,
                                       String replacementBlock, List<Vector3i> blocksToReplace) {
        boolean matches(Vector3i otherCenter, String otherBlock, String otherReplacement) {
            return this.center.equals(otherCenter) &&
                    this.blockToReplace.equals(otherBlock) &&
                    this.replacementBlock.equals(otherReplacement);
        }
    }
}