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

-- Planin indirimli toplami: iptal edilmemis butun kalemler
CREATE FUNCTION fn_plan_toplam(p_plan_id INTEGER) RETURNS NUMERIC
LANGUAGE sql STABLE AS $$
    SELECT ROUND(COALESCE(SUM(t.ucret) FILTER (WHERE t.durum <> 'IPTAL'), 0) * (1 - p.indirim_orani / 100), 2)
      FROM tedavi_plani p
      LEFT JOIN tedavi t ON t.plan_id = p.plan_id
     WHERE p.plan_id = p_plan_id
     GROUP BY p.plan_id, p.indirim_orani;
$$;

CREATE FUNCTION fn_plan_odenen(p_plan_id INTEGER) RETURNS NUMERIC
LANGUAGE sql STABLE AS $$
    SELECT COALESCE(SUM(tutar), 0) FROM odeme WHERE plan_id = p_plan_id;
$$;

-- Dis cekilmis mi? Cekilen dise dolgu, kanal tedavisi veya yeniden cekim yapilamaz.
CREATE FUNCTION fn_dis_cekildi(p_hasta_id INTEGER, p_dis INTEGER) RETURNS BOOLEAN
LANGUAGE sql STABLE AS $$
    SELECT EXISTS (
        SELECT 1 FROM tedavi t
          JOIN tedavi_plani p ON p.plan_id = t.plan_id
          JOIN islem i        ON i.islem_id = t.islem_id
         WHERE p.hasta_id = p_hasta_id AND t.dis_no = p_dis
           AND t.durum = 'YAPILDI' AND i.dis_kurali = 'CEKIM');
$$;

CREATE VIEW v_doktor AS
SELECT d.doktor_id, d.kullanici_id, k.kullanici_adi, k.ad, k.soyad,
       d.unvan || ' ' || k.ad || ' ' || k.soyad AS tam_ad,
       k.eposta, d.unvan, d.telefon, d.oda, d.brans_id, b.ad AS brans, k.aktif
  FROM doktor d
  JOIN kullanici k ON k.kullanici_id = d.kullanici_id
  JOIN brans b     ON b.brans_id = d.brans_id;

-- islem_sayisi: bu seansta yapilan tedavi kalemi
CREATE VIEW v_randevu AS
SELECT r.randevu_id, r.hasta_id, h.ad || ' ' || h.soyad AS hasta, h.telefon AS hasta_telefon,
       r.doktor_id, d.tam_ad AS doktor, d.brans, d.oda,
       r.baslangic, r.baslangic + make_interval(mins => r.sure_dk::INTEGER) AS bitis,
       r.sure_dk, r.durum, r.sikayet, r.notlar, COALESCE(t.sayi, 0) AS islem_sayisi
  FROM randevu r
  JOIN hasta h       ON h.hasta_id = r.hasta_id
  JOIN v_doktor d    ON d.doktor_id = r.doktor_id
  LEFT JOIN (SELECT randevu_id, COUNT(*) AS sayi FROM tedavi
              WHERE durum = 'YAPILDI' GROUP BY randevu_id) t ON t.randevu_id = r.randevu_id;

