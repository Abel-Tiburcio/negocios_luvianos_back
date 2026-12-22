package mx.rutaluvianos.identidad.persistencia;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * J13, el otro caso: en una base nueva (cero sesiones) la V6 no deja fila de auditoría, porque no se
 * cerró nada. Contenedor propio para que el estado no dependa del orden de las pruebas.
 */
@Testcontainers(disabledWithoutDocker = true)
class MigracionV6SinSesionesTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("rutaluvianos")
                    .withUsername("rutaluvianos")
                    .withPassword("rutaluvianos_dev");

    @Test
    @DisplayName("J13: con cero sesiones abiertas la V6 migra bien y no escribe auditoría")
    void sinSesionesNoHayFilaDeAuditoria() throws SQLException {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas("identidad").defaultSchema("identidad")
                .locations("classpath:db/migration").load().migrate();

        try (Connection c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword());
             PreparedStatement p = c.prepareStatement("""
                     SELECT count(*) FROM identidad.auditoria WHERE accion = 'JWT_CLAVE_DE_FIRMA_CAMBIADA'
                     """);
             ResultSet r = p.executeQuery()) {
            r.next();
            assertEquals(0, r.getInt(1));
        }
    }
}
