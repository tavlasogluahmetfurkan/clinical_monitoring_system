package com.klinik.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.klinik.TestData;
import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.util.HtmlUtils;

/**
 * E2E (end-to-end) test: uygulama gerçek bir web sunucusu olarak boş bir portta başlatılır ve
 * bir tarayıcının yaptığı gibi HTTP istekleriyle kullanılır: giriş formu, oturum çerezi,
 * CSRF anahtarı, yönlendirmeler ve yetki kontrolleri. Örnek verideki deneme hesapları kullanılır.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DisplayName("E2E: tarayıcı gibi giriş ve sayfa akışları")
class BrowserFlowTest {
    @LocalServerPort int port;
    @Autowired JdbcClient jdbc;

    /** Çerezleri saklayan, yönlendirmeleri izleyen küçük bir "tarayıcı". */
    class Tarayici {
        final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NORMAL).build();

        HttpResponse<String> ac(String yol) throws IOException, InterruptedException {
            return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + yol)).build(),
                    HttpResponse.BodyHandlers.ofString());
        }

        /** Sayfayı açıp içindeki CSRF anahtarıyla formu gönderir. */
        HttpResponse<String> gonder(String sayfa, String hedef, Map<String, String> alanlar) throws IOException, InterruptedException {
            Matcher m = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(ac(sayfa).body());
            assertThat(m.find()).as("sayfada CSRF anahtarı var").isTrue();
            Map<String, String> v = new LinkedHashMap<>(alanlar);
            v.put("_csrf", m.group(1));
            String govde = v.entrySet().stream()
                    .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                    .collect(Collectors.joining("&"));
            return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + hedef))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .header("Referer", "http://localhost:" + port + sayfa)
                            .POST(HttpRequest.BodyPublishers.ofString(govde)).build(),
                    HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> girisYap(String ad, String sifre) throws IOException, InterruptedException {
            return gonder("/giris", "/giris", Map.of("kullaniciAdi", ad, "sifre", sifre));
        }
    }

    private static String yol(HttpResponse<String> r) {
        return r.uri().getRawPath() + (r.uri().getRawQuery() == null ? "" : "?" + r.uri().getRawQuery());
    }

    private static String metin(HttpResponse<String> r) {
        return HtmlUtils.htmlUnescape(r.body());
    }

    @Test
    @DisplayName("Giriş yapmadan hasta listesi istenirse giriş sayfasına yönlendirir")
    void oturumsuzYonlendirme() throws Exception {
        HttpResponse<String> r = new Tarayici().ac("/hastalar");
        assertThat(yol(r)).isEqualTo("/giris");
        assertThat(metin(r)).contains("Giriş yap");
    }

    @Test
    @DisplayName("Yanlış şifreyle giriş reddedilir")
    void yanlisSifre() throws Exception {
        HttpResponse<String> r = new Tarayici().girisYap("sekreter", "yanlis-sifre");
        assertThat(yol(r)).isEqualTo("/giris?hata");
        assertThat(metin(r)).contains("Kullanıcı adı veya şifre yanlış");
    }

    @Test
    @DisplayName("Sekreter girer ve günlük çizelgeyi görür")
    void sekreterGirisi() throws Exception {
        HttpResponse<String> r = new Tarayici().girisYap("sekreter", "sekreter123");
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(yol(r)).isEqualTo("/");
        assertThat(metin(r)).contains("Günlük çizelge", "Sekreter");
    }

    @Test
    @DisplayName("Hasta kendi sayfasına yönlenir, personel sayfalarına giremez (403)")
    void hastaYetkisi() throws Exception {
        Tarayici t = new Tarayici();
        assertThat(yol(t.girisYap("hasta", "hasta123"))).isEqualTo("/benim");
        assertThat(t.ac("/hastalar").statusCode()).isEqualTo(403);
        assertThat(t.ac("/raporlar").statusCode()).isEqualTo(403);
    }

    @Test
    @DisplayName("Hekim hasta ekleme formunu açar, kullanıcı yönetimine giremez")
    void hekimYetkisi() throws Exception {
        Tarayici t = new Tarayici();
        t.girisYap("doktor", "doktor123");
        assertThat(t.ac("/hastalar/yeni").statusCode()).isEqualTo(200);
        assertThat(t.ac("/kullanicilar").statusCode()).isEqualTo(403);
    }

    @Test
    @DisplayName("Yönetici hazır sorguyu arayüzden çalıştırır")
    void yoneticiSorgusu() throws Exception {
        Tarayici t = new Tarayici();
        t.girisYap("admin", "admin123");
        HttpResponse<String> r = t.ac("/sorgular?sec=BORCLU_HASTALAR");
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(metin(r)).contains("Borcu olan hastalar", "<table");
    }

    @Test
    @DisplayName("Sekreter formdan hasta ekler, hasta sayfası açılır, sonra kaydı siler")
    void hastaEkleVeSil() throws Exception {
        Tarayici t = new Tarayici();
        t.girisYap("sekreter", "sekreter123");
        String tc = TestData.gecerliTc();
        Integer id = null;
        try {
            HttpResponse<String> r = t.gonder("/hastalar/yeni", "/hastalar", Map.of(
                    "tcNo", tc, "ad", "Uçtan", "soyad", "Uca", "dogumTarihi", "1985-02-03",
                    "cinsiyet", "E", "telefon", "05551112233"));
            assertThat(yol(r)).matches("/hastalar/\\d+");
            assertThat(metin(r)).contains("Hasta kaydedildi.", "Uçtan Uca");
            id = Integer.valueOf(yol(r).substring("/hastalar/".length()));

            HttpResponse<String> s = t.gonder("/hastalar/" + id, "/hastalar/" + id + "/sil", Map.of());
            assertThat(metin(s)).contains("Hasta silindi.");
            assertThat(jdbc.sql("SELECT count(*) FROM hasta WHERE tc_no = ?").param(tc).query(Integer.class).single()).isZero();
        } finally {
            // Test kaydının izi kalmasın: hasta (silinmediyse) ve işlem günlüğündeki satırları
            jdbc.sql("DELETE FROM hasta WHERE tc_no = ?").param(tc).update();
            if (id != null) jdbc.sql("DELETE FROM islem_gunlugu WHERE tablo = 'hasta' AND kayit_id = ?").param(id).update();
        }
    }
}
