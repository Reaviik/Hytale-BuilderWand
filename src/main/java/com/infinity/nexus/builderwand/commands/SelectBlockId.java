package com.infinity.nexus.builderwand.commands;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.CommandSender;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractAsyncCommand;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.infinity.nexus.builderwand.util.PlayerBlockConfig;

import javax.annotation.Nonnull;
import java.awt.*;
import java.util.concurrent.CompletableFuture;

public class SelectBlockId extends AbstractAsyncCommand {
    private final PlayerBlockConfig playerBlockConfig;

    public SelectBlockId(PlayerBlockConfig playerBlockConfig) {
        super("wandselect", "Add a block to your builders wand selection.");
        this.addAliases("ws", "wandadd", "addblock");
        this.playerBlockConfig = playerBlockConfig;
        this.setPermissionGroup(GameMode.Adventure);
    }

    @Nonnull
    protected CompletableFuture<Void> executeAsync(@Nonnull CommandContext context) {
        CommandSender commandSender = context.sender();
        if (!(commandSender instanceof Player player)) {
            context.sendMessage(Message.translation("message.Infinity_Nexus_BuildersWands.only_players").color(Color.RED));
            return CompletableFuture.completedFuture(null);
        }

        if (player.getWorld() == null) {
            return CompletableFuture.completedFuture(null);
        }

        return CompletableFuture.runAsync(() -> {
            Ref<EntityStore> ref = player.getReference();
            if (ref == null || !ref.isValid()) {
                return;
            }

            Store<EntityStore> store = ref.getStore();
            UUIDComponent uuidComp = store.getComponent(ref, UUIDComponent.getComponentType());
            if (uuidComp == null) {
                return;
            }

            String playerUuid = uuidComp.getUuid().toString();
            ItemStack itemInHand = player.getInventory().getItemInHand();

            if (itemInHand == null || itemInHand.isEmpty()) {
                // Show current blocks if not holding anything
                java.util.List<String> currentBlocks = playerBlockConfig.getPlayerBlocks(playerUuid);
                if (!currentBlocks.isEmpty()) {
                    StringBuilder blockList = new StringBuilder();
                    for (int i = 0; i < currentBlocks.size(); i++) {
                        blockList.append(currentBlocks.get(i));
                        if (i < currentBlocks.size() - 1) {
                            blockList.append(", ");
                        }
                    }
                    player.sendMessage(Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.current_blocks")
                            .getAnsiMessage()
                            .replace("%s", blockList.toString())
                            .replace("%d", String.valueOf(currentBlocks.size()))).color(Color.CYAN));
                } else {
                    player.sendMessage(Message.translation("message.Infinity_Nexus_BuildersWands.no_blocks_selected_cmd").color(Color.YELLOW));
                }
                return;
            }

            String itemId = itemInHand.getItemId();
            playerBlockConfig.addPlayerBlock(playerUuid, itemId);

            java.util.List<String> currentBlocks = playerBlockConfig.getPlayerBlocks(playerUuid);
            player.sendMessage(Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.added_block")
                    .getAnsiMessage()
                    .replace("%s", itemId)
                    .replace("%d", String.valueOf(currentBlocks.size()))).color(Color.GREEN));

        }, player.getWorld());
    }
}