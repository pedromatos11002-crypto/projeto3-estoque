package com.senac.estoque.security;

/** Request scoped tenant identifier. The value is set only after JWT user lookup. */
public final class TenantContext {
    private static final ThreadLocal<Long> TENANT = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> BOOTSTRAP = new ThreadLocal<>();
    private TenantContext() {}
    public static Long get() { return TENANT.get(); }
    public static void set(Long id) {
        if (id == null || id < 1) throw new IllegalArgumentException("Identificador da empresa inválido.");
        BOOTSTRAP.remove();
        TENANT.set(id);
    }
    public static void setBootstrapTenant() {
        TENANT.remove();
        BOOTSTRAP.set(Boolean.TRUE);
    }
    public static Long requireTenant() {
        Long tenant = TENANT.get();
        if (tenant == null) throw new IllegalStateException("Empresa não definida para esta operação.");
        return tenant;
    }
    public static Long resolveTenantIdentifier() {
        Long tenant = TENANT.get();
        if (tenant != null) return tenant;
        if (Boolean.TRUE.equals(BOOTSTRAP.get())) return 1L;
        throw new IllegalStateException("Empresa não definida antes da operação Hibernate.");
    }
    public static void clear() {
        TENANT.remove();
        BOOTSTRAP.remove();
    }
}
