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
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.infinity.nexus.builderwand.BuilderWand;
import com.infinity.nexus.builderwand.config.BuilderWandConfig;
import com.infinity.nexus.builderwand.util.ItemUtils;
import com.infinity.nexus.builderwand.util.Logger;
import com.infinity.nexus.builderwand.util.SpawnParticles;
import com.infinity.nexus.builderwand.util.WandMathUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class BuilderWandProcessor {
    public static final Map<Ref<EntityStore>, PreviewCache> playerCache = new ConcurrentHashMap<>();

    public BuilderWandProcessor(Player player, World world, Store<EntityStore> store, Ref<EntityStore> ref) {
        int effectiveLimit;
        List<Vector3i> allConnectedBlocks;
        Vector3i solidBlockPos;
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

        int hitBlockId = WandMathUtils.getBlockId(world, target.blockPos().x, target.blockPos().y, target.blockPos().z);
        if (hitBlockId == 0) {
            solidBlockPos = new Vector3i(target.blockPos().x, target.blockPos().y, target.blockPos().z);
            solidBlockPos.subtract(target.face());
        } else {
            solidBlockPos = target.blockPos();
        }

        BlockType sourceType = WandMathUtils.getBlockType(world, solidBlockPos.x, solidBlockPos.y, solidBlockPos.z);
        Logger.debug("sourceType: " + sourceType);
        if (sourceType == null) {
            playerCache.remove(ref);
            return;
        }

        if (!tier.canPlaceBlock(sourceType.getId())) {
            Logger.debug("Wand tier %s cannot place block %s", tier.getTier(), sourceType.getId());
            playerCache.remove(ref);
            return;
        }

        PreviewCache cache = playerCache.get(ref);
        if (cache != null && cache.matches(solidBlockPos, target.face())) {
            allConnectedBlocks = cache.connectedBlocks();
        } else {
            allConnectedBlocks = WandMathUtils.getConnectedBlocks(world, solidBlockPos, target.face(), tierMaxBlocks,
                    tier);
            playerCache.put(ref, new PreviewCache(solidBlockPos, target.face(), allConnectedBlocks));
        }

        if (allConnectedBlocks.isEmpty()) {
            return;
        }

        int inventoryLimit = Integer.MAX_VALUE;
        Logger.debug("GameMode: " + player.getGameMode());
        if (player.getGameMode() != GameMode.Creative) {
            String uuid = uuidComp.getUuid().toString();
            List<String> selectedBlocks = BuilderWand.getInstance().getPlayerBlockConfig().getPlayerBlocks(uuid);

            if (!selectedBlocks.isEmpty()) {
                int totalBlocks = 0;
                for (String blockId : selectedBlocks) {
                    totalBlocks += ItemUtils.countItems(player.getInventory(), blockId);
                }
                inventoryLimit = totalBlocks;
            } else {
                inventoryLimit = ItemUtils.countItems(player.getInventory(), sourceType.getId());
            }
        }

        effectiveLimit = Math.min(allConnectedBlocks.size(), Math.min(tierMaxBlocks, inventoryLimit));
        Logger.debug("Effective limit: %d (Conn: %d, Max: %d, Inv: %d)", effectiveLimit, allConnectedBlocks.size(), tierMaxBlocks, inventoryLimit);

        if (effectiveLimit <= 0) {
            Logger.debug("Skipping placement: effective limit is 0");
            return;
        }

        List<Vector3i> subsetToRender = allConnectedBlocks.subList(0, effectiveLimit);
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        ArrayList<Vector3i> placementBlocks = new ArrayList<Vector3i>();

        Logger.debug("subsetToRender: " + subsetToRender);
        Logger.debug("transform: " + transform);
        Logger.debug("placementBlocks: " + placementBlocks);

        for (Vector3i pos : subsetToRender) {
            Vector3i targetPos = new Vector3i(pos.x, pos.y, pos.z);
            Logger.debug("targetPos: " + targetPos);
            targetPos.add(target.face());
            Logger.debug("targetPos: " + targetPos);

            if (transform != null && WandMathUtils.isBlockOccupiedByPlayer(transform.getPosition(), targetPos.x, targetPos.y, targetPos.z)) {
                Logger.debug("??? Pass: ");
                continue;
            }

            BlockType existingBlock = WandMathUtils.getBlockType(world, targetPos.x, targetPos.y, targetPos.z);
            Logger.debug("existingBlock: " + existingBlock);
            if (existingBlock != null && !tier.canReplaceBlock(existingBlock.getId())) {
                continue;
            }

            placementBlocks.add(targetPos);
        }

        if (placementBlocks.isEmpty()) {
            Logger.debug("placementBlocks: " + placementBlocks);
            return;
        }

        List<Vector3d> finalPoints = WandMathUtils.generateParticlePoints(placementBlocks, 150);
        SpawnParticles.spawnBuilderParticles(finalPoints, store, ref, player);

        Logger.debug("finalPoints: " + finalPoints);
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
