-- =====================================================================
-- V2: FONKSIYONLAR VE GORUNUMLER (VIEW)
-- =====================================================================

-- Uygulama her yazma isleminden once set_config('app.kullanici_id', ...) cagirir.
CREATE FUNCTION fn_aktif_kullanici() RETURNS INTEGER
LANGUAGE sql STABLE AS $$
    SELECT NULLIF(current_setting('app.kullanici_id', TRUE), '')::INTEGER;
$$;

-- T.C. kimlik numarasi kontrol basamaklari
CREATE FUNCTION fn_tc_gecerli(p_tc TEXT) RETURNS BOOLEAN
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
    d INTEGER[];
    tek INTEGER;
    cift INTEGER;
BEGIN
    IF p_tc IS NULL OR p_tc !~ '^[1-9][0-9]{10}$' THEN
        RETURN FALSE;
    END IF;
    d := string_to_array(p_tc, NULL)::INTEGER[];
    tek  := d[1] + d[3] + d[5] + d[7] + d[9];
    cift := d[2] + d[4] + d[6] + d[8];
    RETURN d[10] = ((tek * 7 - cift) % 10 + 10) % 10
       AND d[11] = (tek + cift + d[10]) % 10;
END;
$$;

CREATE FUNCTION fn_fatura_toplam(p_fatura_id INTEGER) RETURNS NUMERIC
LANGUAGE sql STABLE AS $$
    SELECT ROUND(COALESCE(SUM(ti.adet * ti.birim_fiyat), 0) * (1 - f.indirim_orani / 100), 2)
      FROM fatura f
      LEFT JOIN tedavi_islem ti ON ti.tedavi_id = f.tedavi_id
     WHERE f.fatura_id = p_fatura_id
     GROUP BY f.fatura_id, f.indirim_orani;
$$;

CREATE FUNCTION fn_fatura_odenen(p_fatura_id INTEGER) RETURNS NUMERIC
LANGUAGE sql STABLE AS $$
    SELECT COALESCE(SUM(tutar), 0) FROM odeme WHERE fatura_id = p_fatura_id;
$$;

CREATE VIEW v_doktor AS
SELECT d.doktor_id, d.kullanici_id, k.kullanici_adi, k.ad, k.soyad,
       d.unvan || ' ' || k.ad || ' ' || k.soyad AS tam_ad,
       k.eposta, d.unvan, d.telefon, d.oda, d.brans_id, b.ad AS brans, k.aktif
  FROM doktor d
  JOIN kullanici k ON k.kullanici_id = d.kullanici_id
  JOIN brans b     ON b.brans_id = d.brans_id;

CREATE VIEW v_randevu AS
SELECT r.randevu_id, r.hasta_id, h.ad || ' ' || h.soyad AS hasta, h.telefon AS hasta_telefon,
       r.doktor_id, d.tam_ad AS doktor, d.brans, d.oda,
       r.baslangic, r.baslangic + make_interval(mins => r.sure_dk::INTEGER) AS bitis,
       r.sure_dk, r.durum, r.sikayet, t.tedavi_id
  FROM randevu r
  JOIN hasta h       ON h.hasta_id = r.hasta_id
  JOIN v_doktor d    ON d.doktor_id = r.doktor_id
  LEFT JOIN tedavi t ON t.randevu_id = r.randevu_id;

-- Toplam, odenen, kalan ve durum burada hesaplanir; hicbir tabloda saklanmaz.
CREATE VIEW v_fatura AS
SELECT x.*,
       x.toplam - x.odenen AS kalan,
       CASE
           WHEN x.ara_toplam = 0         THEN 'BOS'
           WHEN x.odenen >= x.toplam     THEN 'ODENDI'
           WHEN x.vade < CURRENT_DATE    THEN 'GECIKTI'
           WHEN x.odenen > 0             THEN 'KISMI'
           ELSE 'BEKLIYOR'
       END AS durum
  FROM (
        SELECT f.fatura_id, f.tedavi_id, f.tarih, f.vade, f.indirim_orani,
               r.hasta_id, h.ad || ' ' || h.soyad AS hasta, h.telefon AS hasta_telefon,
               r.doktor_id, d.tam_ad AS doktor,
               COALESCE(i.ara_toplam, 0) AS ara_toplam,
               ROUND(COALESCE(i.ara_toplam, 0) * (1 - f.indirim_orani / 100), 2) AS toplam,
               COALESCE(o.odenen, 0) AS odenen
          FROM fatura f
          JOIN tedavi t   ON t.tedavi_id = f.tedavi_id
          JOIN randevu r  ON r.randevu_id = t.randevu_id
          JOIN hasta h    ON h.hasta_id = r.hasta_id
          JOIN v_doktor d ON d.doktor_id = r.doktor_id
          LEFT JOIN (SELECT tedavi_id, SUM(adet * birim_fiyat) AS ara_toplam
                       FROM tedavi_islem GROUP BY tedavi_id) i ON i.tedavi_id = f.tedavi_id
          LEFT JOIN (SELECT fatura_id, SUM(tutar) AS odenen
                       FROM odeme GROUP BY fatura_id) o ON o.fatura_id = f.fatura_id
       ) x;

