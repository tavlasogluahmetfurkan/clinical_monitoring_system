package com.klinik.depo;

import com.klinik.model.*;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class TedaviDepo {
    private static final String SORGU = """
            SELECT t.tedavi_id, t.randevu_id, t.tani, t.notlar, t.tarih, r.hasta_id, r.hasta,
                   r.doktor_id, r.doktor, r.brans, f.fatura_id
              FROM tedavi t
              JOIN v_randevu r ON r.randevu_id = t.randevu_id
              JOIN fatura f    ON f.tedavi_id = t.tedavi_id
            """;
    private final JdbcClient jdbc;
    private final Veritabani vt;

    public TedaviDepo(JdbcClient jdbc, Veritabani vt) {
        this.jdbc = jdbc;
        this.vt = vt;
    }

    public Optional<Tedavi> bul(int id) {
        return jdbc.sql(SORGU + " WHERE t.tedavi_id = ?").param(id).query(Tedavi.class).optional();
    }

    public List<Tedavi> hastanin(int hastaId) {
        return jdbc.sql(SORGU + " WHERE r.hasta_id = ? ORDER BY t.tarih DESC").param(hastaId).query(Tedavi.class).list();
    }

    public List<TedaviKalemi> kalemler(int tedaviId) {
        return jdbc.sql("""
                        SELECT i.islem_id, i.ad, ti.adet, ti.birim_fiyat, ti.adet * ti.birim_fiyat AS tutar
                          FROM tedavi_islem ti JOIN islem i ON i.islem_id = ti.islem_id
                         WHERE ti.tedavi_id = ? ORDER BY i.ad""")
                .param(tedaviId).query(TedaviKalemi.class).list();
    }

    public List<ReceteKalemi> recete(int tedaviId) {
        return jdbc.sql("""
                        SELECT c.ilac_id, i.ad AS ilac, c.doz, c.kullanim, c.gun
                          FROM recete c JOIN ilac i ON i.ilac_id = c.ilac_id
                         WHERE c.tedavi_id = ? ORDER BY i.ad""")
                .param(tedaviId).query(ReceteKalemi.class).list();
    }

    public int kaydet(int randevuId, TedaviForm f) {
        return vt.cagirDonen(Integer.class, "sp_tedavi_kaydet", randevuId, f.getTani(), f.getNotlar());
    }

    public void guncelle(int id, TedaviForm f) {
        vt.cagir("sp_tedavi_guncelle", id, f.getTani(), f.getNotlar());
    }

    public void islemEkle(int id, int islemId, int adet) {
        vt.cagir("sp_tedavi_islem_ekle", id, islemId, adet);
    }

    public void islemSil(int id, int islemId) {
        vt.cagir("sp_tedavi_islem_sil", id, islemId);
    }

    public void ilacEkle(int id, int ilacId, String doz, String kullanim, int gun) {
        vt.cagir("sp_recete_ekle", id, ilacId, doz, kullanim, gun);
    }

    public void ilacSil(int id, int ilacId) {
        vt.cagir("sp_recete_sil", id, ilacId);
    }
}
