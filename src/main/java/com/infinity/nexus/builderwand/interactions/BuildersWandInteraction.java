package com.infinity.nexus.builderwand.interactions;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.protocol.*;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler.Cooldown;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.data.Collector;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.infinity.nexus.builderwand.BuilderWand;
import com.infinity.nexus.builderwand.processor.BuilderWandProcessor;
import com.infinity.nexus.builderwand.util.*;

import javax.annotation.Nonnull;
import java.awt.Color;
import java.util.*;

public class BuildersWandInteraction extends Interaction {
    public static final BuilderCodec<BuildersWandInteraction> CODEC = BuilderCodec.builder(
            BuildersWandInteraction.class,
            BuildersWandInteraction::new,
            Interaction.ABSTRACT_CODEC).build();

    public BuildersWandInteraction() {
    }

    public BuildersWandInteraction(String id) {
        super(id);
    }

    public WaitForDataFrom getWaitForDataFrom() {
        return WaitForDataFrom.Client;
    }

    protected void tick0(boolean firstRun, float time,
                         @Nonnull InteractionType type,
                         @Nonnull InteractionContext context,
                         @Nonnull CooldownHandler cooldownHandler) {

        if (!firstRun) return;

        // Cooldown
        String rootId = context.getRootInteractionId(type);
        if (rootId != null) {
            Cooldown c = cooldownHandler.getCooldown(rootId);
            if (c != null) c.setCooldownMax(0.05f);
        }

        CommandBuffer cmd = context.getCommandBuffer();
        if (cmd == null) return;

        Ref<EntityStore> ref = context.getOwningEntity();
        if (ref == null) return;

        Player player = (Player) cmd.getComponent(ref, Player.getComponentType());
        if (player == null) return;

        World world = Universe.get()
                .getWorlds()
                .get(player.getPlayerConfigData().getWorld());
        if (world == null) return;

        Store<EntityStore> store = world.getEntityStore().getStore();
        BuilderWand plugin = BuilderWand.getInstance();
        if (plugin == null) return;

        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        UUIDComponent uuidComp = store.getComponent(ref, UUIDComponent.getComponentType());
        if (uuidComp == null) return;

        String uuid = uuidComp.getUuid().toString();
        ItemStack heldTool = player.getInventory().getItemInHand();
        boolean isCreative = player.getGameMode() == GameMode.Creative;

        // Verificar durabilidade
        if (!isCreative && heldTool != null &&
                heldTool.getMaxDurability() > 0 &&
                heldTool.getDurability() <= 0) {

            if (playerRef != null) {
                playSound(playerRef, "SFX_Hit_Stone", 0.5f, 0.5f);
            }
            player.sendMessage(Message.translation("server.message.Infinity_Nexus_BuildersWands.durability_broken")
                    .color(Color.RED));
            return;
        }

        // Verificar se está agachado (modo UNDO)
        MovementStatesComponent movement = store.getComponent(ref, MovementStatesComponent.getComponentType());
        if (movement != null && movement.getMovementStates().crouching) {
            handleUndoMode(player, uuid, playerRef);
            return;
        }

        Logger.debug("BuildersWand triggered by %s", player.getDisplayName());

        // PREPARAR construção via Processor
        BuilderWandProcessor.BuildResult buildData = BuilderWandProcessor.prepareBuild(
                player, world, store, ref);

        if (!buildData.isSuccess()) {
            handleBuildFailure(player, buildData);
            BuilderWandProcessor.invalidatePlayerCache(ref);
            return;
        }

        // EXECUTAR construção via Processor
        BuilderWandProcessor.BuildExecutionResult executionResult =
                BuilderWandProcessor.executeBuild(world, buildData, transform, playerRef);

        if (executionResult.getBlocksPlaced() <= 0) {
            player.sendMessage(Message
                    .translation("server.message.Infinity_Nexus_BuildersWands.no_blocks_placed")
                    .color(Color.RED));
            BuilderWandProcessor.invalidatePlayerCache(ref);
            return;
        }

        // Gerenciar inventário (apenas Survival)
        if (!buildData.isCreative()) {
            // Remover itens usados
            for (Map.Entry<String, Integer> entry : executionResult.getBlocksPlacedCount().entrySet()) {
                InventoryUtils.removeItems(player.getInventory(), entry.getKey(), entry.getValue());
            }

            // Desgastar ferramenta
            if (buildData.getTier().isConsumeDurability()) {
                ItemStack tool = player.getInventory().getItemInHand();
                if (tool != null && !tool.isEmpty()) {
                    player.updateItemStackDurability(
                            ref,
                            tool,
                            player.getInventory().getHotbar(),
                            player.getInventory().getActiveHotbarSlot(),
                            -executionResult.getBlocksPlaced(),
                            store);
                    player.sendInventory();
                }
            }
        }

        // Feedback sonoro
        playSound(playerRef, "SFX_Default_Build", 3.0f, 1.0f);

        // Criar ação de UNDO
        String undoBlockId = buildData.getAvailableBlocks().keySet().iterator().next();
        UndoSystem.UndoAction action = new UndoSystem.UndoAction(
                undoBlockId,
                executionResult.getPlacedPositions()
        );
        plugin.getUndoSystem().addAction(uuid, action);

        // Mensagem de sucesso
        sendSuccessMessage(player, executionResult, buildData);

        BuilderWandProcessor.invalidatePlayerCache(ref);
    }

