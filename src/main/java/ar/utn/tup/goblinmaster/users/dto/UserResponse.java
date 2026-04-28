// ...new file...
package ar.utn.tup.goblinmaster.users.dto;

public record UserResponse(
        Long id,
        String username,
        String email,
        String avatar_url
) {}

