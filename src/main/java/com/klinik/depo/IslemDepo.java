package com.klinik.depo;

import com.klinik.model.*;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class IslemDepo {
    private static final String SORGU = """
            SELECT i.islem_id, i.ad, i.brans_id, b.ad AS brans, i.ucret, i.sure_dk, i.dis_kurali, i.aciklama, i.aktif
              FROM islem i LEFT JOIN brans b ON b.brans_id = i.brans_id
            """;
    private final JdbcClient jdbc;
    private final Veritabani vt;

    public IslemDepo(JdbcClient jdbc, Veritabani vt) {
        this.jdbc = jdbc;
        this.vt = vt;
    }

    public List<Islem> hepsi() {
        return jdbc.sql(SORGU + " ORDER BY i.aktif DESC, b.ad NULLS FIRST, i.ad").query(Islem.class).list();
    }

    /** Hekimin uzmanlık alanına ait ve bütün hekimlere açık işlemler */
    public List<Islem> doktorIcin(int doktorId) {
        return jdbc.sql(SORGU + """
                         WHERE i.aktif AND (i.brans_id IS NULL
                               OR i.brans_id = (SELECT brans_id FROM doktor WHERE doktor_id = ?))
                         ORDER BY i.ad""")
                .param(doktorId).query(Islem.class).list();
    }

    public Optional<Islem> bul(int id) {
        return jdbc.sql(SORGU + " WHERE i.islem_id = ?").param(id).query(Islem.class).optional();
    }

    public void ekle(IslemForm f) {
        vt.cagirDonen(Integer.class, "sp_islem_ekle", f.getAd(), f.getBransId(), f.getUcret(),
                f.getSureDk(), f.getDisKurali(), f.getAciklama());
    }

    public void guncelle(int id, IslemForm f) {
        vt.cagir("sp_islem_guncelle", id, f.getAd(), f.getBransId(), f.getUcret(),
                f.getSureDk(), f.getDisKurali(), f.getAciklama(), f.isAktif());
    }

    public String sil(int id) {
        return vt.cagirDonen(String.class, "sp_islem_sil", id);
    }
}
