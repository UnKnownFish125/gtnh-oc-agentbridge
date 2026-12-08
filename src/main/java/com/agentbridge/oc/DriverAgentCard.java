package com.agentbridge.oc;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.agentbridge.ModItems;

import li.cil.oc.api.driver.item.HostAware;
import li.cil.oc.api.driver.item.Slot;
import li.cil.oc.api.machine.MachineHost;
import li.cil.oc.api.network.EnvironmentHost;
import li.cil.oc.api.network.ManagedEnvironment;

/**
 * OpenComputers item driver: makes the agent card a regular card-slot component.
 */
public class DriverAgentCard implements HostAware {

    @Override
    public boolean worksWith(ItemStack stack) {
        return ModItems.isAgentCard(stack);
    }

    @Override
    public boolean worksWith(ItemStack stack, Class<? extends EnvironmentHost> host) {
        return worksWith(stack) && MachineHost.class.isAssignableFrom(host);
    }

    @Override
    public ManagedEnvironment createEnvironment(ItemStack stack, EnvironmentHost host) {
        return new AgentCardEnvironment(host, stack);
    }

    @Override
    public String slot(ItemStack stack) {
        return Slot.Card;
    }

    @Override
    public int tier(ItemStack stack) {
        // Tier 1 so it fits the card slots of T1+ computer cases.
        return 1;
    }

    @Override
    public NBTTagCompound dataTag(ItemStack stack) {
        if (stack.stackTagCompound == null) {
            stack.stackTagCompound = new NBTTagCompound();
        }
        return stack.stackTagCompound;
    }
}
