package com.agentbridge.oc;

import net.minecraft.nbt.NBTTagCompound;

import com.agentbridge.AgentBridge;
import com.agentbridge.CardRegistry;
import com.agentbridge.TerminalFinder;

import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.EnvironmentHost;
import li.cil.oc.api.network.SimpleComponent;
import li.cil.oc.api.network.Visibility;
import li.cil.oc.api.prefab.ManagedEnvironment;

/**
 * The OC component created for an installed agent card.
 *
 * Visible from Lua as component.agent. The actual agent-facing API is the local HTTP bridge.
 */
public class AgentCardEnvironment extends ManagedEnvironment implements SimpleComponent {

    private static final String NBT_ROOT = "agentbridge";

    private final EnvironmentHost host;
    private final String cardId;
    private final String cardToken;

    public AgentCardEnvironment(EnvironmentHost host, net.minecraft.item.ItemStack stack) {
        this.host = host;
        net.minecraft.nbt.NBTTagCompound tag = stack.stackTagCompound;
        if (tag == null) {
            tag = new net.minecraft.nbt.NBTTagCompound();
            stack.stackTagCompound = tag;
        }
        net.minecraft.nbt.NBTTagCompound data = tag.getCompoundTag(NBT_ROOT);
        java.util.Random random = new java.util.Random();
        if (!data.hasKey("id")) {
            data.setString("id", Long.toHexString(random.nextLong()));
        }
        if (!data.hasKey("token")) {
            StringBuilder token = new StringBuilder();
            for (int i = 0; i < 32; i++) {
                token.append("0123456789abcdef".charAt(random.nextInt(16)));
            }
            data.setString("token", token.toString());
        }
        tag.setTag(NBT_ROOT, data);
        this.cardId = data.getString("id");
        this.cardToken = data.getString("token");
        setNode(
            li.cil.oc.api.API.network
                .newNode(this, Visibility.Network)
                .withComponent("agent")
                .create());
        CardRegistry.register(this);
    }

    public String getCardId() {
        return cardId;
    }

    public String getCardToken() {
        return cardToken;
    }

    public EnvironmentHost getHost() {
        return host;
    }

    public String getHostType() {
        return host.getClass()
            .getSimpleName();
    }

    @Override
    public String getComponentName() {
        return "agent";
    }

    @Override
    public boolean canUpdate() {
        return false;
    }

    @Override
    public void onDisconnect(li.cil.oc.api.network.Node node) {
        CardRegistry.unregister(this);
        super.onDisconnect(node);
    }

    @Override
    public void load(NBTTagCompound nbt) {}

    @Override
    public void save(NBTTagCompound nbt) {}

    @Callback(doc = "function():string -- card id used by the external HTTP bridge")
    public Object[] id(Context context, Arguments args) {
        return new Object[] { cardId };
    }

    @Callback(doc = "function():string -- host type and position")
    public Object[] where(Context context, Arguments args) {
        return new Object[] { cardId };
    }

    @Callback(doc = "function():string -- access token of this card")
    public Object[] token(Context context, Arguments args) {
        return new Object[] { cardToken };
    }

    @Callback(doc = "function():string -- detected terminal buffer description (debug)")
    public Object[] probe(Context context, Arguments args) {
        return new Object[] { TerminalFinder.describe(host) };
    }
}
