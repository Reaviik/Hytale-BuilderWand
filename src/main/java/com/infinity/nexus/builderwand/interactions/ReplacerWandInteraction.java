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
import com.infinity.nexus.builderwand.processor.ReplaceWandProcessor;
import com.infinity.nexus.builderwand.util.*;

import javax.annotation.Nonnull;
import java.awt.Color;
import java.util.*;

public class ReplacerWandInteraction extends Interaction {
    public static final BuilderCodec<ReplacerWandInteraction> CODEC = BuilderCodec.builder(
            ReplacerWandInteraction.class,
            ReplacerWandInteraction::new,
            Interaction.ABSTRACT_CODEC).build();

    public ReplacerWandInteraction() {
    }

    public ReplacerWandInteraction(String id) {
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
                c.setCooldownMax(0.1f);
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

        // Verificar se é a wand de substituição
        if (heldTool == null || !heldTool.getItemId().startsWith("Infinity_Nexus_BuildersWands_ReplaceWand")) {
            return;
        }

        // Verificar durabilidade
        if (!isCreative && heldTool.getMaxDurability() > 0 && heldTool.getDurability() <= 0) {
            if (playerRef != null) {
                playSound(playerRef, "SFX_Hit_Stone", 0.5f, 0.5f);
            }
            player.sendMessage(Message.translation("server.message.Infinity_Nexus_BuildersWands.durability_broken")
                    .color(Color.RED));
            return;
        }

        BuilderWandConfig config = plugin.getConfig();

        // Obter bloco alvo
        WandMathUtils.WandTarget target = WandMathUtils.getWandTarget(player, store, ref);
        Logger.debug("Replacer triggered by %s. Target: %s", player.getDisplayName(),
                target != null ? target.blockPos() : "NONE");

        if (target == null) {
            player.sendMessage(Message
                    .translation("server.message.Infinity_Nexus_BuildersWands.replacer_no_target")
                    .color(Color.RED));
            return;
        }

        // Obter tipo do bloco clicado
        BlockType targetBlockType = WandMathUtils.getBlockType(
                world,
                target.blockPos().x,
                target.blockPos().y,
                target.blockPos().z);

        if (targetBlockType == null) {
            player.sendMessage(Message
                    .translation("server.message.Infinity_Nexus_BuildersWands.replacer_invalid_block")
                    .color(Color.RED));
            return;
        }

        String blockToReplace = targetBlockType.getId();

// Verificar se o bloco alvo está na blacklist (NÃO pode ser substituído)
        if (config.isBlockBlacklistedForReplaceWand(blockToReplace)) {
            player.sendMessage(Message
                    .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_protected_block")
                            .getAnsiMessage().replace("%s", blockToReplace))
                    .color(Color.RED));
            return;
        }

        List<String> replacementBlocks = plugin.getPlayerBlockConfig().getPlayerBlocks(uuid);
        if (replacementBlocks.isEmpty()) {
            player.sendMessage(
                    Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_no_blocks_configured")
                            .color(Color.RED));
            return;
        }

        // Encontrar um bloco de substituição válido
        String replacementBlockId = null;
        int availableReplacementBlocks = 0;

        for (String blockId : replacementBlocks) {
            // Não substituir pelo mesmo bloco
            if (blockId.equals(blockToReplace)) {
                continue;
            }

            // Verificar se o bloco de substituição está na blacklist
            if (config.isBlockBlacklistedForReplaceWand(blockId)) {
                Logger.debug("Replacer: Configured block %s is blacklisted and cannot be used", blockId);
                continue;
            }

            // Criativo: qualquer bloco válido serve
            if (isCreative) {
                replacementBlockId = blockId;
                availableReplacementBlocks = Integer.MAX_VALUE;
                break;
            }

            // Survival: verificar inventário
            int count = countItems(player.getInventory(), blockId);
            if (count > 0) {
                replacementBlockId = blockId;
                availableReplacementBlocks = count;
                break;
            }
        }

        // Se não encontrou nenhum bloco válido
        if (replacementBlockId == null) {
            player.sendMessage(
                    Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_no_valid_blocks")
                            .color(Color.RED));
            return;
        }

        if (replacementBlockId == null) {
            player.sendMessage(
                    Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_no_replacement_blocks")
                            .color(Color.RED));
            return;
        }

        int maxRange = config.getReplaceWandMaxRange();
        int maxBlocks = Math.min(config.getReplaceWandMaxBlocks(), availableReplacementBlocks);

