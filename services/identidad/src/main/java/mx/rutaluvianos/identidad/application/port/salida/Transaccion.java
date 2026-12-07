package mx.rutaluvianos.identidad.application.port.salida;

import java.util.function.Supplier;

/**
 * Puerto de salida para agrupar varias escrituras en <strong>una sola</strong> operacion:
 * todo o nada (decision 167, docs/56 seccion 11).
 *
 * <p>El caso de uso le entrega un bloque de trabajo y {@link #ejecutar(Supplier)} lo corre
 * dentro de una transaccion. Si el bloque termina bien, se confirma entero; si lanza cualquier
 * excepcion, no queda <strong>nada</strong> escrito: ni la mitad de un registro, ni una cuenta
 * sin su codigo.</p>
 *
 * <p>Existe porque los casos de uso escriben mas de una cosa ({@code RegistrarUsuario} guarda
 * al usuario y su codigo) y cada {@code guardar} del adaptador abriria su propia transaccion:
 * si el segundo fallaba, el primero ya estaba confirmado y el cliente quedaba con una cuenta
 * que no podia activar. Con este puerto, el borde transaccional sigue en el adaptador, pero lo
 * decide la aplicacion.</p>
 *
 * <p><strong>El dominio no conoce este puerto</strong> y la aplicacion no usa las anotaciones
 * transaccionales de Spring: aqui solo hay Java puro. Lo implementa
 * {@code adapter/out/transaccion} con Spring (una transaccion real que se une a la que ya
 * exista); en las pruebas lo implementa un doble que solo ejecuta el bloque, sin base.</p>
 */
public interface Transaccion {

    /**
     * Ejecuta {@code trabajo} de forma atomica y devuelve su resultado.
     *
     * @param trabajo lo que hay que hacer dentro de la transaccion; no debe enviar correos ni
     *                hablar con servicios externos, porque no se pueden deshacer
     * @param <T>     tipo del resultado
     * @return lo que devolvio {@code trabajo}
     * @throws RuntimeException si {@code trabajo} falla: la transaccion se revierte y la
     *                          excepcion se propaga tal cual
     */
    <T> T ejecutar(Supplier<T> trabajo);
}
