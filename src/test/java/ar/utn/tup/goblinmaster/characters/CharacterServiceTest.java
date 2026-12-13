package ar.utn.tup.goblinmaster.characters;

import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import ar.utn.tup.goblinmaster.campaigns.CampaignCharacterRepository;
import ar.utn.tup.goblinmaster.characters.dto.CharacterCreateRequest;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserRepository;
import ar.utn.tup.goblinmaster.users.UserService;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CharacterServiceTest {

    private CharacterRepository characters;
    private UserService userService;
    private CampaignAccessService access;
    private CampaignCharacterRepository campaignCharacters;
    private CharacterService service;

    private final User creator = user(1L, "dm@test.com");
    private final User stranger = user(2L, "stranger@test.com");
    private final Authentication strangerAuth = new TestingAuthenticationToken("stranger@test.com", null);
    private final Authentication creatorAuth = new TestingAuthenticationToken("dm@test.com", null);
    private Character npc;

    @BeforeEach
    void setUp() {
        characters = mock(CharacterRepository.class);
        userService = mock(UserService.class);
        access = mock(CampaignAccessService.class);
        campaignCharacters = mock(CampaignCharacterRepository.class);
        service = new CharacterService(characters, mock(UserRepository.class), userService, access, campaignCharacters,
                mock(ApplicationEventPublisher.class), mock(ar.utn.tup.goblinmaster.common.images.ImageUrls.class));

        npc = Character.builder().id(10L).createdBy(creator).name("Goblin").maxHp(7).baseInitiative(2).isNpc(true).build();
        when(characters.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(npc));
        when(userService.requireActive(strangerAuth)).thenReturn(stranger);
        when(userService.requireActive(creatorAuth)).thenReturn(creator);
    }

    @Test
    void strangerCannotReadSomeoneElsesCharacter() {
        when(campaignCharacters.existsActiveInCampaignOwnedBy(10L, "stranger@test.com")).thenReturn(false);

        assertThatThrownBy(() -> service.get(10L, strangerAuth)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void strangerCannotDeleteSomeoneElsesCharacter() {
        assertThatThrownBy(() -> service.delete(10L, strangerAuth)).isInstanceOf(NotFoundException.class);
        verify(characters, never()).save(any());
    }

    @Test
    void creatorCanUpdateCharacter() {
        when(characters.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var updated = service.update(10L, new CharacterCreateRequest(null, "Goblin jefe", 12, 3, true), creatorAuth);

        assertThat(updated.name()).isEqualTo("Goblin jefe");
        assertThat(updated.maxHp()).isEqualTo(12);
    }

    @Test
    void strangerCannotAttachCharacterToTheirCampaign() {
        assertThatThrownBy(() -> service.addToCampaign(10L, 5L, strangerAuth)).isInstanceOf(ForbiddenException.class);
        verify(campaignCharacters, never()).save(any());
    }

    private static User user(Long id, String email) {
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setRole(User.Role.USER);
        return u;
    }
}
