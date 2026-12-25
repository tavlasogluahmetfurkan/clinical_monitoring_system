package com.klinik.depo;

import com.klinik.model.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Hasta hesabıyla giren kişinin kendi kayıtları. Hiçbir sorgu hasta numarası almaz:
 * satırları v_benim_* görünümleri oturumdaki hastaya göre süzer, bu yüzden
 * başka bir hastanın randevu, plan veya ödemesi buradan okunamaz.
 */
@Repository
public class PortalDepo {
    private final JdbcClient jdbc;
    private final Veritabani vt;

    public PortalDepo(JdbcClient jdbc, Veritabani vt) {
        this.jdbc = jdbc;
        this.vt = vt;
    }

    public Optional<Hasta> ben() {
        return vt.oturumla(() -> jdbc.sql("SELECT * FROM v_hasta WHERE hasta_id = fn_aktif_hasta()")
                .query(Hasta.class).optional());
    }

    public List<Secenek> alerjilerim() {
        return vt.oturumla(() -> jdbc.sql("""
                        SELECT a.alerji_id AS id, a.ad FROM hasta_alerji ha
                          JOIN alerji a ON a.alerji_id = ha.alerji_id
                         WHERE ha.hasta_id = fn_aktif_hasta() ORDER BY a.ad""")
                .query(Secenek.class).list());
    }

    public DisSemasi disSemam() {
        return DisSemasi.olustur(vt.oturumla(() -> jdbc.sql("SELECT * FROM v_benim_dislerim")
                .query(DisDurumu.class).list()));
    }

    public List<Randevu> randevularim() {
        return vt.oturumla(() -> jdbc.sql("SELECT * FROM v_benim_randevularim ORDER BY baslangic DESC")
                .query(Randevu.class).list());
    }

    public List<Randevu> yaklasanlar() {
        return vt.oturumla(() -> jdbc.sql("""
                        SELECT * FROM v_benim_randevularim
                         WHERE durum = 'PLANLANDI' AND bitis > LOCALTIMESTAMP ORDER BY baslangic""")
                .query(Randevu.class).list());
    }

    /** Tamamlanmış randevu: hastaya seans özeti olarak gösterilir. */
    public Optional<Randevu> seans(int randevuId) {
        return vt.oturumla(() -> jdbc.sql("SELECT * FROM v_benim_randevularim WHERE randevu_id = ? AND durum = 'TAMAMLANDI'")
                .param(randevuId).query(Randevu.class).optional());
    }

    public List<Tedavi> seanstaYapilanlar(int randevuId) {
        return vt.oturumla(() -> jdbc.sql("""
                        SELECT * FROM v_benim_tedavilerim WHERE randevu_id = ? AND durum = 'YAPILDI'
                         ORDER BY yapilma_tarihi, tedavi_id""")
                .param(randevuId).query(Tedavi.class).list());
    }

    public List<ReceteKalemi> recete(int randevuId) {
        return vt.oturumla(() -> jdbc.sql("""
                        SELECT c.ilac_id, i.ad AS ilac, c.doz, c.kullanim, c.gun
                          FROM recete c
                          JOIN ilac i ON i.ilac_id = c.ilac_id
                          JOIN v_benim_randevularim r ON r.randevu_id = c.randevu_id
                         WHERE c.randevu_id = ? ORDER BY i.ad""")
                .param(randevuId).query(ReceteKalemi.class).list());
    }

    public List<Plan> planlarim() {
        return vt.oturumla(() -> jdbc.sql("SELECT * FROM v_benim_planlarim ORDER BY baslangic DESC, plan_id DESC")
                .query(Plan.class).list());
    }

    public Optional<Plan> plan(int id) {
        return vt.oturumla(() -> jdbc.sql("SELECT * FROM v_benim_planlarim WHERE plan_id = ?")
                .param(id).query(Plan.class).optional());
    }

    public List<Tedavi> planKalemleri(int planId) {
        return vt.oturumla(() -> jdbc.sql("""
                        SELECT * FROM v_benim_tedavilerim WHERE plan_id = ?
                         ORDER BY durum = 'IPTAL', yapilma_tarihi NULLS LAST, tedavi_id""")
                .param(planId).query(Tedavi.class).list());
    }

    /** Ödemeyi alan personelin adı hastaya gösterilmez. */
    public List<Odeme> odemeler(int planId) {
        return vt.oturumla(() -> jdbc.sql("""
                        SELECT o.odeme_id, o.tutar, o.yontem, o.tarih, o.aciklama, NULL AS alan
                          FROM odeme o JOIN v_benim_planlarim p ON p.plan_id = o.plan_id
                         WHERE o.plan_id = ? ORDER BY o.tarih""")
                .param(planId).query(Odeme.class).list());
    }

    /** Hekimin önerdiği planı onaylar (true) veya reddeder (false). */
    public void planKarari(int planId, boolean onay) {
        vt.cagir("sp_hasta_plan_karar", planId, onay);
    }

    public int randevuAl(int doktorId, LocalDateTime baslangic, String sikayet) {
        return vt.cagirDonen(Integer.class, "sp_hasta_randevu_al", doktorId, baslangic, sikayet);
    }

    public void randevuIptal(int randevuId) {
        vt.cagir("sp_hasta_randevu_iptal", randevuId);
    }
}
