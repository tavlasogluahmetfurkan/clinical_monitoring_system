package com.klinik.depo;

/** Sorgular sayfasından çalıştırılan, yalnızca okuma yapan hazır sorgular. */
public enum HazirSorgu {

    BORCLU_HASTALAR("Borcu olan hastalar", "Yapılmış ama ödenmemiş tedavisi olan hastalar, borcu en yüksekten.", false, false, """
            SELECT h.ad || ' ' || h.soyad AS "Hasta", h.telefon AS "Telefon",
                   COUNT(*) AS "Borçlu plan", SUM(p.borc) AS "Borç (₺)", SUM(p.kalan) AS "Planın kalanı (₺)",
                   MIN(p.baslangic) AS "En eski plan"
              FROM v_plan p
              JOIN hasta h ON h.hasta_id = p.hasta_id
             WHERE p.borc > 0
             GROUP BY h.hasta_id, h.ad, h.soyad, h.telefon
             ORDER BY SUM(p.borc) DESC"""),

    EN_COK_YAPILAN("En çok yapılan tedaviler", "Seçilen tarihlerde yapılan tedavilerin adedi ve indirimli tutarı.", true, false, """
            SELECT i.ad AS "Tedavi", COALESCE(b.ad, 'Bütün hekimler') AS "Uzmanlık",
                   COUNT(*) AS "Adet", ROUND(SUM(t.ucret * (1 - p.indirim_orani / 100)), 2) AS "Tutar (₺)"
              FROM tedavi t
              JOIN islem i        ON i.islem_id = t.islem_id
              JOIN tedavi_plani p ON p.plan_id = t.plan_id
              LEFT JOIN brans b   ON b.brans_id = i.brans_id
             WHERE t.durum = 'YAPILDI'
               AND t.yapilma_tarihi >= CAST(:bas AS date) AND t.yapilma_tarihi < CAST(:bit AS date) + 1
             GROUP BY i.islem_id, i.ad, b.ad
             ORDER BY COUNT(*) DESC, 4 DESC"""),

    DIS_DAGILIMI("En çok tedavi gören dişler", "Dişe yapılan tedavilerin FDI numarasına göre dağılımı.", true, false, """
            SELECT t.dis_no AS "Diş",
                   CASE t.dis_no / 10 WHEN 1 THEN 'Sağ üst' WHEN 2 THEN 'Sol üst' WHEN 3 THEN 'Sol alt'
                                      WHEN 4 THEN 'Sağ alt' ELSE 'Süt dişi' END AS "Bölge",
                   COUNT(*) AS "Tedavi",
                   COUNT(*) FILTER (WHERE i.dis_kurali = 'CEKIM') AS "Çekim",
                   COUNT(*) FILTER (WHERE i.ad ILIKE 'Kanal%') AS "Kanal tedavisi",
                   COUNT(*) FILTER (WHERE i.ad ILIKE '%dolgu%') AS "Dolgu"
              FROM tedavi t JOIN islem i ON i.islem_id = t.islem_id
             WHERE t.durum = 'YAPILDI' AND t.dis_no IS NOT NULL
               AND t.yapilma_tarihi >= CAST(:bas AS date) AND t.yapilma_tarihi < CAST(:bit AS date) + 1
             GROUP BY t.dis_no
             ORDER BY COUNT(*) DESC, t.dis_no"""),

    IMPLANT_ADAYLARI("İmplant adayları", "Çekilmiş kalıcı dişinin yerine implant yapılmamış veya planlanmamış hastalar (yirmi yaş dişleri hariç).", false, false, """
            SELECT h.ad || ' ' || h.soyad AS "Hasta", h.telefon AS "Telefon",
                   string_agg(d.dis_no::text, ', ' ORDER BY d.dis_no) AS "Eksik dişler",
                   COUNT(*) AS "Adet"
              FROM v_dis_durumu d
              JOIN hasta h ON h.hasta_id = d.hasta_id
             WHERE d.durum = 'CEKILDI'
               AND d.dis_no < 50 AND d.dis_no % 10 <> 8   -- süt ve yirmi yaş dişlerinin yerine implant yapılmaz
               AND NOT EXISTS (SELECT 1 FROM tedavi t
                                 JOIN tedavi_plani p ON p.plan_id = t.plan_id
                                 JOIN islem i ON i.islem_id = t.islem_id
                                WHERE p.hasta_id = d.hasta_id AND t.dis_no = d.dis_no
                                  AND i.dis_kurali = 'EKSIK' AND t.durum <> 'IPTAL')
             GROUP BY h.hasta_id, h.ad, h.soyad, h.telefon
             ORDER BY COUNT(*) DESC, 1"""),

    PLAN_KABUL_ORANI("Hekime göre plan kabul oranı", "Önerilen planların kaçını hastanın kabul ettiği.", true, false, """
            SELECT d.tam_ad AS "Hekim",
                   COUNT(*) AS "Önerilen plan",
                   COUNT(*) FILTER (WHERE p.durum IN ('ONAYLANDI', 'TAMAMLANDI')) AS "Kabul edilen",
                   COUNT(*) FILTER (WHERE p.durum = 'IPTAL')  AS "Reddedilen",
                   COUNT(*) FILTER (WHERE p.durum = 'TEKLIF') AS "Bekleyen",
                   ROUND(100.0 * COUNT(*) FILTER (WHERE p.durum IN ('ONAYLANDI', 'TAMAMLANDI'))
                         / NULLIF(COUNT(*) FILTER (WHERE p.durum <> 'TEKLIF'), 0), 1) AS "Kabul oranı (%)"
              FROM tedavi_plani p JOIN v_doktor d ON d.doktor_id = p.doktor_id
             WHERE p.baslangic BETWEEN CAST(:bas AS date) AND CAST(:bit AS date)
             GROUP BY d.doktor_id, d.tam_ad
             ORDER BY 6 DESC NULLS LAST"""),

