-- =====================================================================
-- V4: STORED PROCEDURE'LER
-- Uygulamadaki butun ana yazma islemleri bu prosedurlerle yapilir.
-- =====================================================================

-- HASTA ----------------------------------------------------------------
CREATE PROCEDURE sp_hasta_ekle(
    p_tc TEXT, p_ad TEXT, p_soyad TEXT, p_dogum DATE, p_cinsiyet TEXT, p_telefon TEXT,
    p_eposta TEXT, p_adres TEXT, p_il INTEGER, p_kan TEXT, p_tibbi TEXT, p_alerjiler INTEGER[],
    INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO hasta (tc_no, ad, soyad, dogum_tarihi, cinsiyet, telefon, eposta, adres, il_plaka,
                       kan_grubu, tibbi_notlar)
    VALUES (p_tc, p_ad, p_soyad, p_dogum, p_cinsiyet, p_telefon, p_eposta, p_adres, p_il, p_kan, p_tibbi)
    RETURNING hasta_id INTO p_id;

    INSERT INTO hasta_alerji (hasta_id, alerji_id)
    SELECT DISTINCT p_id, a FROM unnest(p_alerjiler) a;
END;
$$;

CREATE PROCEDURE sp_hasta_guncelle(
    p_id INTEGER, p_tc TEXT, p_ad TEXT, p_soyad TEXT, p_dogum DATE, p_cinsiyet TEXT, p_telefon TEXT,
    p_eposta TEXT, p_adres TEXT, p_il INTEGER, p_kan TEXT, p_tibbi TEXT, p_alerjiler INTEGER[],
    p_aktif BOOLEAN)
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE hasta
       SET tc_no = p_tc, ad = p_ad, soyad = p_soyad, dogum_tarihi = p_dogum, cinsiyet = p_cinsiyet,
           telefon = p_telefon, eposta = p_eposta, adres = p_adres, il_plaka = p_il,
           kan_grubu = p_kan, tibbi_notlar = p_tibbi, aktif = p_aktif
     WHERE hasta_id = p_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Hasta bulunamadı.';
    END IF;

    DELETE FROM hasta_alerji
     WHERE hasta_id = p_id AND alerji_id <> ALL (COALESCE(p_alerjiler, '{}'));
    INSERT INTO hasta_alerji (hasta_id, alerji_id)
    SELECT p_id, a FROM unnest(p_alerjiler) a
    ON CONFLICT DO NOTHING;
END;
$$;

-- Randevu veya plan gecmisi olan hasta silinmez, arsivlenir (tibbi ve mali kayit korunur).
CREATE PROCEDURE sp_hasta_sil(p_id INTEGER, INOUT p_sonuc TEXT)
LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM randevu
                WHERE hasta_id = p_id AND durum = 'PLANLANDI' AND baslangic > LOCALTIMESTAMP) THEN
        RAISE EXCEPTION 'Hastanın ileri tarihli randevusu var. Önce randevuyu iptal edin.';
    END IF;
    IF EXISTS (SELECT 1 FROM randevu WHERE hasta_id = p_id)
       OR EXISTS (SELECT 1 FROM tedavi_plani WHERE hasta_id = p_id) THEN
        UPDATE hasta SET aktif = FALSE WHERE hasta_id = p_id;
        p_sonuc := 'ARSIVLENDI';
    ELSE
        DELETE FROM hasta WHERE hasta_id = p_id;
        p_sonuc := 'SILINDI';
    END IF;
END;
$$;

