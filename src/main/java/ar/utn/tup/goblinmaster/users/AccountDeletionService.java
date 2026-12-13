package ar.utn.tup.goblinmaster.users;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Baja de cuenta pedida por el propio usuario.
 * <ol>
 *   <li>Campañas que dirige: si tienen otros participantes, la dirección pasa al más antiguo;
 *       si no, se archivan. Los jugadores no pierden nada.</li>
 *   <li>Deja de participar de todas las campañas.</li>
 *   <li>Su contenido casero (reglas, dotes y conjuros) se borra, también de las campañas donde
 *       estaba habilitado. Si otra dote lo tenía como prerrequisito, ese prerrequisito se quita.</li>
 *   <li>Los personajes que tenía asignados quedan como personajes no jugadores del director. Los que
 *       creó en campañas ajenas pasan al director de cada una; los que no están en ninguna campaña
 *       se borran (borrado lógico).</li>
 *   <li>La fila del usuario no se borra (la referencian registros de XP y personajes): se
 *       anonimiza, se desactiva y se invalida su sesión. La foto de perfil se borra del servicio de imágenes.</li>
 * </ol>
 */
@Service
public class AccountDeletionService {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletionService.class);

    private final UserService userService;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;
    private final ar.utn.tup.goblinmaster.common.images.ImageStorageService images;

    public AccountDeletionService(UserService userService, UserRepository users, PasswordEncoder encoder,
                                  JdbcTemplate jdbc,
                                  ar.utn.tup.goblinmaster.common.images.ImageStorageService images) {
        this.userService = userService;
        this.users = users;
        this.encoder = encoder;
        this.jdbc = jdbc;
        this.images = images;
    }

    @Transactional
    public void deleteOwnAccount(Authentication auth, String password) {
        User u = userService.requireActive(auth);
        if (password == null || !encoder.matches(password, u.getPassword())) {
            throw new BadRequestException(Messages.t("error.account.wrongPassword"));
        }
        long id = u.getId();
        Timestamp now = Timestamp.from(Instant.now());

        handOverCampaigns(id, now);
        jdbc.update("DELETE FROM campaign_members WHERE user_id = ?", id);
        jdbc.update("UPDATE characters SET user_id = NULL, is_npc = 1 WHERE user_id = ?", id);
        // Los personajes que creó en campañas ajenas pasan al director de la campaña.
        jdbc.update("""
                UPDATE characters ch JOIN campaign_characters cc ON cc.character_id = ch.id
                JOIN campaigns c ON c.id = cc.campaign_id
                SET ch.created_by_user_id = c.owner_id WHERE ch.created_by_user_id = ?""", id);
        // Los que no están en ninguna campaña solo los veía él: se borran (borrado lógico).
        jdbc.update("""
                UPDATE characters ch SET ch.deleted_at = COALESCE(ch.deleted_at, ?)
                WHERE ch.created_by_user_id = ?
                  AND NOT EXISTS (SELECT 1 FROM campaign_characters cc WHERE cc.character_id = ch.id)""", now, id);
        // Notas de personajes: las personales solo las leía él y se borran; las demás quedan sin autor.
        jdbc.update("DELETE FROM character_notes WHERE author_user_id = ? AND visibility = 'PERSONAL'", id);
        jdbc.update("UPDATE character_notes SET author_user_id = NULL WHERE author_user_id = ?", id);
        // Tiradas: las generales solo las veía él y se borran; las de campaña quedan sin autor.
        jdbc.update("DELETE FROM dice_rolls WHERE created_by_user_id = ? AND campaign_id IS NULL", id);
        jdbc.update("UPDATE dice_rolls SET created_by_user_id = NULL WHERE created_by_user_id = ?", id);
        deleteHomebrew(id);

        // Avatar: se desvincula y se borra del servicio de imágenes después del commit.
        var avatar = u.getAvatarImage();
        u.setAvatarImage(null);
        u.setEmail("deleted-" + id + "@invalid");
        u.setUsername("usuario-eliminado-" + id);
        u.setPassword(encoder.encode(UUID.randomUUID().toString()));
        u.setBiography(null);
        u.setActive(false);
        u.setDeletedAt(now.toInstant());
        u.setTokenVersion(u.getTokenVersion() + 1);
        users.save(u);

        log.info("Cuenta {} dada de baja por su titular", id);
        images.release(avatar);
    }

    private void handOverCampaigns(long userId, Timestamp now) {
        List<Long> owned = jdbc.queryForList(
                "SELECT campaign_id FROM campaign_members WHERE user_id = ? AND role = 'OWNER'", Long.class, userId);
        for (Long campaignId : owned) {
            List<Long> heirs = jdbc.queryForList(
                    "SELECT user_id FROM campaign_members WHERE campaign_id = ? AND user_id <> ? ORDER BY joined_at, id LIMIT 1",
                    Long.class, campaignId, userId);
            // Primero sale el dueño actual: la base admite un solo OWNER por campaña.
            jdbc.update("DELETE FROM campaign_members WHERE campaign_id = ? AND user_id = ?", campaignId, userId);
            if (heirs.isEmpty()) {
                jdbc.update("UPDATE campaigns SET active = 0, deleted_at = COALESCE(deleted_at, ?) WHERE id = ?", now, campaignId);
            } else {
                long heir = heirs.get(0);
                jdbc.update("UPDATE campaign_members SET role = 'OWNER' WHERE campaign_id = ? AND user_id = ?", campaignId, heir);
                jdbc.update("UPDATE campaigns SET owner_id = ? WHERE id = ?", heir, campaignId);
                // El nuevo director puede administrar los personajes que había creado el anterior.
                jdbc.update("""
                        UPDATE characters ch JOIN campaign_characters cc ON cc.character_id = ch.id
                        SET ch.created_by_user_id = ? WHERE cc.campaign_id = ? AND ch.created_by_user_id = ?""",
                        heir, campaignId, userId);
            }
        }
    }

    private void deleteHomebrew(long userId) {
        // Prerrequisitos de otras dotes que apuntan a dotes de este usuario.
        jdbc.update("DELETE FROM prereq_conditions WHERE feat_id IN (SELECT id FROM feats WHERE owner_user_id = ?)", userId);
        // Las traducciones, niveles, grupos de prerrequisitos y habilitaciones en campañas caen en cascada.
        jdbc.update("DELETE FROM feats WHERE owner_user_id = ?", userId);
        jdbc.update("DELETE FROM rules WHERE owner_user_id = ?", userId);
        jdbc.update("DELETE FROM spells WHERE owner_user_id = ?", userId);
    }
}