CREATE VIEW v_hasta AS
SELECT h.hasta_id, h.tc_no, h.ad, h.soyad, h.dogum_tarihi,
       date_part('year', age(h.dogum_tarihi))::INTEGER AS yas,
       h.cinsiyet, h.telefon, h.eposta, h.adres, h.il_plaka, il.ad AS il,
       h.kan_grubu, h.aktif, h.kayit_tarihi,
       COALESCE(b.borc, 0) AS borc
  FROM hasta h
  LEFT JOIN il ON il.plaka = h.il_plaka
  LEFT JOIN (SELECT hasta_id, SUM(kalan) AS borc FROM v_fatura GROUP BY hasta_id) b
         ON b.hasta_id = h.hasta_id;

-- Doktorun secilen gundeki bos saatleri (09:00-18:00, 15 dakikalik adimlar)
CREATE FUNCTION fn_bos_saatler(p_doktor_id INTEGER, p_tarih DATE, p_sure_dk INTEGER,
                               p_haric_randevu INTEGER DEFAULT NULL)
RETURNS TABLE (saat TIME)
LANGUAGE sql STABLE AS $$
    SELECT s::TIME
      FROM generate_series(p_tarih + TIME '09:00',
                           p_tarih + TIME '18:00' - make_interval(mins => p_sure_dk),
                           INTERVAL '15 minutes') s
     WHERE EXTRACT(ISODOW FROM p_tarih) <> 7
       AND s > LOCALTIMESTAMP
       AND NOT EXISTS (
            SELECT 1 FROM randevu r
             WHERE r.doktor_id = p_doktor_id
               AND r.durum IN ('PLANLANDI', 'TAMAMLANDI')
               AND r.randevu_id IS DISTINCT FROM p_haric_randevu
               AND r.baslangic < s + make_interval(mins => p_sure_dk)
               AND r.baslangic + make_interval(mins => r.sure_dk::INTEGER) > s)
     ORDER BY s;
$$;

-- Yilin 12 ayi icin kesilen fatura ve tahsilat
CREATE FUNCTION fn_aylik_gelir(p_yil INTEGER)
RETURNS TABLE (ay INTEGER, faturalanan NUMERIC, tahsilat NUMERIC)
LANGUAGE sql STABLE AS $$
    SELECT a,
           COALESCE((SELECT SUM(f.toplam) FROM v_fatura f
                      WHERE f.tarih >= make_date(p_yil, a, 1)
                        AND f.tarih <  make_date(p_yil, a, 1) + INTERVAL '1 month'), 0),
           COALESCE((SELECT SUM(o.tutar) FROM odeme o
                      WHERE o.tarih >= make_date(p_yil, a, 1)
                        AND o.tarih <  make_date(p_yil, a, 1) + INTERVAL '1 month'), 0)
      FROM generate_series(1, 12) a
     ORDER BY a;
$$;

CREATE FUNCTION fn_doktor_performansi(p_bas DATE, p_bit DATE)
RETURNS TABLE (doktor TEXT, brans VARCHAR, randevu BIGINT, tamamlanan BIGINT,
               gelmeyen BIGINT, faturalanan NUMERIC)
LANGUAGE sql STABLE AS $$
    SELECT d.tam_ad, d.brans,
           COUNT(r.randevu_id),
           COUNT(*) FILTER (WHERE r.durum = 'TAMAMLANDI'),
           COUNT(*) FILTER (WHERE r.durum = 'GELMEDI'),
           COALESCE(SUM(f.toplam), 0)
      FROM v_doktor d
      LEFT JOIN v_randevu r ON r.doktor_id = d.doktor_id
                           AND r.baslangic >= p_bas AND r.baslangic < p_bit + 1
      LEFT JOIN v_fatura f  ON f.tedavi_id = r.tedavi_id
     GROUP BY d.doktor_id, d.tam_ad, d.brans
     ORDER BY 6 DESC, 1;
$$;