-- KULLANICI (yonetici ve sekreter hesaplari) ---------------------------
CREATE PROCEDURE sp_kullanici_ekle(
    p_kullanici_adi TEXT, p_sifre_hash TEXT, p_ad TEXT, p_soyad TEXT, p_eposta TEXT, p_rol TEXT,
    INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    IF p_rol NOT IN ('ADMIN', 'SEKRETER') THEN
        RAISE EXCEPTION 'Hekim hesapları Hekimler sayfasından açılır.';
    END IF;
    INSERT INTO kullanici (kullanici_adi, sifre_hash, ad, soyad, eposta, rol_id)
    VALUES (p_kullanici_adi, p_sifre_hash, p_ad, p_soyad, p_eposta,
            (SELECT rol_id FROM rol WHERE kod = p_rol))
    RETURNING kullanici_id INTO p_id;
END;
$$;

-- p_sifre_hash NULL gelirse sifre degismez.
CREATE PROCEDURE sp_kullanici_guncelle(
    p_id INTEGER, p_kullanici_adi TEXT, p_sifre_hash TEXT, p_ad TEXT, p_soyad TEXT, p_eposta TEXT,
    p_rol TEXT, p_aktif BOOLEAN)
LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM doktor WHERE kullanici_id = p_id) OR p_rol NOT IN ('ADMIN', 'SEKRETER') THEN
        RAISE EXCEPTION 'Hekim hesapları Hekimler sayfasından düzenlenir.';
    END IF;
    IF p_id = fn_aktif_kullanici() AND (NOT p_aktif OR p_rol <> 'ADMIN') THEN
        RAISE EXCEPTION 'Kendi yönetici yetkinizi kaldıramaz veya hesabınızı kapatamazsınız.';
    END IF;
    UPDATE kullanici
       SET kullanici_adi = p_kullanici_adi, sifre_hash = COALESCE(p_sifre_hash, sifre_hash),
           ad = p_ad, soyad = p_soyad, eposta = p_eposta, aktif = p_aktif,
           rol_id = (SELECT rol_id FROM rol WHERE kod = p_rol)
     WHERE kullanici_id = p_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Kullanıcı bulunamadı.';
    END IF;
END;
$$;

