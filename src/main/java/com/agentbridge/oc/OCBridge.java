package com.agentbridge.oc;

import com.agentbridge.AgentBridge;

import cpw.mods.fml.common.Loader;

public final class OCBridge {

    private static boolean registered;

    private OCBridge() {}

    public static void register() {
        if (!Loader.isModLoaded("OpenComputers")) {
            AgentBridge.LOG.warn("OpenComputers not loaded; agent card driver not registered");
            return;
        }
        try {
            li.cil.oc.api.API.driver.add(new DriverAgentCard());
            registered = true;
            AgentBridge.LOG.info("Registered OpenComputers driver for agent card");
        } catch (Throwable t) {
            AgentBridge.LOG.error("Failed to register OpenComputers driver", t);
        }
    }

    public static boolean isRegistered() {
        return registered;
    }
}
