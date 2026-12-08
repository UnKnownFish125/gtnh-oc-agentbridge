package com.agentbridge;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Iterator;
import java.util.Map;

import li.cil.oc.api.internal.TextBuffer;
import li.cil.oc.api.machine.Machine;
import li.cil.oc.api.machine.MachineHost;
import li.cil.oc.api.network.EnvironmentHost;

/**
 * Locates the OpenComputers terminal buffer (screen) that belongs to a card host.
 *
 * Works for computer cases (GPU/video-ram buffers), robots and machines exposing their screen
 * through installed components. All discovery is reflective, so nothing here depends on OC
 * internals at compile time.
 */
public final class TerminalFinder {

    private TerminalFinder() {}

    public static TextBuffer find(EnvironmentHost host) {
        if (host == null) {
            return null;
        }
        if (host instanceof TextBuffer) {
            return (TextBuffer) host;
        }
        Object components = invokeNoArg(host, "installedComponents");
        TextBuffer buffer = scanCollection(components, 4);
        if (buffer != null) {
            return buffer;
        }
        buffer = scanFields(host, 3);
        if (buffer != null) {
            return buffer;
        }
        buffer = findNearbyScreen(host);
        if (buffer != null) {
            return buffer;
        }
        return null;
    }

    /** Find an attached Screen block / TerminalServer buffer near the host. */
    private static TextBuffer findNearbyScreen(EnvironmentHost host) {
        Machine machine = MachineControl.machine(host);
        java.util.Set<String> addresses = new java.util.HashSet<String>();
        if (machine != null && machine.components() != null) {
            for (java.util.Map.Entry<String, String> entry : machine.components()
                .entrySet()) {
                String name = entry.getValue();
                if ("screen".equals(name) || "terminal".equals(name)) {
                    addresses.add(entry.getKey());
                }
            }
        }
        int cx = (int) Math.floor(host.xPosition());
        int cy = (int) Math.floor(host.yPosition());
        int cz = (int) Math.floor(host.zPosition());
        TextBuffer fallback = null;
        for (int dy = -8; dy <= 8; dy++) {
            for (int dx = -24; dx <= 24; dx++) {
                for (int dz = -24; dz <= 24; dz++) {
                    try {
                        int tx = cx + dx;
                        int ty = cy + dy;
                        int tz = cz + dz;
                        if (!host.world()
                            .blockExists(tx, ty, tz)) {
                            continue;
                        }
                        net.minecraft.tileentity.TileEntity tile = host.world()
                            .getTileEntity(tx, ty, tz);
                        if (tile == null) {
                            continue;
                        }
                        TextBuffer candidate = asTextBuffer(tile);
                        if (candidate == null) {
                            continue;
                        }
                        String address = nodeAddress(tile);
                        if (address != null && addresses.contains(address)) {
                            return candidate;
                        }
                        if (fallback == null) {
                            fallback = candidate;
                        }
                    } catch (Throwable ignored) {
                        // unloaded chunk etc.
                    }
                }
            }
        }
        return fallback;
    }

    private static TextBuffer asTextBuffer(Object object) {
        if (object instanceof TextBuffer) {
            return (TextBuffer) object;
        }
        Object buffer = invokeNoArg(object, "buffer");
        if (buffer instanceof TextBuffer) {
            return (TextBuffer) buffer;
        }
        return null;
    }

    private static String nodeAddress(Object object) {
        Object node = invokeNoArg(object, "node");
        if (node != null) {
            Object address = invokeNoArg(node, "address");
            if (address instanceof String) {
                return (String) address;
            }
        }
        return null;
    }

