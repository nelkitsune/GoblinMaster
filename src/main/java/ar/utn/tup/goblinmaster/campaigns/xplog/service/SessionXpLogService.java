package ar.utn.tup.goblinmaster.campaigns.xplog.service;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import ar.utn.tup.goblinmaster.campaigns.xplog.dto.CreateSessionXpLogRequest;
import ar.utn.tup.goblinmaster.campaigns.xplog.dto.SessionXpLogResponse;
import ar.utn.tup.goblinmaster.campaigns.xplog.entity.SessionXpLog;
import ar.utn.tup.goblinmaster.campaigns.xplog.mapper.SessionXpLogMapper;
import ar.utn.tup.goblinmaster.campaigns.xplog.repository.SessionXpLogRepository;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SessionXpLogService {

    private final SessionXpLogRepository repo;
    private final CampaignAccessService access;
    private final UserService userService;

    public SessionXpLogService(SessionXpLogRepository repo, CampaignAccessService access, UserService userService) {
        this.repo = repo;
        this.access = access;
        this.userService = userService;
    }

    public SessionXpLogResponse createLog(Long campaignId, CreateSessionXpLogRequest req, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        User author = userService.requireActive(auth);
        if (SessionXpLogMapper.parseParticipantsText(req.participantsText()).isEmpty()) {
            throw new BadRequestException(Messages.t("validation.xp.participants.required"));
        }
        SessionXpLog saved = repo.save(SessionXpLogMapper.toEntity(req, campaignId, author.getId()));
        return SessionXpLogMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public Page<SessionXpLogResponse> listLogs(Long campaignId, Pageable pageable, Authentication auth) {
        access.ensureMember(campaignId, auth);
        return repo.findByCampaignIdOrderByCreatedAtDesc(campaignId, pageable).map(SessionXpLogMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<SessionXpLogResponse> listLogsByParticipantUserId(Long campaignId, Long userId, Pageable pageable,
                                                                  Authentication auth) {
        access.ensureMember(campaignId, auth);
        return repo.findByCampaignIdAndParticipantUserId(campaignId, userId, pageable)
                .map(SessionXpLogMapper::toResponse);
    }
}
