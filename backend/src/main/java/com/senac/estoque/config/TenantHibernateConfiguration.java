package com.senac.estoque.config;

import com.senac.estoque.security.TenantContext;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TenantHibernateConfiguration {
    @Bean
    static BeanFactoryPostProcessor tenantBootstrapDuringStartup() {
        // Hibernate asks its resolver while constructing the SessionFactory, before
        // DataLoader runs. Keep bootstrap explicit on the startup thread only.
        TenantContext.setBootstrapTenant();
        return beanFactory -> { };
    }

    @Bean
    CurrentTenantIdentifierResolver<Long> currentTenantIdentifierResolver() {
        return new CurrentTenantIdentifierResolver<>() {
            @Override public Long resolveCurrentTenantIdentifier() {
                return TenantContext.resolveTenantIdentifier();
            }
            @Override public boolean validateExistingCurrentSessions() { return true; }
        };
    }

    @Bean
    HibernatePropertiesCustomizer tenantResolverProperty(CurrentTenantIdentifierResolver<Long> resolver) {
        return properties -> properties.put("hibernate.tenant_identifier_resolver", resolver);
    }
}
