package com.klinik.depo;

import com.klinik.model.*;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class DoktorDepo {
    private final JdbcClient jdbc;
    private final Veritabani vt;

    public DoktorDepo(JdbcClient jdbc, Veritabani vt) {
        this.jdbc = jdbc;
        this.vt = vt;
    }

    public List<Doktor> hepsi() {
        return jdbc.sql("SELECT * FROM v_doktor ORDER BY aktif DESC, ad, soyad").query(Doktor.class).list();
    }

    public List<Doktor> aktifler() {
        return jdbc.sql("SELECT * FROM v_doktor WHERE aktif ORDER BY ad, soyad").query(Doktor.class).list();
    }

    public Optional<Doktor> bul(int id) {
        return jdbc.sql("SELECT * FROM v_doktor WHERE doktor_id = ?").param(id).query(Doktor.class).optional();
    }

    public void ekle(DoktorForm f, String sifreHash) {
        vt.cagirDonen(Integer.class, "sp_doktor_ekle", f.getKullaniciAdi(), sifreHash, f.getAd(), f.getSoyad(),
                f.getEposta(), f.getBransId(), f.getUnvan(), f.getTelefon(), f.getOda());
    }

    /** @param sifreHash null ise şifre değişmez */
    public void guncelle(int id, DoktorForm f, String sifreHash) {
        vt.cagir("sp_doktor_guncelle", id, f.getKullaniciAdi(), sifreHash, f.getAd(), f.getSoyad(),
                f.getEposta(), f.getBransId(), f.getUnvan(), f.getTelefon(), f.getOda(), f.isAktif());
    }

    public String sil(int id) {
        return vt.cagirDonen(String.class, "sp_doktor_sil", id);
    }
}
