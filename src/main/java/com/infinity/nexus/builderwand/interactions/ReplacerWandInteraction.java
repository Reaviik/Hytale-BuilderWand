package com.infinity.nexus.builderwand.interactions;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.*;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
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
import com.infinity.nexus.builderwand.processor.ReplaceWandProcessor;
import com.infinity.nexus.builderwand.util.InventoryUtils;
import com.infinity.nexus.builderwand.util.Logger;

import javax.annotation.Nonnull;
import java.awt.Color;

public class ReplacerWandInteraction extends Interaction {
    public static final BuilderCodec<ReplacerWandInteraction> CODEC = BuilderCodec.builder(
            ReplacerWandInteraction.class,
            ReplacerWandInteraction::new,
            Interaction.ABSTRACT_CODEC).build();

    public ReplacerWandInteraction() {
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
            if (c != null) c.setCooldownMax(0.1f);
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

        UUIDComponent uuidComp = store.getComponent(ref, UUIDComponent.getComponentType());
        if (uuidComp == null) return;

        ItemStack heldTool = player.getInventory().getItemInHand();
        boolean isCreative = player.getGameMode() == GameMode.Creative;

        // Verificação básica da wand
        if (heldTool == null || !heldTool.getItemId().startsWith("Infinity_Nexus_BuildersWands_ReplaceWand")) {
            return;
        }

        // Verificar durabilidade
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        if (!isCreative && heldTool.getMaxDurability() > 0 && heldTool.getDurability() <= 0) {
            if (playerRef != null) {
                playSound(playerRef, "SFX_Hit_Stone", 0.5f, 0.5f);
            }
            player.sendMessage(Message.translation("server.message.Infinity_Nexus_BuildersWands.durability_broken")
                    .color(Color.RED));
            return;
        }

        Logger.debug("Replacer triggered by %s", player.getDisplayName());

        // PREPARAR substituição via Processor
        ReplaceWandProcessor.ReplaceResult result = ReplaceWandProcessor.prepareReplacement(
                player, world, store, ref);

        // Tratar falhas
        if (!result.isSuccess()) {
            handleFailure(player, result);
            ReplaceWandProcessor.invalidatePlayerCache(ref);
            return;
        }

        // Verificar se encontrou blocos
        if (result.getPositions().isEmpty()) {
            player.sendMessage(
                    Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_no_blocks_found")
                            .color(Color.YELLOW));
            ReplaceWandProcessor.invalidatePlayerCache(ref);
            return;
        }

        // EXECUTAR substituição via Processor
        int replaced = ReplaceWandProcessor.performReplacement(
                world,
                result.getPositions(),
                result.getReplacementBlockId(),
                playerRef,
                result.getMaxBlocks()
        );

        if (replaced <= 0) {
            player.sendMessage(Message
                    .translation("server.message.Infinity_Nexus_BuildersWands.replacer_failed")
                    .color(Color.RED));
            ReplaceWandProcessor.invalidatePlayerCache(ref);
            return;
        }

        // Gerenciar inventário (apenas Survival)
        if (!result.isCreative()) {
            // Remover blocos de substituição usados
            InventoryUtils.removeItems(player.getInventory(), result.getReplacementBlockId(), replaced);

            // Adicionar blocos recuperados
            InventoryUtils.giveBlockToPlayer(player, result.getBlockToReplace(), replaced);

            // Desgastar ferramenta
            ItemStack tool = player.getInventory().getItemInHand();
            if (tool != null && !tool.isEmpty()) {
                player.updateItemStackDurability(
                        ref,
                        tool,
                        player.getInventory().getHotbar(),
                        player.getInventory().getActiveHotbarSlot(),
                        -replaced,
                        store);
                player.sendInventory();
            }
        }

        // Feedback de sucesso
        playSound(playerRef, "SFX_Block_Place_Stone", 2.0f, 0.9f);
        player.sendMessage(Message
                .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_success")
                        .getAnsiMessage()
                        .replace("%replaced%", String.valueOf(replaced))
                        .replace("%from%", result.getBlockToReplace())
                        .replace("%to%", result.getReplacementBlockId()))
                .color(Color.GREEN));

        ReplaceWandProcessor.invalidatePlayerCache(ref);
    }

    private void handleFailure(Player player, ReplaceWandProcessor.ReplaceResult result) {
        switch (result.getErrorType()) {
            case BLOCK_BLACKLISTED:
                player.sendMessage(Message
                        .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_protected_block")
                                .getAnsiMessage().replace("%s", result.getErrorBlock()))
                        .color(Color.RED));
                break;

            case NO_BLOCKS_CONFIGURED:
                player.sendMessage(
                        Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_no_blocks_configured")
                                .color(Color.RED));
                break;

            case NO_VALID_REPLACEMENT:
                player.sendMessage(
                        Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_no_valid_blocks")
                                .color(Color.RED));
                break;

            case NO_ITEMS_INVENTORY:
                player.sendMessage(
                        Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_no_replacement_blocks")
                                .color(Color.RED));
                break;

            case NO_TARGET:
                player.sendMessage(
                        Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_no_target")
                                .color(Color.RED));
                break;

            case INVALID_BLOCK:
                player.sendMessage(
                        Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_invalid_block")
                                .color(Color.RED));
                break;

            default:
                Logger.debug("Replacer failed: {}", result.getErrorType());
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