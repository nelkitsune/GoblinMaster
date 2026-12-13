package ar.utn.tup.goblinmaster.support;

import ar.utn.tup.goblinmaster.common.images.ImageCategory;
import ar.utn.tup.goblinmaster.common.images.ImageRejectedException;
import ar.utn.tup.goblinmaster.common.images.ImageServiceClient;
import ar.utn.tup.goblinmaster.common.images.ImageServiceUnavailableException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Servicio de imágenes en memoria para los IT: guarda lo que recibe y deja simular un rechazo o
 * una caída. El cliente HTTP real se prueba aparte (HttpImageServiceClientTest y
 * ImageServiceContractIT, contra el contenedor del servicio).
 */
public class FakeImageServiceClient implements ImageServiceClient {

    public record Stored(ImageCategory category, byte[] data, Instant createdAt) {}

    private final Map<String, Stored> files = new ConcurrentHashMap<>();
    private volatile String rejectWith;
    private volatile boolean down;
    private volatile boolean deleteDown;

    @Override
    public StoredImage put(ImageCategory category, String uuid, byte[] data) {
        if (down) throw new ImageServiceUnavailableException("caído (simulado)", null);
        if (rejectWith != null) throw new ImageRejectedException(rejectWith);
        // Como el servicio real, rechaza lo que no es JPEG, PNG ni WebP (SVG, HTML...).
        if (!ar.utn.tup.goblinmaster.common.images.ImageFileValidator.hasImageSignature(data)) {
            throw new ImageRejectedException("unsupported_format");
        }
        files.put(uuid, new Stored(category, data, Instant.now()));
        return new StoredImage(uuid, 640, 480, data.length, Math.max(1, data.length / 2));
    }

    @Override
    public Optional<StoredImage> get(ImageCategory category, String uuid) {
        if (down) throw new ImageServiceUnavailableException("caído (simulado)", null);
        Stored s = files.get(uuid);
        return s == null ? Optional.empty() : Optional.of(new StoredImage(uuid, 640, 480, s.data().length, 1));
    }

    @Override
    public boolean delete(ImageCategory category, String uuid) {
        if (down || deleteDown) throw new ImageServiceUnavailableException("caído (simulado)", null);
        return files.remove(uuid) != null;
    }

    @Override
    public List<String> listOlderThan(ImageCategory category, Instant olderThan, int limit) {
        if (down) throw new ImageServiceUnavailableException("caído (simulado)", null);
        List<String> ids = new ArrayList<>();
        files.forEach((id, s) -> {
            if (s.category() == category && s.createdAt().isBefore(olderThan) && ids.size() < limit) ids.add(id);
        });
        return ids;
    }

    // ---- control desde los tests

    public boolean has(String uuid) {
        return files.containsKey(uuid);
    }

    /** Guarda un archivo "viejo" sin pasar por Spring (un huérfano). */
    public void plant(ImageCategory category, String uuid, Instant createdAt) {
        files.put(uuid, new Stored(category, new byte[]{1}, createdAt));
    }

    public void rejectNextUploadsWith(String code) {
        this.rejectWith = code;
    }

    public void setDown(boolean down) {
        this.down = down;
    }

    public int size() {
        return files.size();
    }

    public void setDeleteDown(boolean deleteDown) {
        this.deleteDown = deleteDown;
    }

    public void reset() {
        rejectWith = null;
        down = false;
        deleteDown = false;
    }
}
