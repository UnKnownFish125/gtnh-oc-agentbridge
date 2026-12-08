package com.agentbridge.item;

import java.util.List;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;

import com.agentbridge.AgentBridge;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Agent wireless interface card. Insert into an OpenComputers machine (card slot) to expose the
 * machine terminal and power management over the local HTTP bridge.
 */
public class ItemAgentCard extends Item {

    @SideOnly(Side.CLIENT)
    private IIcon icon;

    public ItemAgentCard() {
        super();
        setUnlocalizedName("agentbridge.agent_card");
        setMaxStackSize(1);
        setCreativeTab(CreativeTabs.tabMisc);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        icon = register.registerIcon("agentbridge:agent_card");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIconFromDamage(int damage) {
        return icon;
    }

    @Override
    @SuppressWarnings({ "unchecked", "rawtypes" })
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        lines.add(EnumChatFormatting.GRAY + "外部接口: " + AgentBridge.bind + ":" + AgentBridge.port);
        lines.add(EnumChatFormatting.DARK_GRAY + "token: " + AgentBridge.token);
        lines.add(EnumChatFormatting.DARK_GRAY + "插入 OC 机箱 / 机器人的卡槽");
    }
}
