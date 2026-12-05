package ar.utn.tup.goblinmaster.campaigns.dto;

import java.time.Instant;

public record MemberResponse(
        Long id,
        Long userId,
        String username,
        String email,
        String role,
        Instant joinedAt
) {}
