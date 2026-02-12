package com.infinity.nexus.builderwand.processor;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.infinity.nexus.builderwand.BuilderWand;
import com.infinity.nexus.builderwand.config.BuilderWandConfig;
import com.infinity.nexus.builderwand.util.PlayerSymmetryConfig;
import com.infinity.nexus.builderwand.util.SpawnParticles;
import com.infinity.nexus.builderwand.util.WandMathUtils;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class SymmetryWandProcessor {
    public static final Map<Ref<EntityStore>, PreviewCache> playerCache = new ConcurrentHashMap<>();
    private static final int MAX_SYMMETRY_DISTANCE = PlayerSymmetryConfig.getMaxDistance();

    public SymmetryWandProcessor(Player player, World world, Store<EntityStore> store, Ref<EntityStore> ref) {

        ItemStack heldStack = player.getInventory().getItemInHand();

        // Verificar se é a wand de simetria
        if (heldStack == null || !heldStack.getItemId().startsWith("Infinity_Nexus_BuildersWands_SymmetryWand")) {
            this.playerCache.remove(ref);
            return;
        }

        String wandId = heldStack.getItemId();
        String tierName = wandId.replace("Infinity_Nexus_BuildersWands_SymmetryWand", "").toLowerCase();
        BuilderWandConfig.WandTier tier = BuilderWandConfig.getTierById(tierName);

        UUIDComponent uuidComp = store.getComponent(ref, UUIDComponent.getComponentType());
        if (uuidComp == null) {
            return;
        }

        String playerUuid = uuidComp.getUuid().toString();

        // Verificar configuração de simetria
        PlayerSymmetryConfig symmetryConfig = BuilderWand.getInstance().getPlayerSymmetryConfig();
        Vector3i centerPos = symmetryConfig.getPlayerPosition(playerUuid);
        int multiplier = symmetryConfig.getPlayerMultiplier(playerUuid);

        // Se não tem configuração de simetria, não mostrar preview
        if (centerPos == null || multiplier < 1) {
            this.playerCache.remove(ref);
            return;
        }

        WandMathUtils.WandTarget target = WandMathUtils.getWandTarget(player, store, ref);
        if (target == null) {
            this.playerCache.remove(ref);
            return;
        }

        // Calcular posição onde o bloco seria colocado
        Vector3i placePos = new Vector3i(
                target.blockPos().x + target.face().x,
                target.blockPos().y + target.face().y,
                target.blockPos().z + target.face().z
        );

        // Verificar distância do centro
        int distanceFromCenter = Math.abs(placePos.x - centerPos.x) + Math.abs(placePos.z - centerPos.z);
        if (distanceFromCenter > MAX_SYMMETRY_DISTANCE) {
            this.playerCache.remove(ref);
            return;
        }

        BlockType sourceType = WandMathUtils.getBlockType(
                world,
                target.blockPos().x,
                target.blockPos().y,
                target.blockPos().z
        );
        if (sourceType == null) {
            this.playerCache.remove(ref);
            return;
        }

        if (!tier.canPlaceBlock(sourceType.getId())) {
            this.playerCache.remove(ref);
            return;
        }

        // ====== CALCULAR POSIÇÕES SIMÉTRICAS PARA PREVIEW ======
        List<Vector3i> placementBlocks = new ArrayList<>();

        // Adicionar posição original
        placementBlocks.add(placePos);

        // Calcular delta do centro
        int deltaX = placePos.x - centerPos.x;
        int deltaZ = placePos.z - centerPos.z;

        // Adicionar posições simétricas
        for (int i = 1; i <= multiplier; i++) {
            int mirroredX = centerPos.x - (deltaX * i);
            int mirroredZ = centerPos.z - (deltaZ * i);
            Vector3i mirroredPos = new Vector3i(mirroredX, placePos.y, mirroredZ);

            // Verificar alcance
            int distance = Math.abs(mirroredX - centerPos.x) + Math.abs(mirroredZ - centerPos.z);
            if (distance <= MAX_SYMMETRY_DISTANCE) {
                placementBlocks.add(mirroredPos);
            }
        }

        if (placementBlocks.isEmpty()) {
            return;
        }

        // Verificar limites do mundo e colisões
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        List<Vector3i> validPositions = new ArrayList<>();

        for (Vector3i pos : placementBlocks) {
            // Verificar limites do mundo
            if (pos.y < 0 || pos.y >= 320 ||
                    pos.x < -30000000 || pos.x > 30000000 ||
                    pos.z < -30000000 || pos.z > 30000000) {
                continue;
            }

            // Verificar colisão com jogador
            if (transform != null && WandMathUtils.isBlockOccupiedByPlayer(transform.getPosition(), pos.x, pos.y, pos.z)) {
                continue;
            }

            // Verificar se pode substituir
            BlockType existing = WandMathUtils.getBlockType(world, pos.x, pos.y, pos.z);
            if (existing != null && !tier.canReplaceBlock(existing.getId())) {
                continue;
            }

            validPositions.add(pos);
        }

        if (validPositions.isEmpty()) {
            return;
        }

        // Gerar partículas de preview
        List<Vector3d> finalPoints = WandMathUtils.generateParticlePoints(validPositions, 150);
        SpawnParticles.spawnSymmetryParticles(finalPoints, store, ref, player);
    }

    public static void invalidatePlayerCache(Ref<EntityStore> playerRef) {
        playerCache.remove(playerRef);
    }

    private record PreviewCache(Vector3i block, Vector3i face, List<Vector3i> connectedBlocks) {
        boolean matches(Vector3i otherBlock, Vector3i otherFace) {
            return this.block.equals(otherBlock) && this.face.equals(otherFace);
        }
    }
}