    private void handleBuildFailure(Player player, BuilderWandProcessor.BuildResult result) {
        switch (result.getErrorType()) {
            case BLOCK_NOT_ALLOWED:
                player.sendMessage(Message
                        .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.not_allowed_block")
                                .getAnsiMessage().replace("%s", result.getErrorBlock()))
                        .color(Color.RED));
                break;

            case NO_FALLBACK_BLOCKS:
                player.sendMessage(Message
                        .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.no_fallback_blocks")
                                .getAnsiMessage().replace("%s", result.getErrorBlock()))
                        .color(Color.RED));
                break;

            case NO_INVENTORY_BLOCKS:
                player.sendMessage(Message
                        .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.no_inventory_blocks")
                                .getAnsiMessage().replace("%s", result.getErrorBlock()))
                        .color(Color.RED));
                break;

            case NO_TARGET:
            case INVALID_TARGET_BLOCK:
            case INVALID_SOURCE_BLOCK:
                player.sendMessage(
                        Message.translation("server.message.Infinity_Nexus_BuildersWands.invalid_target")
                                .color(Color.RED));
                break;

            case NO_CONNECTED_BLOCKS:
                // Silêncio - não é erro, só não tem blocos conectados
                break;

            default:
                Logger.debug("Build failed: {}", result.getErrorType());
        }
    }

    private void handleUndoMode(Player player, String playerUuid, PlayerRef playerRef) {
        UndoSystem undoSystem = BuilderWand.getInstance().getUndoSystem();
        if (undoSystem == null) return;

        UndoSystem.UndoAction lastAction = undoSystem.popLastAction(playerUuid);
        if (lastAction == null) return;

        World world = Universe.get().getWorlds().get(player.getPlayerConfigData().getWorld());
        if (world == null) return;

        List<Vector3i> positions = lastAction.getPositions();
        int blocksRemoved = 0;

        for (Vector3i pos : positions) {
            if (!CanPlaceOrClaim.canPlayerBuildAt(playerRef, world, pos)) {
                Logger.debug("Cannot undo at [%d, %d, %d]: no permission", pos.x, pos.y, pos.z);
                continue;
            }

            try {
                String currentBlockId = world.getBlockType(pos).getId();
                world.breakBlock(pos.x, pos.y, pos.z, 0);
                blocksRemoved++;

                if (player.getGameMode() != GameMode.Creative) {
                    InventoryUtils.giveBlockToPlayer(player, currentBlockId, 1);
                }
            } catch (Exception e) {
                Logger.error("Error undoing block at " + pos, e);
            }
        }

        if (blocksRemoved > 0 && playerRef != null) {
            playSound(playerRef, "SFX_Block_Break_Stone", 1.0f, 0.8f);
        }

        sendUndoMessage(player, undoSystem, blocksRemoved, playerUuid);
    }

    private void sendSuccessMessage(Player player,
                                    BuilderWandProcessor.BuildExecutionResult executionResult,
                                    BuilderWandProcessor.BuildResult buildData) {

        int placed = executionResult.getBlocksPlaced();
        Map<String, Integer> blocksPlacedCount = executionResult.getBlocksPlacedCount();
        String fallbackBlock = buildData.getFallbackBlock();
        List<String> selectedBlocks = BuilderWand.getInstance()
                .getPlayerBlockConfig().getPlayerBlocks(buildData.getPlayerUuid());

        StringBuilder extraInfo = new StringBuilder();

        if (blocksPlacedCount.size() > 1) {
            extraInfo.append(" using ").append(blocksPlacedCount.size()).append(" block types");

            if (blocksPlacedCount.size() <= 5) {
                extraInfo.append(" (");
                int i = 0;
                for (Map.Entry<String, Integer> entry : blocksPlacedCount.entrySet()) {
                    if (i > 0) extraInfo.append(", ");
                    extraInfo.append(entry.getValue()).append("x ").append(entry.getKey());
                    i++;
                }
                extraInfo.append(")");
            }
        } else if (blocksPlacedCount.size() == 1) {
            String blockId = blocksPlacedCount.keySet().iterator().next();
            if (!blockId.equals(fallbackBlock) || !selectedBlocks.isEmpty()) {
                extraInfo.append(" (").append(blockId).append(")");
            }
        }

        player.sendMessage(Message.raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.placed_blocks")
                        .getAnsiMessage()
                        .replace("%d", String.valueOf(placed))
                        .replace("%s", extraInfo.toString()))
                .color(Color.GREEN));
    }

    private void sendUndoMessage(Player player, UndoSystem undoSystem, int blocksRemoved, String playerUuid) {
        BuilderWand plugin = BuilderWand.getInstance();
        int maxUndo = plugin.getConfig().getGlobalUndoHistory();
        int remainingUndo = undoSystem.getUndoCount(playerUuid);

        if (blocksRemoved > 0) {
            player.sendMessage(
                    Message.raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.undo_success")
                                    .getAnsiMessage()
                                    .replace("%s", String.valueOf(blocksRemoved))
                                    .replace("%d/%e", remainingUndo + "/" + maxUndo))
                            .color(Color.YELLOW));
        } else {
            player.sendMessage(
                    Message.raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.undo_no_blocks")
                                    .getAnsiMessage()
                                    .replace("%d/%e", remainingUndo + "/" + maxUndo))
                            .color(Color.ORANGE));
        }
    }

    private void playSound(PlayerRef ref, String sound, float vol, float pitch) {
        try {
            SoundUtil.playSoundEvent2dToPlayer(ref,
                    SoundEvent.getAssetMap().getIndex(sound),
                    SoundCategory.SFX,
                    vol, pitch);
        } catch (Exception exception) {
            // Ignorar
        }
    }
    
    // ============ MÉTODOS OBRIGATÓRIOS DA INTERFACE ============

    protected void simulateTick0(boolean firstRun, float time, @Nonnull InteractionType type,
                                 @Nonnull InteractionContext context, @Nonnull CooldownHandler cooldownHandler) {
    }

    public boolean walk(@Nonnull Collector collector, @Nonnull InteractionContext context) {
        return false;
    }

    public boolean needsRemoteSync() {
        return true;
    }

    @Nonnull
    protected com.hypixel.hytale.protocol.Interaction generatePacket() {
        return new SimpleInteraction();
    }
}