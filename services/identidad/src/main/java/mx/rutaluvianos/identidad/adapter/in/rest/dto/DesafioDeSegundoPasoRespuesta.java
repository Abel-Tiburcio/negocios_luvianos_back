package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import java.time.Instant;
import java.util.List;

/**
 * Respuesta de {@code POST /v1/sesiones} con 200 cuando la contraseña es correcta pero la cuenta
 * exige segundo paso (docs/83 S1, S3, S4): <strong>no trae acceso completo ni refresco</strong>, solo
 * el {@code tokenIntermedio}, que sirve únicamente en {@code /v1/sesiones/segundo-paso/**}.
 *
 * <p>{@code estado} dice qué falta: {@code CONFIGURAR} (primera vez: elegir método) o {@code VERIFICAR}
 * (ya configurado: escribir el código). {@code metodo} es el elegido ({@code app} o {@code correo}) o
 * {@code null} si todavía no hay.</p>
 *
 * <p>{@link #toString()} oculta el token: un log con un token es una sesión regalada.</p>
 */
public record DesafioDeSegundoPasoRespuesta(boolean requiereSegundoPaso,
                                            String tokenIntermedio,
                                            Instant expiraEn,
                                            String estado,
                                            String metodo,
                                            List<String> metodosDisponibles) {

    @Override
    public String toString() {
        return "DesafioDeSegundoPasoRespuesta[estado=%s, metodo=%s, expiraEn=%s, token oculto]"
                .formatted(estado, metodo, expiraEn);
    }
}
