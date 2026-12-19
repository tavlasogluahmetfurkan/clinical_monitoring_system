package com.klinik.depo;

import com.klinik.model.*;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.stereotype.Repository;

@Repository
public class HastaDepo {
    private final JdbcClient jdbc;
    private final Veritabani vt;

    public HastaDepo(JdbcClient jdbc, Veritabani vt) {
        this.jdbc = jdbc;
        this.vt = vt;
    }

    public Sayfa<Hasta> ara(String metin, boolean arsiv, int sayfa) {
        return Sayfa.olustur(jdbc.sql("""
                        SELECT * FROM v_hasta
                         WHERE aktif <> :arsiv
                           AND (ad || ' ' || soyad ILIKE '%' || :metin || '%'
                                OR tc_no LIKE :metin || '%' OR telefon LIKE '%' || :metin || '%')
                         ORDER BY soyad, ad, hasta_id LIMIT :adet OFFSET :atla""")
                .param("arsiv", arsiv).param("metin", metin == null ? "" : metin.trim())
                .param("adet", Sayfa.BOYUT + 1).param("atla", Sayfa.atla(sayfa))
                .query(Hasta.class).list(), sayfa);
    }

    public Optional<Hasta> bul(int id) {
        return jdbc.sql("SELECT * FROM v_hasta WHERE hasta_id = ?").param(id).query(Hasta.class).optional();
    }

    public List<Secenek> alerjileri(int hastaId) {
        return jdbc.sql("""
                        SELECT a.alerji_id AS id, a.ad FROM hasta_alerji ha
                          JOIN alerji a ON a.alerji_id = ha.alerji_id
                         WHERE ha.hasta_id = ? ORDER BY a.ad""")
                .param(hastaId).query(Secenek.class).list();
    }

    public int ekle(HastaForm f) {
        return vt.cagirDonen(Integer.class, "sp_hasta_ekle", f.getTcNo(), f.getAd(), f.getSoyad(), f.getDogumTarihi(),
                f.getCinsiyet(), f.getTelefon(), f.getEposta(), f.getAdres(), f.getIlPlaka(), f.getKanGrubu(),
                dizi(f.getAlerjiler()));
    }

    public void guncelle(int id, HastaForm f) {
        vt.cagir("sp_hasta_guncelle", id, f.getTcNo(), f.getAd(), f.getSoyad(), f.getDogumTarihi(),
                f.getCinsiyet(), f.getTelefon(), f.getEposta(), f.getAdres(), f.getIlPlaka(), f.getKanGrubu(),
                dizi(f.getAlerjiler()), f.isAktif());
    }

    /** @return SILINDI veya ARSIVLENDI */
    public String sil(int id) {
        return vt.cagirDonen(String.class, "sp_hasta_sil", id);
    }

    private static SqlArrayValue dizi(List<Integer> l) {
        return new SqlArrayValue("integer", l == null ? new Object[0] : l.toArray());
    }
}
