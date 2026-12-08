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

    /**
     * Feed text into the machine as key_down signals (same events the keyboard component
     * produces for a player). This bypasses the keyboard's player-usable check.
     */
    public static boolean typeText(EnvironmentHost host, String text) {
        Object machine = machine(host);
        if (machine == null || text == null) {
            return false;
        }
        String keyboard = keyboardAddress(machine);
        try {
            Method signal = machine.getClass()
                .getMethod("signal", String.class, Object[].class);
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                signal.invoke(machine, "key_down", eventArgs(keyboard, Character.valueOf(c), Integer.valueOf(keyCode(c))));
            }
            return true;
        } catch (Throwable t) {
            AgentBridge.LOG.warn("Failed to inject keys into machine", t);
            return false;
        }
    }

    private static Object[] eventArgs(String sourceAddress, Object... values) {
        if (sourceAddress == null) {
            return values;
        }
        Object[] args = new Object[values.length + 1];
        args[0] = sourceAddress;
        System.arraycopy(values, 0, args, 1, values.length);
        return args;
    }

    private static String keyboardAddress(Object machine) {
        try {
            Object components = machine.getClass()
                .getMethod("components")
                .invoke(machine);
            if (components instanceof java.util.Map) {
                for (Object entryObject : ((java.util.Map<?, ?>) components).entrySet()) {
                    java.util.Map.Entry<?, ?> entry = (java.util.Map.Entry<?, ?>) entryObject;
                    if ("keyboard".equals(entry.getValue())) {
                        return String.valueOf(entry.getKey());
                    }
                }
            }
        } catch (Throwable ignored) {
            // no keyboard component
        }
        return null;
    }

    public static boolean sendKey(EnvironmentHost host, char c, int code, boolean down) {
        Object machine = machine(host);
        if (machine == null) {
            return false;
        }
        String keyboard = keyboardAddress(machine);
        try {
            Method signal = machine.getClass()
                .getMethod("signal", String.class, Object[].class);
            signal.invoke(
                machine,
                down ? "key_down" : "key_up",
                eventArgs(keyboard, Character.valueOf(c), Integer.valueOf(code)));
            return true;
        } catch (Throwable t) {
            AgentBridge.LOG.warn("Failed to inject key into machine", t);
            return false;
        }
    }

    public static int keyCode(char c) {
        if (c == '\n' || c == '\r') {
            return 28;
        }
        if (c == '\b') {
            return 14;
        }
        if (c == '\t') {
            return 15;
        }
        if (c == 27) {
            return 1;
        }
        return 0;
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
