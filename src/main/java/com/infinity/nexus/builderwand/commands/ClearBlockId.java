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
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.infinity.nexus.builderwand.util.PlayerBlockConfig;

import javax.annotation.Nonnull;
import java.awt.*;
import java.util.concurrent.CompletableFuture;

public class ClearBlockId extends AbstractAsyncCommand {
    private final PlayerBlockConfig playerBlockConfig;

    public ClearBlockId(PlayerBlockConfig playerBlockConfig) {
        super("wandclear", "Clear your builders wand block selection.");
        this.addAliases("wc", "clearselection");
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

        assert player.getWorld() != null;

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

            playerBlockConfig.clearPlayerBlocks(playerUuid);
            player.sendMessage(Message.translation("message.Infinity_Nexus_BuildersWands.blocks_cleared").color(Color.GREEN));
        }, player.getWorld());
    }
}