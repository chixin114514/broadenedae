package io.github.ydmq.broadenedae.client;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Set;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

public final class AeTerminalViewBatchingSupport {
    private static final Set<DeferredRepoViewFlush> PENDING_REPOS = Collections
            .newSetFromMap(new IdentityHashMap<>());

    private static boolean initialized;
    private static int clientTick;

    private AeTerminalViewBatchingSupport() {
    }

    public static void initialize() {
        if (initialized) {
            return;
        }

        initialized = true;
        MinecraftForge.EVENT_BUS.addListener(AeTerminalViewBatchingSupport::onClientTick);
    }

    public static int currentClientTick() {
        return clientTick;
    }

    public static void enqueue(DeferredRepoViewFlush repo) {
        synchronized (PENDING_REPOS) {
            PENDING_REPOS.add(repo);
        }
    }

    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        clientTick++;
        synchronized (PENDING_REPOS) {
            Iterator<DeferredRepoViewFlush> iterator = PENDING_REPOS.iterator();
            while (iterator.hasNext()) {
                if (iterator.next().broadenedae$flushDeferredViewUpdate(clientTick)) {
                    iterator.remove();
                }
            }
        }
    }

    public interface DeferredRepoViewFlush {
        boolean broadenedae$flushDeferredViewUpdate(int currentClientTick);
    }
}
