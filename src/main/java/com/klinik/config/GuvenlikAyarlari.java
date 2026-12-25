package com.klinik.config;

import jakarta.servlet.DispatcherType;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class GuvenlikAyarlari {

    @Bean
    SecurityFilterChain guvenlik(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(a -> a
                .dispatcherTypeMatchers(DispatcherType.FORWARD, DispatcherType.ERROR).permitAll()
                .requestMatchers("/giris", "/kayit", "/css/**", "/js/**", "/font/**").permitAll()
                // Hasta yalnızca kendi sayfalarını görür; personel sayfalarının hiçbirine giremez.
                .requestMatchers("/benim/**").hasRole("HASTA")
                .requestMatchers("/", "/sifre").authenticated()
                .requestMatchers("/hekimler/**", "/islemler/**", "/kullanicilar/**", "/tanimlar/**",
                        "/raporlar/**", "/sorgular/**", "/gunluk/**").hasRole("ADMIN")
                // Tedavi planı: hekim hazırlar; sekreter ve yönetici onay ve ödeme alır.
                .requestMatchers("/planlar/*/odemeler/*/iptal").hasRole("ADMIN")
                .requestMatchers("/planlar/*/odemeler", "/planlar/*/indirim").hasAnyRole("ADMIN", "SEKRETER")
                .requestMatchers("/planlar/*/onayla").hasAnyRole("ADMIN", "SEKRETER", "DOKTOR")
                .requestMatchers("/planlar/*/kapat").hasAnyRole("ADMIN", "DOKTOR")
                .requestMatchers("/planlar/yeni").hasRole("DOKTOR")
                .requestMatchers(HttpMethod.POST, "/planlar/**").hasRole("DOKTOR")
                // Seans: randevunun hekimi çalışır, yönetici yalnızca görür.
                .requestMatchers(HttpMethod.GET, "/seanslar/**").hasAnyRole("ADMIN", "DOKTOR")
                .requestMatchers("/seanslar/**").hasRole("DOKTOR")
                .requestMatchers("/hastalar/*/sil", "/hastalar/*/hesap/**").hasAnyRole("ADMIN", "SEKRETER")
                .requestMatchers("/hastalar/yeni", "/hastalar/*/duzenle").hasAnyRole("ADMIN", "SEKRETER", "DOKTOR")
                .requestMatchers(HttpMethod.POST, "/hastalar/**").hasAnyRole("ADMIN", "SEKRETER", "DOKTOR")
                .requestMatchers("/randevular/yeni", "/randevular/*/duzenle", "/randevular/*/sil").hasAnyRole("ADMIN", "SEKRETER")
                .requestMatchers(HttpMethod.POST, "/randevular").hasAnyRole("ADMIN", "SEKRETER")
                .anyRequest().hasAnyRole("ADMIN", "SEKRETER", "DOKTOR"));
        http.formLogin(f -> f.loginPage("/giris")
                .usernameParameter("kullaniciAdi").passwordParameter("sifre")
                .defaultSuccessUrl("/", true).failureUrl("/giris?hata"));
        http.logout(l -> l.logoutUrl("/cikis").logoutSuccessUrl("/giris?cikis"));
        return http.build();
    }

    /** Kullanıcı adları yalnızca a-z içerir; Caps Lock açıkken yazılan "ADMIN" veya "ADMİN" de kabul edilir. */
    private static String sadelestir(String ad) {
        return ad.trim().replace('İ', 'i').replace('ı', 'i').toLowerCase(Locale.ROOT);
    }

    @Bean
    PasswordEncoder sifreleyici() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService kullaniciServisi(JdbcClient jdbc) {
        return ad -> jdbc.sql("""
                        SELECT k.kullanici_id, k.kullanici_adi, k.sifre_hash,
                               k.aktif AND (r.kod <> 'HASTA' OR h.aktif IS TRUE) AS aktif,
                               COALESCE(d.unvan || ' ', '') || COALESCE(k.ad, h.ad) || ' ' || COALESCE(k.soyad, h.soyad) AS ad_soyad,
                               r.kod, r.ad AS rol_adi, d.doktor_id, h.hasta_id
                          FROM kullanici k
                          JOIN rol r ON r.rol_id = k.rol_id
                          LEFT JOIN doktor d ON d.kullanici_id = k.kullanici_id
                          LEFT JOIN hasta h  ON h.kullanici_id = k.kullanici_id
                         WHERE k.kullanici_adi = ?""")
                .param(sadelestir(ad))
                .query((rs, i) -> new Oturum(rs.getInt("kullanici_id"), rs.getString("kullanici_adi"),
                        rs.getString("sifre_hash"), rs.getBoolean("aktif"), rs.getString("ad_soyad"),
                        rs.getString("kod"), rs.getString("rol_adi"), rs.getObject("doktor_id", Integer.class),
                        rs.getObject("hasta_id", Integer.class)))
                .optional()
                .orElseThrow(() -> new UsernameNotFoundException("Kullanıcı bulunamadı"));
    }
}
