package mx.rutaluvianos.identidad.application.dto;

/** Qué le falta hacer a quien tiene el acceso intermedio. */
public enum PasoPendiente {

    /** No tiene segundo paso activo: solo puede configurarlo (docs/83 S4). */
    CONFIGURAR,

    /** Ya lo tiene: tiene que escribir su código (docs/83 S1). */
    VERIFICAR
}
