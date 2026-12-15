package com.slsmart.shared.tenant;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * Aplica o escopo de {@link TenantContext} em cada conexão entregue pelo pool, alimentando as
 * políticas de Row Level Security ({@code app.tenant_id} e {@code app.rls_bypass}).
 * Toda conexão é sobrescrita ao ser obtida, de modo que um escopo anterior nunca vaza entre usos.
 */
public class TenantAwareDataSource extends DelegatingDataSource {

    static final String APPLY_SCOPE_SQL =
            "select set_config('app.tenant_id', ?, false), set_config('app.rls_bypass', ?, false), "
                    + "set_config('app.store_scope', ?, false)";

    public TenantAwareDataSource(DataSource target) {
        super(target);
    }

    @Override
    public Connection getConnection() throws SQLException {
        return applyScope(super.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return applyScope(super.getConnection(username, password));
    }

    private static Connection applyScope(Connection connection) throws SQLException {
        TenantContext.Scope scope = TenantContext.current();
        try (PreparedStatement statement = connection.prepareStatement(APPLY_SCOPE_SQL)) {
            statement.setString(1, scope.tenantId() == null ? "" : scope.tenantId().toString());
            statement.setString(2, scope.system() ? "on" : "off");
            statement.setString(3, StoreScopeContext.current());
            statement.execute();
            return connection;
        } catch (SQLException ex) {
            connection.close();
            throw ex;
        }
    }
}