-- Plan tutarlari burada hesaplanir; hicbir tabloda saklanmaz.
--   toplam  : iptal edilmemis kalemlerin indirimli toplami (hastanin onayladigi tutar)
--   yapilan : yapilmis kalemlerin indirimli toplami (hak edilen tutar)
--   kalan   : toplam - odenen (planin geri kalani icin odenecek)
--   borc    : yapilan - odenen; yapilan isin henuz odenmemis kismi
CREATE VIEW v_plan AS
SELECT x.*,
       x.toplam - x.odenen AS kalan,
       GREATEST(x.yapilan - x.odenen, 0) AS borc,
       CASE
           WHEN x.toplam = 0           THEN 'BOS'
           WHEN x.odenen >= x.toplam   THEN 'ODENDI'
           WHEN x.yapilan > x.odenen   THEN 'BORCLU'
           WHEN x.odenen > 0           THEN 'KISMI'
           ELSE 'BEKLIYOR'
       END AS odeme_durumu
  FROM (
        SELECT p.plan_id, p.hasta_id, h.ad || ' ' || h.soyad AS hasta, h.telefon AS hasta_telefon,
               p.doktor_id, d.tam_ad AS doktor, d.brans, p.tani, p.notlar, p.durum,
               p.baslangic, p.bitis, p.indirim_orani,
               COALESCE(t.kalem, 0) AS kalem_sayisi,
               COALESCE(t.yapilan_kalem, 0) AS yapilan_kalem,
               COALESCE(t.ara_toplam, 0) AS ara_toplam,
               ROUND(COALESCE(t.ara_toplam, 0) * (1 - p.indirim_orani / 100), 2) AS toplam,
               ROUND(COALESCE(t.yapilan_tutar, 0) * (1 - p.indirim_orani / 100), 2) AS yapilan,
               COALESCE(o.odenen, 0) AS odenen
          FROM tedavi_plani p
          JOIN hasta h    ON h.hasta_id = p.hasta_id
          JOIN v_doktor d ON d.doktor_id = p.doktor_id
          LEFT JOIN (SELECT plan_id,
                            COUNT(*) FILTER (WHERE durum <> 'IPTAL')       AS kalem,
                            COUNT(*) FILTER (WHERE durum = 'YAPILDI')      AS yapilan_kalem,
                            SUM(ucret) FILTER (WHERE durum <> 'IPTAL')     AS ara_toplam,
                            SUM(ucret) FILTER (WHERE durum = 'YAPILDI')    AS yapilan_tutar
                       FROM tedavi GROUP BY plan_id) t ON t.plan_id = p.plan_id
          LEFT JOIN (SELECT plan_id, SUM(tutar) AS odenen
                       FROM odeme GROUP BY plan_id) o ON o.plan_id = p.plan_id
       ) x;

-- Tedavi kalemi; hasta plandan, yapan hekim seanstan bulunur.
CREATE VIEW v_tedavi AS
SELECT t.tedavi_id, t.plan_id, p.hasta_id, p.tani, p.durum AS plan_durumu,
       p.doktor_id AS plan_doktor_id,
       t.islem_id, i.ad AS islem, i.dis_kurali, t.dis_no, t.ucret, t.durum,
       t.randevu_id, t.yapilma_tarihi, r.doktor_id AS yapan_doktor_id, d.tam_ad AS yapan_doktor
  FROM tedavi t
  JOIN tedavi_plani p ON p.plan_id = t.plan_id
  JOIN islem i        ON i.islem_id = t.islem_id
  LEFT JOIN randevu r  ON r.randevu_id = t.randevu_id
  LEFT JOIN v_doktor d ON d.doktor_id = r.doktor_id;

-- Dis semasi: hastanin her disinin son durumu ve bekleyen isi.
CREATE VIEW v_dis_durumu AS
SELECT p.hasta_id, t.dis_no,
       CASE
           WHEN bool_or(t.durum = 'YAPILDI' AND i.dis_kurali = 'EKSIK') THEN 'PROTEZ'
           WHEN bool_or(t.durum = 'YAPILDI' AND i.dis_kurali = 'CEKIM') THEN 'CEKILDI'
           WHEN bool_or(t.durum = 'YAPILDI')                            THEN 'TEDAVILI'
           ELSE 'SAGLAM'
       END AS durum,
       bool_or(t.durum = 'PLANLANDI') AS planli,
       string_agg(i.ad || CASE t.durum WHEN 'YAPILDI'
                                       THEN ' (' || to_char(t.yapilma_tarihi, 'DD.MM.YYYY') || ')'
                                       ELSE ' (planlı)' END,
                  ', ' ORDER BY t.yapilma_tarihi NULLS LAST, t.tedavi_id) AS aciklama
  FROM tedavi t
  JOIN tedavi_plani p ON p.plan_id = t.plan_id
  JOIN islem i        ON i.islem_id = t.islem_id
 WHERE t.dis_no IS NOT NULL AND t.durum <> 'IPTAL'
 GROUP BY p.hasta_id, t.dis_no;

