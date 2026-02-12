package com.infinity.nexus.builderwand.interactions;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.protocol.*;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.InteractionChain;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.RootInteraction;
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
import com.hypixel.hytale.server.core.universe.world.accessor.BlockAccessor;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.infinity.nexus.builderwand.BuilderWand;
import com.infinity.nexus.builderwand.config.BuilderWandConfig;
import com.infinity.nexus.builderwand.processor.BuilderWandProcessor;
import com.infinity.nexus.builderwand.util.*;

import javax.annotation.Nonnull;
import java.awt.Color;
import java.util.*;
import java.util.List;

public class BuildersWandInteraction extends Interaction {
    public static final BuilderCodec<BuildersWandInteraction> CODEC = BuilderCodec.builder(
            BuildersWandInteraction.class,
            BuildersWandInteraction::new,
            Interaction.ABSTRACT_CODEC).build();

    public BuildersWandInteraction() {
    }

    public BuildersWandInteraction(String id) {
        super(id);
    }

    public WaitForDataFrom getWaitForDataFrom() {
        return WaitForDataFrom.Client;
    }

    protected void tick0(boolean firstRun, float time,
            @Nonnull InteractionType type,
            @Nonnull InteractionContext context,
            @Nonnull CooldownHandler cooldownHandler) {

        // context.getMetaStore().putMetaObject(Interaction.TARGET_BLOCK_RAW, new
        // BlockPosition(Objects.requireNonNull(context.getTargetBlock()).x,
        // context.getTargetBlock().y, context.getTargetBlock().z));

        if (!firstRun)
            return;

        String rootId = context.getRootInteractionId(type);
        if (rootId != null) {
            Cooldown c = cooldownHandler.getCooldown(rootId);
            if (c != null)
                c.setCooldownMax(0.05f);
        }

        CommandBuffer cmd = context.getCommandBuffer();
        if (cmd == null)
            return;

        Ref<EntityStore> ref = context.getOwningEntity();
        if (ref == null)
            return;

        Player player = (Player) cmd.getComponent(ref, Player.getComponentType());
        if (player == null)
            return;

        World world = Universe.get()
                .getWorlds()
                .get(player.getPlayerConfigData().getWorld());
        if (world == null)
            return;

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

        if (!isCreative && heldTool != null &&
                heldTool.getMaxDurability() > 0 &&
                heldTool.getDurability() <= 0) {

            if (playerRef != null) {
                playSound(playerRef, "SFX_Hit_Stone", 0.5f, 0.5f);
            }
            player.sendMessage(Message.translation("server.message.Infinity_Nexus_BuildersWands.durability_broken")
                    .color(Color.RED));
            return;
        }

        if (heldTool == null ||
                !heldTool.getItemId().startsWith("Infinity_Nexus_BuildersWands_Wand_")) {
            return;
        }

        String tierName = heldTool.getItemId()
                .replace("Infinity_Nexus_BuildersWands_Wand_", "")
                .toLowerCase();

        BuilderWandConfig.WandTier tier = BuilderWandConfig.getTierById(tierName);

        boolean consumesDurability = tier.isConsumeDurability();

        MovementStatesComponent movement = store.getComponent(ref, MovementStatesComponent.getComponentType());

        if (movement != null && movement.getMovementStates().crouching) {
            handleUndoMode(player, world, uuid, playerRef);
            return;
        }

        List<String> selectedBlocks = plugin.getPlayerBlockConfig().getPlayerBlocks(uuid);

        WandMathUtils.WandTarget target = WandMathUtils.getWandTarget(player, store, ref);
        Logger.debug("Interaction triggered by %s. Target: %s", player.getDisplayName(),
                target != null ? target.blockPos() : "NONE");

        if (target == null)
            return;

        BlockType sourceType = WandMathUtils.getBlockType(
                world,
                target.blockPos().x,
                target.blockPos().y,
                target.blockPos().z);
        if (sourceType == null)
            return;

        String fallbackBlock = sourceType.getId();

        Map<String, Integer> availableBlocks = new LinkedHashMap<>();

        if (!selectedBlocks.isEmpty()) {
            for (String blockId : selectedBlocks) {
                if (!tier.canPlaceBlock(blockId)) {
                    player.sendMessage(Message
                            .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.not_allowed_block")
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
                        .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.no_inventory_blocks")
                                .getAnsiMessage().replace("%s", blockList.toString()))
                        .color(Color.RED));
                return;
            }
        } else {
            // NÃO TEM blocos selecionados - usar bloco olhado
            if (!tier.canPlaceBlock(fallbackBlock)) {
                player.sendMessage(
                        Message.translation("server.message.Infinity_Nexus_BuildersWands.not_allowed_this_block")
                                .color(Color.RED));
                return;
            }

            if (isCreative) {
                availableBlocks.put(fallbackBlock, Integer.MAX_VALUE);
            } else {
                int count = countItems(player.getInventory(), fallbackBlock);
                if (count <= 0) {
                    player.sendMessage(Message
                            .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.no_fallback_blocks")
                                    .getAnsiMessage().replace("%s", fallbackBlock))
                            .color(Color.RED));
                    return;
                }
                availableBlocks.put(fallbackBlock, count);
            }
        }

