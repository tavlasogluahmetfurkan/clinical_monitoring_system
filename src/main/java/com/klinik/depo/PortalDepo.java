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
 * başka bir hastanın randevu, tedavi veya faturası buradan okunamaz.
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

    public List<Tedavi> tedavilerim() {
        return vt.oturumla(() -> jdbc.sql("SELECT * FROM v_benim_tedavilerim ORDER BY tarih DESC")
                .query(Tedavi.class).list());
    }

    public Optional<Tedavi> tedavi(int id) {
        return vt.oturumla(() -> jdbc.sql("SELECT * FROM v_benim_tedavilerim WHERE tedavi_id = ?")
                .param(id).query(Tedavi.class).optional());
    }

    public List<TedaviKalemi> tedaviKalemleri(int tedaviId) {
        return vt.oturumla(() -> jdbc.sql("""
                        SELECT i.islem_id, i.ad, ti.adet, ti.birim_fiyat, ti.adet * ti.birim_fiyat AS tutar
                          FROM tedavi_islem ti
                          JOIN islem i ON i.islem_id = ti.islem_id
                          JOIN v_benim_tedavilerim t ON t.tedavi_id = ti.tedavi_id
                         WHERE ti.tedavi_id = ? ORDER BY i.ad""")
                .param(tedaviId).query(TedaviKalemi.class).list());
    }

    public List<ReceteKalemi> recete(int tedaviId) {
        return vt.oturumla(() -> jdbc.sql("""
                        SELECT c.ilac_id, i.ad AS ilac, c.doz, c.kullanim, c.gun
                          FROM recete c
                          JOIN ilac i ON i.ilac_id = c.ilac_id
                          JOIN v_benim_tedavilerim t ON t.tedavi_id = c.tedavi_id
                         WHERE c.tedavi_id = ? ORDER BY i.ad""")
                .param(tedaviId).query(ReceteKalemi.class).list());
    }

    public List<Fatura> faturalarim() {
        return vt.oturumla(() -> jdbc.sql("SELECT * FROM v_benim_faturalarim ORDER BY tarih DESC, fatura_id DESC")
                .query(Fatura.class).list());
    }

    public Optional<Fatura> fatura(int id) {
        return vt.oturumla(() -> jdbc.sql("SELECT * FROM v_benim_faturalarim WHERE fatura_id = ?")
                .param(id).query(Fatura.class).optional());
    }

    /** Ödemeyi alan personelin adı hastaya gösterilmez. */
    public List<Odeme> odemeler(int faturaId) {
        return vt.oturumla(() -> jdbc.sql("""
                        SELECT o.odeme_id, o.tutar, o.yontem, o.tarih, o.aciklama, NULL AS alan
                          FROM odeme o JOIN v_benim_faturalarim f ON f.fatura_id = o.fatura_id
                         WHERE o.fatura_id = ? ORDER BY o.tarih""")
                .param(faturaId).query(Odeme.class).list());
    }

    public int randevuAl(int doktorId, LocalDateTime baslangic, String sikayet) {
        return vt.cagirDonen(Integer.class, "sp_hasta_randevu_al", doktorId, baslangic, sikayet);
    }

    public void randevuIptal(int randevuId) {
        vt.cagir("sp_hasta_randevu_iptal", randevuId);
    }
}