    public static String describe(EnvironmentHost host) {
        StringBuilder sb = new StringBuilder();
        sb.append("host=")
            .append(
                host.getClass()
                    .getName());
        TextBuffer buffer = find(host);
        sb.append(" terminal=")
            .append(
                buffer == null ? "NONE"
                    : buffer.getClass()
                        .getName());
        Object components = invokeNoArg(host, "installedComponents");
        Iterable<?> iterable = asIterable(components);
        if (iterable != null) {
            StringBuilder names = new StringBuilder();
            for (Object component : iterable) {
                if (names.length() > 0) {
                    names.append(", ");
                }
                names.append(
                    component.getClass()
                        .getName());
            }
            sb.append(" installed=[")
                .append(names)
                .append("]");
        }
        Machine machine = MachineControl.machine(host);
        if (machine != null) {
            sb.append(" machine=")
                .append(
                    machine.getClass()
                        .getName());
            Map<String, String> comps = machine.components();
            if (comps != null) {
                sb.append(" components=")
                    .append(comps.values());
            }
        }
        return sb.toString();
    }

    private static Object invokeNoArg(Object target, String name) {
        if (target == null) {
            return null;
        }
        try {
            Method m = target.getClass()
                .getMethod(name);
            return m.invoke(target);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Scan an Iterable (java or scala), Map values or object fields for a TextBuffer. */
    private static TextBuffer scanCollection(Object object, int depth) {
        if (object == null || depth <= 0) {
            return null;
        }
        if (object instanceof Map) {
            for (Object value : ((Map<?, ?>) object).values()) {
                if (value instanceof TextBuffer) {
                    return (TextBuffer) value;
                }
            }
        }
        // scala Map / Iterable: try values() first, then iterator()
        Object values = invokeNoArg(object, "values");
        if (values != null && values != object) {
            TextBuffer buffer = scanIterable(asIterable(values), depth - 1);
            if (buffer != null) {
                return buffer;
            }
        }
        return scanIterable(asIterable(object), depth - 1);
    }

    private static TextBuffer scanIterable(Iterable<?> iterable, int depth) {
        if (iterable == null) {
            return null;
        }
        for (Object element : iterable) {
            if (element instanceof TextBuffer) {
                return (TextBuffer) element;
            }
            TextBuffer nested = scanFields(element, depth - 1);
            if (nested != null) {
                return nested;
            }
        }
        return null;
    }

    private static TextBuffer scanFields(Object object, int depth) {
        if (object == null || depth <= 0) {
            return null;
        }
        Class<?> type = object.getClass();
        while (type != null && type != Object.class) {
            for (Field field : type.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(object);
                    if (value == null) {
                        continue;
                    }
                    if (value instanceof TextBuffer) {
                        return (TextBuffer) value;
                    }
                    String cls = value.getClass()
                        .getName();
                    if (cls.startsWith("li.cil.oc") || value instanceof Map
                        || value instanceof Iterable
                        || cls.startsWith("scala.collection")) {
                        TextBuffer nested = scanCollection(value, depth - 1);
                        if (nested != null) {
                            return nested;
                        }
                    }
                } catch (Throwable ignored) {
                    // inaccessible field
                }
            }
            type = type.getSuperclass();
        }
        return null;
    }

    private static Iterable<?> asIterable(final Object object) {
        if (object == null) {
            return null;
        }
        if (object instanceof Iterable) {
            return (Iterable<?>) object;
        }
        final Object iterator;
        try {
            iterator = object.getClass()
                .getMethod("iterator")
                .invoke(object);
        } catch (Throwable t) {
            return null;
        }
        if (iterator == null) {
            return null;
        }
        return new Iterable<Object>() {

            @Override
            public Iterator<Object> iterator() {
                return new Iterator<Object>() {

                    @Override
                    public boolean hasNext() {
                        try {
                            return (Boolean) iterator.getClass()
                                .getMethod("hasNext")
                                .invoke(iterator);
                        } catch (Throwable t) {
                            return false;
                        }
                    }

                    @Override
                    public Object next() {
                        try {
                            return iterator.getClass()
                                .getMethod("next")
                                .invoke(iterator);
                        } catch (Throwable t) {
                            throw new java.util.NoSuchElementException();
                        }
                    }

                    @Override
                    public void remove() {
                        throw new UnsupportedOperationException();
                    }
                };
            }
        };
    }
}
