package com.infinity.nexus.builderwand.util;

import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.Inventory;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;

public class InventoryUtils {


    public static int countItems(Inventory inv, String itemId) {
        return countInContainer(inv.getHotbar(), itemId) + countInContainer(inv.getStorage(), itemId);
    }

    public static int countInContainer(ItemContainer container, String itemId) {
        int count = 0;
        for (int i = 0; i < container.getCapacity(); ++i) {
            ItemStack stack = container.getItemStack((short) i);
            if (stack == null || stack.isEmpty() || !stack.getItemId().equals(itemId)) continue;
            count += stack.getQuantity();
        }
        return count;
    }

    public static void removeItems(Inventory inv, String itemId, int amount) {
        int remaining = amount;
        remaining = removeFromContainer(inv.getHotbar(), itemId, remaining);
        if (remaining > 0) {
            removeFromContainer(inv.getStorage(), itemId, remaining);
        }
    }

    public static int removeFromContainer(ItemContainer container, String itemId, int amount) {
        for (int i = 0; i < container.getCapacity() && amount > 0; ++i) {
            short slot = (short) i;
            ItemStack stack = container.getItemStack(slot);
            if (stack == null || stack.isEmpty() || !stack.getItemId().equals(itemId)) continue;

            int q = stack.getQuantity();
            if (q <= amount) {
                container.removeItemStackFromSlot(slot);
                amount -= q;
            } else {
                container.setItemStackForSlot(slot, stack.withQuantity(q - amount));
                amount = 0;
            }
        }
        return amount;
    }


    public static void giveBlockToPlayer(Player player, String blockId, int amount) {
        Inventory inv = player.getInventory();

        // Hotbar - empilhar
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

        // Hotbar - slots vazios
        for (int i = 0; i < inv.getHotbar().getCapacity() && amount > 0; i++) {
            ItemStack stack = inv.getHotbar().getItemStack((short) i);
            if (stack == null || stack.isEmpty()) {
                ItemStack newStack = new ItemStack(blockId, Math.min(amount, 64));
                inv.getHotbar().setItemStackForSlot((short) i, newStack);
                amount -= Math.min(amount, 64);
            }
        }

        // Storage - empilhar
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

        // Storage - slots vazios
        for (int i = 0; i < inv.getStorage().getCapacity() && amount > 0; i++) {
            ItemStack stack = inv.getStorage().getItemStack((short) i);
            if (stack == null || stack.isEmpty()) {
                ItemStack newStack = new ItemStack(blockId, Math.min(amount, 64));
                inv.getStorage().setItemStackForSlot((short) i, newStack);
                amount -= Math.min(amount, 64);
            }
        }

        player.sendInventory();
    }
}