        // Encontrar blocos para substituir na área
        List<Vector3i> positionsToReplace = findBlocksToReplace(world, target.blockPos(), blockToReplace, maxRange,
                maxBlocks);
        if (positionsToReplace.isEmpty()) {
            player.sendMessage(
                    Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_no_blocks_found")
                            .color(Color.YELLOW));
            return;
        }

        // Substituir blocos
        List<Vector3i> replacedPositions = new ArrayList<>();
        int replaced = 0;
        Map<String, Integer> recoveredBlocks = new HashMap<>();

        for (Vector3i pos : positionsToReplace) {

            try {
                // OTIMIZAÇÃO: Quebrar o bloco antes de colocar o novo para garantir
                // substituição
                world.breakBlock(pos.x, pos.y, pos.z, 0);

                // Substituir bloco
                if (SetBlock.setBlockAt(world, pos, replacementBlockId, playerRef)) {
                    replacedPositions.add(pos);
                    replaced++;

                    // Contar bloco recuperado (para survival/balanceamento)
                    if (!isCreative) {
                        recoveredBlocks.put(blockToReplace, recoveredBlocks.getOrDefault(blockToReplace, 0) + 1);
                    }

                    // Verificar limite
                    if (replaced >= maxBlocks) {
                        break;
                    }
                }
            } catch (Exception e) {
                Logger.error("Error replacing block at " + pos, e);
            }
        }

        if (replaced <= 0) {
            player.sendMessage(Message
                    .translation("server.message.Infinity_Nexus_BuildersWands.replacer_failed")
                    .color(Color.RED));
            return;
        }

        // Gerenciar inventário (survival apenas)
        if (!isCreative) {
            // Remover blocos de substituição usados
            removeItems(player.getInventory(), replacementBlockId, replaced);

            // Adicionar blocos recuperados
            for (Map.Entry<String, Integer> entry : recoveredBlocks.entrySet()) {
                String recoveredBlockId = entry.getKey();
                int count = entry.getValue();
                giveBlockToPlayer(player, recoveredBlockId, count);
            }

            ItemStack tool = player.getInventory().getItemInHand();
            if (tool != null && !tool.isEmpty()) {
                player.updateItemStackDurability(
                        ref,
                        tool,
                        player.getInventory().getHotbar(),
                        player.getInventory().getActiveHotbarSlot(),
                        -replaced,
                        store);
                player.sendInventory();
            }
        }

        // Som de substituição
        if (playerRef != null) {
            playSound(playerRef, "SFX_Block_Place_Stone", 2.0f, 0.9f);
        }
        // Mensagem de feedback
        player.sendMessage(Message
                .raw(Message.translation("server.message.Infinity_Nexus_BuildersWands.replacer_success")
                        .getAnsiMessage()
                        .replace("%replaced%", String.valueOf(replaced))
                        .replace("%from%", blockToReplace)
                        .replace("%to%", replacementBlockId))
                .color(Color.GREEN));

        ReplaceWandProcessor.invalidatePlayerCache(ref);
    }

    private List<Vector3i> findBlocksToReplace(World world, Vector3i center, String blockId, int maxRange, int maxBlocks) {

        List<Vector3i> positions = new ArrayList<>();
        Queue<Vector3i> queue = new LinkedList<>();
        Set<Vector3i> visited = new HashSet<>();

        queue.add(center);
        visited.add(center);

        while (!queue.isEmpty() && positions.size() < maxBlocks) {
            Vector3i current = queue.poll();

            // Verificar o tipo do bloco
            BlockType type = WandMathUtils.getBlockType(world, current.x, current.y, current.z);
            if (type != null && type.getId().equals(blockId)) {
                positions.add(current);

                // Adicionar vizinhos (26 direções para conexão completa)
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dy == 0 && dz == 0)
                                continue;

                            Vector3i neighbor = new Vector3i(current.x + dx, current.y + dy, current.z + dz);

                            // Verificar limite de distância (manhattan ou chebyshev)
                            if (Math.abs(neighbor.x - center.x) <= maxRange &&
                                    Math.abs(neighbor.y - center.y) <= maxRange &&
                                    Math.abs(neighbor.z - center.z) <= maxRange) {

                                if (!visited.contains(neighbor)) {
                                    visited.add(neighbor);
                                    queue.add(neighbor);
                                }
                            }
                        }
                    }
                }
            }
        }

        Logger.debug("ReplacerWand BFS: Found %d connected blocks to replace", positions.size());
        return positions;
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
            SoundUtil.playSoundEvent2dToPlayer(ref,
                    SoundEvent.getAssetMap().getIndex(sound),
                    SoundCategory.SFX,
                    vol, pitch);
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