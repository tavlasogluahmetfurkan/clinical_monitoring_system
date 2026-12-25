package com.klinik.depo;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.config.Oturum;
import java.util.Collections;
import java.util.function.Supplier;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Bütün yazma işlemlerinin geçtiği yer. Her işlem bir transaction içinde çalışır,
 * önce işlemi yapan kullanıcı veritabanına bildirilir (denetim trigger'ı bunu okur).
 * Trigger ve prosedürlerin RAISE EXCEPTION mesajları IsKuraliHatasi'na çevrilir.
 */
@Component
public class Veritabani {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public Veritabani(JdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    /** CALL prosedur(p1, p2, ...) */
    public void cagir(String prosedur, Object... p) {
        yaz("CALL " + prosedur + "(" + soruIsaretleri(p.length) + ")", p);
    }

    /** Son parametresi INOUT olan prosedürü çağırır ve o parametrenin değerini döndürür. */
    public <T> T cagirDonen(Class<T> tur, String prosedur, Object... p) {
        String sql = "CALL " + prosedur + "(" + soruIsaretleri(p.length) + ", NULL)";
        return islemIcinde(() -> jdbc.queryForObject(sql, tur, p));
    }

    public int yaz(String sql, Object... p) {
        return islemIcinde(() -> jdbc.update(sql, p));
    }

    /**
     * Okumayı da oturumdaki kullanıcı adına yapar. v_benim_* görünümleri hangi hastanın
     * satırlarını döndüreceğini buradan öğrenir; bu yol kullanılmazsa boş döner.
     */
    public <T> T oturumla(Supplier<T> is) {
        return islemIcinde(is);
    }

    private <T> T islemIcinde(Supplier<T> is) {
        try {
            return tx.execute(durum -> {
                Integer kim = Oturum.aktifKullaniciId();
                jdbc.queryForObject("SELECT set_config('app.kullanici_id', ?, TRUE)", String.class,
                        kim == null ? "" : kim.toString());
                return is.get();
            });
        } catch (DataAccessException e) {
            throw cevir(e);
        }
    }

    private static String soruIsaretleri(int n) {
        return String.join(", ", Collections.nCopies(n, "?"));
    }

    private static RuntimeException cevir(DataAccessException e) {
        if (!(e.getMostSpecificCause() instanceof PSQLException pg) || pg.getServerErrorMessage() == null) {
            return e;
        }
        ServerErrorMessage m = pg.getServerErrorMessage();
        return switch (String.valueOf(pg.getSQLState())) {
            case "P0001" -> new IsKuraliHatasi(m.getMessage());                    // RAISE EXCEPTION
            case "23505" -> new IsKuraliHatasi(tekrarMesaji(m.getConstraint()));   // UNIQUE
            case "23503" -> new IsKuraliHatasi("Bu kayıt başka kayıtlarda kullanılıyor, silinemez."); // FOREIGN KEY
            case "23514" -> new IsKuraliHatasi(kisitMesaji(m.getConstraint()));     // CHECK
            default -> e;
        };
    }

    private static String kisitMesaji(String kisit) {
        return switch (String.valueOf(kisit)) {
            case "ck_tedavi_dis" -> "Diş numarası geçerli değil. Kalıcı dişler 11-48, süt dişleri 51-85 arasındadır.";
            case "ck_hasta_telefon", "ck_doktor_telefon" -> "Telefonu 0 ile başlayan 11 rakam olarak girin.";
            default -> "Girilen değerlerden biri izin verilen aralığın dışında.";
        };
    }

    private static String tekrarMesaji(String kisit) {
        return switch (String.valueOf(kisit)) {
            case "uq_hasta_tc" -> "Bu T.C. kimlik numarasıyla kayıtlı bir hasta var.";
            case "uq_kullanici_adi" -> "Bu kullanıcı adı alınmış. Başka bir ad seçin.";
            default -> "Aynı adla bir kayıt zaten var.";
        };
    }
}
