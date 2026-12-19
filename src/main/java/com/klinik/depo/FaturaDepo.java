package com.klinik.depo;

import com.klinik.model.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class FaturaDepo {
    private final JdbcClient jdbc;
    private final Veritabani vt;

    public FaturaDepo(JdbcClient jdbc, Veritabani vt) {
        this.jdbc = jdbc;
        this.vt = vt;
    }

    /** @param durum fatura durumu, "ACIK" (borcu kalan hepsi) veya boş */
    public Sayfa<Fatura> ara(String metin, String durum, int sayfa) {
        return Sayfa.olustur(jdbc.sql("""
                        SELECT * FROM v_fatura
                         WHERE hasta ILIKE '%' || :metin || '%'
                           AND (CAST(:durum AS text) IS NULL OR durum = :durum OR (:durum = 'ACIK' AND kalan > 0))
                         ORDER BY tarih DESC, fatura_id DESC LIMIT :adet OFFSET :atla""")
                .param("metin", metin == null ? "" : metin.trim()).param("durum", durum)
                .param("adet", Sayfa.BOYUT + 1).param("atla", Sayfa.atla(sayfa))
                .query(Fatura.class).list(), sayfa);
    }

    public List<Fatura> vadesiGecenler(int adet) {
        return jdbc.sql("SELECT * FROM v_fatura WHERE durum = 'GECIKTI' ORDER BY vade, fatura_id LIMIT ?")
                .param(adet).query(Fatura.class).list();
    }

    public BigDecimal vadesiGecenToplam() {
        return jdbc.sql("SELECT COALESCE(SUM(kalan), 0) FROM v_fatura WHERE durum = 'GECIKTI'")
                .query(BigDecimal.class).single();
    }

    public Optional<Fatura> bul(int id) {
        return jdbc.sql("SELECT * FROM v_fatura WHERE fatura_id = ?").param(id).query(Fatura.class).optional();
    }

    public List<Fatura> hastanin(int hastaId) {
        return jdbc.sql("SELECT * FROM v_fatura WHERE hasta_id = ? ORDER BY tarih DESC, fatura_id DESC")
                .param(hastaId).query(Fatura.class).list();
    }

    public List<Odeme> odemeler(int faturaId) {
        return jdbc.sql("""
                        SELECT o.odeme_id, o.tutar, o.yontem, o.tarih, o.aciklama, k.ad || ' ' || k.soyad AS alan
                          FROM odeme o LEFT JOIN kullanici k ON k.kullanici_id = o.kullanici_id
                         WHERE o.fatura_id = ? ORDER BY o.tarih""")
                .param(faturaId).query(Odeme.class).list();
    }

    public void odemeAl(int faturaId, BigDecimal tutar, String yontem, String aciklama) {
        vt.cagirDonen(Integer.class, "sp_odeme_al", faturaId, tutar, yontem, aciklama);
    }

    public void odemeIptal(int odemeId) {
        vt.cagir("sp_odeme_iptal", odemeId);
    }

    public void indirim(int faturaId, BigDecimal oran) {
        vt.cagir("sp_fatura_indirim", faturaId, oran);
    }
}
