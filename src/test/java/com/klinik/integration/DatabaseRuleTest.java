package com.klinik.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.klinik.TestData;
import com.klinik.config.IsKuraliHatasi;
import com.klinik.depo.*;
import com.klinik.model.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration test: Java kodu → saklı yordam → tetikleyici zinciri gerçek PostgreSQL üzerinde denenir.
 * Her test bir işlem (transaction) içinde çalışır ve sonunda geri alınır; veritabanında kayıt kalmaz.
 * Hata beklenen testlerde hatalı çağrı en sona konur, çünkü PostgreSQL hatadan sonra işlemi kapatır.
 */
@SpringBootTest
@Transactional
@DisplayName("Integration: saklı yordamlar ve tetikleyiciler")
class DatabaseRuleTest {
    @Autowired HastaDepo hastalar;
    @Autowired RandevuDepo randevular;
    @Autowired PlanDepo planlar;
    @Autowired JdbcClient jdbc;

    private int doktor() {
        return jdbc.sql("SELECT doktor_id FROM v_doktor WHERE aktif ORDER BY doktor_id LIMIT 1").query(Integer.class).single();
    }

    private int disIslemi() {
        return jdbc.sql("SELECT islem_id FROM islem WHERE aktif AND dis_kurali = 'DIS' ORDER BY islem_id LIMIT 1")
                .query(Integer.class).single();
    }

    private RandevuForm randevu(int hastaId, int doktorId, LocalDate gun, LocalTime saat) {
        RandevuForm f = new RandevuForm();
        f.setHastaId(hastaId);
        f.setDoktorId(doktorId);
        f.setTarih(gun);
        f.setSaat(saat);
        f.setSureDk(30);
        return f;
    }

    /** Yeni hasta, bu hastaya yeni plan ve plana dişe yapılan bir tedavi kalemi açar; plan numarasını döndürür. */
    private int kalemliPlan() {
        int hasta = hastalar.ekle(TestData.hasta(TestData.gecerliTc()));
        PlanForm f = new PlanForm();
        f.setTani("Test tanısı");
        int plan = planlar.ekle(hasta, doktor(), f);
        planlar.kalemEkle(plan, disIslemi(), 36, null);
        return plan;
    }

    @Test
    @DisplayName("sp_hasta_ekle: geçerli hasta eklenir, yaşı görünümde hesaplanır")
    void hastaEklenir() {
        int id = hastalar.ekle(TestData.hasta(TestData.gecerliTc()));
        Hasta h = hastalar.bul(id).orElseThrow();
        assertThat(h.tamAd()).isEqualTo("Test Hastası");
        assertThat(h.yas()).isEqualTo(LocalDate.of(1990, 5, 4).until(LocalDate.now()).getYears());
    }

    @Test
    @DisplayName("trg_hasta_dogrula: kontrol basamağı yanlış T.C. kimlik no reddedilir")
    void gecersizTc() {
        assertThatThrownBy(() -> hastalar.ekle(TestData.hasta("12345678901")))
                .isInstanceOf(IsKuraliHatasi.class).hasMessageContaining("geçerli değil");
    }

    @Test
    @DisplayName("Aynı T.C. kimlik no ile ikinci hasta eklenemez (UNIQUE kısıtı)")
    void ayniTc() {
        String tc = TestData.gecerliTc();
        hastalar.ekle(TestData.hasta(tc));
        assertThatThrownBy(() -> hastalar.ekle(TestData.hasta(tc)))
                .isInstanceOf(IsKuraliHatasi.class).hasMessageContaining("kayıtlı bir hasta var");
    }

    @Test
    @DisplayName("trg_randevu_kontrol: pazar günü randevu verilemez")
    void pazarRandevu() {
        int hasta = hastalar.ekle(TestData.hasta(TestData.gecerliTc()));
        assertThatThrownBy(() -> randevular.ekle(randevu(hasta, doktor(), TestData.sonrakiPazar(), LocalTime.of(10, 0))))
                .isInstanceOf(IsKuraliHatasi.class).hasMessageContaining("pazar");
    }

    @Test
    @DisplayName("trg_randevu_kontrol: hekime aynı saate ikinci randevu verilemez")
    void cakisanRandevu() {
        int doktor = doktor();
        LocalDate gun = TestData.isGunu(3);
        LocalTime saat = randevular.bosSaatler(doktor, gun, 30, null).get(0);
        int birinci = hastalar.ekle(TestData.hasta(TestData.gecerliTc()));
        int ikinci = hastalar.ekle(TestData.hasta(TestData.gecerliTc()));

        randevular.ekle(randevu(birinci, doktor, gun, saat));
        assertThat(randevular.bosSaatler(doktor, gun, 30, null)).doesNotContain(saat);

        assertThatThrownBy(() -> randevular.ekle(randevu(ikinci, doktor, gun, saat)))
                .isInstanceOf(IsKuraliHatasi.class).hasMessageContaining("başka bir randevusu var");
    }

    @Test
    @DisplayName("CHECK fn_dis_gecerli: FDI'da olmayan 19 numaralı diş reddedilir")
    void gecersizDisNo() {
        int hasta = hastalar.ekle(TestData.hasta(TestData.gecerliTc()));
        PlanForm f = new PlanForm();
        f.setTani("Test tanısı");
        int plan = planlar.ekle(hasta, doktor(), f);
        assertThatThrownBy(() -> planlar.kalemEkle(plan, disIslemi(), 19, null))
                .isInstanceOf(IsKuraliHatasi.class);
    }

    @Test
    @DisplayName("trg_odeme_kontrol: hasta onaylamadan plana ödeme alınamaz")
    void onaysizOdeme() {
        int plan = kalemliPlan();
        assertThat(planlar.bul(plan).orElseThrow().durum()).isEqualTo("TEKLIF");
        assertThatThrownBy(() -> planlar.odemeAl(plan, new BigDecimal("100"), "NAKIT", null))
                .isInstanceOf(IsKuraliHatasi.class).hasMessageContaining("onaylamadan");
    }

    @Test
    @DisplayName("trg_odeme_kontrol: kalan borç görünümde hesaplanır, fazla ödeme reddedilir")
    void fazlaOdeme() {
        int plan = kalemliPlan();
        planlar.onayla(plan);
        BigDecimal toplam = planlar.bul(plan).orElseThrow().toplam();

        planlar.odemeAl(plan, new BigDecimal("50"), "KART", null);
        assertThat(planlar.bul(plan).orElseThrow().kalan()).isEqualByComparingTo(toplam.subtract(new BigDecimal("50")));

        assertThatThrownBy(() -> planlar.odemeAl(plan, toplam, "NAKIT", null))
                .isInstanceOf(IsKuraliHatasi.class).hasMessageContaining("plan tutarından fazla");
    }
}
