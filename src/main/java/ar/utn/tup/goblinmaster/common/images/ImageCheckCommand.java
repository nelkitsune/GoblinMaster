package ar.utn.tup.goblinmaster.common.images;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Controla que cada imagen activa de la base exista en el servicio de imágenes. Pensado para
 * después de restaurar un backup (base e imágenes se copian por separado). Solo lee: no cambia
 * nada. Corre con {@code --check-images}; con {@code --exit-after-check} cierra al terminar con
 * código 0 si no falta ninguna y 1 si falta alguna:
 * <pre>docker compose -f docker-compose.prod.yml run --rm api --check-images --exit-after-check</pre>
 */
@Component
public class ImageCheckCommand implements ApplicationRunner {

    public static final String OPTION = "check-images";
    public static final String EXIT_OPTION = "exit-after-check";
    private static final Logger log = LoggerFactory.getLogger(ImageCheckCommand.class);
    private static final int BATCH = 200;
    private static final int MAX_LISTED = 50;

    private final ImageRepository images;
    private final ImageServiceClient client;
    private final ApplicationContext context;

    public ImageCheckCommand(ImageRepository images, ImageServiceClient client, ApplicationContext context) {
        this.images = images;
        this.client = client;
        this.context = context;
    }

    public record Result(int checked, List<String> missing) {}

    @Override
    public void run(ApplicationArguments args) {
        if (!args.containsOption(OPTION)) return;
        Result r = check();
        if (r.missing().isEmpty()) {
            log.info("Control de imágenes: {} activas, todas presentes en el servicio", r.checked());
        } else {
            log.error("Control de imágenes: faltan {} de {} en el servicio (las primeras: {}). Esas entidades "
                    + "muestran el reemplazo; se puede volver a subir la imagen o restaurar una copia de imágenes "
                    + "más nueva.", r.missing().size(), r.checked(), r.missing().subList(0, Math.min(MAX_LISTED, r.missing().size())));
        }
        if (args.containsOption(EXIT_OPTION)) {
            int code = r.missing().isEmpty() ? 0 : 1;
            System.exit(SpringApplication.exit(context, () -> code));
        }
    }

    public Result check() {
        int checked = 0;
        List<String> missing = new ArrayList<>();
        long after = 0;
        while (true) {
            List<Image> batch = images.findByStatusAndIdGreaterThanOrderById(ImageStatus.ACTIVE, after, PageRequest.of(0, BATCH));
            if (batch.isEmpty()) break;
            for (Image i : batch) {
                checked++;
                if (client.get(i.getCategory(), i.getUuid()).isEmpty()) missing.add(i.getCategory().folder() + "/" + i.getUuid());
            }
            after = batch.get(batch.size() - 1).getId();
        }
        return new Result(checked, missing);
    }
}
