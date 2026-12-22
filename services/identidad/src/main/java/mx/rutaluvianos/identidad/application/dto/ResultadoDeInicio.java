package mx.rutaluvianos.identidad.application.dto;

import java.util.Objects;

/**
 * Cómo termina el inicio de sesión con contraseña: o la persona entra, o le falta el segundo paso
 * (docs/83 S1 y S2). Es {@code sealed}: quien lo recibe está obligado a atender los dos casos y no
 * puede tratar un desafío como si fuera una sesión.
 */
public sealed interface ResultadoDeInicio {

    /** Entró: el caso normal de clientes, dueños, encargados, empleados y repartidores. */
    record Completo(SesionIniciada sesion) implements ResultadoDeInicio {
        public Completo {
            Objects.requireNonNull(sesion, "La sesión es obligatoria");
        }
    }

    /** La contraseña estaba bien pero falta el segundo paso: no hay sesión todavía. */
    record RequiereSegundoPaso(DesafioDeSegundoPaso desafio) implements ResultadoDeInicio {
        public RequiereSegundoPaso {
            Objects.requireNonNull(desafio, "El desafío es obligatorio");
        }
    }

    /**
     * La contraseña es la temporal y está vigente: no hay sesión ni desafío del segundo paso, solo un acceso
     * intermedio que sirve únicamente para cambiarla (decisión 270, docs/85 T1).
     */
    record RequiereCambioDeContrasena(TokenDeAcceso accesoIntermedio) implements ResultadoDeInicio {
        public RequiereCambioDeContrasena {
            Objects.requireNonNull(accesoIntermedio, "El acceso intermedio es obligatorio");
        }
    }
}
