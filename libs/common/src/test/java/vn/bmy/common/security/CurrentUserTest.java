package vn.bmy.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class CurrentUserTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void readsSubjectAndPreferredUsername() {
        signIn(Jwt.withTokenValue("t").header("alg", "none").subject("u-42").claim("preferred_username", "lan").build());

        assertThat(CurrentUser.id()).isEqualTo("u-42");
        assertThat(CurrentUser.name()).isEqualTo("lan");
    }

    @Test
    void nameFallsBackToSubject() {
        signIn(Jwt.withTokenValue("t").header("alg", "none").subject("u-42").build());

        assertThat(CurrentUser.name()).isEqualTo("u-42");
    }

    @Test
    void noUserIsSystem() {
        assertThat(CurrentUser.id()).isEqualTo("system");
        assertThat(CurrentUser.name()).isEqualTo("system");
    }

    @Test
    void anonymousIsSystem() {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "k", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

        assertThat(CurrentUser.id()).isEqualTo("system");
    }

    private static void signIn(Jwt jwt) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
}
