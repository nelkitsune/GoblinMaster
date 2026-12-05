package ar.utn.tup.goblinmaster.campaigns;

import ar.utn.tup.goblinmaster.campaigns.CampaignMember.CampaignRole;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class CampaignAccessServiceTest {

    private CampaignRepository campaigns;
    private CampaignMemberRepository members;
    private CampaignAccessService access;
    private final Authentication player = new TestingAuthenticationToken("player@test.com", null);

    @BeforeEach
    void setUp() {
        campaigns = mock(CampaignRepository.class);
        members = mock(CampaignMemberRepository.class);
        access = new CampaignAccessService(campaigns, members);
        when(campaigns.findById(1L)).thenReturn(Optional.of(new Campaign()));
    }

    @Test
    void ensureOwnerRejectsPlayers() {
        when(members.existsByCampaignIdAndUserEmailAndRole(1L, "player@test.com", CampaignRole.OWNER)).thenReturn(false);

        assertThatThrownBy(() -> access.ensureOwner(1L, player)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void ensureOwnerAcceptsOwner() {
        when(members.existsByCampaignIdAndUserEmailAndRole(1L, "player@test.com", CampaignRole.OWNER)).thenReturn(true);

        assertThatCode(() -> access.ensureOwner(1L, player)).doesNotThrowAnyException();
    }

    @Test
    void ensureMemberRejectsOutsiders() {
        when(members.findByCampaignIdAndUserEmail(1L, "player@test.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> access.ensureMember(1L, player)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void missingCampaignIsNotFound() {
        when(campaigns.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> access.ensureMember(99L, player)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void anonymousIsNeverOwner() {
        assertThatThrownBy(() -> access.ensureOwner(1L, null)).isInstanceOf(ForbiddenException.class);
    }
}
