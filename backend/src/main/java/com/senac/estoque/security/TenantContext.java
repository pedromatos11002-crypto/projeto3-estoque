package com.senac.estoque.security;

/** Request scoped tenant identifier. The value is set only after JWT user lookup. */
public final class TenantContext {
    private static final ThreadLocal<Long> TENANT = new ThreadLocal<>();
    private TenantContext() {}
    public static Long get() { return TENANT.get(); }
    public static void set(Long id) { TENANT.set(id); }
    public static void clear() { TENANT.remove(); }
}
