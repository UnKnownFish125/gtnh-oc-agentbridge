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

    private final EnvironmentHost host;
    private final String cardId;

    public AgentCardEnvironment(EnvironmentHost host) {
        this.host = host;
        this.cardId = CardRegistry.makeId(host);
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

    @Callback(doc = "function():string -- detected terminal buffer description (debug)")
    public Object[] probe(Context context, Arguments args) {
        return new Object[] { TerminalFinder.describe(host) };
    }
}
