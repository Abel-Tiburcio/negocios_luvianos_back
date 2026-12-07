package mx.rutaluvianos.identidad.domain.modelo;

import mx.rutaluvianos.identidad.domain.estado.NivelConfianza;
import mx.rutaluvianos.identidad.domain.politica.UmbralNivel;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.Dinero;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/** Datos de apoyo para las pruebas: no es dominio, solo fabrica usuarios validos. */
final class UsuarioDePrueba {

    static final Instant REGISTRO = Instant.parse("2026-01-10T12:00:00Z");
    static final String CONTRASENA = "contrasena-larga-2026";
    static final String HASH = "$argon2id$v=19$m=65536,t=3,p=4$c2FsdA$hashDePruebaNoEsLaContrasena";
    static final LocalDate NACIMIENTO_ADULTO = LocalDate.of(1990, 5, 20);

    private UsuarioDePrueba() {
    }

    static Usuario registrado() {
        return registrado(REGISTRO);
    }

    static Usuario registrado(Instant ahora) {
        return registrado(ahora, NACIMIENTO_ADULTO);
    }

    static Usuario registrado(Instant ahora, LocalDate nacimiento) {
        return Usuario.registrar(
                UsuarioId.generar(),
                new NombrePersona("María", "López Ramírez"),
                new Correo("maria@correo.com"),
                new Telefono("7891234567"),
                new Contrasena(CONTRASENA),
                HASH,
                nacimiento,
                false,
                ahora);
    }

    static Usuario sinFechaDeNacimiento() {
        return Usuario.registrar(
                UsuarioId.generar(),
                new NombrePersona("Sin", "Fecha"),
                new Correo("sinfecha@correo.com"),
                new Telefono("7891234500"),
                new Contrasena(CONTRASENA),
                HASH,
                null,
                false,
                REGISTRO);
    }

    static Usuario activo() {
        return activo(REGISTRO);
    }

    static Usuario activo(Instant ahora) {
        Usuario usuario = registrado(ahora);
        usuario.verificarCorreo(ahora);
        usuario.confirmarTelefono(ahora);
        usuario.activar(ahora);
        usuario.tomarEventos();
        return usuario;
    }

    static Usuario activoSinFechaDeNacimiento() {
        Usuario usuario = sinFechaDeNacimiento();
        usuario.verificarCorreo(REGISTRO);
        usuario.confirmarTelefono(REGISTRO);
        usuario.activar(REGISTRO);
        usuario.tomarEventos();
        return usuario;
    }

    /** Umbrales de ejemplo: los numeros son de configuracion, no del dominio. */
    static Map<NivelConfianza, UmbralNivel> umbrales() {
        return Map.of(
                NivelConfianza.NUEVO, new UmbralNivel(Dinero.cero(), 0, 0),
                NivelConfianza.CONFIABLE, new UmbralNivel(Dinero.pesos(1500), 5, 90),
                NivelConfianza.FRECUENTE, new UmbralNivel(Dinero.pesos(5000), 15, 180),
                NivelConfianza.PREFERENTE, new UmbralNivel(Dinero.pesos(15000), 30, 365));
    }
}
