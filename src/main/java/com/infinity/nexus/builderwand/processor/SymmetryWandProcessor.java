package com.infinity.nexus.builderwand.processor;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.Inventory;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.infinity.nexus.builderwand.BuilderWand;
import com.infinity.nexus.builderwand.config.BuilderWandConfig;
import com.infinity.nexus.builderwand.util.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class SymmetryWandProcessor {
    public static final Map<Ref<EntityStore>, PreviewCache> playerCache = new ConcurrentHashMap<>();
    public static final int MAX_SYMMETRY_DISTANCE = PlayerSymmetryConfig.getMaxDistance();


    public SymmetryWandProcessor(Player player, World world, Store<EntityStore> store, Ref<EntityStore> ref) {
        ItemStack heldStack = player.getInventory().getItemInHand();

        if (heldStack == null || !heldStack.getItemId().startsWith("Infinity_Nexus_BuildersWands_SymmetryWand")) {
            playerCache.remove(ref);
            return;
        }

        String tierName = extractTierName(heldStack.getItemId());
        BuilderWandConfig.WandTier tier = BuilderWandConfig.getTierById(tierName);
        if (tier == null) {
            playerCache.remove(ref);
            return;
        }

        UUIDComponent uuidComp = store.getComponent(ref, UUIDComponent.getComponentType());
        if (uuidComp == null) {
            return;
        }

        String playerUuid = uuidComp.getUuid().toString();

        // Verificar configuração de simetria
        PlayerSymmetryConfig symmetryConfig = BuilderWand.getInstance().getPlayerSymmetryConfig();
        Vector3i centerPos = symmetryConfig.getPlayerPosition(playerUuid);
        int multiplier = symmetryConfig.getPlayerMultiplier(playerUuid);

        if (centerPos == null || multiplier < 1) {
            playerCache.remove(ref);
            return;
        }

        WandMathUtils.WandTarget target = WandMathUtils.getWandTarget(player, store, ref);
        if (target == null) {
            playerCache.remove(ref);
            return;
        }

        // Calcular posição de colocação
        Vector3i placePos = new Vector3i(
                target.blockPos().x + target.face().x,
                target.blockPos().y + target.face().y,
                target.blockPos().z + target.face().z
        );

        // Verificar distância do centro
        if (!isWithinRange(placePos, centerPos)) {
            playerCache.remove(ref);
            return;
        }

        BlockType sourceType = WandMathUtils.getBlockType(
                world, target.blockPos().x, target.blockPos().y, target.blockPos().z);
        if (sourceType == null) {
            playerCache.remove(ref);
            return;
        }

        if (!tier.canPlaceBlock(sourceType.getId())) {
            playerCache.remove(ref);
            return;
        }

        // Calcular posições simétricas
        List<Vector3i> placementBlocks = calculateSymmetryPositions(placePos, centerPos, multiplier);

        // Filtrar posições válidas
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        List<Vector3i> validPositions = filterValidPositions(world, placementBlocks, transform, tier);

        if (validPositions.isEmpty()) {
            return;
        }

        // Gerar partículas de preview
        List<Vector3d> finalPoints = WandMathUtils.generateParticlePoints(validPositions, 150);
        SpawnParticles.spawnSymmetryParticles(finalPoints, store, ref, player);

        // Cache para próxima vez? (Simetria não usa BFS, mas podemos guardar o target)
        playerCache.put(ref, new PreviewCache(target.blockPos(), target.face(), validPositions));
    }

    /**
     * Prepara operação de simetria
     */
    public static SymmetryResult prepareSymmetry(Player player, World world,
                                                 Store<EntityStore> store, Ref<EntityStore> ref) {

        ItemStack heldTool = player.getInventory().getItemInHand();

        // Validações básicas
        if (heldTool == null || !heldTool.getItemId().startsWith("Infinity_Nexus_BuildersWands_SymmetryWand")) {
            return SymmetryResult.failure(SymmetryResult.ErrorType.INVALID_WAND);
        }

        String tierName = extractTierName(heldTool.getItemId());
        BuilderWandConfig.WandTier tier = BuilderWandConfig.getTierById(tierName);
        if (tier == null) {
            return SymmetryResult.failure(SymmetryResult.ErrorType.INVALID_TIER);
        }

        UUIDComponent uuidComp = store.getComponent(ref, UUIDComponent.getComponentType());
        if (uuidComp == null) {
            return SymmetryResult.failure(SymmetryResult.ErrorType.INVALID_PLAYER);
        }

        String uuid = uuidComp.getUuid().toString();
        boolean isCreative = player.getGameMode() == GameMode.Creative;

        // Verificar configuração de simetria
        PlayerSymmetryConfig symmetryConfig = BuilderWand.getInstance().getPlayerSymmetryConfig();
        Vector3i centerPos = symmetryConfig.getPlayerPosition(uuid);
        int multiplier = symmetryConfig.getPlayerMultiplier(uuid);

        if (centerPos == null) {
            return SymmetryResult.failure(SymmetryResult.ErrorType.NO_CENTER);
        }

        if (multiplier < 1) {
            return SymmetryResult.failure(SymmetryResult.ErrorType.NO_MULTIPLIER);
        }

        // Obter target
        WandMathUtils.WandTarget target = WandMathUtils.getWandTarget(player, store, ref);
        if (target == null) {
            return SymmetryResult.failure(SymmetryResult.ErrorType.NO_TARGET);
        }

        // Calcular posição de colocação
        Vector3i placePos = new Vector3i(
                target.blockPos().x + target.face().x,
                target.blockPos().y + target.face().y,
                target.blockPos().z + target.face().z
        );

        // Verificar distância do centro
        if (!isWithinRange(placePos, centerPos)) {
            int distance = Math.abs(placePos.x - centerPos.x) + Math.abs(placePos.z - centerPos.z);
            return SymmetryResult.failure(SymmetryResult.ErrorType.TOO_FAR, distance);
        }

        // Obter bloco de origem
        BlockType sourceType = WandMathUtils.getBlockType(
                world, target.blockPos().x, target.blockPos().y, target.blockPos().z);
        if (sourceType == null) {
            return SymmetryResult.failure(SymmetryResult.ErrorType.INVALID_SOURCE_BLOCK);
        }

        String fallbackBlock = sourceType.getId();

        // Obter blocos selecionados
        List<String> selectedBlocks = BuilderWand.getInstance()
                .getPlayerBlockConfig().getPlayerBlocks(uuid);

        // Calcular blocos disponíveis e escolher bloco
        SymmetryBlockSelection blockSelection = selectBlockToPlace(
                player, selectedBlocks, fallbackBlock, tier, isCreative);

        if (!blockSelection.isSuccess()) {
            return SymmetryResult.failure(blockSelection.getErrorType(), blockSelection.getErrorBlock());
        }

        // Calcular blocos necessários
        int blocksNeeded = 1 + multiplier; // 1 original + N simétricas

        // Verificar se tem blocos suficientes
        if (!isCreative) {
            int availableCount = blockSelection.getAvailableCount();
            if (availableCount < blocksNeeded) {
                return SymmetryResult.failure(SymmetryResult.ErrorType.NOT_ENOUGH_BLOCKS,
                        blocksNeeded, availableCount, blockSelection.getBlockId());
            }
        }

        // Calcular todas as posições simétricas
        List<Vector3i> allPositions = calculateSymmetryPositions(placePos, centerPos, multiplier);

        // Filtrar posições válidas
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        List<Vector3i> validPositions = filterValidPositions(world, allPositions, transform, tier);

        if (validPositions.isEmpty()) {
            return SymmetryResult.failure(SymmetryResult.ErrorType.NO_VALID_POSITIONS);
        }

        // Limitar pela quantidade de blocos disponíveis
        int maxBlocksToPlace = Math.min(validPositions.size(),
                isCreative ? Integer.MAX_VALUE : blockSelection.getAvailableCount());

        if (maxBlocksToPlace <= 0) {
            return SymmetryResult.failure(SymmetryResult.ErrorType.NO_BLOCKS_AVAILABLE);
        }

        List<Vector3i> positionsToPlace = validPositions.subList(0, maxBlocksToPlace);

        return SymmetryResult.success(uuid, target, placePos, centerPos, multiplier,
                blockSelection.getBlockId(), blockSelection.getAvailableCount(),
                positionsToPlace, tier, isCreative);
    }

    /**
     * Executa a colocação simétrica dos blocos
     */
    public static SymmetryExecutionResult executeSymmetry(World world,
                                                          SymmetryResult result,
                                                          TransformComponent transform,
                                                          PlayerRef playerRef) {

        List<Vector3i> placedPositions = new ArrayList<>();
        int placed = 0;
        String blockToPlace = result.getBlockToPlace();

        for (Vector3i pos : result.getPositionsToPlace()) {
            // Validações de permissão e colisão
            if (!CanPlaceOrClaim.canPlayerBuildAt(playerRef, world, pos)) {
                Logger.debug("Skipping symmetry pos %s: permission denied", pos);
                continue;
            }

            if (transform != null && WandMathUtils.isBlockOccupiedByPlayer(
                    transform.getPosition(), pos.x, pos.y, pos.z)) {
                Logger.debug("Skipping symmetry pos %s: occupied by player", pos);
                continue;
            }

            // Colocar bloco
            try {
                if (SetBlock.setBlockAt(world, pos, blockToPlace, playerRef)) {
                    placedPositions.add(pos);
                    placed++;
                }
            } catch (Exception e) {
                Logger.error("Error at symmetry setBlock at " + pos, e);
            }
        }

        return new SymmetryExecutionResult(placed, placedPositions);
    }

    // ============ MÉTODOS AUXILIARES ============

    private static String extractTierName(String itemId) {
        return itemId.replace("Infinity_Nexus_BuildersWands_SymmetryWand", "").toLowerCase();
    }

    private static boolean isWithinRange(Vector3i placePos, Vector3i centerPos) {
        int distance = Math.abs(placePos.x - centerPos.x) + Math.abs(placePos.z - centerPos.z);
        return distance <= MAX_SYMMETRY_DISTANCE;
    }

    /**
     * Calcula posições simétricas baseado no centro e multiplicador
     */
    public static List<Vector3i> calculateSymmetryPositions(Vector3i placePos, Vector3i centerPos, int multiplier) {
        List<Vector3i> positions = new ArrayList<>();

        // Posição original
        positions.add(placePos);

        // Delta do centro
        int deltaX = placePos.x - centerPos.x;
        int deltaZ = placePos.z - centerPos.z;

        // Posições simétricas
        for (int i = 1; i <= multiplier; i++) {
            int mirroredX = centerPos.x - (deltaX * i);
            int mirroredZ = centerPos.z - (deltaZ * i);
            Vector3i mirroredPos = new Vector3i(mirroredX, placePos.y, mirroredZ);

            if (isWithinRange(mirroredPos, centerPos)) {
                positions.add(mirroredPos);
            }
        }

        return positions;
    }

    /**
     * Filtra posições válidas para colocação
     */
    private static List<Vector3i> filterValidPositions(World world,
                                                       List<Vector3i> positions,
                                                       TransformComponent transform,
                                                       BuilderWandConfig.WandTier tier) {
        List<Vector3i> valid = new ArrayList<>();

        for (Vector3i pos : positions) {
            // Limites do mundo
            if (pos.y < 0 || pos.y >= 320 ||
                    pos.x < -30000000 || pos.x > 30000000 ||
                    pos.z < -30000000 || pos.z > 30000000) {
                continue;
            }

            // Colisão com jogador
            if (transform != null && WandMathUtils.isBlockOccupiedByPlayer(
                    transform.getPosition(), pos.x, pos.y, pos.z)) {
                continue;
            }

            // Verificar se pode substituir
            BlockType existing = WandMathUtils.getBlockType(world, pos.x, pos.y, pos.z);
            if (existing != null && !tier.canReplaceBlock(existing.getId())) {
                continue;
            }

            valid.add(pos);
        }

        return valid;
    }

    /**
     * Seleciona qual bloco colocar baseado na configuração do jogador
     */
    private static SymmetryBlockSelection selectBlockToPlace(Player player,
                                                             List<String> selectedBlocks,
                                                             String fallbackBlock,
                                                             BuilderWandConfig.WandTier tier,
                                                             boolean isCreative) {

        if (!selectedBlocks.isEmpty()) {
            Map<String, Integer> availableBlocks = new LinkedHashMap<>();

            for (String blockId : selectedBlocks) {
                if (!tier.canPlaceBlock(blockId)) {
                    return SymmetryBlockSelection.failure(
                            SymmetryResult.ErrorType.BLOCK_NOT_ALLOWED, blockId);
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

            if (!isCreative && availableBlocks.isEmpty()) {
                return SymmetryBlockSelection.failure(
                        SymmetryResult.ErrorType.NO_INVENTORY_BLOCKS,
                        String.join(", ", selectedBlocks));
            }

            // Escolher bloco
            String selectedBlock;
            int availableCount;

            if (availableBlocks.size() == 1) {
                selectedBlock = availableBlocks.keySet().iterator().next();
                availableCount = availableBlocks.get(selectedBlock);
            } else {
                // Distribuição ponderada
                List<String> weightedList = new ArrayList<>();
                for (Map.Entry<String, Integer> entry : availableBlocks.entrySet()) {
                    int count = Math.min(entry.getValue(), 64);
                    for (int i = 0; i < count; i++) {
                        weightedList.add(entry.getKey());
                    }
                }
                Collections.shuffle(weightedList);
                selectedBlock = weightedList.get(0);
                availableCount = availableBlocks.get(selectedBlock);
            }

            return SymmetryBlockSelection.success(selectedBlock, availableCount);

        } else {
            // Usar bloco olhado
            if (!tier.canPlaceBlock(fallbackBlock)) {
                return SymmetryBlockSelection.failure(
                        SymmetryResult.ErrorType.BLOCK_NOT_ALLOWED, fallbackBlock);
            }

            if (isCreative) {
                return SymmetryBlockSelection.success(fallbackBlock, Integer.MAX_VALUE);
            } else {
                int count = InventoryUtils.countItems(player.getInventory(), fallbackBlock);
                if (count <= 0) {
                    return SymmetryBlockSelection.failure(
                            SymmetryResult.ErrorType.NO_FALLBACK_BLOCKS, fallbackBlock);
                }
                return SymmetryBlockSelection.success(fallbackBlock, count);
            }
        }
    }


    public static void invalidatePlayerCache(Ref<EntityStore> playerRef) {
        playerCache.remove(playerRef);
    }

    // ============ CLASSES DE RESULTADO ============

    public static class SymmetryResult {
        private final boolean success;
        private final String playerUuid;
        private final WandMathUtils.WandTarget target;
        private final Vector3i placePos;
        private final Vector3i centerPos;
        private final int multiplier;
        private final String blockToPlace;
        private final int availableBlocks;
        private final List<Vector3i> positionsToPlace;
        private final BuilderWandConfig.WandTier tier;
        private final boolean isCreative;
        private final ErrorType errorType;
        private final String errorBlock;
        private final int errorDistance;
        private final int errorNeeded;
        private final int errorAvailable;

        public enum ErrorType {
            SUCCESS,
            INVALID_WAND,
            INVALID_TIER,
            INVALID_PLAYER,
            NO_CENTER,
            NO_MULTIPLIER,
            NO_TARGET,
            TOO_FAR,
            INVALID_SOURCE_BLOCK,
            BLOCK_NOT_ALLOWED,
            NO_FALLBACK_BLOCKS,
            NO_INVENTORY_BLOCKS,
            NOT_ENOUGH_BLOCKS,
            NO_VALID_POSITIONS,
            NO_BLOCKS_AVAILABLE
        }

        private SymmetryResult(boolean success, String playerUuid, WandMathUtils.WandTarget target,
                               Vector3i placePos, Vector3i centerPos, int multiplier,
                               String blockToPlace, int availableBlocks, List<Vector3i> positionsToPlace,
                               BuilderWandConfig.WandTier tier, boolean isCreative,
                               ErrorType errorType, String errorBlock, int errorDistance,
                               int errorNeeded, int errorAvailable) {
            this.success = success;
            this.playerUuid = playerUuid;
            this.target = target;
            this.placePos = placePos;
            this.centerPos = centerPos;
            this.multiplier = multiplier;
            this.blockToPlace = blockToPlace;
            this.availableBlocks = availableBlocks;
            this.positionsToPlace = positionsToPlace;
            this.tier = tier;
            this.isCreative = isCreative;
            this.errorType = errorType;
            this.errorBlock = errorBlock;
            this.errorDistance = errorDistance;
            this.errorNeeded = errorNeeded;
            this.errorAvailable = errorAvailable;
        }

        public static SymmetryResult success(String playerUuid, WandMathUtils.WandTarget target,
                                             Vector3i placePos, Vector3i centerPos, int multiplier,
                                             String blockToPlace, int availableBlocks,
                                             List<Vector3i> positionsToPlace,
                                             BuilderWandConfig.WandTier tier, boolean isCreative) {
            return new SymmetryResult(true, playerUuid, target, placePos, centerPos, multiplier,
                    blockToPlace, availableBlocks, positionsToPlace, tier, isCreative,
                    ErrorType.SUCCESS, null, 0, 0, 0);
        }

        public static SymmetryResult failure(ErrorType errorType) {
            return new SymmetryResult(false, null, null, null, null, 0,
                    null, 0, null, null, false,
                    errorType, null, 0, 0, 0);
        }

        public static SymmetryResult failure(ErrorType errorType, String errorBlock) {
            return new SymmetryResult(false, null, null, null, null, 0,
                    null, 0, null, null, false,
                    errorType, errorBlock, 0, 0, 0);
        }

        public static SymmetryResult failure(ErrorType errorType, int errorDistance) {
            return new SymmetryResult(false, null, null, null, null, 0,
                    null, 0, null, null, false,
                    errorType, null, errorDistance, 0, 0);
        }

        public static SymmetryResult failure(ErrorType errorType, int needed, int available, String block) {
            return new SymmetryResult(false, null, null, null, null, 0,
                    null, 0, null, null, false,
                    errorType, block, 0, needed, available);
        }

        // Getters
        public boolean isSuccess() { return success; }
        public String getPlayerUuid() { return playerUuid; }
        public WandMathUtils.WandTarget getTarget() { return target; }
        public Vector3i getPlacePos() { return placePos; }
        public Vector3i getCenterPos() { return centerPos; }
        public int getMultiplier() { return multiplier; }
        public String getBlockToPlace() { return blockToPlace; }
        public int getAvailableBlocks() { return availableBlocks; }
        public List<Vector3i> getPositionsToPlace() { return positionsToPlace; }
        public BuilderWandConfig.WandTier getTier() { return tier; }
        public boolean isCreative() { return isCreative; }
        public ErrorType getErrorType() { return errorType; }
        public String getErrorBlock() { return errorBlock; }
        public int getErrorDistance() { return errorDistance; }
        public int getErrorNeeded() { return errorNeeded; }
        public int getErrorAvailable() { return errorAvailable; }
    }

    private static class SymmetryBlockSelection {
        private final boolean success;
        private final String blockId;
        private final int availableCount;
        private final SymmetryResult.ErrorType errorType;
        private final String errorBlock;

        private SymmetryBlockSelection(boolean success, String blockId, int availableCount,
                                       SymmetryResult.ErrorType errorType, String errorBlock) {
            this.success = success;
            this.blockId = blockId;
            this.availableCount = availableCount;
            this.errorType = errorType;
            this.errorBlock = errorBlock;
        }

        public static SymmetryBlockSelection success(String blockId, int availableCount) {
            return new SymmetryBlockSelection(true, blockId, availableCount, null, null);
        }

        public static SymmetryBlockSelection failure(SymmetryResult.ErrorType errorType, String errorBlock) {
            return new SymmetryBlockSelection(false, null, 0, errorType, errorBlock);
        }

        public boolean isSuccess() { return success; }
        public String getBlockId() { return blockId; }
        public int getAvailableCount() { return availableCount; }
        public SymmetryResult.ErrorType getErrorType() { return errorType; }
        public String getErrorBlock() { return errorBlock; }
    }

    public static class SymmetryExecutionResult {
        private final int blocksPlaced;
        private final List<Vector3i> placedPositions;

        public SymmetryExecutionResult(int blocksPlaced, List<Vector3i> placedPositions) {
            this.blocksPlaced = blocksPlaced;
            this.placedPositions = placedPositions;
        }

        public int getBlocksPlaced() { return blocksPlaced; }
        public List<Vector3i> getPlacedPositions() { return placedPositions; }
    }

    private record PreviewCache(Vector3i block, Vector3i face, List<Vector3i> positions) {
        boolean matches(Vector3i otherBlock, Vector3i otherFace) {
            return this.block.equals(otherBlock) && this.face.equals(otherFace);
        }
    }
}