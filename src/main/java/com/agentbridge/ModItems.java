package com.agentbridge;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.agentbridge.item.ItemAgentCard;

import cpw.mods.fml.common.registry.GameRegistry;

public final class ModItems {

    public static Item itemAgentCard;

    private ModItems() {}

    public static void init() {
        itemAgentCard = new ItemAgentCard();
        GameRegistry.registerItem(itemAgentCard, "agent_card");
    }

    public static boolean isAgentCard(ItemStack stack) {
        return stack != null && stack.getItem() == itemAgentCard;
    }
}
