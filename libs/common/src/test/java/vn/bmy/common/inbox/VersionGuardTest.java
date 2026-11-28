package vn.bmy.common.inbox;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class VersionGuardTest {
    @Test void olderThanStoredIsStale()   { assertThat(VersionGuard.isStale(2, 3L)).isTrue(); }
    @Test void sameAsStoredIsNotStale()   { assertThat(VersionGuard.isStale(3, 3L)).isFalse(); }
    @Test void newerThanStoredIsNotStale(){ assertThat(VersionGuard.isStale(4, 3L)).isFalse(); }
    @Test void nothingStoredIsNotStale()  { assertThat(VersionGuard.isStale(1, null)).isFalse(); }
}
