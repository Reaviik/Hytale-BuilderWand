package com.infinity.nexus.builderwand.util;

import com.hypixel.hytale.server.core.inventory.Inventory;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;

public class ItemUtils {

    public static int countItems(Inventory inv, String itemId) {
        return countInContainer(inv.getHotbar(), itemId) + countInContainer(inv.getStorage(), itemId);
    }

    private static int countInContainer(ItemContainer container, String itemId) {
        int count = 0;
        for (int i = 0; i < container.getCapacity(); ++i) {
            ItemStack stack = container.getItemStack((short)i);
            if (stack == null || stack.isEmpty() || !stack.getItemId().equals(itemId)) continue;
            count += stack.getQuantity();
        }
        return count;
    }
}
