package vn.bmy.common.audit;

import java.time.Instant;
import java.util.Optional;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import jakarta.persistence.EntityManagerFactory;
import vn.bmy.common.security.CurrentUser;

/**
 * Tự bật kiểm toán của Spring Data JPA cho {@link Auditable}: người ghi từ {@link CurrentUser#id()}, thời điểm là
 * {@link Instant#now()}.
 *
 * <p>Chỉ bật khi dịch vụ có JPA (khai {@code spring-boot-starter-data-jpa}) và đã có {@link EntityManagerFactory}.
 * Dịch vụ không khai thêm {@code @EnableJpaAuditing}; nếu đã khai thì thư viện lùi lại.
 */
@AutoConfiguration(afterName = "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration")
@ConditionalOnClass({EntityManagerFactory.class, AuditingEntityListener.class})
@ConditionalOnBean(EntityManagerFactory.class)
@ConditionalOnMissingBean(name = "jpaAuditingHandler")
@EnableJpaAuditing(auditorAwareRef = "bmyAuditorAware", dateTimeProviderRef = "bmyAuditDateTimeProvider")
public class AuditAutoConfiguration {

    @Bean
    AuditorAware<String> bmyAuditorAware() {
        return () -> Optional.of(CurrentUser.id());
    }

    @Bean
    DateTimeProvider bmyAuditDateTimeProvider() {
        return () -> Optional.of(Instant.now());
    }
}
