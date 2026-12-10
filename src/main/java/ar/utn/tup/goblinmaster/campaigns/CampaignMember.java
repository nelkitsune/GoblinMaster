package ar.utn.tup.goblinmaster.campaigns;

import ar.utn.tup.goblinmaster.users.User;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "campaign_members",
        uniqueConstraints = @UniqueConstraint(columnNames = {"campaign_id","user_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CampaignMember {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional=false, fetch = FetchType.LAZY) @JoinColumn(name="campaign_id")
    private Campaign campaign;

    @ManyToOne(optional=false, fetch = FetchType.LAZY) @JoinColumn(name="user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable=false, length=16)
    private CampaignRole role;

    @Column(name = "joined_at", nullable = false, insertable = false, updatable = false)
    private java.time.Instant joinedAt;

    /** Última vez que este miembro abrió la campaña (acceso rápido del dashboard). */
    @Column(name = "last_opened_at")
    private java.time.Instant lastOpenedAt;

    public enum CampaignRole { OWNER, PLAYER }
}
