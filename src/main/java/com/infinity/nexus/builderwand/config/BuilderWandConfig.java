package com.infinity.nexus.builderwand.config;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.codecs.array.ArrayCodec;
import com.hypixel.hytale.codec.validation.validator.ArraySizeRangeValidator;
import com.hypixel.hytale.codec.validation.validator.RangeValidator;
import com.infinity.nexus.builderwand.BuilderWand;

import java.util.HashMap;
import java.util.Map;

public class BuilderWandConfig {

    public static final BuilderCodec<BuilderWandConfig> CODEC = BuilderCodec
            .builder(BuilderWandConfig.class, BuilderWandConfig::new)
            .append(new KeyedCodec<>("Wands", new ArrayCodec<>(WandTier.CODEC, WandTier[]::new)),
                    BuilderWandConfig::setWands, BuilderWandConfig::getWands)
            .documentation("Configuration for different wand tiers.")
            .add()
            .append(new KeyedCodec<>("GlobalUndoHistory", Codec.INTEGER),
                    BuilderWandConfig::setGlobalUndoHistory, BuilderWandConfig::getGlobalUndoHistory)
            .addValidator(new RangeValidator<>(1, 50, true))
            .documentation("Global maximum undo history for all wands (1-50).")
            .add()
            .append(new KeyedCodec<>("MaxSymmetryMultiplier", Codec.INTEGER),
                    BuilderWandConfig::setMaxSymmetryMultiplier, BuilderWandConfig::getMaxSymmetryMultiplier)
            .addValidator(new RangeValidator<>(1, 20, true))
            .documentation("Maximum symmetry multiplier for all wands (1-20).")
            .add()
            .append(new KeyedCodec<>("MaxSymmetryRange", Codec.INTEGER),
                    BuilderWandConfig::setMaxSymmetryRange, BuilderWandConfig::getMaxSymmetryRange)
            .addValidator(new RangeValidator<>(10, 500, true))
            .documentation("Maximum symmetry range for all wands (10-500 blocks).")
            .add()
            // NOVO: Configurações para a ReplaceWand
            .append(new KeyedCodec<>("ReplaceWandMaxBlocks", Codec.INTEGER),
                    BuilderWandConfig::setReplaceWandMaxBlocks, BuilderWandConfig::getReplaceWandMaxBlocks)
            .addValidator(new RangeValidator<>(1, 1000, true))
            .documentation("Maximum number of blocks that can be replaced at once with ReplaceWand (1-1000).")
            .add()
            .append(new KeyedCodec<>("ReplaceWandMaxRange", Codec.INTEGER),
                    BuilderWandConfig::setReplaceWandMaxRange, BuilderWandConfig::getReplaceWandMaxRange)
            .addValidator(new RangeValidator<>(1, 100, true))
            .documentation("Maximum range for ReplaceWand operations (1-100 blocks).")
            .add()
            .append(new KeyedCodec<>("ReplaceWandBlacklist", new ArrayCodec<>(Codec.STRING, String[]::new)),
                    BuilderWandConfig::setReplaceWandBlacklist, BuilderWandConfig::getReplaceWandBlacklist)
            .addValidator(new ArraySizeRangeValidator<>(0, 200))
            .documentation("List of block IDs that CANNOT be replaced by ReplaceWand.")
            .add()
            .append(new KeyedCodec<>("Debug", Codec.BOOLEAN),
                    BuilderWandConfig::setDebug, BuilderWandConfig::isDebug)
            .documentation("Enable debug logging for troubleshooting block placement and other actions.")
            .add()
            // NOVO: Configuração para renderização personalizada
            .append(new KeyedCodec<>("UseCustomRender", Codec.BOOLEAN),
                    BuilderWandConfig::setUseCustomRender, BuilderWandConfig::isUseCustomRender)
            .documentation("Enable custom rendering for visual feedback (outlines, previews, etc.).")
            .add()
            .build();

