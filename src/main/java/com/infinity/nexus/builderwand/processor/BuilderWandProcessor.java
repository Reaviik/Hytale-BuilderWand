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
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.infinity.nexus.builderwand.BuilderWand;
import com.infinity.nexus.builderwand.config.BuilderWandConfig;
import com.infinity.nexus.builderwand.util.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class BuilderWandProcessor {
    public static final Map<Ref<EntityStore>, PreviewCache> playerCache = new ConcurrentHashMap<>();


    public BuilderWandProcessor(Player player, World world, Store<EntityStore> store, Ref<EntityStore> ref) {
        ItemStack heldStack = player.getInventory().getItemInHand();
        if (heldStack == null || !heldStack.getItemId().startsWith("Infinity_Nexus_BuildersWands_Wand_")) {
            playerCache.remove(ref);
            return;
        }

        String wandId = heldStack.getItemId();
        String tierName = wandId.replace("Infinity_Nexus_BuildersWands_Wand_", "").toLowerCase();
        BuilderWandConfig.WandTier tier = BuilderWandConfig.getTierById(tierName);

        int tierMaxBlocks = tier.getMaxBlocks();

        UUIDComponent uuidComp = store.getComponent(ref, UUIDComponent.getComponentType());
        if (uuidComp == null) {
            return;
        }

        WandMathUtils.WandTarget target = WandMathUtils.getWandTarget(player, store, ref);
        if (target == null) {
            playerCache.remove(ref);
            return;
        }

        Logger.debug("Player %s targeting block at %s, face %s", player.getDisplayName(), target.blockPos(), target.face());

        // Obter posição do bloco sólido
        Vector3i solidBlockPos = getSolidBlockPos(world, target);
        if (solidBlockPos == null) {
            playerCache.remove(ref);
            return;
        }

        BlockType sourceType = WandMathUtils.getBlockType(world, solidBlockPos.x, solidBlockPos.y, solidBlockPos.z);
        if (sourceType == null) {
            playerCache.remove(ref);
            return;
        }

        // Verificar se pode colocar este bloco
        if (!tier.canPlaceBlock(sourceType.getId())) {
            Logger.debug("Wand tier %s cannot place block %s", tier.getTier(), sourceType.getId());
            playerCache.remove(ref);
            return;
        }

        // Obter blocos conectados (com cache)
        List<Vector3i> allConnectedBlocks = getConnectedBlocksWithCache(ref, world, solidBlockPos, target.face(), tierMaxBlocks, tier);

        if (allConnectedBlocks.isEmpty()) {
            return;
        }

        // Calcular limite efetivo
        int inventoryLimit = calculateInventoryLimit(player, uuidComp, sourceType);
        int effectiveLimit = Math.min(allConnectedBlocks.size(), Math.min(tierMaxBlocks, inventoryLimit));

        Logger.debug("Effective limit: %d (Conn: %d, Max: %d, Inv: %d)",
                effectiveLimit, allConnectedBlocks.size(), tierMaxBlocks, inventoryLimit);

        if (effectiveLimit <= 0) {
            Logger.debug("Skipping placement: effective limit is 0");
            return;
        }

        List<Vector3i> subsetToRender = allConnectedBlocks.subList(0, effectiveLimit);
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());

        // Filtrar posições válidas para preview
        List<Vector3i> placementBlocks = filterValidPlacementPositions(world, subsetToRender, target.face(), transform, tier);

        if (placementBlocks.isEmpty()) {
            Logger.debug("No valid placement positions found");
            return;
        }

        // Gerar partículas
        List<Vector3d> finalPoints = WandMathUtils.generateParticlePoints(placementBlocks, 150);
        SpawnParticles.spawnBuilderParticles(finalPoints, store, ref, player);
    }

    /**
     * Prepara operação de construção
     */
    public static BuildResult prepareBuild(Player player, World world, Store<EntityStore> store, Ref<EntityStore> ref) {
        ItemStack heldTool = player.getInventory().getItemInHand();

        // Validações básicas
        if (heldTool == null || !heldTool.getItemId().startsWith("Infinity_Nexus_BuildersWands_Wand_")) {
            return BuildResult.failure(BuildResult.ErrorType.INVALID_WAND);
        }

        String tierName = heldTool.getItemId()
                .replace("Infinity_Nexus_BuildersWands_Wand_", "")
                .toLowerCase();

        BuilderWandConfig.WandTier tier = BuilderWandConfig.getTierById(tierName);
        if (tier == null) {
            return BuildResult.failure(BuildResult.ErrorType.INVALID_TIER);
        }

        UUIDComponent uuidComp = store.getComponent(ref, UUIDComponent.getComponentType());
        if (uuidComp == null) {
            return BuildResult.failure(BuildResult.ErrorType.INVALID_PLAYER);
        }

        String uuid = uuidComp.getUuid().toString();
        boolean isCreative = player.getGameMode() == GameMode.Creative;

        // Obter target
        WandMathUtils.WandTarget target = WandMathUtils.getWandTarget(player, store, ref);
        if (target == null) {
            return BuildResult.failure(BuildResult.ErrorType.NO_TARGET);
        }

        // Obter bloco de origem
        Vector3i solidBlockPos = getSolidBlockPos(world, target);
        if (solidBlockPos == null) {
            return BuildResult.failure(BuildResult.ErrorType.INVALID_TARGET_BLOCK);
        }

        BlockType sourceType = WandMathUtils.getBlockType(world, solidBlockPos.x, solidBlockPos.y, solidBlockPos.z);
        if (sourceType == null) {
            return BuildResult.failure(BuildResult.ErrorType.INVALID_SOURCE_BLOCK);
        }

        String fallbackBlock = sourceType.getId();

        // Verificar permissão do bloco de origem
        if (!tier.canPlaceBlock(fallbackBlock)) {
            return BuildResult.failure(BuildResult.ErrorType.BLOCK_NOT_ALLOWED, fallbackBlock);
        }

        // Obter blocos selecionados pelo jogador
        List<String> selectedBlocks = BuilderWand.getInstance().getPlayerBlockConfig().getPlayerBlocks(uuid);

        // Calcular blocos disponíveis
        Map<String, Integer> availableBlocks = calculateAvailableBlocks(
                player, selectedBlocks, fallbackBlock, tier, isCreative);

        if (availableBlocks.isEmpty()) {
            if (selectedBlocks.isEmpty()) {
                return BuildResult.failure(BuildResult.ErrorType.NO_FALLBACK_BLOCKS, fallbackBlock);
            } else {
                return BuildResult.failure(BuildResult.ErrorType.NO_INVENTORY_BLOCKS,
                        String.join(", ", selectedBlocks));
            }
        }

        // Criar lista ponderada para distribuição aleatória
        List<String> weightedBlockList = createWeightedBlockList(availableBlocks);

        // Calcular limite máximo de blocos
        int maxBlocksToPlace = calculateMaxBlocksToPlace(tier, availableBlocks, isCreative);

        if (maxBlocksToPlace <= 0) {
            return BuildResult.failure(BuildResult.ErrorType.NO_BLOCKS_AVAILABLE);
        }

        // Obter blocos conectados
        List<Vector3i> connectedBlocks = WandMathUtils.getConnectedBlocks(
                world, target.blockPos(), target.face(), maxBlocksToPlace, tier);

        if (connectedBlocks.isEmpty()) {
            return BuildResult.failure(BuildResult.ErrorType.NO_CONNECTED_BLOCKS);
        }

        return BuildResult.success(uuid, target, solidBlockPos, fallbackBlock,
                availableBlocks, weightedBlockList, maxBlocksToPlace,
                connectedBlocks, tier, isCreative);
    }

    /**
     * Executa a construção física dos blocos
     */
    public static BuildExecutionResult executeBuild(World world,
                                                    BuildResult buildData,
                                                    TransformComponent transform,
                                                    PlayerRef playerRef) {

        List<Vector3i> placedPositions = new ArrayList<>();
        int placed = 0;
        Map<String, Integer> blocksPlacedCount = new HashMap<>();

        // Cópia mutável dos dados
        Map<String, Integer> availableBlocks = new LinkedHashMap<>(buildData.getAvailableBlocks());
        List<String> weightedBlockList = new ArrayList<>(buildData.getWeightedBlockList());
        List<Vector3i> connectedBlocks = buildData.getConnectedBlocks();
        Vector3i face = buildData.getTarget().face();
        BuilderWandConfig.WandTier tier = buildData.getTier();
        boolean isCreative = buildData.isCreative();

        // Embaralhar para distribuição aleatória
        if (!weightedBlockList.isEmpty()) {
            Collections.shuffle(weightedBlockList);
        }

        for (Vector3i pos : connectedBlocks) {
            int nx = pos.x + face.x;
            int ny = pos.y + face.y;
            int nz = pos.z + face.z;

            // Validações de posição
            if (!isValidPosition(nx, ny, nz, transform, world, tier)) {
                continue;
            }

            // Escolher bloco
            String blockKey = chooseBlock(weightedBlockList, availableBlocks, placed);
            if (blockKey == null) {
                continue;
            }

            // Colocar bloco
            if (!SetBlock.setBlockAt(world, new Vector3i(nx, ny, nz), blockKey, playerRef)) {
                continue;
            }

            placedPositions.add(new Vector3i(nx, ny, nz));
            placed++;

            // Atualizar contadores
            blocksPlacedCount.put(blockKey, blocksPlacedCount.getOrDefault(blockKey, 0) + 1);

            if (!isCreative) {
                // Atualizar disponibilidade
                int newCount = availableBlocks.get(blockKey) - 1;
                availableBlocks.put(blockKey, newCount);

                // Remover da lista ponderada
                removeOneFromWeightedList(weightedBlockList, blockKey);
            }

            if (placed >= buildData.getMaxBlocksToPlace()) {
                break;
            }
        }

        return new BuildExecutionResult(placed, placedPositions, blocksPlacedCount);
    }

    // ============ MÉTODOS AUXILIARES ============

    private static Vector3i getSolidBlockPos(World world, WandMathUtils.WandTarget target) {
        int hitBlockId = WandMathUtils.getBlockId(world, target.blockPos().x, target.blockPos().y, target.blockPos().z);
        if (hitBlockId == 0) {
            Vector3i pos = new Vector3i(target.blockPos().x, target.blockPos().y, target.blockPos().z);
            pos.subtract(target.face());
            return pos;
        }
        return target.blockPos();
    }

    private static List<Vector3i> getConnectedBlocksWithCache(Ref<EntityStore> ref, World world,
                                                              Vector3i solidBlockPos, Vector3i face,
                                                              int maxBlocks, BuilderWandConfig.WandTier tier) {
        PreviewCache cache = playerCache.get(ref);
        if (cache != null && cache.matches(solidBlockPos, face)) {
            return cache.connectedBlocks();
        }

        List<Vector3i> connectedBlocks = WandMathUtils.getConnectedBlocks(world, solidBlockPos, face, maxBlocks, tier);
        playerCache.put(ref, new PreviewCache(solidBlockPos, face, connectedBlocks));
        return connectedBlocks;
    }

    private static int calculateInventoryLimit(Player player, UUIDComponent uuidComp, BlockType sourceType) {
        if (player.getGameMode() == GameMode.Creative) {
            return Integer.MAX_VALUE;
        }

        String uuid = uuidComp.getUuid().toString();
        List<String> selectedBlocks = BuilderWand.getInstance().getPlayerBlockConfig().getPlayerBlocks(uuid);

        if (!selectedBlocks.isEmpty()) {
            int totalBlocks = 0;
            for (String blockId : selectedBlocks) {
                totalBlocks += ItemUtils.countItems(player.getInventory(), blockId);
            }
            return totalBlocks;
        }

        return ItemUtils.countItems(player.getInventory(), sourceType.getId());
    }

    private static List<Vector3i> filterValidPlacementPositions(World world, List<Vector3i> positions,
                                                                Vector3i face, TransformComponent transform,
                                                                BuilderWandConfig.WandTier tier) {
        List<Vector3i> valid = new ArrayList<>();

        for (Vector3i pos : positions) {
            Vector3i targetPos = new Vector3i(pos.x + face.x, pos.y + face.y, pos.z + face.z);

            if (transform != null && WandMathUtils.isBlockOccupiedByPlayer(
                    transform.getPosition(), targetPos.x, targetPos.y, targetPos.z)) {
                continue;
            }

            BlockType existingBlock = WandMathUtils.getBlockType(world, targetPos.x, targetPos.y, targetPos.z);
            if (existingBlock != null && !tier.canReplaceBlock(existingBlock.getId())) {
                continue;
            }

            valid.add(targetPos);
        }

        return valid;
    }

    private static Map<String, Integer> calculateAvailableBlocks(Player player,
                                                                 List<String> selectedBlocks,
                                                                 String fallbackBlock,
                                                                 BuilderWandConfig.WandTier tier,
                                                                 boolean isCreative) {
        Map<String, Integer> availableBlocks = new LinkedHashMap<>();

        if (!selectedBlocks.isEmpty()) {
            for (String blockId : selectedBlocks) {
                if (!tier.canPlaceBlock(blockId)) {
                    continue;
                }

                if (isCreative) {
                    availableBlocks.put(blockId, Integer.MAX_VALUE);
                } else {
                    int count = InventoryUtils.countItems(player.getInventory(), blockId);
                    if (count > 0) {
                        availableBlocks.put(blockId, count);
                    }
                }
            }
        } else {
            // Usar bloco olhado
            if (tier.canPlaceBlock(fallbackBlock)) {
                if (isCreative) {
                    availableBlocks.put(fallbackBlock, Integer.MAX_VALUE);
                } else {
                    int count = InventoryUtils.countItems(player.getInventory(), fallbackBlock);
                    if (count > 0) {
                        availableBlocks.put(fallbackBlock, count);
                    }
                }
            }
        }

        return availableBlocks;
    }

    private static List<String> createWeightedBlockList(Map<String, Integer> availableBlocks) {
        List<String> weightedList = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : availableBlocks.entrySet()) {
            String blockId = entry.getKey();
            int count = Math.min(entry.getValue(), 64); // Limitar para performance
            for (int i = 0; i < count; i++) {
                weightedList.add(blockId);
            }
        }
        return weightedList;
    }

    private static int calculateMaxBlocksToPlace(BuilderWandConfig.WandTier tier,
                                                 Map<String, Integer> availableBlocks,
                                                 boolean isCreative) {
        int maxBlocks = tier.getMaxBlocks();

        if (!isCreative) {
            int totalAvailable = 0;
            for (int count : availableBlocks.values()) {
                totalAvailable += count;
            }
            maxBlocks = Math.min(maxBlocks, totalAvailable);
        }

        return maxBlocks;
    }

    private static boolean isValidPosition(int x, int y, int z,
                                           TransformComponent transform,
                                           World world,
                                           BuilderWandConfig.WandTier tier) {
        // Limites do mundo
        if (y < 0 || y >= 320 ||
                x < -30000000 || x > 30000000 ||
                z < -30000000 || z > 30000000) {
            return false;
        }

        // Colisão com jogador
        if (transform != null &&
                WandMathUtils.isBlockOccupiedByPlayer(transform.getPosition(), x, y, z)) {
            return false;
        }

        // Verificar se pode substituir
        BlockType existing = WandMathUtils.getBlockType(world, x, y, z);
        if (existing != null && !tier.canReplaceBlock(existing.getId())) {
            return false;
        }

        return true;
    }

    private static String chooseBlock(List<String> weightedBlockList,
                                      Map<String, Integer> availableBlocks,
                                      int placed) {
        if (weightedBlockList.isEmpty()) {
            return null;
        }

        if (availableBlocks.size() == 1) {
            return weightedBlockList.get(0);
        }

        int index = placed % Math.min(weightedBlockList.size(), 100);
        String blockKey = weightedBlockList.get(index);

        // Verificar se ainda tem disponível
        if (availableBlocks.getOrDefault(blockKey, 0) <= 0) {
            return null;
        }

        return blockKey;
    }

    private static void removeOneFromWeightedList(List<String> weightedList, String blockKey) {
        int indexToRemove = -1;
        for (int i = 0; i < weightedList.size(); i++) {
            if (weightedList.get(i).equals(blockKey)) {
                indexToRemove = i;
                break;
            }
        }
        if (indexToRemove != -1) {
            weightedList.remove(indexToRemove);
        }
    }


    public static void invalidatePlayerCache(Ref<EntityStore> playerRef) {
        playerCache.remove(playerRef);
    }

    // ============ CLASSES DE RESULTADO ============

    public static class BuildResult {
        private final boolean success;
        private final String playerUuid;
        private final WandMathUtils.WandTarget target;
        private final Vector3i solidBlockPos;
        private final String fallbackBlock;
        private final Map<String, Integer> availableBlocks;
        private final List<String> weightedBlockList;
        private final int maxBlocksToPlace;
        private final List<Vector3i> connectedBlocks;
        private final BuilderWandConfig.WandTier tier;
        private final boolean isCreative;
        private final ErrorType errorType;
        private final String errorBlock;

        public enum ErrorType {
            SUCCESS,
            INVALID_WAND,
            INVALID_TIER,
            INVALID_PLAYER,
            NO_TARGET,
            INVALID_TARGET_BLOCK,
            INVALID_SOURCE_BLOCK,
            BLOCK_NOT_ALLOWED,
            NO_FALLBACK_BLOCKS,
            NO_INVENTORY_BLOCKS,
            NO_BLOCKS_AVAILABLE,
            NO_CONNECTED_BLOCKS
        }

        private BuildResult(boolean success, String playerUuid, WandMathUtils.WandTarget target,
                            Vector3i solidBlockPos, String fallbackBlock,
                            Map<String, Integer> availableBlocks, List<String> weightedBlockList,
                            int maxBlocksToPlace, List<Vector3i> connectedBlocks,
                            BuilderWandConfig.WandTier tier, boolean isCreative,
                            ErrorType errorType, String errorBlock) {
            this.success = success;
            this.playerUuid = playerUuid;
            this.target = target;
            this.solidBlockPos = solidBlockPos;
            this.fallbackBlock = fallbackBlock;
            this.availableBlocks = availableBlocks;
            this.weightedBlockList = weightedBlockList;
            this.maxBlocksToPlace = maxBlocksToPlace;
            this.connectedBlocks = connectedBlocks;
            this.tier = tier;
            this.isCreative = isCreative;
            this.errorType = errorType;
            this.errorBlock = errorBlock;
        }

        public static BuildResult success(String playerUuid, WandMathUtils.WandTarget target,
                                          Vector3i solidBlockPos, String fallbackBlock,
                                          Map<String, Integer> availableBlocks, List<String> weightedBlockList,
                                          int maxBlocksToPlace, List<Vector3i> connectedBlocks,
                                          BuilderWandConfig.WandTier tier, boolean isCreative) {
            return new BuildResult(true, playerUuid, target, solidBlockPos, fallbackBlock,
                    availableBlocks, weightedBlockList, maxBlocksToPlace, connectedBlocks,
                    tier, isCreative, ErrorType.SUCCESS, null);
        }

        public static BuildResult failure(ErrorType errorType) {
            return new BuildResult(false, null, null, null, null,
                    null, null, 0, null, null, false, errorType, null);
        }

        public static BuildResult failure(ErrorType errorType, String errorBlock) {
            return new BuildResult(false, null, null, null, null,
                    null, null, 0, null, null, false, errorType, errorBlock);
        }

        // Getters
        public boolean isSuccess() { return success; }
        public String getPlayerUuid() { return playerUuid; }
        public WandMathUtils.WandTarget getTarget() { return target; }
        public Vector3i getSolidBlockPos() { return solidBlockPos; }
        public String getFallbackBlock() { return fallbackBlock; }
        public Map<String, Integer> getAvailableBlocks() { return availableBlocks; }
        public List<String> getWeightedBlockList() { return weightedBlockList; }
        public int getMaxBlocksToPlace() { return maxBlocksToPlace; }
        public List<Vector3i> getConnectedBlocks() { return connectedBlocks; }
        public BuilderWandConfig.WandTier getTier() { return tier; }
        public boolean isCreative() { return isCreative; }
        public ErrorType getErrorType() { return errorType; }
        public String getErrorBlock() { return errorBlock; }
    }

    public static class BuildExecutionResult {
        private final int blocksPlaced;
        private final List<Vector3i> placedPositions;
        private final Map<String, Integer> blocksPlacedCount;

        public BuildExecutionResult(int blocksPlaced, List<Vector3i> placedPositions,
                                    Map<String, Integer> blocksPlacedCount) {
            this.blocksPlaced = blocksPlaced;
            this.placedPositions = placedPositions;
            this.blocksPlacedCount = blocksPlacedCount;
        }

        public int getBlocksPlaced() { return blocksPlaced; }
        public List<Vector3i> getPlacedPositions() { return placedPositions; }
        public Map<String, Integer> getBlocksPlacedCount() { return blocksPlacedCount; }
    }

    private record PreviewCache(Vector3i block, Vector3i face, List<Vector3i> connectedBlocks) {
        boolean matches(Vector3i otherBlock, Vector3i otherFace) {
            return this.block.equals(otherBlock) && this.face.equals(otherFace);
        }
    }
}