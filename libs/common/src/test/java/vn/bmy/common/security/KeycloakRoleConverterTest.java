package vn.bmy.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class KeycloakRoleConverterTest {

    private final KeycloakRoleConverter converter = new KeycloakRoleConverter();

    @Test
    void realmRolesBecomeRoleAuthorities() {
        Jwt jwt = jwt(Map.of("realm_access", Map.of("roles", List.of("ADMIN", "STAFF"))));

        assertThat(names(converter.convert(jwt))).containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_STAFF");
    }

    @Test
    void missingRealmAccessGivesNoAuthorities() {
        Jwt jwt = jwt(Map.of("preferred_username", "khach"));

        assertThat(converter.convert(jwt)).isEmpty();
    }

    @Test
    void clientRolesAndScopesAreIgnored() {
        Jwt jwt = jwt(Map.of(
                "realm_access", Map.of("roles", List.of("STAFF")),
                "resource_access", Map.of("bmy-web", Map.of("roles", List.of("ADMIN"))),
                "scope", "openid profile"));

        assertThat(names(converter.convert(jwt))).containsExactly("ROLE_STAFF");
    }

    @Test
    void malformedRealmAccessGivesNoAuthorities() {
        assertThat(converter.convert(jwt(Map.of("realm_access", "ADMIN")))).isEmpty();
        assertThat(converter.convert(jwt(Map.of("realm_access", Map.of("roles", "ADMIN"))))).isEmpty();
    }

    private static Jwt jwt(Map<String, Object> claims) {
        Jwt.Builder builder = Jwt.withTokenValue("token").header("alg", "none").subject("u1");
        claims.forEach(builder::claim);
        return builder.build();
    }

    private static List<String> names(Collection<GrantedAuthority> authorities) {
        return authorities.stream().map(GrantedAuthority::getAuthority).toList();
    }
}
