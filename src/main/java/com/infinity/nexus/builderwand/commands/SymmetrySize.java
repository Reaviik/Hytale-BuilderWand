package com.infinity.nexus.builderwand.commands;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.CommandSender;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractAsyncCommand;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.infinity.nexus.builderwand.util.PlayerSymmetryConfig;

import javax.annotation.Nonnull;
import java.awt.*;
import java.util.concurrent.CompletableFuture;

public class SymmetrySize extends AbstractAsyncCommand {
    private final PlayerSymmetryConfig playerSymmetryConfig;
    private final RequiredArg<Integer> sizeArg;

    public SymmetrySize(PlayerSymmetryConfig playerSymmetryConfig) {
        super("symmetrysize", "Set the symmetry multiplier (how many times to mirror).");
        this.addAliases("symsize", "wandsymmetry", "ws", "symmultiplier");
        this.playerSymmetryConfig = playerSymmetryConfig;
        this.setPermissionGroup(GameMode.Adventure);

        this.sizeArg = withRequiredArg("multiplier", "Symmetry multiplier (1-8) or 0 to clear", ArgTypes.INTEGER);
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

        int multiplier = context.get(sizeArg);

        int maxMultiplier = playerSymmetryConfig.getMaxMultiplier();

        if (multiplier < 0 || multiplier > maxMultiplier) {
            player.sendMessage(Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.invalid_multiplier_range").getAnsiMessage()
                            .replace("%min%", "0")
                            .replace("%max%", String.valueOf(maxMultiplier)))
                    .color(Color.RED));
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

            Vector3i currentPos = playerSymmetryConfig.getPlayerPosition(playerUuid);
            boolean hasPosition = currentPos != null;

            if (multiplier == 0) {
                playerSymmetryConfig.clearPlayerMultiplier(playerUuid);
                player.sendMessage(Message.translation("message.Infinity_Nexus_BuildersWands.symmetry_multiplier_cleared")
                        .color(Color.YELLOW));
            } else {
                int previousMultiplier = playerSymmetryConfig.getPlayerMultiplier(playerUuid);
                boolean hadPreviousMultiplier = playerSymmetryConfig.hasPlayerMultiplier(playerUuid);

                playerSymmetryConfig.setPlayerMultiplier(playerUuid, multiplier);

                if (hadPreviousMultiplier) {
                    player.sendMessage(Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.symmetry_multiplier_updated").getAnsiMessage()
                                    .replace("%old%", String.valueOf(previousMultiplier))
                                    .replace("%new%", String.valueOf(multiplier)))
                            .color(Color.GREEN));
                } else {
                    player.sendMessage(Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.symmetry_multiplier_set").getAnsiMessage()
                                    .replace("%multiplier%", String.valueOf(multiplier)))
                            .color(Color.GREEN));
                }

                if (!hasPosition) {
                    player.sendMessage(Message.translation("message.Infinity_Nexus_BuildersWands.symmetry_no_position_warning")
                            .color(Color.YELLOW));
                } else {
                    player.sendMessage(Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.symmetry_info_with_pos").getAnsiMessage()
                                    .replace("%x%", String.valueOf(currentPos.x))
                                    .replace("%y%", String.valueOf(currentPos.y))
                                    .replace("%z%", String.valueOf(currentPos.z))
                                    .replace("%multiplier%", String.valueOf(multiplier))
                                    .replace("%range%", ""+ PlayerSymmetryConfig.getMaxDistance()))
                            .color(Color.CYAN));
                }
            }

        }, player.getWorld());
    }
}