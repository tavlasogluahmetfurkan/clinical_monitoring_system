package com.klinik.depo;

import com.klinik.model.Secenek;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Yalnızca addan oluşan küçük tanım tabloları: uzmanlık alanı, ilaç, alerji. */
@Repository
public class TanimDepo {

    /** Tablo adları yalnızca bu listeden gelir; kullanıcı girdisi SQL'e eklenmez. */
    public enum Tur {
        BRANS("brans", "Uzmanlık alanları"), ILAC("ilac", "İlaçlar"), ALERJI("alerji", "Alerjiler");

        final String tablo;
        public final String baslik;

        Tur(String tablo, String baslik) {
            this.tablo = tablo;
            this.baslik = baslik;
        }
    }

    private final JdbcClient jdbc;
    private final Veritabani vt;

    public TanimDepo(JdbcClient jdbc, Veritabani vt) {
        this.jdbc = jdbc;
        this.vt = vt;
    }

    public List<Secenek> hepsi(Tur t) {
        return jdbc.sql("SELECT %1$s_id AS id, ad FROM %1$s ORDER BY ad".formatted(t.tablo)).query(Secenek.class).list();
    }

    public List<Secenek> iller() {
        return jdbc.sql("SELECT plaka AS id, ad FROM il ORDER BY plaka").query(Secenek.class).list();
    }

    public void ekle(Tur t, String ad) {
        vt.yaz("INSERT INTO %s (ad) VALUES (?)".formatted(t.tablo), ad);
    }

    public void sil(Tur t, int id) {
        vt.yaz("DELETE FROM %1$s WHERE %1$s_id = ?".formatted(t.tablo), id);
    }
}