        // 2. Criar lista de blocos com peso proporcional à quantidade
        List<String> weightedBlockList = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : availableBlocks.entrySet()) {
            String blockId = entry.getKey();
            int count = Math.min(entry.getValue(), 64); // Limitar para evitar listas muito grandes

            // Adicionar o bloco múltiplas vezes baseado na quantidade
            // Mais quantidade = mais chances de aparecer
            for (int i = 0; i < count; i++) {
                weightedBlockList.add(blockId);
            }
        }

        if (weightedBlockList.isEmpty()) {
            return;
        }

        // 3. Calcular limite máximo de blocos
        int maxBlocksToPlace = tier.getMaxBlocks();

        if (!isCreative) {
            // Calcular total de blocos disponíveis
            int totalAvailable = 0;
            for (int count : availableBlocks.values()) {
                totalAvailable += count;
            }
            maxBlocksToPlace = Math.min(maxBlocksToPlace, totalAvailable);
        }

        if (maxBlocksToPlace <= 0) {
            return;
        }

        // 4. Obter posições conectadas
        List<Vector3i> connectedBlocks = WandMathUtils.getConnectedBlocks(
                world,
                target.blockPos(),
                target.face(),
                maxBlocksToPlace,
                tier);

        if (connectedBlocks.isEmpty())
            return;

        List<Vector3i> placedPositions = new ArrayList<>();
        int placed = 0;
        Map<String, Integer> blocksPlacedCount = new HashMap<>();

        // Embaralhar a lista para distribuição aleatória
        if (!weightedBlockList.isEmpty()) {
            Collections.shuffle(weightedBlockList);
        }

        for (Vector3i pos : connectedBlocks) {
            int nx = pos.x + target.face().x;
            int ny = pos.y + target.face().y;
            int nz = pos.z + target.face().z;

            // Verificar limites do mundo
            if (ny < 0 || ny >= 320 ||
                    nx < -30000000 || nx > 30000000 ||
                    nz < -30000000 || nz > 30000000) {
                Logger.debug("Skipping pos [%d, %d, %d]: outside world limits", nx, ny, nz);
                continue;
            }

            // Verificar colisão com jogador
            if (transform != null &&
                    WandMathUtils.isBlockOccupiedByPlayer(
                            transform.getPosition(), nx, ny, nz)) {
                Logger.debug("Skipping pos [%d, %d, %d]: occupied by player", nx, ny, nz);
                continue;
            }

            // Verificar se pode substituir bloco existente
            BlockType existing = WandMathUtils.getBlockType(world, nx, ny, nz);

            if (existing != null &&
                    !tier.canReplaceBlock(existing.getId())) {
                Logger.debug("Skipping pos [%d, %d, %d]: cannot replace block %s", nx, ny, nz, existing.getId());
                continue;
            }

            // Escolher bloco baseado na lista ponderada
            String blockKey;
            if (weightedBlockList.isEmpty()) {
                // Lista vazia, não pode colocar
                continue;
            } else if (availableBlocks.size() == 1) {
                // Apenas um tipo de bloco
                blockKey = weightedBlockList.get(0);
            } else {
                // Usar lista ponderada por quantidade
                int index = placed % Math.min(weightedBlockList.size(), 100); // Limitar índice
                blockKey = weightedBlockList.get(index);
            }

            // Verificar se ainda temos este bloco disponível
            if (!isCreative) {
                int remaining = availableBlocks.getOrDefault(blockKey, 0);
                if (remaining <= 0) {
                    // Este bloco acabou, pular
                    continue;
                }
            }


            if (!SetBlock.setBlockAt(world, new Vector3i(nx, ny, nz), blockKey, playerRef)) {
                continue;
            }

            // world.setBlock(nx, ny, nz, blockKey);
            // placeBlockViaFork(context, nx, ny, nz, player, blockKey);

            placedPositions.add(new Vector3i(nx, ny, nz));
            placed++;

            // Atualizar contadores
            blocksPlacedCount.put(blockKey, blocksPlacedCount.getOrDefault(blockKey, 0) + 1);

            if (!isCreative) {
                // Atualizar quantidade disponível
                int newCount = availableBlocks.get(blockKey) - 1;
                availableBlocks.put(blockKey, newCount);

                // Remover uma ocorrência da lista ponderada
                // Precisamos remover apenas uma instância, não todas
                int indexToRemove = -1;
                for (int i = 0; i < weightedBlockList.size(); i++) {
                    if (weightedBlockList.get(i).equals(blockKey)) {
                        indexToRemove = i;
                        break;
                    }
                }
                if (indexToRemove != -1) {
                    weightedBlockList.remove(indexToRemove);
                }
            }

            if (placed >= maxBlocksToPlace)
                break;
        }

        if (placed <= 0)
            return;

        // 6. Remover itens do inventário (survival apenas)
        if (!isCreative) {
            for (Map.Entry<String, Integer> entry : blocksPlacedCount.entrySet()) {
                String blockId = entry.getKey();
                int count = entry.getValue();
                removeItems(player.getInventory(), blockId, count);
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

        if (playerRef != null) {
            playSound(playerRef, "SFX_Default_Build", 3.0f, 1.0f);
        }

        // 7. Criar ação de UNDO
        String undoBlockId = availableBlocks.keySet().iterator().next(); // Primeiro bloco
        UndoSystem.UndoAction action = new UndoSystem.UndoAction(undoBlockId, placedPositions);

        plugin.getUndoSystem().addAction(uuid, action);

        // 8. Mensagem de feedback
        String extraInfo = "";

        if (blocksPlacedCount.size() > 1) {
            extraInfo = " using " + blocksPlacedCount.size() + " block types";

            // Mostrar distribuição se não for muita
            if (blocksPlacedCount.size() <= 5) {
                StringBuilder distribution = new StringBuilder(" (");
                int i = 0;
                for (Map.Entry<String, Integer> entry : blocksPlacedCount.entrySet()) {
                    if (i > 0)
                        distribution.append(", ");
                    distribution.append(entry.getValue()).append("x ").append(entry.getKey());
                    i++;
                }
                distribution.append(")");
                extraInfo += distribution.toString();
            }
        } else if (blocksPlacedCount.size() == 1) {
            String blockId = blocksPlacedCount.keySet().iterator().next();
            if (!blockId.equals(fallbackBlock) || !selectedBlocks.isEmpty()) {
                extraInfo = " (" + blockId + ")";
            }
        }

        player.sendMessage(Message.raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.placed_blocks")
                .getAnsiMessage()
                .replace("%d", String.valueOf(placed))
                .replace("%s", extraInfo)).color(Color.GREEN));

        BuilderWandProcessor.invalidatePlayerCache(ref);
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
                if (!CanPlaceOrClaim.canPlayerBuildAt(playerRef, world, pos)) {
                    Logger.debug("Cannot undo at [%d, %d, %d]: no SimpleClaims permission", pos.x, pos.y, pos.z);
                    continue;
                }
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
                    Message.raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.undo_success")
                            .getAnsiMessage()
                            .replace("%s", String.valueOf(blocksRemoved))
                            .replace("%d/%e", remainingUndo + "/" + maxUndo)).color(Color.YELLOW));
        } else {
            player.sendMessage(
                    Message.raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.undo_no_blocks")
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