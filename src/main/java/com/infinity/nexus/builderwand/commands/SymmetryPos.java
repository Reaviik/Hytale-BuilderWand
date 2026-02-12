package com.infinity.nexus.builderwand.commands;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.CommandSender;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractAsyncCommand;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.infinity.nexus.builderwand.util.PlayerSymmetryConfig;

import javax.annotation.Nonnull;
import java.awt.*;
import java.util.concurrent.CompletableFuture;

public class SymmetryPos extends AbstractAsyncCommand {
    private final PlayerSymmetryConfig playerSymmetryConfig;


    public SymmetryPos(PlayerSymmetryConfig playerSymmetryConfig) {
        super("setsymmetrypos", "Set the central position for symmetry calculations.");
        this.addAliases("sympos", "wspos", "symmetrypos");
        this.playerSymmetryConfig = playerSymmetryConfig;
        this.setPermissionGroup(GameMode.Adventure);
    }

    @Nonnull
    @Override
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

            Vector3i position;
            TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
            assert transform != null;

            position = new Vector3i(
                    (int) Math.floor(transform.getPosition().x),
                    (int) Math.floor(transform.getPosition().y),
                    (int) Math.floor(transform.getPosition().z)
            );

            playerSymmetryConfig.setPlayerPosition(playerUuid, position);
            int currentSize = playerSymmetryConfig.getPlayerMultiplier(playerUuid);

            player.sendMessage(Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.symmetry_pos_set").getAnsiMessage()
                            .replace("%x%", String.valueOf(position.x))
                            .replace("%y%", String.valueOf(position.y))
                            .replace("%z%", String.valueOf(position.z))
                            .replace("%size%", String.valueOf(currentSize)))
                    .color(Color.GREEN));

        }, player.getWorld());
    }
}