    private WandTier[] wands;
    private final Map<String, WandTier> tierCache = new HashMap<>();
    private int globalUndoHistory = 10;
    private int maxSymmetryMultiplier = 8;
    private int maxSymmetryRange = 200;

    // NOVAS CONFIGURAÇÕES PARA REPLACEWAND
    private int replaceWandMaxBlocks = 50;          // Máximo de blocos por operação
    private int replaceWandMaxRange = 50;            // Alcance máximo em blocos
    private String[] replaceWandBlacklist = {       // Blacklist padrão
            "Ore_Copper_Stone",
            "Ore_Copper_Sandstone",
            "Ore_Copper_Shale",
            "Ore_Iron_Stone",
            "Ore_Iron_Basalt",
            "Ore_Iron_Slate",
            "Ore_Iron_Volcanic",
            "Ore_Iron_Sandstone",
            "Ore_Iron_Shale",
            "Ore_Gold_Stone",
            "Ore_Gold_Basalt",
            "Ore_Gold_Calcite",
            "Ore_Gold_Volcanic",
            "Ore_Gold_Sandstone",
            "Ore_Gold_Shale",
            "Ore_Cobalt_Shale",
            "Ore_Cobalt_Slate",
            "Ore_Adamantite_Magma",
            "Ore_Thorium_Sandstone",
            "Ore_Thorium_Mud",
            "Ore_Silver_Stone",
            "Ore_Silver_Basalt",
            "Ore_Silver_Slate",
            "Ore_Silver_Volcanic",
            "Ore_Silver_Sandstone",
            "Ore_Silver_Shale",
            "Ore_Mithril_Stone"
    };

    private boolean debug = false;

    private boolean useCustomRender = false;

    public BuilderWandConfig() {
        String[] replaceable = { "Plant_Grass_Sharp", "Plant_Grass_Wind", "Plant_Grass_Sharp_Tall",
                "Plant_Grass_Sharp_Short", "Plant_Grass_Lush_Short", "Plant_Grass_Arid", "Plant_Grass_Arid_Short",
                "Plant_Grass_Tall", "Plant_Grass_Dry", "Plant_Grass_Dry_Tall",
                "Plant_Grass_Gnarled", "Plant_Grass_Gnarled_Short", "Plant_Grass_Gnarled_Tall",
                "Plant_Grass_Cave_Short", "Plant_Grass_Jungle", "Plant_Grass_Jungle_Short",
                "Plant_Grass_Jungle_Tall" };
        String[] no_placeable = { "Rock_Bedrock" };

        wands = new WandTier[] {
                new WandTier("copper", 8, no_placeable, replaceable, true, 5),
                new WandTier("iron", 12, no_placeable, replaceable, true, 5),
                new WandTier("gold", 16, no_placeable, replaceable, true, 5),
                new WandTier("bronze", 24, no_placeable, replaceable, true, 5),
                new WandTier("cobalt", 32, no_placeable, replaceable, true, 5),
                new WandTier("thorium", 48, no_placeable, replaceable, true, 5),
                new WandTier("silver", 64, no_placeable, replaceable, true, 5),
                new WandTier("adamantite", 96, no_placeable, replaceable, true, 5),
                new WandTier("onyxium", 128, no_placeable, replaceable, true, 5),
                new WandTier("prisma", 156, no_placeable, replaceable, true, 5),
                new WandTier("mithril", 256, no_placeable, replaceable, true, 5)
        };
        buildCache();
    }

    private void setWands(WandTier[] wands) {
        this.wands = wands;
        buildCache();
    }

    private void setGlobalUndoHistory(int undoHistory) {
        this.globalUndoHistory = undoHistory;
    }

    public int getGlobalUndoHistory() {
        return globalUndoHistory;
    }

    private void setMaxSymmetryMultiplier(int maxMultiplier) {
        this.maxSymmetryMultiplier = maxMultiplier;
    }

    public int getMaxSymmetryMultiplier() {
        return maxSymmetryMultiplier;
    }

    private void setMaxSymmetryRange(int maxRange) {
        this.maxSymmetryRange = maxRange;
    }

