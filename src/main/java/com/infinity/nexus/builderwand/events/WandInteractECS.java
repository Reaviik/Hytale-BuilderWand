package com.infinity.nexus.builderwand.events;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.ecs.DamageBlockEvent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.infinity.nexus.builderwand.BuilderWand;
import com.infinity.nexus.builderwand.util.PlayerBlockConfig;
import com.infinity.nexus.builderwand.util.WandMathUtils;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.awt.*;
import java.util.List;

public class WandInteractECS extends EntityEventSystem<EntityStore, DamageBlockEvent> {
    public WandInteractECS() {
        super(DamageBlockEvent.class);
    }

    @Override
    public void handle(int id, @NonNull ArchetypeChunk<EntityStore> archetypeChunk, @NonNull Store<EntityStore> store,
            @NonNull CommandBuffer<EntityStore> commandBuffer, @NonNull DamageBlockEvent event) {
        var reference = archetypeChunk.getReferenceTo(id);
        Player player = store.getComponent(reference, Player.getComponentType());
        ItemStack heldItem = player.getInventory().getItemInHand();

        if (heldItem == null) {
            return;
        }

        String itemId = heldItem.getItemId();

        boolean isSymmetryWand = itemId.startsWith("Infinity_Nexus_BuildersWands_SymmetryWand");
        boolean isReplaceWand = itemId.startsWith("Infinity_Nexus_BuildersWands_ReplaceWand");
        boolean isBuilderWand = itemId.startsWith("Infinity_Nexus_BuildersWands_Wand_");

        if (!isSymmetryWand && !isBuilderWand && !isReplaceWand) {
            return;
        }

        Vector3i targetBlock = event.getTargetBlock();
        String blockID = event.getBlockType().getId();
        UUIDComponent uuidComp = store.getComponent(reference, UUIDComponent.getComponentType());
        String playerUuid = uuidComp.getUuid().toString();
        BuilderWand instance = BuilderWand.getInstance();
        boolean isCrouching = WandMathUtils.isPlayerCrouching(player);

        // Lógica separada para cada tipo de wand
        if (isSymmetryWand) {
            if (!isCrouching) {
                instance.getPlayerSymmetryConfig().setPlayerPosition(playerUuid, targetBlock);
                int currentSize = instance.getPlayerSymmetryConfig().getPlayerMultiplier(playerUuid);
                player.sendMessage(Message
                        .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.symmetry_pos_set")
                                .getAnsiMessage()
                                .replace("%x%", String.valueOf(targetBlock.x))
                                .replace("%y%", String.valueOf(targetBlock.y))
                                .replace("%z%", String.valueOf(targetBlock.z))
                                .replace("%size%", String.valueOf(currentSize)))
                        .color(Color.GREEN));
                event.setCancelled(true);
            }
        } else if (isReplaceWand) {
            // LÓGICA ESPECÍFICA PARA REPLACEWAND
            PlayerBlockConfig blockConfig = instance.getPlayerBlockConfig();
            List<String> currentBlocks = blockConfig.getPlayerBlocks(playerUuid);

            if (isCrouching) {
                // Agachado: REMOVER bloco da lista
                if (currentBlocks.contains(blockID)) {
                    currentBlocks.remove(blockID);
                    player.sendMessage(Message.raw(
                            Message.translation("server.message.Infinity_Nexus_BuildersWands.removed_replacement_block")
                                    .getAnsiMessage()
                                    .replace("%s", blockID)
                                    .replace("%d", String.valueOf(currentBlocks.size())))
                            .color(Color.YELLOW));
                }
            } else {
                // Não agachado: ADICIONAR bloco à lista de substituição
                if (!currentBlocks.contains(blockID)) {
                    blockConfig.addPlayerBlock(playerUuid, blockID);
                    currentBlocks = blockConfig.getPlayerBlocks(playerUuid); // Atualizar lista
                    player.sendMessage(Message.raw(
                            Message.translation("server.message.Infinity_Nexus_BuildersWands.added_replacement_block")
                                    .getAnsiMessage()
                                    .replace("%s", blockID)
                                    .replace("%d", String.valueOf(currentBlocks.size())))
                            .color(Color.GREEN));
                } else {
                    player.sendMessage(Message.raw(
                            Message.translation("server.message.Infinity_Nexus_BuildersWands.already_replacement_block")
                                    .getAnsiMessage()
                                    .replace("%s", blockID))
                            .color(Color.YELLOW));
                }
            }
            event.setCancelled(true);
        } else if (isBuilderWand) {
            // Lógica original para BuilderWand
            String[] parts = itemId.split("_");
            String type = parts.length > 3 ? parts[3] : "default";
            int tier = getTierById(type);

            if (!instance.config.get().getWands()[tier].canPlaceBlock(blockID)) {
                player.sendMessage(
                        Message.raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.not_allowed_block")
                                .getAnsiMessage().replace("%s", blockID)).color(Color.RED));
                event.setCancelled(true);
                return;
            }

            if (!isCrouching) {
                // Adicionar bloco à lista
                instance.getPlayerBlockConfig().addPlayerBlock(playerUuid, blockID);
                List<String> currentBlocks = instance.getPlayerBlockConfig().getPlayerBlocks(playerUuid);
                player.sendMessage(
                        Message.raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.added_block")
                                .getAnsiMessage()
                                .replace("%s", blockID)
                                .replace("%d", String.valueOf(currentBlocks.size()))).color(Color.GREEN));
            } else {
                // Remover bloco da lista
                instance.getPlayerBlockConfig().getPlayerBlocks(playerUuid).remove(blockID);
                List<String> currentBlocks = instance.getPlayerBlockConfig().getPlayerBlocks(playerUuid);
                player.sendMessage(
                        Message.raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.current_blocks")
                                .getAnsiMessage()
                                .replace("%s", currentBlocks.toString())
                                .replace("%d", String.valueOf(currentBlocks.size()))).color(Color.CYAN));
            }
            event.setCancelled(true);
        }
    }

    private int getTierById(String id) {
        return switch (id) {
            case "copper" -> 0;
            case "iron" -> 1;
            case "gold" -> 2;
            case "bronze" -> 3;
            case "cobalt" -> 4;
            case "thorium" -> 5;
            case "silver" -> 6;
            case "adamantite" -> 7;
            case "onyxium" -> 8;
            case "prisma" -> 9;
            case "mithril" -> 10;
            default -> 0;
        };
    }

    @Override
    public @Nullable Query<EntityStore> getQuery() {
        return PlayerRef.getComponentType();
    }
}