CREATE VIEW v_hasta AS
SELECT h.hasta_id, h.tc_no, h.ad, h.soyad, h.dogum_tarihi,
       date_part('year', age(h.dogum_tarihi))::INTEGER AS yas,
       h.cinsiyet, h.telefon, h.eposta, h.adres, h.il_plaka, il.ad AS il,
       h.kan_grubu, h.tibbi_notlar, h.aktif, h.kayit_tarihi,
       COALESCE(b.borc, 0) AS borc
  FROM hasta h
  LEFT JOIN il ON il.plaka = h.il_plaka
  LEFT JOIN (SELECT hasta_id, SUM(borc) AS borc FROM v_plan GROUP BY hasta_id) b
         ON b.hasta_id = h.hasta_id;

-- Hekimin secilen gundeki bos saatleri (09:00-18:00, 15 dakikalik adimlar)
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

-- Yilin 12 ayi icin yapilan tedavilerin tutari ve tahsilat
CREATE FUNCTION fn_aylik_gelir(p_yil INTEGER)
RETURNS TABLE (ay INTEGER, yapilan NUMERIC, tahsilat NUMERIC)
LANGUAGE sql STABLE AS $$
    SELECT a,
           COALESCE((SELECT ROUND(SUM(t.ucret * (1 - p.indirim_orani / 100)), 2)
                       FROM tedavi t JOIN tedavi_plani p ON p.plan_id = t.plan_id
                      WHERE t.durum = 'YAPILDI'
                        AND t.yapilma_tarihi >= make_date(p_yil, a, 1)
                        AND t.yapilma_tarihi <  make_date(p_yil, a, 1) + INTERVAL '1 month'), 0),
           COALESCE((SELECT SUM(o.tutar) FROM odeme o
                      WHERE o.tarih >= make_date(p_yil, a, 1)
                        AND o.tarih <  make_date(p_yil, a, 1) + INTERVAL '1 month'), 0)
      FROM generate_series(1, 12) a
     ORDER BY a;
$$;

-- Hekim basina randevu, yapilan islem ve yapilan islemlerin tutari
CREATE FUNCTION fn_doktor_performansi(p_bas DATE, p_bit DATE)
RETURNS TABLE (doktor TEXT, brans VARCHAR, randevu BIGINT, tamamlanan BIGINT,
               gelmeyen BIGINT, islem BIGINT, yapilan NUMERIC)
LANGUAGE sql STABLE AS $$
    SELECT d.tam_ad, d.brans,
           COALESCE(r.randevu, 0), COALESCE(r.tamamlanan, 0), COALESCE(r.gelmeyen, 0),
           COALESCE(t.islem, 0), COALESCE(t.yapilan, 0)
      FROM v_doktor d
      LEFT JOIN (SELECT doktor_id, COUNT(*) AS randevu,
                        COUNT(*) FILTER (WHERE durum = 'TAMAMLANDI') AS tamamlanan,
                        COUNT(*) FILTER (WHERE durum = 'GELMEDI')    AS gelmeyen
                   FROM randevu
                  WHERE baslangic >= p_bas AND baslangic < p_bit + 1
                  GROUP BY doktor_id) r ON r.doktor_id = d.doktor_id
      LEFT JOIN (SELECT r.doktor_id, COUNT(*) AS islem,
                        ROUND(SUM(t.ucret * (1 - p.indirim_orani / 100)), 2) AS yapilan
                   FROM tedavi t
                   JOIN randevu r      ON r.randevu_id = t.randevu_id
                   JOIN tedavi_plani p ON p.plan_id = t.plan_id
                  WHERE t.durum = 'YAPILDI'
                    AND t.yapilma_tarihi >= p_bas AND t.yapilma_tarihi < p_bit + 1
                  GROUP BY r.doktor_id) t ON t.doktor_id = d.doktor_id
     WHERE d.aktif OR r.randevu IS NOT NULL
     ORDER BY 7 DESC, 1;
$$;
