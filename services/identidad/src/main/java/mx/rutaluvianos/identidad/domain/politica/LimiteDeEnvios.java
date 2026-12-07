package mx.rutaluvianos.identidad.domain.politica;

import java.time.Duration;

import mx.rutaluvianos.identidad.domain.error.DemasiadosEnvios;

/**
 * Politica: cuantos codigos puede pedir una misma persona y por que canal (docs/54 seccion 6.9.6).
 *
 * <p>Vive en el dominio porque un limite <strong>es</strong> una regla de negocio: el caso de uso
 * solo pregunta "puede enviar?" y obedece. Tener los numeros en un solo lugar permite cambiarlos
 * (o dar otro limite a las cuentas nuevas) sin tocar los casos de uso.</p>
 *
 * <p>Las ventanas se cuentan como tiempo hacia atras desde "ahora": el caso de uso pasa esa fecha
 * al repositorio. Esta clase no lee el reloj del sistema.</p>
 *
 * <p>El limite por IP (20 por hora) no se aplica aqui: lo corta el gateway (docs/54 seccion 6.9.3).</p>
 */
public final class LimiteDeEnvios {

    /** Maximo de codigos por usuario y tipo en una hora (docs/54 seccion 6.9.3). */
    public static final int MAXIMO_POR_HORA = 3;

    /** Maximo de codigos por usuario y tipo en un dia (docs/54 seccion 6.9.3). */
    public static final int MAXIMO_POR_DIA = 10;

    /** Ancho de la ventana corta: una hora. */
    public static final Duration VENTANA_POR_HORA = Duration.ofHours(1);

    /** Ancho de la ventana larga: un dia. */
    public static final Duration VENTANA_POR_DIA = Duration.ofHours(24);

    private LimiteDeEnvios() {
        // Solo constantes y una regla: no se instancia.
    }

    /**
     * Dice si se puede mandar otro codigo.
     *
     * @param enLaUltimaHora codigos ya enviados a ese usuario y tipo en la ultima hora
     * @param enLasUltimas24h codigos ya enviados a ese usuario y tipo en las ultimas 24 horas
     * @return {@code true} si hay lugar en las dos ventanas
     * @throws DemasiadosEnvios si la ventana de la hora o la del dia esta llena; lleva el tiempo
     *     de espera de la ventana que se lleno
     */
    public static boolean puedeEnviar(int enLaUltimaHora, int enLasUltimas24h) {
        if (enLaUltimaHora < 0 || enLasUltimas24h < 0) {
            throw new IllegalArgumentException("Los envíos contados no pueden ser negativos");
        }
        if (enLaUltimaHora >= MAXIMO_POR_HORA) {
            throw new DemasiadosEnvios(VENTANA_POR_HORA);
        }
        if (enLasUltimas24h >= MAXIMO_POR_DIA) {
            throw new DemasiadosEnvios(VENTANA_POR_DIA);
        }
        return true;
    }
}
