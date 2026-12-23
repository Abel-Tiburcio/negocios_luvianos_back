package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.valor.Cantidad;
import mx.rutaluvianos.catalogo.domain.valor.Dinero;

/** Dinero y cantidades (docs/88 P4, P5, P15): DECIMAL de 2 cifras, nunca flotante, y el stock entero y no negativo. */
class DineroYCantidadTest {

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-1", "-0.01", "1.234", "10.001", "12345678901", "99999999999.99", "1E+11", "1e999"})
    void p4_un_precio_cero_negativo_con_mas_de_dos_decimales_o_demasiado_grande_se_rechaza(String crudo) {
        assertThatThrownBy(() -> Dinero.precio(new BigDecimal(crudo))).isInstanceOf(ErrorDominio.class);
    }

    @Test
    void p4_un_precio_nulo_se_rechaza_y_uno_valido_queda_con_dos_decimales() {
        assertThatThrownBy(() -> Dinero.precio(null)).isInstanceOf(ErrorDominio.class);
        assertThat(Dinero.precio(new BigDecimal("25.5")).importe()).isEqualByComparingTo("25.50").hasScaleOf(2);
        assertThat(Dinero.precio(new BigDecimal("7")).importe()).hasScaleOf(2);
        assertThat(Dinero.precio(new BigDecimal("9999999999.99")).importe()).isEqualByComparingTo("9999999999.99");
        assertThat(Dinero.precio(new BigDecimal("0.01")).importe()).isEqualByComparingTo("0.01");
    }

    @Test
    void p5_el_costo_puede_ser_nulo_o_cero_pero_no_negativo_ni_con_tres_decimales() {
        assertThat(Dinero.costoONulo(null)).isNull();
        assertThat(Dinero.costoONulo(BigDecimal.ZERO).importe()).isEqualByComparingTo("0.00").hasScaleOf(2);
        assertThat(Dinero.costoONulo(new BigDecimal("12.5")).importe()).hasScaleOf(2);
        assertThatThrownBy(() -> Dinero.costoONulo(new BigDecimal("-0.01"))).isInstanceOf(ErrorDominio.class);
        assertThatThrownBy(() -> Dinero.costoONulo(new BigDecimal("1.234"))).isInstanceOf(ErrorDominio.class);
        assertThatThrownBy(() -> Dinero.costoONulo(new BigDecimal("12345678901"))).isInstanceOf(ErrorDominio.class);
    }

    @Test
    void p15_el_stock_es_entero_y_no_negativo() {
        assertThat(Cantidad.entera(new BigDecimal("5"), "el stock")).isEqualTo(5);
        assertThat(Cantidad.entera(new BigDecimal("5.0"), "el stock")).isEqualTo(5);
        assertThat(Cantidad.entera(BigDecimal.ZERO, "el stock")).isZero();
        assertThat(Cantidad.entera(new BigDecimal("5.00"), "el stock")).isEqualTo(5);
        assertThat(Cantidad.entera(new BigDecimal("1E+2"), "el stock")).isEqualTo(100);
        assertThat(Cantidad.entera(new BigDecimal("-0"), "el stock")).isZero();
        for (String malo : new String[] {"-1", "-0.5", "5.5", "0.1", "2147483648", "1E+999", "99999999999", "5.000000001", "1E-3", "0.0001",
                "4.9999999999", "1E-999999999", "2.5E+0", "-0.0001", "7.1"}) {
            assertThatThrownBy(() -> Cantidad.entera(new BigDecimal(malo), "el stock")).as(malo).isInstanceOf(ErrorDominio.class);
        }
        assertThatThrownBy(() -> Cantidad.entera(null, "el stock")).isInstanceOf(ErrorDominio.class);
    }

    @Test
    void p13_un_limite_nulo_es_sin_limite_y_un_cero_es_cero() {
        assertThat(Cantidad.enteraONula(null, "el límite")).isNull();
        assertThat(Cantidad.enteraONula(BigDecimal.ZERO, "el límite")).isZero();
        assertThat(Cantidad.enteraONula(new BigDecimal("10"), "el límite")).isEqualTo(10);
        assertThatThrownBy(() -> Cantidad.enteraONula(new BigDecimal("-1"), "el límite")).isInstanceOf(ErrorDominio.class);
        assertThatThrownBy(() -> Cantidad.enteraONula(new BigDecimal("1.5"), "el límite")).isInstanceOf(ErrorDominio.class);
    }
}
