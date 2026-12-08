package com.agentbridge.oc;

import net.minecraft.nbt.NBTTagCompound;

import com.agentbridge.AgentBridge;
import com.agentbridge.CardRegistry;
import com.agentbridge.TerminalFinder;

import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.EnvironmentHost;
import li.cil.oc.api.network.Visibility;
import li.cil.oc.api.prefab.ManagedEnvironment;

/**
 * The OC component created for an installed agent card.
 *
 * Visible from Lua as component.agent. The actual agent-facing API is the local HTTP bridge.
 */
public class AgentCardEnvironment extends ManagedEnvironment {

    private static final String TAG_ID = "agentbridgeCardId";
    private static final String TAG_TOKEN = "agentbridgeCardToken";

    private final EnvironmentHost host;
    private String cardId;
    private String cardToken;

    public AgentCardEnvironment(EnvironmentHost host, net.minecraft.item.ItemStack stack) {
        this.host = host;
        java.util.Random random = new java.util.Random();
        String id = null;
        String token = null;
        net.minecraft.nbt.NBTTagCompound stackTag = stack.stackTagCompound;
        if (stackTag != null) {
            if (stackTag.hasKey(TAG_ID)) {
                id = stackTag.getString(TAG_ID);
            }
            if (stackTag.hasKey(TAG_TOKEN)) {
                token = stackTag.getString(TAG_TOKEN);
            }
        }
        if (id == null || id.isEmpty()) {
            id = Long.toHexString(random.nextLong());
        }
        if (token == null || token.isEmpty()) {
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < 32; i++) {
                builder.append("0123456789abcdef".charAt(random.nextInt(16)));
            }
            token = builder.toString();
        }
        this.cardId = id;
        this.cardToken = token;
        if (stackTag == null) {
            stackTag = new net.minecraft.nbt.NBTTagCompound();
            stack.stackTagCompound = stackTag;
        }
        stackTag.setString(TAG_ID, cardId);
        stackTag.setString(TAG_TOKEN, cardToken);
        setNode(
            li.cil.oc.api.API.network
                .newNode(this, Visibility.Network)
                .withComponent("agent")
                .create());
        CardRegistry.register(this);
    }

    private void writeState(net.minecraft.nbt.NBTTagCompound nbt) {
        if (nbt == null) {
            return;
        }
        nbt.setString(TAG_ID, cardId);
        nbt.setString(TAG_TOKEN, cardToken);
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
    public boolean canUpdate() {
        return false;
    }

    @Override
    public void onConnect(li.cil.oc.api.network.Node node) {
        CardRegistry.refresh(this);
        super.onConnect(node);
    }

    @Override
    public void onDisconnect(li.cil.oc.api.network.Node node) {
        CardRegistry.unregister(this);
        super.onDisconnect(node);
    }

    @Override
    public void load(NBTTagCompound nbt) {
        if (nbt != null && nbt.hasKey(TAG_ID) && nbt.hasKey(TAG_TOKEN)) {
            String storedId = nbt.getString(TAG_ID);
            String storedToken = nbt.getString(TAG_TOKEN);
            if (storedId != null && !storedId.isEmpty() && storedToken != null && !storedToken.isEmpty()) {
                this.cardId = storedId;
                this.cardToken = storedToken;
                CardRegistry.refresh(this);
            }
        }
    }

    @Override
    public void save(NBTTagCompound nbt) {
        writeState(nbt);
    }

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
