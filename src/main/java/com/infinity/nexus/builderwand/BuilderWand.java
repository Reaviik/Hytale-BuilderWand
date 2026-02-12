
package com.infinity.nexus.builderwand;

import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.util.Config;
import com.infinity.nexus.builderwand.commands.*;
import com.infinity.nexus.builderwand.config.BuilderWandConfig;
import com.infinity.nexus.builderwand.events.WandInteractECS;
import com.infinity.nexus.builderwand.interactions.BuildersWandInteraction;
import com.infinity.nexus.builderwand.interactions.ReplacerWandInteraction;
import com.infinity.nexus.builderwand.interactions.SymmetryWandInteraction;
import com.infinity.nexus.builderwand.processor.BuilderWandProcessor;
import com.infinity.nexus.builderwand.processor.ReplaceWandProcessor;
import com.infinity.nexus.builderwand.processor.SymmetryWandProcessor;
import com.infinity.nexus.builderwand.util.PlayerBlockConfig;
import com.infinity.nexus.builderwand.util.PlayerReplaceConfig;
import com.infinity.nexus.builderwand.util.PlayerSymmetryConfig;
import com.infinity.nexus.builderwand.util.UndoSystem;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class BuilderWand extends JavaPlugin {
    private static BuilderWand instance;
    public final Config<BuilderWandConfig> config;
    private final ScheduledExecutorService scheduler;
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private final UndoSystem undoSystem = new UndoSystem();
    private final PlayerBlockConfig playerBlockConfig = new PlayerBlockConfig();
    private final PlayerSymmetryConfig playerSymmetryConfig = new PlayerSymmetryConfig();
    private final PlayerReplaceConfig playerReplaceConfigConfig = new PlayerReplaceConfig();

    public BuilderWand(JavaPluginInit init) {
        super(init);
        instance = this;
        config = this.withConfig(BuilderWandConfig.CODEC);
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Builder-Area");
            t.setDaemon(true);
            return t;
        });
    }

    public static BuilderWand getInstance() {
        return instance;
    }

    protected void setup() {
        this.config.save();

        Interaction.CODEC.register("BuildersProcessor", BuildersWandInteraction.class, BuildersWandInteraction.CODEC);
        Interaction.CODEC.register("SymmetryProcessor", SymmetryWandInteraction.class, SymmetryWandInteraction.CODEC);
        Interaction.CODEC.register("ReplacerProcessor", ReplacerWandInteraction.class, ReplacerWandInteraction.CODEC);

        this.getEntityStoreRegistry().registerSystem(new WandInteractECS());

        this.getCommandRegistry().registerCommand(new SelectBlockId(this.playerBlockConfig));
        this.getCommandRegistry().registerCommand(new MergeBlockId(this.playerBlockConfig));
        this.getCommandRegistry().registerCommand(new ClearBlockId(this.playerBlockConfig));
        this.getCommandRegistry().registerCommand(new SymmetrySize(this.playerSymmetryConfig));
        this.getCommandRegistry().registerCommand(new SymmetryPos(this.playerSymmetryConfig));
        this.getCommandRegistry().registerCommand(new WandDebug());

        this.scheduler.scheduleAtFixedRate(this::runLoop, 0L, 50L, TimeUnit.MILLISECONDS);
        log();
    }

    private void runLoop() {
        if (Universe.get() == null) {
            return;
        }
        for (World world : Universe.get().getWorlds().values()) {
            if (world == null)
                continue;
            world.execute(() -> {
                for (PlayerRef playerRef : world.getPlayerRefs()) {
                    Player player;
                    Ref entityRef;
                    if (playerRef == null
                            || (entityRef = world.getEntityStore().getRefFromUUID(playerRef.getUuid())) == null
                            || !entityRef.isValid()
                            || (player = world.getEntityStore().getStore().getComponent(entityRef,
                                    Player.getComponentType())) == null)
                        continue;

                    ItemStack heldItem = player.getInventory().getItemInHand();
                    if(heldItem == null){
                        return;
                    }

                    String hedId = heldItem.getItemId();

                    if (hedId.startsWith("Infinity_Nexus_BuildersWands_SymmetryWand")) {
                        new SymmetryWandProcessor(player, world, world.getEntityStore().getStore(), (Ref<EntityStore>) entityRef);

                    } else if (hedId.startsWith("Infinity_Nexus_BuildersWands_ReplaceWand")) {
                        new ReplaceWandProcessor(player, world, world.getEntityStore().getStore(), (Ref<EntityStore>) entityRef);

                    } else if (hedId.startsWith("Infinity_Nexus_BuildersWands_Wand_")) {
                        new BuilderWandProcessor(player, world, world.getEntityStore().getStore(), (Ref<EntityStore>) entityRef);

                    } else {
                        ReplaceWandProcessor.invalidatePlayerCache((Ref<EntityStore>) entityRef);
                        SymmetryWandProcessor.invalidatePlayerCache((Ref<EntityStore>) entityRef);
                        BuilderWandProcessor.invalidatePlayerCache((Ref<EntityStore>) entityRef);
                    }
                }
            });
        }
    }


    public UndoSystem getUndoSystem() {
        return undoSystem;
    }

    public BuilderWandConfig getConfig() {
        return config.get();
    }

    public PlayerBlockConfig getPlayerBlockConfig() {
        return playerBlockConfig;
    }
    public PlayerSymmetryConfig getPlayerSymmetryConfig() {
        return playerSymmetryConfig;
    }
    public PlayerReplaceConfig getPlayerReplaceConfig() {
        return playerReplaceConfigConfig;
    }

    private void log() {
        LOGGER.atInfo().log("   ______   _____________   _____________  __");
        LOGGER.atInfo().log("  /_  _/ | / / ____/  _/ | / /  _/_  __| \\/ /");
        LOGGER.atInfo().log("   / //  |/ / /_   / //  |/ // /  / /   \\  / ");
        LOGGER.atInfo().log(" _/ // /|  / __/ _/ // /|  // /  / /    / /  ");
        LOGGER.atInfo().log("/___/_/ |_/_/   /___/_/ |_/___/ /_/    /_/   ");
        LOGGER.atInfo().log("       Infinity Nexus Builder Wands");
    }
}