CREATE PROCEDURE sp_kullanici_sil(p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    IF p_id = fn_aktif_kullanici() THEN
        RAISE EXCEPTION 'Kendi hesabınızı silemezsiniz.';
    END IF;
    IF EXISTS (SELECT 1 FROM doktor WHERE kullanici_id = p_id) THEN
        RAISE EXCEPTION 'Hekim hesapları Hekimler sayfasından silinir.';
    END IF;
    DELETE FROM kullanici WHERE kullanici_id = p_id;
END;
$$;

CREATE PROCEDURE sp_sifre_degistir(p_id INTEGER, p_sifre_hash TEXT)
LANGUAGE sql AS $$
    UPDATE kullanici SET sifre_hash = p_sifre_hash WHERE kullanici_id = p_id;
$$;

-- HEKIM (kullanici + doktor tablolarina birlikte yazar) ----------------
CREATE PROCEDURE sp_doktor_ekle(
    p_kullanici_adi TEXT, p_sifre_hash TEXT, p_ad TEXT, p_soyad TEXT, p_eposta TEXT,
    p_brans_id INTEGER, p_unvan TEXT, p_telefon TEXT, p_oda TEXT, INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
DECLARE
    v_kullanici_id INTEGER;
BEGIN
    INSERT INTO kullanici (kullanici_adi, sifre_hash, ad, soyad, eposta, rol_id)
    VALUES (p_kullanici_adi, p_sifre_hash, p_ad, p_soyad, p_eposta,
            (SELECT rol_id FROM rol WHERE kod = 'DOKTOR'))
    RETURNING kullanici_id INTO v_kullanici_id;

    INSERT INTO doktor (kullanici_id, brans_id, unvan, telefon, oda)
    VALUES (v_kullanici_id, p_brans_id, p_unvan, p_telefon, p_oda)
    RETURNING doktor_id INTO p_id;
END;
$$;

CREATE PROCEDURE sp_doktor_guncelle(
    p_id INTEGER, p_kullanici_adi TEXT, p_sifre_hash TEXT, p_ad TEXT, p_soyad TEXT, p_eposta TEXT,
    p_brans_id INTEGER, p_unvan TEXT, p_telefon TEXT, p_oda TEXT, p_aktif BOOLEAN)
LANGUAGE plpgsql AS $$
DECLARE
    v_kullanici_id INTEGER;
BEGIN
    UPDATE doktor SET brans_id = p_brans_id, unvan = p_unvan, telefon = p_telefon, oda = p_oda
     WHERE doktor_id = p_id
    RETURNING kullanici_id INTO v_kullanici_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Hekim bulunamadı.';
    END IF;
    UPDATE kullanici
       SET kullanici_adi = p_kullanici_adi, sifre_hash = COALESCE(p_sifre_hash, sifre_hash),
           ad = p_ad, soyad = p_soyad, eposta = p_eposta, aktif = p_aktif
     WHERE kullanici_id = v_kullanici_id;
END;
$$;

CREATE PROCEDURE sp_doktor_sil(p_id INTEGER, INOUT p_sonuc TEXT)
LANGUAGE plpgsql AS $$
DECLARE
    v_kullanici_id INTEGER;
BEGIN
    SELECT kullanici_id INTO v_kullanici_id FROM doktor WHERE doktor_id = p_id;
    IF EXISTS (SELECT 1 FROM randevu
                WHERE doktor_id = p_id AND durum = 'PLANLANDI' AND baslangic > LOCALTIMESTAMP) THEN
        RAISE EXCEPTION 'Hekimin ileri tarihli randevuları var. Önce bunları iptal edin veya başka hekime aktarın.';
    END IF;
    IF EXISTS (SELECT 1 FROM randevu WHERE doktor_id = p_id)
       OR EXISTS (SELECT 1 FROM tedavi_plani WHERE doktor_id = p_id) THEN
        UPDATE kullanici SET aktif = FALSE WHERE kullanici_id = v_kullanici_id;
        p_sonuc := 'ARSIVLENDI';
    ELSE
        DELETE FROM kullanici WHERE kullanici_id = v_kullanici_id;  -- doktor satiri CASCADE ile silinir
        p_sonuc := 'SILINDI';
    END IF;
END;
$$;

-- TEDAVI TURU (fiyat listesi) -----------------------------------------
CREATE PROCEDURE sp_islem_ekle(p_ad TEXT, p_brans_id INTEGER, p_ucret NUMERIC, p_sure_dk INTEGER,
                               p_dis_kurali TEXT, p_aciklama TEXT, INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO islem (ad, brans_id, ucret, sure_dk, dis_kurali, aciklama)
    VALUES (p_ad, p_brans_id, p_ucret, p_sure_dk, p_dis_kurali, p_aciklama)
    RETURNING islem_id INTO p_id;
END;
$$;

-- Planlarda kullanilmis bir islemin dis kurali degistirilemez: eski kalemler gecersiz kalirdi.
CREATE PROCEDURE sp_islem_guncelle(p_id INTEGER, p_ad TEXT, p_brans_id INTEGER, p_ucret NUMERIC,
                                   p_sure_dk INTEGER, p_dis_kurali TEXT, p_aciklama TEXT, p_aktif BOOLEAN)
LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM tedavi WHERE islem_id = p_id)
       AND p_dis_kurali IS DISTINCT FROM (SELECT dis_kurali FROM islem WHERE islem_id = p_id) THEN
        RAISE EXCEPTION 'Bu işlem planlarda kullanıldığı için diş kuralı değiştirilemez.';
    END IF;
    UPDATE islem
       SET ad = p_ad, brans_id = p_brans_id, ucret = p_ucret, sure_dk = p_sure_dk,
           dis_kurali = p_dis_kurali, aciklama = p_aciklama, aktif = p_aktif
     WHERE islem_id = p_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'İşlem bulunamadı.';
    END IF;
END;
$$;

CREATE PROCEDURE sp_islem_sil(p_id INTEGER, INOUT p_sonuc TEXT)
LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM tedavi WHERE islem_id = p_id) THEN
        UPDATE islem SET aktif = FALSE WHERE islem_id = p_id;
        p_sonuc := 'ARSIVLENDI';
    ELSE
        DELETE FROM islem WHERE islem_id = p_id;
        p_sonuc := 'SILINDI';
    END IF;
END;
$$;

-- RANDEVU --------------------------------------------------------------
CREATE PROCEDURE sp_randevu_ekle(
    p_hasta_id INTEGER, p_doktor_id INTEGER, p_baslangic TIMESTAMP, p_sure_dk INTEGER, p_sikayet TEXT,
    INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO randevu (hasta_id, doktor_id, baslangic, sure_dk, sikayet, olusturan_id)
    VALUES (p_hasta_id, p_doktor_id, p_baslangic, p_sure_dk, p_sikayet, fn_aktif_kullanici())
    RETURNING randevu_id INTO p_id;
END;
$$;

CREATE PROCEDURE sp_randevu_guncelle(
    p_id INTEGER, p_hasta_id INTEGER, p_doktor_id INTEGER, p_baslangic TIMESTAMP, p_sure_dk INTEGER,
    p_sikayet TEXT)
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE randevu
       SET hasta_id = p_hasta_id, doktor_id = p_doktor_id, baslangic = p_baslangic,
           sure_dk = p_sure_dk, sikayet = p_sikayet
     WHERE randevu_id = p_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Randevu bulunamadı.';
    END IF;
END;
$$;

CREATE PROCEDURE sp_randevu_durum(p_id INTEGER, p_durum TEXT)
LANGUAGE plpgsql AS $$
BEGIN
    IF p_durum NOT IN ('PLANLANDI', 'IPTAL', 'GELMEDI') THEN
        RAISE EXCEPTION 'Randevu, hekim seansı kapatınca tamamlanır.';
    END IF;
    UPDATE randevu SET durum = p_durum WHERE randevu_id = p_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Randevu bulunamadı.';
    END IF;
END;
$$;

CREATE PROCEDURE sp_randevu_sil(p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM tedavi WHERE randevu_id = p_id)
       OR EXISTS (SELECT 1 FROM recete WHERE randevu_id = p_id)
       OR EXISTS (SELECT 1 FROM randevu WHERE randevu_id = p_id AND durum = 'TAMAMLANDI') THEN
        RAISE EXCEPTION 'Seans kaydı olan randevu silinemez.';
    END IF;
    DELETE FROM randevu WHERE randevu_id = p_id;
END;
$$;

-- SEANS: hekimin randevu sirasindaki kaydi -----------------------------
CREATE PROCEDURE sp_seans_notu(p_randevu_id INTEGER, p_notlar TEXT)
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE randevu SET notlar = p_notlar
     WHERE randevu_id = p_randevu_id AND durum IN ('PLANLANDI', 'TAMAMLANDI');
    IF NOT FOUND THEN
        RAISE EXCEPTION 'İptal edilmiş veya gelinmemiş randevuya not yazılamaz.';
    END IF;
END;
$$;

CREATE PROCEDURE sp_seans_kapat(p_randevu_id INTEGER, p_notlar TEXT)
LANGUAGE plpgsql AS $$
DECLARE
    v_randevu randevu%ROWTYPE;
BEGIN
    SELECT * INTO v_randevu FROM randevu WHERE randevu_id = p_randevu_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Randevu bulunamadı.';
    END IF;
    IF v_randevu.durum <> 'PLANLANDI' THEN
        RAISE EXCEPTION 'Yalnızca açık seans kapatılabilir.';
    END IF;
    IF v_randevu.baslangic::DATE > CURRENT_DATE THEN
        RAISE EXCEPTION 'Günü gelmemiş randevu kapatılamaz.';
    END IF;
    UPDATE randevu SET durum = 'TAMAMLANDI', notlar = COALESCE(p_notlar, notlar)
     WHERE randevu_id = p_randevu_id;
END;
$$;

CREATE PROCEDURE sp_recete_ekle(p_randevu_id INTEGER, p_ilac_id INTEGER, p_doz TEXT, p_kullanim TEXT, p_gun INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM randevu WHERE randevu_id = p_randevu_id AND durum IN ('PLANLANDI', 'TAMAMLANDI')) THEN
        RAISE EXCEPTION 'İptal edilmiş veya gelinmemiş randevuya reçete yazılamaz.';
    END IF;
    INSERT INTO recete (randevu_id, ilac_id, doz, kullanim, gun)
    VALUES (p_randevu_id, p_ilac_id, p_doz, p_kullanim, p_gun)
    ON CONFLICT (randevu_id, ilac_id)
    DO UPDATE SET doz = EXCLUDED.doz, kullanim = EXCLUDED.kullanim, gun = EXCLUDED.gun;
END;
$$;

CREATE PROCEDURE sp_recete_sil(p_randevu_id INTEGER, p_ilac_id INTEGER)
LANGUAGE sql AS $$
    DELETE FROM recete WHERE randevu_id = p_randevu_id AND ilac_id = p_ilac_id;
$$;

-- TEDAVI PLANI ---------------------------------------------------------
-- Plan onay bekleyerek acilir. Kalemler eklendikten sonra hasta kendi hesabindan
-- (sp_hasta_plan_onayla) veya klinikte sozlu olarak (sp_plan_onayla) onaylar.
CREATE PROCEDURE sp_plan_ekle(p_hasta_id INTEGER, p_doktor_id INTEGER, p_tani TEXT, p_notlar TEXT,
                              INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM hasta WHERE hasta_id = p_hasta_id AND aktif) THEN
        RAISE EXCEPTION 'Arşivdeki hastaya plan açılamaz.';
    END IF;
    INSERT INTO tedavi_plani (hasta_id, doktor_id, tani, notlar)
    VALUES (p_hasta_id, p_doktor_id, p_tani, p_notlar)
    RETURNING plan_id INTO p_id;
END;
$$;

CREATE PROCEDURE sp_plan_guncelle(p_id INTEGER, p_tani TEXT, p_notlar TEXT)
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE tedavi_plani SET tani = p_tani, notlar = p_notlar WHERE plan_id = p_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Plan bulunamadı.';
    END IF;
END;
$$;

-- Hasta plani ve tutarini klinikte kabul etti
CREATE PROCEDURE sp_plan_onayla(p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE tedavi_plani SET durum = 'ONAYLANDI' WHERE plan_id = p_id AND durum = 'TEKLIF';
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Yalnızca onay bekleyen plan onaylanabilir.';
    END IF;
END;
$$;

-- Plani kapatir: bekleyen isler iptal edilir. Hic is yapilmadiysa plan iptal,
-- yapildiysa tamamlanmis sayilir (trg_tedavi_sonrasi).
CREATE PROCEDURE sp_plan_kapat(p_id INTEGER, INOUT p_sonuc TEXT)
LANGUAGE plpgsql AS $$
DECLARE
    v_durum VARCHAR;
BEGIN
    SELECT durum INTO v_durum FROM tedavi_plani WHERE plan_id = p_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Plan bulunamadı.';
    END IF;
    IF v_durum NOT IN ('TEKLIF', 'ONAYLANDI') THEN
        RAISE EXCEPTION 'Plan zaten kapalı.';
    END IF;
    UPDATE tedavi SET durum = 'IPTAL' WHERE plan_id = p_id AND durum = 'PLANLANDI';
    IF EXISTS (SELECT 1 FROM tedavi WHERE plan_id = p_id AND durum = 'YAPILDI') THEN
        p_sonuc := 'TAMAMLANDI';
    ELSE
        UPDATE tedavi_plani SET durum = 'IPTAL' WHERE plan_id = p_id;
        p_sonuc := 'IPTAL';
    END IF;
END;
$$;

-- Yalnizca onay bekleyen plan silinir; digerleri kapatilir.
CREATE PROCEDURE sp_plan_sil(p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM tedavi_plani WHERE plan_id = p_id AND durum = 'TEKLIF') THEN
        RAISE EXCEPTION 'Yalnızca onay bekleyen plan silinebilir. Onaylanmış planı kapatın.';
    END IF;
    DELETE FROM tedavi_plani WHERE plan_id = p_id;     -- kalemler CASCADE ile silinir
END;
$$;

CREATE PROCEDURE sp_plan_indirim(p_id INTEGER, p_oran NUMERIC)
LANGUAGE plpgsql AS $$
BEGIN
    IF p_oran IS NULL OR p_oran NOT BETWEEN 0 AND 100 THEN
        RAISE EXCEPTION 'İndirim oranı 0 ile 100 arasında olmalı.';
    END IF;
    UPDATE tedavi_plani SET indirim_orani = p_oran WHERE plan_id = p_id AND durum <> 'IPTAL';
    IF NOT FOUND THEN
        RAISE EXCEPTION 'İptal edilmiş plana indirim uygulanamaz.';
    END IF;
END;
$$;

-- TEDAVI KALEMI --------------------------------------------------------
-- p_ucret NULL ise liste fiyati yazilir (trg_tedavi_kontrol). Dis kurali da orada denetlenir.
CREATE PROCEDURE sp_tedavi_ekle(p_plan_id INTEGER, p_islem_id INTEGER, p_dis_no INTEGER, p_ucret NUMERIC,
                                INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO tedavi (plan_id, islem_id, dis_no, ucret)
    VALUES (p_plan_id, p_islem_id, p_dis_no, p_ucret)
    RETURNING tedavi_id INTO p_id;
END;
$$;

-- Onay bekleyen plandan kalem silinir; onaylanmis planda kalem iptal edilir (iz kalir).
CREATE PROCEDURE sp_tedavi_cikar(p_id INTEGER)
LANGUAGE plpgsql AS $$
DECLARE
    v_plan_durumu VARCHAR;
    v_durum       VARCHAR;
BEGIN
    SELECT p.durum, t.durum INTO v_plan_durumu, v_durum
      FROM tedavi t JOIN tedavi_plani p ON p.plan_id = t.plan_id
     WHERE t.tedavi_id = p_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Tedavi kalemi bulunamadı.';
    END IF;
    IF v_durum <> 'PLANLANDI' THEN
        RAISE EXCEPTION 'Yalnızca yapılmamış iş plandan çıkarılabilir.';
    END IF;
    IF v_plan_durumu = 'TEKLIF' THEN
        DELETE FROM tedavi WHERE tedavi_id = p_id;
    ELSE
        UPDATE tedavi SET durum = 'IPTAL' WHERE tedavi_id = p_id;
    END IF;
END;
$$;

-- Bekleyen bir isi bu seansta yapildi olarak isaretler.
CREATE PROCEDURE sp_tedavi_yap(p_id INTEGER, p_randevu_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE tedavi SET durum = 'YAPILDI', randevu_id = p_randevu_id
     WHERE tedavi_id = p_id AND durum = 'PLANLANDI';
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Bu iş yapılmayı beklemiyor.';
    END IF;
END;
$$;

CREATE PROCEDURE sp_tedavi_geri_al(p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE tedavi SET durum = 'PLANLANDI' WHERE tedavi_id = p_id AND durum = 'YAPILDI';
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Bu iş yapılmış görünmüyor.';
    END IF;
END;
$$;

-- Seansta plana yeni is ekleyip ayni anda yapildi isaretler (tek transaction).
CREATE PROCEDURE sp_seans_islem(p_randevu_id INTEGER, p_plan_id INTEGER, p_islem_id INTEGER,
                                p_dis_no INTEGER, INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    CALL sp_tedavi_ekle(p_plan_id, p_islem_id, p_dis_no, NULL, p_id);
    CALL sp_tedavi_yap(p_id, p_randevu_id);
END;
$$;

-- ODEME ----------------------------------------------------------------
CREATE PROCEDURE sp_odeme_al(p_plan_id INTEGER, p_tutar NUMERIC, p_yontem TEXT, p_aciklama TEXT, INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO odeme (plan_id, tutar, yontem, aciklama, kullanici_id)
    VALUES (p_plan_id, p_tutar, p_yontem, p_aciklama, fn_aktif_kullanici())
    RETURNING odeme_id INTO p_id;
END;
$$;

CREATE PROCEDURE sp_odeme_iptal(p_odeme_id INTEGER)
LANGUAGE sql AS $$
    DELETE FROM odeme WHERE odeme_id = p_odeme_id;
$$;
