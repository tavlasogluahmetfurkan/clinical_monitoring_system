package com.klinik.depo;

import com.klinik.model.*;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Hekimin randevu sırasındaki kaydı: yapılan işler, seans notu, reçete; ayrıca hastanın diş şeması. */
@Repository
public class SeansDepo {
    private final JdbcClient jdbc;
    private final Veritabani vt;

    public SeansDepo(JdbcClient jdbc, Veritabani vt) {
        this.jdbc = jdbc;
        this.vt = vt;
    }

    /** Hastanın onaylanmış planlarında yapılmayı bekleyen işler */
    public List<Tedavi> bekleyenler(int hastaId) {
        return jdbc.sql("""
                        SELECT * FROM v_tedavi
                         WHERE hasta_id = ? AND durum = 'PLANLANDI' AND plan_durumu = 'ONAYLANDI'
                         ORDER BY plan_id, tedavi_id""")
                .param(hastaId).query(Tedavi.class).list();
    }

    public List<Tedavi> seanstaYapilanlar(int randevuId) {
        return jdbc.sql("SELECT * FROM v_tedavi WHERE randevu_id = ? AND durum = 'YAPILDI' ORDER BY yapilma_tarihi, tedavi_id")
                .param(randevuId).query(Tedavi.class).list();
    }

    /** Hastaya yapılmış bütün işler, en yeniden */
    public List<Tedavi> yapilanlar(int hastaId) {
        return jdbc.sql("SELECT * FROM v_tedavi WHERE hasta_id = ? AND durum = 'YAPILDI' ORDER BY yapilma_tarihi DESC, tedavi_id DESC")
                .param(hastaId).query(Tedavi.class).list();
    }

    public DisSemasi disSemasi(int hastaId) {
        return DisSemasi.olustur(jdbc.sql("SELECT * FROM v_dis_durumu WHERE hasta_id = ?")
                .param(hastaId).query(DisDurumu.class).list());
    }

    public List<ReceteKalemi> recete(int randevuId) {
        return jdbc.sql("""
                        SELECT c.ilac_id, i.ad AS ilac, c.doz, c.kullanim, c.gun
                          FROM recete c JOIN ilac i ON i.ilac_id = c.ilac_id
                         WHERE c.randevu_id = ? ORDER BY i.ad""")
                .param(randevuId).query(ReceteKalemi.class).list();
    }

    /** Saati geçmiş ama hekimin kapatmadığı seanslar */
    public List<Randevu> kapatilmamislar(int doktorId) {
        return jdbc.sql("""
                        SELECT * FROM v_randevu
                         WHERE doktor_id = ? AND durum = 'PLANLANDI' AND bitis < LOCALTIMESTAMP
                         ORDER BY baslangic LIMIT 20""")
                .param(doktorId).query(Randevu.class).list();
    }

    public void notKaydet(int randevuId, String notlar) {
        vt.cagir("sp_seans_notu", randevuId, notlar);
    }

    public void kapat(int randevuId, String notlar) {
        vt.cagir("sp_seans_kapat", randevuId, notlar);
    }

    public void yap(int tedaviId, int randevuId) {
        vt.cagir("sp_tedavi_yap", tedaviId, randevuId);
    }

    public void geriAl(int tedaviId) {
        vt.cagir("sp_tedavi_geri_al", tedaviId);
    }

    /** Plana yeni iş ekler ve bu seansta yapıldı işaretler. */
    public void ekleVeYap(int randevuId, int planId, int islemId, Integer disNo) {
        vt.cagirDonen(Integer.class, "sp_seans_islem", randevuId, planId, islemId, disNo);
    }

    public void ilacEkle(int randevuId, int ilacId, String doz, String kullanim, int gun) {
        vt.cagir("sp_recete_ekle", randevuId, ilacId, doz, kullanim, gun);
    }

    public void ilacSil(int randevuId, int ilacId) {
        vt.cagir("sp_recete_sil", randevuId, ilacId);
    }
}
