package mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

/**
 * Fila de {@code catalogo.negocio} (migración V1). En este paso solo se lee: no hay endpoint que
 * cree negocios (llega en el paso 3). Solo se mapean las columnas que hacen falta; Hibernate valida
 * que existan, no que no haya otras.
 */
@Entity
@Immutable
@Table(name = "negocio", schema = "catalogo")
public class NegocioFila {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "usuario_dueno_id", nullable = false)
    private UUID usuarioDuenoId;

    @Column(name = "nombre_comercial", nullable = false)
    private String nombreComercial;

    @Column(name = "estado", nullable = false)
    private String estado;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    /** Constructor vacío que exige JPA; sin lógica. */
    public NegocioFila() {
    }

    public UUID getId() {
        return id;
    }
}
