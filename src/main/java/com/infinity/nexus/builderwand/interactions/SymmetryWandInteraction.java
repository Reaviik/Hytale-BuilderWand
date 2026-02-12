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
import com.hypixel.hytale.server.core.inventory.Inventory;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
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
import com.infinity.nexus.builderwand.config.BuilderWandConfig;
import com.infinity.nexus.builderwand.processor.SymmetryWandProcessor;
import com.infinity.nexus.builderwand.util.*;

import javax.annotation.Nonnull;
import java.awt.Color;
import java.util.*;

public class SymmetryWandInteraction extends Interaction {
    public static final BuilderCodec<SymmetryWandInteraction> CODEC = BuilderCodec.builder(
            SymmetryWandInteraction.class,
            SymmetryWandInteraction::new,
            Interaction.ABSTRACT_CODEC).build();

    public SymmetryWandInteraction() {
    }

    public SymmetryWandInteraction(String id) {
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

        // Verificar se é a wand de simetria
        if (heldTool == null || !heldTool.getItemId().startsWith("Infinity_Nexus_BuildersWands_SymmetryWand")) {
            return;
        }

        // Verificar durabilidade
        if (!isCreative && heldTool.getMaxDurability() > 0 && heldTool.getDurability() <= 1) {
            if (playerRef != null) {
                playSound(playerRef, "SFX_Hit_Stone", 0.5f, 0.5f);
            }
            player.sendMessage(Message.translation("server.message.Infinity_Nexus_BuildersWands.durability_broken")
                    .color(Color.RED));
            return;
        }

        String tierName = extractTierName(heldTool.getItemId());
        BuilderWandConfig.WandTier tier = BuilderWandConfig.getTierById(tierName);
        boolean consumesDurability = tier != null && tier.isConsumeDurability();

        // Modo agachado = UNDO
        MovementStatesComponent movement = store.getComponent(ref, MovementStatesComponent.getComponentType());
        if (movement != null && movement.getMovementStates().crouching) {
            handleUndoMode(player, world, uuid, playerRef);
            return;
        }

        Logger.debug("SymmetryWand triggered by %s", player.getDisplayName());

        // PREPARAR simetria via Processor
        SymmetryWandProcessor.SymmetryResult result = SymmetryWandProcessor.prepareSymmetry(
                player, world, store, ref);

        if (!result.isSuccess()) {
            handleFailure(player, result);
            SymmetryWandProcessor.invalidatePlayerCache(ref);
            return;
        }

        // EXECUTAR simetria via Processor
        SymmetryWandProcessor.SymmetryExecutionResult executionResult =
                SymmetryWandProcessor.executeSymmetry(world, result, transform, playerRef);

        if (executionResult.getBlocksPlaced() <= 0) {
            player.sendMessage(Message
                    .translation("server.message.Infinity_Nexus_BuildersWands.no_blocks_placed")
                    .color(Color.RED));
            SymmetryWandProcessor.invalidatePlayerCache(ref);
            return;
        }

        // Gerenciar inventário (apenas Survival)
        if (!result.isCreative()) {
            // Remover blocos usados
            InventoryUtils.removeItems(player.getInventory(), result.getBlockToPlace(), executionResult.getBlocksPlaced());

            // Desgastar ferramenta
            if (consumesDurability) {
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
        UndoSystem.UndoAction action = new UndoSystem.UndoAction(
                result.getBlockToPlace(),
                executionResult.getPlacedPositions()
        );
        plugin.getUndoSystem().addAction(uuid, action);

        // Mensagem de sucesso
        sendSuccessMessage(player, executionResult, result);

        SymmetryWandProcessor.invalidatePlayerCache(ref);
    }

    private void handleFailure(Player player, SymmetryWandProcessor.SymmetryResult result) {
        switch (result.getErrorType()) {
            case NO_CENTER:
                player.sendMessage(Message.translation("server.message.Infinity_Nexus_BuildersWands.symmetry_no_center")
                        .color(Color.RED));
                break;

            case NO_MULTIPLIER:
                player.sendMessage(Message.translation("server.message.Infinity_Nexus_BuildersWands.symmetry_no_multiplier")
                        .color(Color.RED));
                break;

            case TOO_FAR:
                player.sendMessage(Message
                        .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.symmetry_too_far")
                                .getAnsiMessage()
                                .replace("%distance%", String.valueOf(result.getErrorDistance()))
                                .replace("%max%", String.valueOf(SymmetryWandProcessor.MAX_SYMMETRY_DISTANCE)))
                        .color(Color.RED));
                break;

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

            case NOT_ENOUGH_BLOCKS:
                player.sendMessage(Message
                        .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.not_enough_blocks")
                                .getAnsiMessage()
                                .replace("%needed%", String.valueOf(result.getErrorNeeded()))
                                .replace("%available%", String.valueOf(result.getErrorAvailable()))
                                .replace("%block%", result.getErrorBlock()))
                        .color(Color.RED));
                break;

            case INVALID_SOURCE_BLOCK:
            case NO_TARGET:
                player.sendMessage(
                        Message.translation("server.message.Infinity_Nexus_BuildersWands.invalid_target")
                                .color(Color.RED));
                break;

            default:
                Logger.debug("Symmetry failed: {}", result.getErrorType());
        }
    }

    private void handleUndoMode(Player player, World world, String playerUuid, PlayerRef playerRef) {
        UndoSystem undoSystem = BuilderWand.getInstance().getUndoSystem();
        if (undoSystem == null) return;

        UndoSystem.UndoAction lastAction = undoSystem.popLastAction(playerUuid);
        if (lastAction == null) return;

        List<Vector3i> positions = lastAction.getPositions();
        int blocksRemoved = 0;

        for (Vector3i pos : positions) {
            try {
                String currentBlockId = world.getBlockType(pos).getId();
                if (currentBlockId != null) {
                    world.breakBlock(pos.x, pos.y, pos.z, 0);
                    blocksRemoved++;

                    if (player.getGameMode() != GameMode.Creative) {
                       InventoryUtils.giveBlockToPlayer(player, currentBlockId, 1);
                    }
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
                                    SymmetryWandProcessor.SymmetryExecutionResult executionResult,
                                    SymmetryWandProcessor.SymmetryResult result) {

        player.sendMessage(Message
                .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.symmetry_placed")
                        .getAnsiMessage()
                        .replace("%count%", String.valueOf(executionResult.getBlocksPlaced()))
                        .replace("%multiplier%", String.valueOf(result.getMultiplier()))
                        .replace("%center_x%", String.valueOf(result.getCenterPos().x))
                        .replace("%center_z%", String.valueOf(result.getCenterPos().z)))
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

    private String extractTierName(String itemId) {
        return itemId.replace("Infinity_Nexus_BuildersWands_SymmetryWand", "").toLowerCase();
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