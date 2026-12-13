package ar.utn.tup.goblinmaster.common.images;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Corre el barrido de imágenes cada {@code app.images.cleanup-interval} (10 min por defecto). */
@Component
@ConditionalOnProperty(name = "app.images.cleanup-enabled", havingValue = "true", matchIfMissing = true)
public class ImageCleanupJob {

    private final ImageStorageService storage;

    public ImageCleanupJob(ImageStorageService storage) {
        this.storage = storage;
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "${app.images.cleanup-interval:PT10M}")
    public void run() {
        storage.sweep();
    }
}
