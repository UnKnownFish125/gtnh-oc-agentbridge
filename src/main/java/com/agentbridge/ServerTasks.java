package com.agentbridge;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Small server-thread task queue. HTTP threads hand work (terminal / machine access) to the
 * server thread and wait for the result, because OC state must only be touched on that thread.
 */
public final class ServerTasks {

    private static final ServerTasks INSTANCE = new ServerTasks();
    private static final List<Task> QUEUE = new ArrayList<Task>();
    private static volatile Thread serverThread;

    private ServerTasks() {}

    public static void register() {
        FMLCommonHandler.instance()
            .bus()
            .register(INSTANCE);
    }

    public static void schedule(Runnable runnable, int delayTicks) {
        synchronized (QUEUE) {
            QUEUE.add(new Task(runnable, Math.max(0, delayTicks)));
        }
    }

    public static <T> T callOnServer(Callable<T> callable, long timeoutMillis) throws Exception {
        if (Thread.currentThread() == serverThread) {
            return callable.call();
        }
        FutureTask<T> future = new FutureTask<T>(callable);
        schedule(future, 0);
        return future.get(timeoutMillis, TimeUnit.MILLISECONDS);
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        serverThread = Thread.currentThread();
        List<Task> ready = new ArrayList<Task>();
        synchronized (QUEUE) {
            for (int i = QUEUE.size() - 1; i >= 0; i--) {
                Task task = QUEUE.get(i);
                if (task.delay > 0) {
                    task.delay--;
                } else {
                    ready.add(task);
                    QUEUE.remove(i);
                }
            }
        }
        for (Task task : ready) {
            try {
                task.runnable.run();
            } catch (Throwable t) {
                AgentBridge.LOG.error("Server task failed", t);
            }
        }
    }

    private static final class Task {

        private final Runnable runnable;
        private int delay;

        private Task(Runnable runnable, int delay) {
            this.runnable = runnable;
            this.delay = delay;
        }
    }
}
