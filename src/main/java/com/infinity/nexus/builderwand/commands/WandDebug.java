package com.infinity.nexus.builderwand.commands;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.AbstractCommand;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.protocol.GameMode;
import com.infinity.nexus.builderwand.BuilderWand;
import com.infinity.nexus.builderwand.config.BuilderWandConfig;

import javax.annotation.Nonnull;
import java.awt.*;
import java.util.concurrent.CompletableFuture;

public class WandDebug extends AbstractCommand {

    public WandDebug() {
        super("wanddebug", "Toggles debug mode for BuildersWand.");
        this.addAliases("wdebug");
        this.setPermissionGroup(GameMode.Creative);
    }

    @Override
    protected CompletableFuture<Void> execute(@Nonnull CommandContext context) {
        BuilderWandConfig config = BuilderWand.getInstance().getConfig();
        boolean newState = !config.isDebug();
        config.setDebug(newState);

        BuilderWand.getInstance().config.save();

        context.sendMessage(Message.raw("Modo debug " + (newState ? "ativado" : "desativado") + ".")
                .color(newState ? Color.GREEN : Color.RED));
        return null;
    }
}