    GELMEYEN_HASTALAR("Randevusuna gelmeyen hastalar", "Bir veya daha fazla randevusuna gelmeyenler ve gelmeme oranları.", false, false, """
            SELECT hasta AS "Hasta", hasta_telefon AS "Telefon",
                   COUNT(*) FILTER (WHERE durum = 'GELMEDI') AS "Gelmediği",
                   COUNT(*) FILTER (WHERE durum IN ('GELMEDI', 'TAMAMLANDI')) AS "Toplam randevu",
                   ROUND(100.0 * COUNT(*) FILTER (WHERE durum = 'GELMEDI')
                         / NULLIF(COUNT(*) FILTER (WHERE durum IN ('GELMEDI', 'TAMAMLANDI')), 0), 1) AS "Oran (%)"
              FROM v_randevu
             GROUP BY hasta_id, hasta, hasta_telefon
            HAVING COUNT(*) FILTER (WHERE durum = 'GELMEDI') >= 1
             ORDER BY 3 DESC, 1"""),

    KONTROLE_GELMEYEN("Kontrole çağrılacak hastalar", "Son 60 günde seansı olmayan ve ileri tarihli randevusu bulunmayan hastalar.", false, false, """
            SELECT h.ad || ' ' || h.soyad AS "Hasta", h.telefon AS "Telefon",
                   MAX(r.baslangic) FILTER (WHERE r.durum = 'TAMAMLANDI') AS "Son seans"
              FROM hasta h
              LEFT JOIN randevu r ON r.hasta_id = h.hasta_id
             WHERE h.aktif
               AND NOT EXISTS (SELECT 1 FROM randevu x
                                WHERE x.hasta_id = h.hasta_id AND x.durum = 'PLANLANDI' AND x.baslangic > LOCALTIMESTAMP)
             GROUP BY h.hasta_id, h.ad, h.soyad, h.telefon
            HAVING COALESCE(MAX(r.baslangic) FILTER (WHERE r.durum = 'TAMAMLANDI'), DATE '1900-01-01') < CURRENT_DATE - 60
             ORDER BY 3 NULLS FIRST"""),

    ORTALAMA_USTU_HEKIM("Ortalamanın üstünde ciro yapan hekimler", "Yaptığı tedavilerin tutarı, hekimlerin ortalamasını geçenler.", true, false, """
            WITH ciro AS (
                SELECT r.doktor_id, ROUND(SUM(t.ucret * (1 - p.indirim_orani / 100)), 2) AS toplam
                  FROM tedavi t
                  JOIN randevu r      ON r.randevu_id = t.randevu_id
                  JOIN tedavi_plani p ON p.plan_id = t.plan_id
                 WHERE t.durum = 'YAPILDI'
                   AND t.yapilma_tarihi >= CAST(:bas AS date) AND t.yapilma_tarihi < CAST(:bit AS date) + 1
                 GROUP BY r.doktor_id)
            SELECT d.tam_ad AS "Hekim", d.brans AS "Uzmanlık", c.toplam AS "Ciro (₺)",
                   ROUND((SELECT AVG(toplam) FROM ciro), 2) AS "Ortalama (₺)"
              FROM ciro c JOIN v_doktor d ON d.doktor_id = c.doktor_id
             WHERE c.toplam > (SELECT AVG(toplam) FROM ciro)
             ORDER BY c.toplam DESC"""),

    ODEME_YONTEMLERI("Ödeme yöntemine göre tahsilat", "Nakit, kart ve havale tahsilatının toplam içindeki payı.", true, false, """
            SELECT CASE yontem WHEN 'NAKIT' THEN 'Nakit' WHEN 'KART' THEN 'Kart' ELSE 'Havale' END AS "Yöntem",
                   COUNT(*) AS "Ödeme sayısı", SUM(tutar) AS "Tutar (₺)",
                   ROUND(100 * SUM(tutar) / SUM(SUM(tutar)) OVER (), 1) AS "Pay (%)"
              FROM odeme
             WHERE tarih >= CAST(:bas AS date) AND tarih < CAST(:bit AS date) + 1
             GROUP BY yontem
             ORDER BY SUM(tutar) DESC"""),

    ILAC_YAZILAN("İlaca göre reçeteler", "Adında aranan metin geçen ilaçların yazıldığı hastalar.", false, true, """
            SELECT i.ad AS "İlaç", r.hasta AS "Hasta", r.doktor AS "Hekim",
                   c.doz AS "Doz", c.gun AS "Gün", r.baslangic AS "Yazıldığı seans"
              FROM recete c
              JOIN ilac i      ON i.ilac_id = c.ilac_id
              JOIN v_randevu r ON r.randevu_id = c.randevu_id
             WHERE i.ad ILIKE '%' || :metin || '%'
             ORDER BY r.baslangic DESC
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
