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
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.infinity.nexus.builderwand.BuilderWand;
import com.infinity.nexus.builderwand.config.BuilderWandConfig;
import com.infinity.nexus.builderwand.util.Logger;
import com.infinity.nexus.builderwand.util.SpawnParticles;
import com.infinity.nexus.builderwand.util.WandMathUtils;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ReplaceWandProcessor {
    public static final Map<Ref<EntityStore>, ReplacePreviewCache> playerCache = new ConcurrentHashMap<>();

    public ReplaceWandProcessor(Player player, World world, Store<EntityStore> store, Ref<EntityStore> ref) {
        ItemStack heldStack = player.getInventory().getItemInHand();

        // VERIFICAÇÃO CORRIGIDA: Verificar se é a wand de substituição
        if (heldStack == null || !heldStack.getItemId().startsWith("Infinity_Nexus_BuildersWands_ReplaceWand")) {
            this.playerCache.remove(ref);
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
            this.playerCache.remove(ref);
            return;
        }

        Logger.debug("ReplaceWand: Player %s targeting block at %s", player.getDisplayName(), target.blockPos());

        // Obter tipo do bloco clicado
        BlockType targetBlockType = WandMathUtils.getBlockType(
                world,
                target.blockPos().x,
                target.blockPos().y,
                target.blockPos().z);

        if (targetBlockType == null) {
            this.playerCache.remove(ref);
            return;
        }

        String blockToReplace = targetBlockType.getId();

// Verificar blacklist - bloco que será substituído
        if (config.isBlockBlacklistedForReplaceWand(blockToReplace)) {
            Logger.debug("ReplaceWand: Block %s is blacklisted and cannot be replaced", blockToReplace);
            this.playerCache.remove(ref);
            return;
        }

// Obter blocos de substituição do PlayerBlockConfig
        String uuid = uuidComp.getUuid().toString();
        List<String> replacementBlocks = BuilderWand.getInstance().getPlayerBlockConfig().getPlayerBlocks(uuid);

        if (replacementBlocks.isEmpty()) {
            Logger.debug("ReplaceWand: No replacement blocks configured for player");
            this.playerCache.remove(ref);
            return;
        }

// Encontrar primeiro bloco de substituição válido
        String replacementBlockId = null;
        boolean isCreative = player.getGameMode() == GameMode.Creative;

        for (String blockId : replacementBlocks) {
            // Pular blocos que estão na blacklist
            if (config.isBlockBlacklistedForReplaceWand(blockId)) {
                Logger.debug("ReplaceWand: Replacement block %s is blacklisted and cannot be used", blockId);
                continue;
            }

            // Criativo: qualquer bloco válido serve
            if (isCreative) {
                replacementBlockId = blockId;
                break;
            }

            // Survival: precisa ter o bloco no inventário
            int available = countItems(player.getInventory(), blockId);
            if (available > 0) {
                replacementBlockId = blockId;
                break;
            }
        }

// Se não encontrou nenhum bloco válido
        if (replacementBlockId == null) {
            Logger.debug("ReplaceWand: No valid replacement blocks found (all blacklisted or no items in inventory)");
            this.playerCache.remove(ref);
            return;
        }

        if (replacementBlockId == null) {
            Logger.debug("ReplaceWand: No valid replacement blocks available");
            this.playerCache.remove(ref);
            return;
        }

        // Verificar limites da configuração
        int maxRange = config.getReplaceWandMaxRange();
        int maxBlocks = config.getReplaceWandMaxBlocks();

        // Contar blocos disponíveis (survival apenas)
        int availableReplacementBlocks = isCreative ? Integer.MAX_VALUE
                : countItems(player.getInventory(), replacementBlockId);

        if (!isCreative && availableReplacementBlocks <= 0) {
            this.playerCache.remove(ref);
            return;
        }

        // Limitar pelo inventário
        maxBlocks = Math.min(maxBlocks, availableReplacementBlocks);

        List<Vector3i> blocksToReplace;
        // Cache para evitar recálculos pesados a cada tick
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

        // Gerar pontos de partículas igual à Builder Wand (mais densidade e estilo)
        List<Vector3d> particlePoints = WandMathUtils.generateParticlePoints(blocksToReplace, 150);
        SpawnParticles.spawnReplacerParticles(particlePoints, store, ref, player);
    }

    private List<Vector3i> findBlocksToReplace(World world, Vector3i center,
            String blockId, int maxRange, int maxBlocks) {
        List<Vector3i> positions = new ArrayList<>();
        Queue<Vector3i> queue = new LinkedList<>();
        Set<Vector3i> visited = new HashSet<>();

        queue.add(center);
        visited.add(center);

        while (!queue.isEmpty() && positions.size() < maxBlocks) {
            Vector3i current = queue.poll();

            // Verificar tipo do bloco
            BlockType type = WandMathUtils.getBlockType(world, current.x, current.y, current.z);
            if (type != null && type.getId().equals(blockId)) {
                positions.add(current);

                // Adicionar vizinhos (26 direções)
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dy == 0 && dz == 0)
                                continue;

                            Vector3i neighbor = new Vector3i(current.x + dx, current.y + dy, current.z + dz);

                            // Verificar limites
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

    private int countItems(com.hypixel.hytale.server.core.inventory.Inventory inv, String itemId) {
        int count = 0;
        for (int i = 0; i < inv.getHotbar().getCapacity(); i++) {
            ItemStack stack = inv.getHotbar().getItemStack((short) i);
            if (stack != null && stack.getItemId().equals(itemId)) {
                count += stack.getQuantity();
            }
        }
        for (int i = 0; i < inv.getStorage().getCapacity(); i++) {
            ItemStack stack = inv.getStorage().getItemStack((short) i);
            if (stack != null && stack.getItemId().equals(itemId)) {
                count += stack.getQuantity();
            }
        }
        return count;
    }

    public static void invalidatePlayerCache(Ref<EntityStore> playerRef) {
        playerCache.remove(playerRef);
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