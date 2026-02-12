package com.infinity.nexus.builderwand.interactions;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.protocol.*;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.inventory.Inventory;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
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
import com.infinity.nexus.builderwand.config.BuilderWandConfig;
import com.infinity.nexus.builderwand.processor.SymmetryWandProcessor;
import com.infinity.nexus.builderwand.util.*;

import javax.annotation.Nonnull;
import java.awt.Color;
import java.util.*;
import java.util.List;

public class SymmetryWandInteraction extends Interaction {
    public static final BuilderCodec<SymmetryWandInteraction> CODEC = BuilderCodec.builder(
            SymmetryWandInteraction.class,
            SymmetryWandInteraction::new,
            Interaction.ABSTRACT_CODEC).build();

    private static final int MAX_SYMMETRY_DISTANCE = PlayerSymmetryConfig.getMaxDistance();

    public SymmetryWandInteraction() {
    }

    public SymmetryWandInteraction(String id) {
        super(id);
    }

    public WaitForDataFrom getWaitForDataFrom() {
        return WaitForDataFrom.Client;
    }

    protected void tick0(boolean firstRun, float time,
            @Nonnull InteractionType type,
            @Nonnull InteractionContext context,
            @Nonnull CooldownHandler cooldownHandler) {

        if (!firstRun)
            return;

        String rootId = context.getRootInteractionId(type);
        if (rootId != null) {
            Cooldown c = cooldownHandler.getCooldown(rootId);
            if (c != null)
                c.setCooldownMax(0.05f);
        }

        CommandBuffer cmd = context.getCommandBuffer();
        if (cmd == null) {
            return;
        }

        Ref<EntityStore> ref = context.getOwningEntity();
        if (ref == null) {
            return;
        }

        Player player = (Player) cmd.getComponent(ref, Player.getComponentType());
        if (player == null) {
            return;
        }

        World world = Universe.get()
                .getWorlds()
                .get(player.getPlayerConfigData().getWorld());
        if (world == null) {
            return;
        }

        Store<EntityStore> store = world.getEntityStore().getStore();
        BuilderWand plugin = BuilderWand.getInstance();
        if (plugin == null)
            return;

        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        UUIDComponent uuidComp = (UUIDComponent) cmd.getComponent(ref, UUIDComponent.getComponentType());
        if (uuidComp == null)
            return;

        String uuid = uuidComp.getUuid().toString();
        ItemStack heldTool = player.getInventory().getItemInHand();
        boolean isCreative = player.getGameMode() == GameMode.Creative;

        // Verificar se é a wand de simetria
        if (heldTool == null || !heldTool.getItemId().startsWith("Infinity_Nexus_BuildersWands_SymmetryWand")) {
            return;
        }

        // Verificar durabilidade (se aplicável)
        if (!isCreative && heldTool.getMaxDurability() > 0 && heldTool.getDurability() <= 1) {
            if (playerRef != null) {
                playSound(playerRef, "SFX_Hit_Stone", 0.5f, 0.5f);
            }
            player.sendMessage(Message.translation("message.Infinity_Nexus_BuildersWands.durability_broken")
                    .color(Color.RED));
            return;
        }

        String tierName = heldTool.getItemId()
                .replace("Infinity_Nexus_BuildersWands_SymmetryWand", "")
                .toLowerCase();

        BuilderWandConfig.WandTier tier = BuilderWandConfig.getTierById(tierName);
        boolean consumesDurability = tier.isConsumeDurability();

        MovementStatesComponent movement = store.getComponent(ref, MovementStatesComponent.getComponentType());

        // Modo agachado = UNDO (igual à wand normal)
        if (movement != null && movement.getMovementStates().crouching) {
            handleUndoMode(player, world, uuid, playerRef);
            return;
        }

        // Verificar configuração de simetria
        PlayerSymmetryConfig symmetryConfig = plugin.getPlayerSymmetryConfig();
        Vector3i centerPos = symmetryConfig.getPlayerPosition(uuid);
        int multiplier = symmetryConfig.getPlayerMultiplier(uuid);

        if (centerPos == null) {
            player.sendMessage(Message.translation("message.Infinity_Nexus_BuildersWands.symmetry_no_center")
                    .color(Color.RED));
            return;
        }

        if (multiplier < 1) { // Alterado de <= 0 para < 1 (multiplicador deve ser pelo menos 1)
            player.sendMessage(Message.translation("message.Infinity_Nexus_BuildersWands.symmetry_no_multiplier")
                    .color(Color.RED));
            return;
        }

        // Obter bloco alvo
        WandMathUtils.WandTarget target = WandMathUtils.getWandTarget(player, store, ref);
        Logger.debug("Symmetry triggered by %s. Target: %s", player.getDisplayName(),
                target != null ? target.blockPos() : "NONE");
        if (target == null) {
            return;
        }

        // Calcular posição onde o bloco será colocado (na frente do bloco clicado)
        Vector3i placePos = new Vector3i(
                target.blockPos().x + target.face().x,
                target.blockPos().y + target.face().y,
                target.blockPos().z + target.face().z);

        // Verificar se está dentro da distância máxima do centro
        int distanceFromCenter = Math.abs(placePos.x - centerPos.x) + Math.abs(placePos.z - centerPos.z);
        if (distanceFromCenter > MAX_SYMMETRY_DISTANCE) {
            player.sendMessage(Message
                    .raw(Message.translation("message.Infinity_Nexus_BuildersWands.symmetry_too_far")
                            .getAnsiMessage()
                            .replace("%distance%", String.valueOf(distanceFromCenter))
                            .replace("%max%", String.valueOf(MAX_SYMMETRY_DISTANCE)))
                    .color(Color.RED));
            return;
        }

        List<String> selectedBlocks = plugin.getPlayerBlockConfig().getPlayerBlocks(uuid);
        BlockType sourceType = WandMathUtils.getBlockType(
                world,
                target.blockPos().x,
                target.blockPos().y,
                target.blockPos().z);
        if (sourceType == null)
            return;

        String fallbackBlock = sourceType.getId();

        String blockToPlace;
        Map<String, Integer> availableBlocks = new LinkedHashMap<>();

        if (!selectedBlocks.isEmpty()) {

            for (String blockId : selectedBlocks) {
                if (!tier.canPlaceBlock(blockId)) {
                    player.sendMessage(Message
                            .raw(Message.translation("message.Infinity_Nexus_BuildersWands.not_allowed_block")
                                    .getAnsiMessage().replace("%s", blockId))
                            .color(Color.RED));
                    return;
                }

                if (isCreative) {
                    availableBlocks.put(blockId, Integer.MAX_VALUE);
                } else {
                    int count = countItems(player.getInventory(), blockId);
                    if (count > 0) {
                        availableBlocks.put(blockId, count);
                    }
                }
            }

            // Se não tem nenhum bloco disponível (survival)
            if (!isCreative && availableBlocks.isEmpty()) {
                StringBuilder blockList = new StringBuilder();
                for (int i = 0; i < selectedBlocks.size(); i++) {
                    if (i > 0)
                        blockList.append(", ");
                    blockList.append(selectedBlocks.get(i));
                }
                player.sendMessage(Message
                        .raw(Message.translation("message.Infinity_Nexus_BuildersWands.no_inventory_blocks")
                                .getAnsiMessage().replace("%s", blockList.toString()))
                        .color(Color.RED));
                return;
            }

            // Escolher um bloco da lista disponível
            if (availableBlocks.size() == 1) {
                // Apenas um tipo de bloco disponível
                blockToPlace = availableBlocks.keySet().iterator().next();
            } else {
                // Escolher aleatoriamente baseado na quantidade (como o BuilderWand)
                List<String> weightedBlockList = new ArrayList<>();
                for (Map.Entry<String, Integer> entry : availableBlocks.entrySet()) {
                    String blockId = entry.getKey();
                    int count = Math.min(entry.getValue(), 64);

                    for (int i = 0; i < count; i++) {
                        weightedBlockList.add(blockId);
                    }
                }

                if (weightedBlockList.isEmpty()) {
                    return;
                }

                java.util.Collections.shuffle(weightedBlockList);
                blockToPlace = weightedBlockList.get(0);
            }
        } else {

            if (!tier.canPlaceBlock(fallbackBlock)) {
                player.sendMessage(
                        Message.translation("message.Infinity_Nexus_BuildersWands.not_allowed_this_block")
                                .color(Color.RED));
                return;
            }

            if (isCreative) {
                blockToPlace = fallbackBlock;
                availableBlocks.put(fallbackBlock, Integer.MAX_VALUE);
            } else {
                int count = countItems(player.getInventory(), fallbackBlock);
                if (count <= 0) {
                    player.sendMessage(Message
                            .raw(Message.translation("message.Infinity_Nexus_BuildersWands.no_fallback_blocks")
                                    .getAnsiMessage().replace("%s", fallbackBlock))
                            .color(Color.RED));
                    return;
                }
                blockToPlace = fallbackBlock;
                availableBlocks.put(fallbackBlock, count);
            }
        }

        if (multiplier < 1) {
            player.sendMessage(Message.translation("message.Infinity_Nexus_BuildersWands.symmetry_no_multiplier")
                    .color(Color.RED));
            return;
        }

        int blocksNeeded = 1 + multiplier; // 1 original + N simétricas

        if (!isCreative) {
            int availableCount = availableBlocks.getOrDefault(blockToPlace, 0);
            if (availableCount < blocksNeeded) {
                player.sendMessage(Message
                        .raw(Message.translation("message.Infinity_Nexus_BuildersWands.not_enough_blocks")
                                .getAnsiMessage()
                                .replace("%needed%", String.valueOf(blocksNeeded))
                                .replace("%available%", String.valueOf(availableCount))
                                .replace("%block%", blockToPlace))
                        .color(Color.RED));
                return;
            }
        }

        // ====== CALCULAR POSIÇÕES SIMÉTRICAS ======
        List<Vector3i> positionsToPlace = new ArrayList<>();

        // Adicionar a posição original (onde o jogador clicou)
        positionsToPlace.add(placePos);

        // Calcular delta do centro
        int deltaX = placePos.x - centerPos.x;
        int deltaZ = placePos.z - centerPos.z;

        // Adicionar posições simétricas (do outro lado do centro)
        for (int i = 1; i <= multiplier; i++) {
            // Posição simétrica: do outro lado do centro
            int mirroredX = centerPos.x - (deltaX * i);
            int mirroredZ = centerPos.z - (deltaZ * i);
            Vector3i mirroredPos = new Vector3i(mirroredX, placePos.y, mirroredZ);

            // Verificar se está dentro do alcance
            int distance = Math.abs(mirroredX - centerPos.x) + Math.abs(mirroredZ - centerPos.z);
            if (distance <= MAX_SYMMETRY_DISTANCE) {
                positionsToPlace.add(mirroredPos);
            }
        }

        // ====== COLOCAR BLOCOS ======
        List<Vector3i> placedPositions = new ArrayList<>();
        int placed = 0;

        for (Vector3i pos : positionsToPlace) {

            if (!CanPlaceOrClaim.canPlayerBuildAt(playerRef, world, pos)) {
                Logger.debug("Skipping symmetry pos %s: SimpleClaims permission denied", pos);
                continue;
            }

            // Verificar colisão com jogador
            if (transform != null
                    && WandMathUtils.isBlockOccupiedByPlayer(transform.getPosition(), pos.x, pos.y, pos.z)) {
                Logger.debug("Skipping symmetry pos %s: occupied by player", pos);
                continue;
            }

            // Verificar se pode substituir bloco existente
            BlockType existing = WandMathUtils.getBlockType(world, pos.x, pos.y, pos.z);
            if (existing != null && !tier.canReplaceBlock(existing.getId())) {
                Logger.debug("Skipping symmetry pos %s: cannot replace block %s", pos, existing.getId());
                continue;
            }

            // Colocar bloco
            try {
                Logger.debug("Symmetry placing block %s at %s", blockToPlace, pos);
                SetBlock.setBlockAt(world, pos, blockToPlace, playerRef);
                placedPositions.add(pos);
                placed++;
            } catch (Exception e) {
                Logger.error("Error at symmetry setBlock at " + pos, e);
            }
        }

        if (placed <= 0) {
            return;
        }

        if (!isCreative) {
            if (selectedBlocks.isEmpty()) {
                removeItems(player.getInventory(), blockToPlace, placed);
            } else {
                removeItems(player.getInventory(), blockToPlace, placed);
            }

            if (consumesDurability) {
                ItemStack tool = player.getInventory().getItemInHand();
                if (tool != null && !tool.isEmpty()) {
                    player.updateItemStackDurability(
                            ref,
                            tool,
                            player.getInventory().getHotbar(),
                            player.getInventory().getActiveHotbarSlot(),
                            -placed,
                            store);
                    player.sendInventory();
                }
            }
        }

        // Som de construção
        if (playerRef != null) {
            playSound(playerRef, "SFX_Default_Build", 3.0f, 1.0f);
        }

        // Criar ação de UNDO
        UndoSystem.UndoAction action = new UndoSystem.UndoAction(blockToPlace, placedPositions);
        plugin.getUndoSystem().addAction(uuid, action);

        // Mensagem de feedback
        player.sendMessage(Message
                .raw(Message.translation("message.Infinity_Nexus_BuildersWands.symmetry_placed").getAnsiMessage()
                        .replace("%count%", String.valueOf(placed))
                        .replace("%multiplier%", String.valueOf(multiplier))
                        .replace("%center_x%", String.valueOf(centerPos.x))
                        .replace("%center_z%", String.valueOf(centerPos.z)))
                .color(Color.GREEN));

        SymmetryWandProcessor.invalidatePlayerCache(ref);
    }

