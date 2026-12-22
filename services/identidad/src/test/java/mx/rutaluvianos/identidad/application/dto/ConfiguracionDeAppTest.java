package mx.rutaluvianos.identidad.application.dto;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.ConfiguracionDeAppRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.DesafioDeSegundoPasoRespuesta;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeSegundoPasoRest;

/** S5 y «nada sensible en logs»: ningún DTO del segundo paso imprime secretos, códigos ni tokens. */
class ConfiguracionDeAppTest {

    private static final String SECRETO = "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP";
    private static final String CODIGO = "K7QXM-2PNVA";

    @Test
    @DisplayName("ConfiguracionDeApp.toString no revela el secreto, el enlace ni los códigos")
    void laConfiguracionNoSeImprime() {
        String texto = new ConfiguracionDeApp(SECRETO, "otpauth://totp/x?secret=".concat(SECRETO), List.of(CODIGO)).toString();
        assertFalse(texto.contains(SECRETO));
        assertFalse(texto.contains(CODIGO));
        assertFalse(texto.contains("otpauth"));
    }

    @Test
    @DisplayName("Las respuestas y la solicitud REST tampoco imprimen secretos, códigos ni tokens")
    void losDtoDeLaApiNoSeImprimen() {
        assertFalse(new ConfiguracionDeAppRespuesta(SECRETO, "otpauth://x", List.of(CODIGO)).toString().contains(SECRETO));
        assertFalse(new ConfiguracionDeAppRespuesta(SECRETO, "otpauth://x", List.of(CODIGO)).toString().contains(CODIGO));
        assertFalse(new DesafioDeSegundoPasoRespuesta(true, "token-intermedio-secreto", null, "VERIFICAR", "app", List.of())
                .toString().contains("token-intermedio-secreto"));
        assertFalse(new SolicitudDeSegundoPasoRest("123456", CODIGO).toString().contains("123456"));
        assertFalse(new SolicitudDeSegundoPasoRest("123456", CODIGO).toString().contains(CODIGO));
        assertFalse(new SolicitudDeSegundoPaso(mx.rutaluvianos.identidad.domain.valor.UsuarioId.generar(), "123456", CODIGO,
                false, "x", null, null, null, null).toString().contains("123456"));
    }
}
