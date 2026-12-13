package ar.utn.tup.goblinmaster.common.images;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.util.Base64;

/**
 * Firma las URL de las imágenes privadas, con el mismo formato que verifica el servicio:
 * {@code sig = base64url(HMAC-SHA256(secreto, "{carpeta}/{uuid}:{exp}"))}.
 *
 * <p>El vencimiento no es "ahora + N": es el fin de la ventana de 12 h en curso más 12 h, así que
 * dura entre 12 y 24 h y es el mismo para todos los pedidos de esa ventana. La URL no cambia en
 * cada respuesta y el navegador la puede tener en caché.
 */
@Component
public class ImageUrlSigner {

    static final long WINDOW_SECONDS = 12 * 3600;

    private final ImagesProperties.SigningKey key;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public ImageUrlSigner(ImagesProperties props) {
        this(props.keys().getFirst(), Clock.systemUTC());
    }

    ImageUrlSigner(ImagesProperties.SigningKey key, Clock clock) {
        this.key = key;
        this.clock = clock;
    }

    /** Query de la URL firmada: {@code exp=…&kid=…&sig=…}. */
    public String query(ImageCategory category, String uuid) {
        long exp = expiry();
        return "exp=" + exp + "&kid=" + key.id() + "&sig=" + sign(key.secret(), category.folder(), uuid, exp);
    }

    long expiry() {
        long now = clock.instant().getEpochSecond();
        return (now / WINDOW_SECONDS + 1) * WINDOW_SECONDS + WINDOW_SECONDS;
    }

    static String sign(byte[] secret, String folder, String uuid, long exp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] digest = mac.doFinal((folder + "/" + uuid + ":" + exp).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 no disponible", e);
        }
    }
}
