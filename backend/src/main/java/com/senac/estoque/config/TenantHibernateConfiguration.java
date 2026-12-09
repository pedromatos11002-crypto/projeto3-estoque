package com.senac.estoque.config;

import com.senac.estoque.security.TenantContext;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TenantHibernateConfiguration {
    @Bean
    CurrentTenantIdentifierResolver<Long> currentTenantIdentifierResolver() {
        return new CurrentTenantIdentifierResolver<>() {
            @Override public Long resolveCurrentTenantIdentifier() {
                Long tenant = TenantContext.get();
                // Tenant 1 is reserved for bootstrap and local service work; HTTP API routes
                // remain authenticated except the explicit login and registration endpoints.
                return tenant == null ? 1L : tenant;
            }
            @Override public boolean validateExistingCurrentSessions() { return true; }
        };
    }

    @Bean
    HibernatePropertiesCustomizer tenantResolverProperty(CurrentTenantIdentifierResolver<Long> resolver) {
        return properties -> properties.put("hibernate.tenant_identifier_resolver", resolver);
    }
}
