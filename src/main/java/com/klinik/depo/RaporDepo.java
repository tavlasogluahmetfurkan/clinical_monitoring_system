package com.klinik.depo;

import com.klinik.model.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class RaporDepo {
    private final JdbcClient jdbc;

    public RaporDepo(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<AylikGelir> aylikGelir(int yil) {
        return jdbc.sql("SELECT * FROM fn_aylik_gelir(?)").param(yil).query(AylikGelir.class).list();
    }

    public List<DoktorPerformansi> doktorPerformansi(LocalDate bas, LocalDate bit) {
        return jdbc.sql("SELECT * FROM fn_doktor_performansi(CAST(? AS date), CAST(? AS date))")
                .param(bas).param(bit).query(DoktorPerformansi.class).list();
    }

    public List<Map<String, Object>> calistir(HazirSorgu s, Map<String, Object> parametreler) {
        return jdbc.sql(s.sql).params(parametreler).query().listOfRows();
    }

    public Sayfa<GunlukKaydi> gunluk(String tablo, int sayfa) {
        return Sayfa.olustur(jdbc.sql("""
                        SELECT g.gunluk_id, g.tablo, g.islem, g.kayit_id, g.kullanici_adi, g.zaman,
                               (SELECT string_agg(
                                           CASE g.islem WHEN 'GUNCELLEME'
                                                THEN k || ': ' || COALESCE(g.eski ->> k, 'boş') || ' yerine ' || COALESCE(g.yeni ->> k, 'boş')
                                                ELSE k || ': ' || COALESCE(g.yeni ->> k, g.eski ->> k) END, chr(10) ORDER BY k)
                                  FROM jsonb_object_keys(COALESCE(g.yeni, g.eski)) k
                                 WHERE (g.eski -> k) IS DISTINCT FROM (g.yeni -> k)) AS ayrinti
                          FROM islem_gunlugu g
                         WHERE CAST(:tablo AS text) IS NULL OR g.tablo = :tablo
                         ORDER BY g.gunluk_id DESC LIMIT :adet OFFSET :atla""")
                .param("tablo", tablo).param("adet", Sayfa.BOYUT + 1).param("atla", Sayfa.atla(sayfa))
                .query(GunlukKaydi.class).list(), sayfa);
    }
}
