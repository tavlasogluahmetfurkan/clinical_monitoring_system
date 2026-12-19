package com.klinik.depo;

/** Sorgular sayfasından çalıştırılan, yalnızca okuma yapan hazır sorgular. */
public enum HazirSorgu {

    BORCLU_HASTALAR("Borcu olan hastalar", "Kalan borcu en yüksek hastadan başlayarak listeler.", false, false, """
            SELECT h.ad || ' ' || h.soyad AS "Hasta", h.telefon AS "Telefon",
                   COUNT(*) AS "Açık fatura", SUM(f.kalan) AS "Kalan borç (₺)", MIN(f.vade) AS "En eski vade"
              FROM v_fatura f
              JOIN hasta h ON h.hasta_id = f.hasta_id
             WHERE f.kalan > 0
             GROUP BY h.hasta_id, h.ad, h.soyad, h.telefon
             ORDER BY SUM(f.kalan) DESC"""),

    EN_COK_YAPILAN("En çok yapılan işlemler", "Seçilen tarihlerde yapılan işlemlerin adedi ve tutarı.", true, false, """
            SELECT i.ad AS "İşlem", COALESCE(b.ad, 'Tüm branşlar') AS "Branş",
                   SUM(ti.adet) AS "Adet", SUM(ti.adet * ti.birim_fiyat) AS "Tutar (₺)"
              FROM tedavi_islem ti
              JOIN islem i  ON i.islem_id = ti.islem_id
              JOIN tedavi t ON t.tedavi_id = ti.tedavi_id
              LEFT JOIN brans b ON b.brans_id = i.brans_id
             WHERE t.tarih >= CAST(:bas AS date) AND t.tarih < CAST(:bit AS date) + 1
             GROUP BY i.islem_id, i.ad, b.ad
             ORDER BY SUM(ti.adet) DESC"""),

    GELMEYEN_HASTALAR("Randevusuna gelmeyen hastalar", "İki veya daha fazla randevusuna gelmeyenler ve gelmeme oranları.", false, false, """
            SELECT hasta AS "Hasta", hasta_telefon AS "Telefon",
                   COUNT(*) FILTER (WHERE durum = 'GELMEDI') AS "Gelmediği",
                   COUNT(*) FILTER (WHERE durum IN ('GELMEDI', 'TAMAMLANDI')) AS "Toplam randevu",
                   ROUND(100.0 * COUNT(*) FILTER (WHERE durum = 'GELMEDI')
                         / NULLIF(COUNT(*) FILTER (WHERE durum IN ('GELMEDI', 'TAMAMLANDI')), 0), 1) AS "Oran (%)"
              FROM v_randevu
             GROUP BY hasta_id, hasta, hasta_telefon
            HAVING COUNT(*) FILTER (WHERE durum = 'GELMEDI') >= 2
             ORDER BY 3 DESC, 1"""),

    UZUN_SUREDIR_GELMEYEN("Uzun süredir gelmeyen hastalar", "Son 60 günde muayene olmayan ve ileri tarihli randevusu bulunmayan hastalar.", false, false, """
            SELECT h.ad || ' ' || h.soyad AS "Hasta", h.telefon AS "Telefon", MAX(t.tarih) AS "Son muayene"
              FROM hasta h
              LEFT JOIN randevu r ON r.hasta_id = h.hasta_id
              LEFT JOIN tedavi t  ON t.randevu_id = r.randevu_id
             WHERE h.aktif
               AND NOT EXISTS (SELECT 1 FROM randevu x
                                WHERE x.hasta_id = h.hasta_id AND x.durum = 'PLANLANDI' AND x.baslangic > LOCALTIMESTAMP)
             GROUP BY h.hasta_id, h.ad, h.soyad, h.telefon
            HAVING MAX(t.tarih) IS NULL OR MAX(t.tarih) < CURRENT_DATE - 60
             ORDER BY MAX(t.tarih) NULLS FIRST"""),

    ORTALAMA_USTU_DOKTOR("Ortalamanın üstünde kazandıran doktorlar", "Fatura toplamı, doktorların ortalamasını geçenler.", true, false, """
            WITH gelir AS (
                SELECT doktor_id, doktor, SUM(toplam) AS toplam
                  FROM v_fatura
                 WHERE tarih BETWEEN CAST(:bas AS date) AND CAST(:bit AS date)
                 GROUP BY doktor_id, doktor)
            SELECT doktor AS "Doktor", toplam AS "Toplam (₺)",
                   ROUND((SELECT AVG(toplam) FROM gelir), 2) AS "Ortalama (₺)"
              FROM gelir
             WHERE toplam > (SELECT AVG(toplam) FROM gelir)
             ORDER BY toplam DESC"""),

    TANI_DAGILIMI("Tanıların yaş grubuna göre dağılımı", "Hangi tanı hangi yaş grubunda kaç kez konmuş.", true, false, """
            SELECT t.tani AS "Tanı",
                   COUNT(*) FILTER (WHERE h.yas < 18)              AS "0-17 yaş",
                   COUNT(*) FILTER (WHERE h.yas BETWEEN 18 AND 39) AS "18-39 yaş",
                   COUNT(*) FILTER (WHERE h.yas BETWEEN 40 AND 64) AS "40-64 yaş",
                   COUNT(*) FILTER (WHERE h.yas >= 65)             AS "65 yaş ve üstü",
                   COUNT(*) AS "Toplam"
              FROM tedavi t
              JOIN randevu r ON r.randevu_id = t.randevu_id
              JOIN v_hasta h ON h.hasta_id = r.hasta_id
             WHERE t.tarih >= CAST(:bas AS date) AND t.tarih < CAST(:bit AS date) + 1
             GROUP BY t.tani
             ORDER BY COUNT(*) DESC"""),

    ODEME_YONTEMLERI("Ödeme yöntemine göre tahsilat", "Nakit, kart ve havale tahsilatının toplam içindeki payı.", true, false, """
            SELECT CASE yontem WHEN 'NAKIT' THEN 'Nakit' WHEN 'KART' THEN 'Kart' ELSE 'Havale' END AS "Yöntem",
                   COUNT(*) AS "Ödeme sayısı", SUM(tutar) AS "Tutar (₺)",
                   ROUND(100 * SUM(tutar) / SUM(SUM(tutar)) OVER (), 1) AS "Pay (%)"
              FROM odeme
             WHERE tarih >= CAST(:bas AS date) AND tarih < CAST(:bit AS date) + 1
             GROUP BY yontem
             ORDER BY SUM(tutar) DESC"""),

    ILAC_YAZILAN("İlaca göre reçeteler", "Adında aranan metin geçen ilaçları kullanan hastalar.", false, true, """
            SELECT i.ad AS "İlaç", r.hasta AS "Hasta", r.doktor AS "Doktor",
                   c.doz AS "Doz", c.gun AS "Gün", t.tarih AS "Yazıldığı tarih"
              FROM recete c
              JOIN ilac i      ON i.ilac_id = c.ilac_id
              JOIN tedavi t    ON t.tedavi_id = c.tedavi_id
              JOIN v_randevu r ON r.randevu_id = t.randevu_id
             WHERE i.ad ILIKE '%' || :metin || '%'
             ORDER BY t.tarih DESC
             LIMIT 100""");

    public final String baslik;
    public final String aciklama;
    public final boolean tarihli;
    public final boolean metinli;
    public final String sql;

    HazirSorgu(String baslik, String aciklama, boolean tarihli, boolean metinli, String sql) {
        this.baslik = baslik;
        this.aciklama = aciklama;
        this.tarihli = tarihli;
        this.metinli = metinli;
        this.sql = sql;
    }
}