    private void handleUndoMode(Player player, World world, String playerUuid, PlayerRef playerRef) {
        UndoSystem undoSystem = BuilderWand.getInstance().getUndoSystem();
        if (undoSystem == null) {
            return;
        }
        UndoSystem.UndoAction lastAction = undoSystem.popLastAction(playerUuid);

        if (lastAction == null) {
            return;
        }

        List<Vector3i> positions = lastAction.getPositions();
        int blocksRemoved = 0;

        for (Vector3i pos : positions) {
            String currentBlockId = world.getBlockType(pos).getId();

            if (currentBlockId != null) {
                try {
                    world.breakBlock(pos.x, pos.y, pos.z, 0);
                    blocksRemoved++;
                    if (player.getGameMode() != GameMode.Creative) {
                        this.giveBlockToPlayer(player, currentBlockId, 1);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }

        // Tocar som de desfazer
        if (blocksRemoved > 0 && playerRef != null) {
            this.playSound(playerRef, "SFX_Block_Break_Stone", 1.0f, 0.8f);
        }

        BuilderWand builderWands = BuilderWand.getInstance();
        int maxUndo = builderWands.getConfig().getGlobalUndoHistory();
        int remainingUndo = undoSystem.getUndoCount(playerUuid);

        if (blocksRemoved > 0) {
            player.sendMessage(
                    Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.undo_success")
                            .getAnsiMessage()
                            .replace("%s", String.valueOf(blocksRemoved))
                            .replace("%d/%e", remainingUndo + "/" + maxUndo)).color(Color.YELLOW));
        } else {
            player.sendMessage(
                    Message.raw(Message.translation("message.Infinity_Nexus_BuildersWands.undo_no_blocks")
                            .getAnsiMessage()
                            .replace("%d/%e", remainingUndo + "/" + maxUndo)).color(Color.ORANGE));
        }
    }

    private void giveBlockToPlayer(Player player, String blockId, int amount) {
        Inventory inv = player.getInventory();

        // Primeiro tenta adicionar aos slots existentes do hotbar
        for (int i = 0; i < inv.getHotbar().getCapacity() && amount > 0; i++) {
            ItemStack stack = inv.getHotbar().getItemStack((short) i);
            if (stack != null && stack.getItemId().equals(blockId)
                    && stack.getQuantity() < stack.getItem().getMaxStack()) {
                int canAdd = stack.getItem().getMaxStack() - stack.getQuantity();
                int toAdd = Math.min(canAdd, amount);
                inv.getHotbar().setItemStackForSlot((short) i, stack.withQuantity(stack.getQuantity() + toAdd));
                amount -= toAdd;
            }
        }

        // Se ainda sobrar, tenta em slots vazios do hotbar
        for (int i = 0; i < inv.getHotbar().getCapacity() && amount > 0; i++) {
            ItemStack stack = inv.getHotbar().getItemStack((short) i);
            if (stack == null || stack.isEmpty()) {
                ItemStack newStack = new ItemStack(blockId, Math.min(amount, 64));
                inv.getHotbar().setItemStackForSlot((short) i, newStack);
                amount -= Math.min(amount, 64);
            }
        }

        // Se ainda sobrar, tenta no storage (inventário principal)
        for (int i = 0; i < inv.getStorage().getCapacity() && amount > 0; i++) {
            ItemStack stack = inv.getStorage().getItemStack((short) i);
            if (stack != null && stack.getItemId().equals(blockId)
                    && stack.getQuantity() < stack.getItem().getMaxStack()) {
                int canAdd = stack.getItem().getMaxStack() - stack.getQuantity();
                int toAdd = Math.min(canAdd, amount);
                inv.getStorage().setItemStackForSlot((short) i, stack.withQuantity(stack.getQuantity() + toAdd));
                amount -= toAdd;
            }
        }

        // Se ainda sobrar, tenta slots vazios no storage
        for (int i = 0; i < inv.getStorage().getCapacity() && amount > 0; i++) {
            ItemStack stack = inv.getStorage().getItemStack((short) i);
            if (stack == null || stack.isEmpty()) {
                ItemStack newStack = new ItemStack(blockId, Math.min(amount, 64));
                inv.getStorage().setItemStackForSlot((short) i, newStack);
                amount -= Math.min(amount, 64);
            }
        }

        // Atualizar inventário
        player.sendInventory();
    }

    private void playSound(PlayerRef ref, String sound, float vol, float pitch) {
        try {
            SoundUtil.playSoundEvent2dToPlayer((PlayerRef) ref,
                    (int) SoundEvent.getAssetMap().getIndex((String) sound),
                    (SoundCategory) SoundCategory.SFX,
                    (float) vol, (float) pitch);
        } catch (Exception exception) {
            // Ignorar exceção
        }
    }

    private int countItems(Inventory inv, String itemId) {
        return this.countInContainer(inv.getHotbar(), itemId) + this.countInContainer(inv.getStorage(), itemId);
    }

    private int countInContainer(ItemContainer container, String itemId) {
        int count = 0;
        for (int i = 0; i < container.getCapacity(); ++i) {
            ItemStack stack = container.getItemStack((short) i);
            if (stack == null || stack.isEmpty() || !stack.getItemId().equals(itemId))
                continue;
            count += stack.getQuantity();
        }
        return count;
    }

    private void removeItems(Inventory inv, String itemId, int amount) {
        int remaining = amount;
        remaining = this.removeFromContainer(inv.getHotbar(), itemId, remaining);
        if (remaining > 0) {
            this.removeFromContainer(inv.getStorage(), itemId, remaining);
        }
    }

    private int removeFromContainer(ItemContainer container, String itemId, int amount) {
        for (int i = 0; i < container.getCapacity() && amount > 0; ++i) {
            short slot = (short) i;
            ItemStack stack = container.getItemStack(slot);
            if (stack == null || stack.isEmpty() || !stack.getItemId().equals(itemId))
                continue;
            int q = stack.getQuantity();
            if (q <= amount) {
                container.removeItemStackFromSlot(slot);
                amount -= q;
                continue;
            }
            container.setItemStackForSlot(slot, stack.withQuantity(q - amount));
            amount = 0;
        }
        return amount;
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