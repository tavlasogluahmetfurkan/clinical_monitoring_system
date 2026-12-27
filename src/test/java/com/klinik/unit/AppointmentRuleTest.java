package com.klinik.unit;

import static org.assertj.core.api.Assertions.assertThat;

import com.klinik.model.Randevu;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Unit test: hastanın randevusunu kendisi iptal edebilmesi kuralı. Veritabanı ve sunucu gerekmez. */
@DisplayName("Unit: hastanın randevu iptali kuralı")
class AppointmentRuleTest {

    private static Randevu randevu(LocalDateTime baslangic, String durum) {
        return new Randevu(1, 1, "Ayşe Yılmaz", "05551234567", 1, "Dt. Kerem Aydoğan", "Genel Diş Hekimliği",
                "101", baslangic, baslangic.plusMinutes(30), 30, durum, null, null, 0);
    }

    @Test
    @DisplayName("Üç saat sonraki planlı randevu iptal edilebilir")
    void ucSaatSonra() {
        assertThat(randevu(LocalDateTime.now().plusHours(3), "PLANLANDI").hastaIptalEdebilir()).isTrue();
    }

    @Test
    @DisplayName("Bir saat kalan randevu iptal edilemez")
    void birSaatKala() {
        assertThat(randevu(LocalDateTime.now().plusHours(1), "PLANLANDI").hastaIptalEdebilir()).isFalse();
    }

    @Test
    @DisplayName("İptal edilmiş veya tamamlanmış randevu tekrar iptal edilemez")
    void planliDegil() {
        LocalDateTime yarin = LocalDateTime.now().plusDays(1);
        assertThat(randevu(yarin, "IPTAL").hastaIptalEdebilir()).isFalse();
        assertThat(randevu(yarin, "TAMAMLANDI").hastaIptalEdebilir()).isFalse();
    }
}
