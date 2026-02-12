package com.infinity.nexus.builderwand.commands;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.CommandSender;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractAsyncCommand;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.infinity.nexus.builderwand.util.PlayerBlockConfig;

import javax.annotation.Nonnull;
import java.awt.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public class MergeBlockId extends AbstractAsyncCommand {
    private final PlayerBlockConfig playerBlockConfig;

    private static final int MAX_BLOCKS = 20;

    public MergeBlockId(PlayerBlockConfig playerBlockConfig) {
        super("wandmerge", "Grab all blocks from your hotbar (except wands).");
        this.addAliases("wm", "mergeblocks");
        this.playerBlockConfig = playerBlockConfig;
        this.setPermissionGroup(GameMode.Adventure);
    }

    @Nonnull
    protected CompletableFuture<Void> executeAsync(@Nonnull CommandContext context) {
        CommandSender commandSender = context.sender();
        if (!(commandSender instanceof Player)) {
            context.sendMessage(Message.translation("message.Infinity_Nexus_BuildersWands.only_players").color(Color.RED));
            return CompletableFuture.completedFuture(null);
        }

        Player player = (Player) commandSender;
        if (player.getWorld() == null) {
            return CompletableFuture.completedFuture(null);
        }

        return CompletableFuture.runAsync(() -> {
            Ref ref = player.getReference();
            if (ref == null || !ref.isValid()) {
                return;
            }

            Store store = ref.getStore();
            UUIDComponent uuidComp = (UUIDComponent) store.getComponent(ref, UUIDComponent.getComponentType());
            if (uuidComp == null) {
                return;
            }

            String playerUuid = uuidComp.getUuid().toString();

            // Get blocks from hotbar (except wands)
            Set<String> blocksToAdd = new HashSet<>();
            int hotbarCapacity = player.getInventory().getHotbar().getCapacity();
            int wandCount = 0;
            int blockCount = 0;

            // Pegar o item na mão para verificar se é uma wand
            ItemStack heldItem = player.getInventory().getItemInHand();
            boolean holdingWand = heldItem != null &&
                    heldItem.getItemId().startsWith("Infinity_Nexus_BuildersWands_Wand_");

            // Percorrer todos os slots do hotbar
            for (int i = 0; i < hotbarCapacity; i++) {
                ItemStack stack = player.getInventory().getHotbar().getItemStack((short) i);

                if (stack != null && !stack.isEmpty()) {
                    String itemId = stack.getItemId();

                    // Verificar se é uma wand
                    if (itemId.startsWith("Infinity_Nexus_BuildersWands_Wand_")) {
                        wandCount++;
                        continue; // Pular wands
                    }

                    // Adicionar bloco à lista (evitar duplicados)
                    if (!blocksToAdd.contains(itemId)) {
                        blocksToAdd.add(itemId);
                        blockCount++;
                    }
                }
            }

            if (!blocksToAdd.isEmpty()) {
                // Aplicar limite máximo se necessário
                List<String> finalBlocks;
                if (blocksToAdd.size() > MAX_BLOCKS) {
                    player.sendMessage(Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.max_blocks_limit")
                            .getAnsiMessage()
                            .replace("%d", String.valueOf(MAX_BLOCKS))).color(Color.YELLOW));
                    finalBlocks = new ArrayList<>(blocksToAdd).subList(0, MAX_BLOCKS);
                } else {
                    finalBlocks = new ArrayList<>(blocksToAdd);
                }

                playerBlockConfig.setPlayerBlocks(playerUuid, finalBlocks);

                // Mensagem de sucesso
                String wandIgnored = holdingWand ? " (wand in hand ignored)" : "";
                String wandsSkipped = wandCount > 0 ? " (" + wandCount + " wand(s) skipped)" : "";
                
                player.sendMessage(Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.merge_success")
                        .getAnsiMessage()
                        .replace("%d", String.valueOf(finalBlocks.size()))
                        .replace("%s", wandIgnored)
                        .replace("%e", wandsSkipped)).color(Color.GREEN));

                // Show the list of added blocks
                if (finalBlocks.size() <= 10) {
                    StringBuilder blockList = new StringBuilder();
                    for (int i = 0; i < finalBlocks.size(); i++) {
                        blockList.append(finalBlocks.get(i));
                        if (i < finalBlocks.size() - 1) {
                            blockList.append(", ");
                        }
                    }
                    player.sendMessage(Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.showing_blocks")
                            .getAnsiMessage()
                            .replace("%s", blockList.toString())).color(Color.CYAN));
                } else {
                    player.sendMessage(Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.showing_first_blocks")
                            .getAnsiMessage()
                            .replace("%s", "10")
                            .replace("%d", String.valueOf(finalBlocks.size()))).color(Color.CYAN));
                    
                    StringBuilder blockList = new StringBuilder();
                    for (int i = 0; i < Math.min(10, finalBlocks.size()); i++) {
                        blockList.append(finalBlocks.get(i));
                        if (i < Math.min(10, finalBlocks.size()) - 1) {
                            blockList.append(", ");
                        }
                    }
                    if (finalBlocks.size() > 10) {
                        blockList.append(", ...");
                    }
                    player.sendMessage(Message.raw(blockList.toString()));
                }
            } else {
                // Message if no blocks were found
                if (wandCount > 0) {
                    player.sendMessage(Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.no_blocks_found_wands")
                            .getAnsiMessage()
                            .replace("%d", String.valueOf(wandCount))).color(Color.ORANGE));
                } else {
                    player.sendMessage(Message.translation("message.Infinity_Nexus_BuildersWands.no_blocks_found").color(Color.ORANGE));
                }
            }

        }, player.getWorld());
    }
}