    public int getMaxSymmetryRange() {
        return maxSymmetryRange;
    }

    // NOVOS GETTERS E SETTERS PARA REPLACEWAND
    private void setReplaceWandMaxBlocks(int maxBlocks) {
        this.replaceWandMaxBlocks = maxBlocks;
    }

    public int getReplaceWandMaxBlocks() {
        return replaceWandMaxBlocks;
    }

    private void setReplaceWandMaxRange(int maxRange) {
        this.replaceWandMaxRange = maxRange;
    }

    public int getReplaceWandMaxRange() {
        return replaceWandMaxRange;
    }

    private void setReplaceWandBlacklist(String[] blacklist) {
        this.replaceWandBlacklist = blacklist;
    }

    public String[] getReplaceWandBlacklist() {
        return replaceWandBlacklist;
    }

    // Método de verificação para ReplaceWand
    public boolean isBlockBlacklistedForReplaceWand(String blockId) {
        for (String denied : replaceWandBlacklist) {
            if (denied.equalsIgnoreCase(blockId)) {
                return true;
            }
        }
        return false;
    }

    public void setDebug(boolean debug) {
        this.debug = debug;
    }

    public boolean isDebug() {
        return debug;
    }

    // NOVO: GETTER e SETTER para UseCustomRender
    private void setUseCustomRender(boolean useCustomRender) {
        this.useCustomRender = useCustomRender;
    }

    public boolean isUseCustomRender() {
        return useCustomRender;
    }

    // Método de conveniência para verificar se deve renderizar
    public boolean shouldRender() {
        return useCustomRender;
    }

    private void buildCache() {
        tierCache.clear();
        for (WandTier tier : wands) {
            tierCache.put(tier.getTier().toLowerCase(), tier);
        }
    }

    public WandTier[] getWands() {
        return wands;
    }

    public static WandTier getTierById(String tierName) {
        BuilderWandConfig config = BuilderWand.getInstance().getConfig();
        if (config == null) {
            return config.getDefaultTier();
        }
        return config.getWandTierInternal(tierName);
    }

    private WandTier getWandTierInternal(String tierName) {
        if (tierName == null || tierName.isEmpty()) {
            return getDefaultTier();
        }

        WandTier tier = tierCache.get(tierName.toLowerCase());
        return tier != null ? tier : getDefaultTier();
    }

    private WandTier getDefaultTier() {
        return wands.length > 0 ? wands[0] : new WandTier("default", 64, new String[] {}, new String[] {}, false, 5);
    }

    public static class WandTier {
        public static final BuilderCodec<WandTier> CODEC = BuilderCodec
                .builder(WandTier.class, WandTier::new)
                .append(new KeyedCodec<>("Tier", Codec.STRING),
                        WandTier::setTier, WandTier::getTier)
                .documentation("Name/identifier of the wand tier.")
                .add()
                .append(new KeyedCodec<>("MaxBlocks", Codec.INTEGER),
                        WandTier::setMaxBlocks, WandTier::getMaxBlocks)
                .addValidator(new RangeValidator<>(1, 1024, true))
                .documentation("Maximum number of blocks that can be placed at once (1-1024).")
                .add()
                .append(new KeyedCodec<>("DeniedBlocks", new ArrayCodec<>(Codec.STRING, String[]::new)),
                        WandTier::setDeniedBlocks, WandTier::getDeniedBlocks)
                .addValidator(new ArraySizeRangeValidator<>(0, 100))
                .documentation("List of block IDs that CANNOT be placed with this wand.")
                .add()
                .append(new KeyedCodec<>("ReplaceableBlocks", new ArrayCodec<>(Codec.STRING, String[]::new)),
                        WandTier::setReplaceableBlocks, WandTier::getReplaceableBlocks)
                .addValidator(new ArraySizeRangeValidator<>(0, 100))
                .documentation("List of block IDs that can be replaced.")
                .add()
                .append(new KeyedCodec<>("ConsumeDurability", Codec.BOOLEAN),
                        WandTier::setConsumeDurability, WandTier::isConsumeDurability)
                .documentation("Whether the wand consumes durability when placing blocks.")
                .add()
                .append(new KeyedCodec<>("UndoHistory", Codec.INTEGER),
                        WandTier::setUndoHistory, WandTier::getUndoHistory)
                .addValidator(new RangeValidator<>(1, 50, true))
                .documentation("Maximum number of undo storage for this tier (1-50).")
                .add()
                .append(new KeyedCodec<>("SymmetryRange", Codec.INTEGER),
                        WandTier::setLegacySymmetryRange, WandTier::getLegacySymmetryRange)
                .documentation("[DEPRECATED] Use MaxSymmetryRange in global config instead.")
                .add()
                .append(new KeyedCodec<>("MaxSymmetryMultiplier", Codec.INTEGER),
                        WandTier::setLegacyMaxSymmetryMultiplier, WandTier::getLegacyMaxSymmetryMultiplier)
                .documentation("[DEPRECATED] Use MaxSymmetryMultiplier in global config instead.")
                .add()
                .codecVersion(1, 1)
                .build();

