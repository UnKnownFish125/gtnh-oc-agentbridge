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
        lines.add(EnumChatFormatting.GRAY + "插入 OC 机箱 / 机器人的卡槽，");
        lines.add(EnumChatFormatting.GRAY + "外部 agent 即可通过本机 HTTP 接口访问终端与电源管理。");
        if (advanced) {
            lines.add(EnumChatFormatting.GOLD + "外部接口: " + EnumChatFormatting.WHITE + AgentBridge.bind + ":" + AgentBridge.port);
            String cardId = null;
            String cardToken = null;
            net.minecraft.nbt.NBTTagCompound tag = stack.stackTagCompound;
            if (tag != null) {
                if (tag.hasKey("agentbridgeCardId")) {
                    cardId = tag.getString("agentbridgeCardId");
                }
                if (tag.hasKey("agentbridgeCardToken")) {
                    cardToken = tag.getString("agentbridgeCardToken");
                }
            }
            if (cardToken != null) {
                lines.add(EnumChatFormatting.GOLD + "card id: " + EnumChatFormatting.WHITE + cardId);
                lines.add(EnumChatFormatting.GOLD + "card token: " + EnumChatFormatting.WHITE + cardToken);
            } else {
                lines.add(EnumChatFormatting.DARK_GRAY + "card id/token: 插入 OC 后生成");
            }
            lines.add(EnumChatFormatting.GOLD + "Lua: " + EnumChatFormatting.WHITE + "component.agent.id() / token() / probe()");
            lines.add(EnumChatFormatting.GOLD + "接口: " + EnumChatFormatting.WHITE + "GET /cards, /screen; POST /reboot, /paste");
        } else {
            lines.add(EnumChatFormatting.DARK_GRAY + "按住 Shift 查看接口信息");
        }
    }
}
