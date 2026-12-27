package com.klinik.unit;

import static org.assertj.core.api.Assertions.assertThat;

import com.klinik.config.Bicim;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Unit test: ekranda gösterilen Türkçe biçimler. Veritabanı ve sunucu gerekmez. */
@DisplayName("Unit: Türkçe gösterim (Bicim)")
class FormatterTest {
    private final Bicim bicim = new Bicim();

    @Test
    @DisplayName("Para Türk biçiminde yazılır: 1.234,50 ₺")
    void para() {
        assertThat(bicim.para(new BigDecimal("1234.5"))).isEqualTo("1.234,50 ₺");
        assertThat(bicim.para(null)).isEmpty();
    }

    @Test
    @DisplayName("Tarih gün.ay.yıl biçiminde yazılır")
    void tarih() {
        assertThat(bicim.tarih(LocalDate.of(2026, 12, 5))).isEqualTo("05.12.2026");
    }

    @Test
    @DisplayName("T.C. kimlik numarasının ortası gizlenir")
    void tcMaskeli() {
        assertThat(bicim.tcMaskeli("10000000146")).isEqualTo("100******46");
    }

    @Test
    @DisplayName("FDI diş numarası adıyla yazılır: 36 → sol alt 1. büyük azı")
    void disAdi() {
        assertThat(bicim.dis(36)).isEqualTo("36, sol alt 1. büyük azı");
        assertThat(bicim.dis(null)).isEmpty();
    }

    @Test
    @DisplayName("Durum kodları Türkçe etikete çevrilir")
    void etiket() {
        assertThat(bicim.etiket("PLANLANDI")).isEqualTo("Planlandı");
        assertThat(bicim.etiket("BILINMEYEN")).isEqualTo("BILINMEYEN");
    }
}
