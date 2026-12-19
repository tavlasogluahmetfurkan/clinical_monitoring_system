package com.klinik.depo;

import com.klinik.model.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class RandevuDepo {
    private final JdbcClient jdbc;
    private final Veritabani vt;

    public RandevuDepo(JdbcClient jdbc, Veritabani vt) {
        this.jdbc = jdbc;
        this.vt = vt;
    }

    /** Boş bırakılan süzgeçler uygulanmaz. */
    public Sayfa<Randevu> ara(LocalDate bas, LocalDate bit, Integer doktorId, String durum, int sayfa) {
        return Sayfa.olustur(jdbc.sql("""
                        SELECT * FROM v_randevu
                         WHERE baslangic >= :bas AND baslangic < CAST(:bit AS date) + 1
                           AND (CAST(:doktor AS integer) IS NULL OR doktor_id = :doktor)
                           AND (CAST(:durum AS text) IS NULL OR durum = :durum)
                         ORDER BY baslangic, doktor LIMIT :adet OFFSET :atla""")
                .param("bas", bas).param("bit", bit).param("doktor", doktorId).param("durum", durum)
                .param("adet", Sayfa.BOYUT + 1).param("atla", Sayfa.atla(sayfa))
                .query(Randevu.class).list(), sayfa);
    }

    public List<Randevu> gunun(LocalDate gun) {
        return jdbc.sql("""
                        SELECT * FROM v_randevu
                         WHERE baslangic >= :gun AND baslangic < CAST(:gun AS date) + 1 ORDER BY baslangic""")
                .param("gun", gun).query(Randevu.class).list();
    }

    /** Saati geçmiş ama tedavisi kaydedilmemiş randevular */
    public List<Randevu> kaydiEksikler(int doktorId) {
        return jdbc.sql("""
                        SELECT * FROM v_randevu
                         WHERE doktor_id = ? AND durum = 'PLANLANDI' AND bitis < LOCALTIMESTAMP
                         ORDER BY baslangic LIMIT 20""")
                .param(doktorId).query(Randevu.class).list();
    }

    public List<Randevu> hastanin(int hastaId) {
        return jdbc.sql("SELECT * FROM v_randevu WHERE hasta_id = ? ORDER BY baslangic DESC LIMIT 50")
                .param(hastaId).query(Randevu.class).list();
    }

    public Optional<Randevu> bul(int id) {
        return jdbc.sql("SELECT * FROM v_randevu WHERE randevu_id = ?").param(id).query(Randevu.class).optional();
    }

    public List<LocalTime> bosSaatler(int doktorId, LocalDate tarih, int sureDk, Integer haricRandevu) {
        return jdbc.sql("SELECT saat FROM fn_bos_saatler(:d, CAST(:t AS date), :s, CAST(:h AS integer))")
                .param("d", doktorId).param("t", tarih).param("s", sureDk).param("h", haricRandevu)
                .query((rs, i) -> rs.getObject(1, LocalTime.class)).list();
    }

    public int ekle(RandevuForm f) {
        return vt.cagirDonen(Integer.class, "sp_randevu_ekle", f.getHastaId(), f.getDoktorId(),
                f.getTarih().atTime(f.getSaat()), f.getSureDk(), f.getSikayet());
    }

    public void guncelle(int id, RandevuForm f) {
        vt.cagir("sp_randevu_guncelle", id, f.getHastaId(), f.getDoktorId(),
                f.getTarih().atTime(f.getSaat()), f.getSureDk(), f.getSikayet());
    }

    public void durumDegistir(int id, String durum) {
        vt.cagir("sp_randevu_durum", id, durum);
    }

    public void sil(int id) {
        vt.cagir("sp_randevu_sil", id);
    }
}
