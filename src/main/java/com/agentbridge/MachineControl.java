package com.agentbridge;

import java.lang.reflect.Method;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayerFactory;

import com.google.gson.JsonObject;

import li.cil.oc.api.machine.Machine;
import li.cil.oc.api.machine.MachineHost;
import li.cil.oc.api.network.EnvironmentHost;

/**
 * Power/state control of the OC machine behind a card. Uses OpenComputers internals through
 * reflection so the mod stays source-compatible across OC builds.
 */
public final class MachineControl {

    private MachineControl() {}

    public static Machine machine(EnvironmentHost host) {
        if (host instanceof MachineHost) {
            return ((MachineHost) host).machine();
        }
        return null;
    }

    private static Object invoke(Object target, String method) {
        if (target == null) {
            return null;
        }
        try {
            Method m = target.getClass()
                .getMethod(method);
            return m.invoke(target);
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean isRunning(EnvironmentHost host) {
        Object m = machine(host);
        Object r = invoke(m, "isRunning");
        return r instanceof Boolean && (Boolean) r;
    }

    public static boolean start(EnvironmentHost host) {
        Object m = machine(host);
        Object r = invoke(m, "start");
        return r instanceof Boolean && (Boolean) r;
    }

    public static boolean stop(EnvironmentHost host) {
        Object m = machine(host);
        Object r = invoke(m, "stop");
        return r instanceof Boolean && (Boolean) r;
    }

    /** Stop the machine, then start it again after {@code delayTicks} server ticks. */
    public static void reboot(EnvironmentHost host, int delayTicks) {
        stop(host);
        ServerTasks.schedule(new Runnable() {

            private final EnvironmentHost target = host;

            @Override
            public void run() {
                start(target);
            }
        }, Math.max(1, delayTicks));
    }

    public static JsonObject status(EnvironmentHost host) {
        JsonObject json = new JsonObject();
        Machine machine = machine(host);
        json.addProperty("host", host.getClass()
            .getName());
        json.addProperty("machine", machine == null ? null : machine.getClass()
            .getName());
        json.addProperty("running", isRunning(host));
        if (machine != null) {
            json.addProperty("uptime", machine.upTime());
            json.addProperty("components", machine.componentCount());
            json.addProperty("maxComponents", machine.maxComponents());
            json.addProperty("cpuTime", machine.cpuTime());
            json.addProperty("lastError", machine.lastError());
            JsonObject comps = new JsonObject();
            java.util.Map<String, String> components = machine.components();
            if (components != null) {
                for (java.util.Map.Entry<String, String> e : components.entrySet()) {
                    comps.addProperty(e.getKey(), e.getValue());
                }
            }
            json.add("componentList", comps);
        }
        return json;
    }

    public static EntityPlayer fakePlayer(EnvironmentHost host) {
        try {
            if (host.world() instanceof WorldServer) {
                return FakePlayerFactory.getMinecraft((WorldServer) host.world());
            }
            return null;
        } catch (Throwable t) {
            AgentBridge.LOG.warn("Could not create fake player", t);
            return null;
        }
    }
}
