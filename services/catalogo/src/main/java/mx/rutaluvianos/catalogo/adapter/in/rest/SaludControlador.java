package mx.rutaluvianos.catalogo.adapter.in.rest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Salud del servicio: {@code GET /actuator/health}. Pública y sin datos sensibles: comprueba la base con
 * un {@code SELECT 1} y, si no responde, contesta 503 para que el monitor lo vea sin leer el cuerpo.
 */
@RestController
@RequestMapping("/actuator")
public class SaludControlador {

    private static final Logger REGISTRO = LoggerFactory.getLogger(SaludControlador.class);

    private final JdbcTemplate jdbc;

    public SaludControlador(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/health")
    public ResponseEntity<Salud> salud() {
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return ResponseEntity.ok(new Salud("ok", "ok"));
        } catch (DataAccessException fallo) {
            // La causa va al registro, no al cliente.
            REGISTRO.error("La base de datos no respondió al chequeo de salud", fallo);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new Salud("degradado", "error"));
        }
    }

    /** Respuesta de salud: estado del servicio y de la base. */
    public record Salud(String estado, String base) {
    }
}