        private String tier;
        private int maxBlocks;
        private String[] deniedBlocks;
        private String[] replaceableBlocks;
        private boolean consumeDurability;
        private int undoHistory;
        // Campos legacy - ignorados na versão atual
        private Integer legacySymmetryRange = null;
        private Integer legacyMaxSymmetryMultiplier = null;

        public WandTier() {
        }

        public WandTier(String tier, int maxBlocks, String[] deniedBlocks,
                        String[] replaceableBlocks, boolean consumeDurability,
                        int undoHistory) {
            this.tier = tier;
            this.maxBlocks = maxBlocks;
            this.deniedBlocks = deniedBlocks;
            this.replaceableBlocks = replaceableBlocks;
            this.consumeDurability = consumeDurability;
            this.undoHistory = undoHistory;
        }

        private void setTier(String tier) {
            this.tier = tier;
        }

        public String getTier() {
            return tier;
        }

        private void setMaxBlocks(int maxBlocks) {
            this.maxBlocks = maxBlocks;
        }

        public int getMaxBlocks() {
            return maxBlocks;
        }

        private void setUndoHistory(int undoHistory) {
            this.undoHistory = undoHistory;
        }

        public int getUndoHistory() {
            return undoHistory;
        }

        private void setDeniedBlocks(String[] deniedBlocks) {
            this.deniedBlocks = deniedBlocks;
        }

        public String[] getDeniedBlocks() {
            return deniedBlocks;
        }

        private void setReplaceableBlocks(String[] replaceableBlocks) {
            this.replaceableBlocks = replaceableBlocks;
        }

        public String[] getReplaceableBlocks() {
            return replaceableBlocks;
        }

        private void setConsumeDurability(boolean consumeDurability) {
            this.consumeDurability = consumeDurability;
        }

        public boolean isConsumeDurability() {
            return consumeDurability;
        }

        private void setLegacySymmetryRange(Integer symmetryRange) {
            this.legacySymmetryRange = symmetryRange;
        }

        private Integer getLegacySymmetryRange() {
            return legacySymmetryRange;
        }

        private void setLegacyMaxSymmetryMultiplier(Integer maxSymmetryMultiplier) {
            this.legacyMaxSymmetryMultiplier = maxSymmetryMultiplier;
        }

        private Integer getLegacyMaxSymmetryMultiplier() {
            return legacyMaxSymmetryMultiplier;
        }

        // Helper methods
        public boolean canPlaceBlock(String blockId) {
            for (String denied : deniedBlocks) {
                if (denied.equalsIgnoreCase(blockId)) {
                    return false;
                }
            }
            return true;
        }

        public boolean canReplaceBlock(String blockId) {
            for (String replaceable : replaceableBlocks) {
                if (replaceable.equalsIgnoreCase(blockId)) {
                    return true;
                }
            }
            return false;
        }
    }
}