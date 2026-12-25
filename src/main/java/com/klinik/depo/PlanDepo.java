package com.klinik.depo;

import com.klinik.model.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Tedavi planları, plan kalemleri ve plana alınan ödemeler. */
@Repository
public class PlanDepo {
    private final JdbcClient jdbc;
    private final Veritabani vt;

    public PlanDepo(JdbcClient jdbc, Veritabani vt) {
        this.jdbc = jdbc;
        this.vt = vt;
    }

    /**
     * Boş bırakılan süzgeçler uygulanmaz.
     * @param durum plan durumu veya "ACIK" (onay bekleyen ve süren planlar)
     * @param odeme ödeme durumu veya "BORCLU"
     */
    public Sayfa<Plan> ara(String metin, String durum, String odeme, Integer doktorId, int sayfa) {
        return Sayfa.olustur(jdbc.sql("""
                        SELECT * FROM v_plan
                         WHERE hasta ILIKE '%' || :metin || '%'
                           AND (CAST(:durum AS text) IS NULL OR durum = :durum
                                OR (:durum = 'ACIK' AND durum IN ('TEKLIF', 'ONAYLANDI')))
                           AND (CAST(:odeme AS text) IS NULL OR odeme_durumu = :odeme)
                           AND (CAST(:doktor AS integer) IS NULL OR doktor_id = :doktor)
                         ORDER BY baslangic DESC, plan_id DESC LIMIT :adet OFFSET :atla""")
                .param("metin", metin == null ? "" : metin.trim()).param("durum", durum).param("odeme", odeme)
                .param("doktor", doktorId).param("adet", Sayfa.BOYUT + 1).param("atla", Sayfa.atla(sayfa))
                .query(Plan.class).list(), sayfa);
    }

    public Optional<Plan> bul(int id) {
        return jdbc.sql("SELECT * FROM v_plan WHERE plan_id = ?").param(id).query(Plan.class).optional();
    }

    public List<Plan> hastanin(int hastaId) {
        return jdbc.sql("SELECT * FROM v_plan WHERE hasta_id = ? ORDER BY baslangic DESC, plan_id DESC")
                .param(hastaId).query(Plan.class).list();
    }

    /** Seansta işi yapılabilecek planlar: hastanın onaylanmış planları */
    public List<Plan> onayliPlanlari(int hastaId) {
        return jdbc.sql("SELECT * FROM v_plan WHERE hasta_id = ? AND durum = 'ONAYLANDI' ORDER BY baslangic, plan_id")
                .param(hastaId).query(Plan.class).list();
    }

    /** @param doktorId null ise bütün hekimlerin */
    public List<Plan> onayBekleyenler(Integer doktorId) {
        return jdbc.sql("""
                        SELECT * FROM v_plan WHERE durum = 'TEKLIF'
                           AND (CAST(:doktor AS integer) IS NULL OR doktor_id = :doktor)
                         ORDER BY baslangic, plan_id LIMIT 20""")
                .param("doktor", doktorId).query(Plan.class).list();
    }

    public List<Plan> borclular(int adet) {
        return jdbc.sql("SELECT * FROM v_plan WHERE borc > 0 ORDER BY borc DESC, plan_id LIMIT ?")
                .param(adet).query(Plan.class).list();
    }

    public BigDecimal borcToplami() {
        return jdbc.sql("SELECT COALESCE(SUM(borc), 0) FROM v_plan").query(BigDecimal.class).single();
    }

    public List<Tedavi> kalemler(int planId) {
        return jdbc.sql("""
                        SELECT * FROM v_tedavi WHERE plan_id = ?
                         ORDER BY durum = 'IPTAL', yapilma_tarihi NULLS LAST, tedavi_id""")
                .param(planId).query(Tedavi.class).list();
    }

    public List<Odeme> odemeler(int planId) {
        return jdbc.sql("""
                        SELECT o.odeme_id, o.tutar, o.yontem, o.tarih, o.aciklama, k.ad || ' ' || k.soyad AS alan
                          FROM odeme o LEFT JOIN kullanici k ON k.kullanici_id = o.kullanici_id
                         WHERE o.plan_id = ? ORDER BY o.tarih""")
                .param(planId).query(Odeme.class).list();
    }

    public int ekle(int hastaId, int doktorId, PlanForm f) {
        return vt.cagirDonen(Integer.class, "sp_plan_ekle", hastaId, doktorId, f.getTani(), f.getNotlar());
    }

    public void guncelle(int id, PlanForm f) {
        vt.cagir("sp_plan_guncelle", id, f.getTani(), f.getNotlar());
    }

    public void onayla(int id) {
        vt.cagir("sp_plan_onayla", id);
    }

    /** @return TAMAMLANDI veya IPTAL */
    public String kapat(int id) {
        return vt.cagirDonen(String.class, "sp_plan_kapat", id);
    }

    public void sil(int id) {
        vt.cagir("sp_plan_sil", id);
    }

    public void indirim(int id, BigDecimal oran) {
        vt.cagir("sp_plan_indirim", id, oran);
    }

    /** @param ucret null ise liste fiyatı yazılır */
    public void kalemEkle(int planId, int islemId, Integer disNo, BigDecimal ucret) {
        vt.cagirDonen(Integer.class, "sp_tedavi_ekle", planId, islemId, disNo, ucret);
    }

    public void kalemCikar(int tedaviId) {
        vt.cagir("sp_tedavi_cikar", tedaviId);
    }

    public void odemeAl(int planId, BigDecimal tutar, String yontem, String aciklama) {
        vt.cagirDonen(Integer.class, "sp_odeme_al", planId, tutar, yontem, aciklama);
    }

    public void odemeIptal(int odemeId) {
        vt.cagir("sp_odeme_iptal", odemeId);
    }
}
