package dev.aether.core;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Small typed event bus; dispatch is synchronous on the calling thread by design. */
public final class EventBus {

    private final Map<Class<?>, CopyOnWriteArrayList<Consumer<?>>> handlers = new ConcurrentHashMap<>();

    public <T> Subscription subscribe(Class<T> type, Consumer<T> handler) {
        if (type == null || handler == null) throw new IllegalArgumentException("type/handler required");
        CopyOnWriteArrayList<Consumer<?>> list = handlers.computeIfAbsent(type, k -> new CopyOnWriteArrayList<>());
        list.add(handler);
        return () -> list.remove(handler);
    }

    @SuppressWarnings("unchecked")
    public <T> void post(T event) {
        if (event == null) return;
        for (Class<?> type : List.copyOf(handlers.keySet())) {
            if (!type.isInstance(event)) continue;
            CopyOnWriteArrayList<Consumer<?>> list = handlers.get(type);
            if (list == null) continue;
            for (Consumer<?> handler : list) {
                try {
                    ((Consumer<T>) handler).accept(event);
                } catch (RuntimeException e) {
                    Log.error("Event handler failed for " + type.getSimpleName(), e);
                }
            }
        }
    }

    public void clear() {
        handlers.clear();
    }

    @FunctionalInterface
    public interface Subscription extends AutoCloseable {
        void unsubscribe();

        @Override
        default void close() {
            unsubscribe();
        }
    }
}
