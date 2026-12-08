package com.agentbridge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.agentbridge.oc.AgentCardEnvironment;

import li.cil.oc.api.network.EnvironmentHost;

/**
 * Runtime registry of all installed agent cards (one per card item).
 */
public final class CardRegistry {

    private static final Map<String, AgentCardEnvironment> CARDS = new ConcurrentHashMap<String, AgentCardEnvironment>();

    private CardRegistry() {}

    /** Fallback id used only if a card item has no stored id. */
    public static String makeId(EnvironmentHost host) {
        int dim = host.world() == null ? Integer.MIN_VALUE : host.world().provider.dimensionId;
        int x = (int) Math.floor(host.xPosition());
        int y = (int) Math.floor(host.yPosition());
        int z = (int) Math.floor(host.zPosition());
        String type = host.getClass()
            .getSimpleName();
        return type + "@" + dim + ":" + x + "," + y + "," + z;
    }

    public static void register(AgentCardEnvironment env) {
        CARDS.put(env.getCardId(), env);
        AgentBridge.LOG.info("Agent card registered: {} ({})", env.getCardId(), env.getHostType());
    }

    public static void refresh(AgentCardEnvironment env) {
        for (java.util.Map.Entry<String, AgentCardEnvironment> entry : CARDS.entrySet()) {
            if (entry.getValue() == env) {
                CARDS.remove(entry.getKey());
                break;
            }
        }
        CARDS.put(env.getCardId(), env);
    }

    public static void unregister(AgentCardEnvironment env) {
        // Only remove the mapping if it still points at this instance; a newer environment
        // for the same card item may already have replaced it (chunk reload cycles).
        if (CARDS.remove(env.getCardId(), env)) {
            AgentBridge.LOG.info("Agent card removed: {}", env.getCardId());
        }
    }

    public static AgentCardEnvironment find(String id) {
        return id == null ? null : CARDS.get(id);
    }

    public static Collection<AgentCardEnvironment> all() {
        return CARDS.values();
    }

    public static List<String> ids() {
        List<String> list = new ArrayList<String>();
        list.addAll(CARDS.keySet());
        java.util.Collections.sort(list);
        return list;
    }
}
