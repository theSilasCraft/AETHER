package dev.aether.ui;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.imageio.ImageIO;

import dev.aether.core.Log;
import dev.aether.net.Http;

/** Small LRU of remote thumbnails with background loading and repaint callbacks. */
public final class ImageCache {

    private final Http http;
    private final ExecutorService executor = Executors.newFixedThreadPool(3, runnable -> {
        Thread thread = new Thread(runnable, "aether-images");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<String, BufferedImage> cache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) {
            return size() > 96;
        }
    };
    private final Set<String> loading = ConcurrentHashMap.newKeySet();
    private Runnable repaint = () -> {
    };

    public ImageCache(Http http) {
        this.http = http;
    }

    public void onLoaded(Runnable repaint) {
        this.repaint = repaint;
    }

    /** Returns a cached image or null; a miss schedules a download. */
    public BufferedImage get(String url) {
        if (url == null || url.isBlank()) return null;
        synchronized (cache) {
            BufferedImage image = cache.get(url);
            if (image != null) return image;
        }
        if (!loading.add(url)) return null;
        executor.submit(() -> {
            try {
                byte[] bytes = http.bytes(url, java.util.Map.of());
                BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
                if (image != null) {
                    synchronized (cache) {
                        cache.put(url, image);
                    }
                }
            } catch (Exception e) {
                Log.debug("Icon failed: " + e.getMessage());
            } finally {
                loading.remove(url);
                repaint.run();
            }
        });
        return null;
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}
