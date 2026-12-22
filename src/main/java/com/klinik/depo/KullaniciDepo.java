package com.klinik.depo;

import com.klinik.model.*;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Yönetici ve sekreter hesapları. Doktorlar DoktorDepo, hastalar HastaDepo üzerinden yönetilir. */
@Repository
public class KullaniciDepo {
    private static final String SORGU = """
            SELECT k.kullanici_id, k.kullanici_adi, k.ad, k.soyad, k.eposta, r.kod AS rol, r.ad AS rol_adi, k.aktif
              FROM kullanici k JOIN rol r ON r.rol_id = k.rol_id
             WHERE r.kod IN ('ADMIN', 'SEKRETER')
            """;
    private final JdbcClient jdbc;
    private final Veritabani vt;

    public KullaniciDepo(JdbcClient jdbc, Veritabani vt) {
        this.jdbc = jdbc;
        this.vt = vt;
    }

    public List<Kullanici> hepsi() {
        return jdbc.sql(SORGU + " ORDER BY k.aktif DESC, k.ad, k.soyad").query(Kullanici.class).list();
    }

    public Optional<Kullanici> bul(int id) {
        return jdbc.sql(SORGU + " AND k.kullanici_id = ?").param(id).query(Kullanici.class).optional();
    }

    public void ekle(KullaniciForm f, String sifreHash) {
        vt.cagirDonen(Integer.class, "sp_kullanici_ekle", f.getKullaniciAdi(), sifreHash, f.getAd(), f.getSoyad(),
                f.getEposta(), f.getRol());
    }

    /** @param sifreHash null ise şifre değişmez */
    public void guncelle(int id, KullaniciForm f, String sifreHash) {
        vt.cagir("sp_kullanici_guncelle", id, f.getKullaniciAdi(), sifreHash, f.getAd(), f.getSoyad(),
                f.getEposta(), f.getRol(), f.isAktif());
    }

    public void sil(int id) {
        vt.cagir("sp_kullanici_sil", id);
    }

    public String sifreHash(int id) {
        return jdbc.sql("SELECT sifre_hash FROM kullanici WHERE kullanici_id = ?").param(id).query(String.class).single();
    }

    public void sifreDegistir(int id, String sifreHash) {
        vt.cagir("sp_sifre_degistir", id, sifreHash);
    }
}
