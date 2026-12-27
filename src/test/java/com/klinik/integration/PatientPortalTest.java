package com.klinik.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.config.Oturum;
import com.klinik.depo.PortalDepo;
import com.klinik.model.Plan;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration test: hasta portalının veri yalıtımı. Hasta sorguları hasta numarası almaz;
 * v_benim_* görünümleri satırları oturumdaki kullanıcıya göre veritabanında süzer.
 * Örnek verideki "hasta" hesabıyla giriş yapılmış gibi çalışır, sonunda her şey geri alınır.
 */
@SpringBootTest
@Transactional
@DisplayName("Integration: hasta yalnızca kendi verisini görür")
class PatientPortalTest {
    @Autowired PortalDepo portal;
    @Autowired JdbcClient jdbc;

    private int benimHastaId;

    @BeforeEach
    void hastaOlarakGir() {
        Map<String, Object> k = jdbc.sql("""
                        SELECT k.kullanici_id, h.hasta_id FROM kullanici k JOIN hasta h ON h.kullanici_id = k.kullanici_id
                         WHERE k.kullanici_adi = 'hasta'""").query().singleRow();
        benimHastaId = (Integer) k.get("hasta_id");
        Oturum o = new Oturum((Integer) k.get("kullanici_id"), "hasta", "", true, "Test", "HASTA", "Hasta", null, benimHastaId);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(o, null, o.getAuthorities()));
    }

    @AfterEach
    void cik() {
        SecurityContextHolder.clearContext();
    }

    private int baskasininPlani() {
        return jdbc.sql("SELECT plan_id FROM tedavi_plani WHERE hasta_id <> ? ORDER BY plan_id LIMIT 1")
                .param(benimHastaId).query(Integer.class).single();
    }

    @Test
    @DisplayName("Plan listesinde yalnızca oturumdaki hastanın planları var")
    void yalnizcaKendiPlanlari() {
        assertThat(portal.planlarim()).extracting(Plan::hastaId).containsOnly(benimHastaId);
    }

    @Test
    @DisplayName("Başka hastanın plan numarası istenirse kayıt dönmez")
    void baskasininPlaniGorunmez() {
        assertThat(portal.plan(baskasininPlani())).isEmpty();
    }

    @Test
    @DisplayName("Oturum bilgisi verilmeden sorulursa görünüm boş döner")
    void oturumsuzBos() {
        int adet = jdbc.sql("SELECT count(*) FROM v_benim_planlarim").query(Integer.class).single();
        assertThat(adet).isZero();
    }

    @Test
    @DisplayName("sp_hasta_plan_karar: hasta başkasının planını onaylayamaz")
    void baskasininPlaniniOnaylayamaz() {
        int plan = baskasininPlani();
        assertThatThrownBy(() -> portal.planKarari(plan, true))
                .isInstanceOf(IsKuraliHatasi.class).hasMessageContaining("böyle bir plan yok");
    }
}
