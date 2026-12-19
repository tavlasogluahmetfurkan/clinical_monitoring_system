-- =====================================================================
-- V4: STORED PROCEDURE'LER
-- Uygulamadaki butun ana yazma islemleri bu prosedurlerle yapilir.
-- =====================================================================

-- HASTA ----------------------------------------------------------------
CREATE PROCEDURE sp_hasta_ekle(
    p_tc TEXT, p_ad TEXT, p_soyad TEXT, p_dogum DATE, p_cinsiyet TEXT, p_telefon TEXT,
    p_eposta TEXT, p_adres TEXT, p_il INTEGER, p_kan TEXT, p_alerjiler INTEGER[],
    INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO hasta (tc_no, ad, soyad, dogum_tarihi, cinsiyet, telefon, eposta, adres, il_plaka, kan_grubu)
    VALUES (p_tc, p_ad, p_soyad, p_dogum, p_cinsiyet, p_telefon, p_eposta, p_adres, p_il, p_kan)
    RETURNING hasta_id INTO p_id;

    INSERT INTO hasta_alerji (hasta_id, alerji_id)
    SELECT DISTINCT p_id, a FROM unnest(p_alerjiler) a;
END;
$$;

CREATE PROCEDURE sp_hasta_guncelle(
    p_id INTEGER, p_tc TEXT, p_ad TEXT, p_soyad TEXT, p_dogum DATE, p_cinsiyet TEXT, p_telefon TEXT,
    p_eposta TEXT, p_adres TEXT, p_il INTEGER, p_kan TEXT, p_alerjiler INTEGER[], p_aktif BOOLEAN)
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE hasta
       SET tc_no = p_tc, ad = p_ad, soyad = p_soyad, dogum_tarihi = p_dogum, cinsiyet = p_cinsiyet,
           telefon = p_telefon, eposta = p_eposta, adres = p_adres, il_plaka = p_il,
           kan_grubu = p_kan, aktif = p_aktif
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

-- Randevu gecmisi olan hasta silinmez, arsivlenir (tibbi ve mali kayit korunur).
CREATE PROCEDURE sp_hasta_sil(p_id INTEGER, INOUT p_sonuc TEXT)
LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM randevu
                WHERE hasta_id = p_id AND durum = 'PLANLANDI' AND baslangic > LOCALTIMESTAMP) THEN
        RAISE EXCEPTION 'Hastanın ileri tarihli randevusu var. Önce randevuyu iptal edin.';
    END IF;
    IF EXISTS (SELECT 1 FROM randevu WHERE hasta_id = p_id) THEN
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
        RAISE EXCEPTION 'Doktor hesapları Doktorlar sayfasından açılır.';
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
        RAISE EXCEPTION 'Doktor hesapları Doktorlar sayfasından düzenlenir.';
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
        RAISE EXCEPTION 'Doktor hesapları Doktorlar sayfasından silinir.';
    END IF;
    DELETE FROM kullanici WHERE kullanici_id = p_id;
END;
$$;

CREATE PROCEDURE sp_sifre_degistir(p_id INTEGER, p_sifre_hash TEXT)
LANGUAGE sql AS $$
    UPDATE kullanici SET sifre_hash = p_sifre_hash WHERE kullanici_id = p_id;
$$;

-- DOKTOR (kullanici + doktor tablolarina birlikte yazar) ---------------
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
        RAISE EXCEPTION 'Doktor bulunamadı.';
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
        RAISE EXCEPTION 'Doktorun ileri tarihli randevuları var. Önce bunları iptal edin veya başka doktora aktarın.';
    END IF;
    IF EXISTS (SELECT 1 FROM randevu WHERE doktor_id = p_id) THEN
        UPDATE kullanici SET aktif = FALSE WHERE kullanici_id = v_kullanici_id;
        p_sonuc := 'ARSIVLENDI';
    ELSE
        DELETE FROM kullanici WHERE kullanici_id = v_kullanici_id;  -- doktor satiri CASCADE ile silinir
        p_sonuc := 'SILINDI';
    END IF;
END;
$$;

-- ISLEM (fiyat listesi) ------------------------------------------------
CREATE PROCEDURE sp_islem_ekle(p_ad TEXT, p_brans_id INTEGER, p_ucret NUMERIC, INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO islem (ad, brans_id, ucret) VALUES (p_ad, p_brans_id, p_ucret)
    RETURNING islem_id INTO p_id;
END;
$$;

CREATE PROCEDURE sp_islem_guncelle(p_id INTEGER, p_ad TEXT, p_brans_id INTEGER, p_ucret NUMERIC, p_aktif BOOLEAN)
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE islem SET ad = p_ad, brans_id = p_brans_id, ucret = p_ucret, aktif = p_aktif
     WHERE islem_id = p_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'İşlem bulunamadı.';
    END IF;
END;
$$;

CREATE PROCEDURE sp_islem_sil(p_id INTEGER, INOUT p_sonuc TEXT)
LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM tedavi_islem WHERE islem_id = p_id) THEN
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
        RAISE EXCEPTION 'Randevu yalnızca tedavi kaydedilerek tamamlanır.';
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
    IF EXISTS (SELECT 1 FROM tedavi WHERE randevu_id = p_id) THEN
        RAISE EXCEPTION 'Tedavi kaydı olan randevu silinemez.';
    END IF;
    DELETE FROM randevu WHERE randevu_id = p_id;
END;
$$;

-- TEDAVI ---------------------------------------------------------------
CREATE PROCEDURE sp_tedavi_kaydet(p_randevu_id INTEGER, p_tani TEXT, p_notlar TEXT, INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
DECLARE
    v_randevu randevu%ROWTYPE;
BEGIN
    SELECT * INTO v_randevu FROM randevu WHERE randevu_id = p_randevu_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Randevu bulunamadı.';
    END IF;
    IF v_randevu.durum <> 'PLANLANDI' THEN
        RAISE EXCEPTION 'Yalnızca planlanmış randevu için tedavi kaydedilebilir.';
    END IF;
    IF v_randevu.baslangic::DATE > CURRENT_DATE THEN
        RAISE EXCEPTION 'Günü gelmemiş randevu için tedavi kaydedilemez.';
    END IF;
    INSERT INTO tedavi (randevu_id, tani, notlar) VALUES (p_randevu_id, p_tani, p_notlar)
    RETURNING tedavi_id INTO p_id;     -- fatura: trg_tedavi_sonrasi
END;
$$;

CREATE PROCEDURE sp_tedavi_guncelle(p_id INTEGER, p_tani TEXT, p_notlar TEXT)
LANGUAGE sql AS $$
    UPDATE tedavi SET tani = p_tani, notlar = p_notlar WHERE tedavi_id = p_id;
$$;

-- Ayni islem tekrar eklenirse adet artar, ilk fiyat korunur.
CREATE PROCEDURE sp_tedavi_islem_ekle(p_tedavi_id INTEGER, p_islem_id INTEGER, p_adet INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM islem WHERE islem_id = p_islem_id AND aktif) THEN
        RAISE EXCEPTION 'Bu işlem artık fiyat listesinde değil.';
    END IF;
    INSERT INTO tedavi_islem (tedavi_id, islem_id, adet) VALUES (p_tedavi_id, p_islem_id, p_adet)
    ON CONFLICT (tedavi_id, islem_id) DO UPDATE SET adet = tedavi_islem.adet + EXCLUDED.adet;
END;
$$;

CREATE PROCEDURE sp_tedavi_islem_sil(p_tedavi_id INTEGER, p_islem_id INTEGER)
LANGUAGE sql AS $$
    DELETE FROM tedavi_islem WHERE tedavi_id = p_tedavi_id AND islem_id = p_islem_id;
$$;

CREATE PROCEDURE sp_recete_ekle(p_tedavi_id INTEGER, p_ilac_id INTEGER, p_doz TEXT, p_kullanim TEXT, p_gun INTEGER)
LANGUAGE sql AS $$
    INSERT INTO recete (tedavi_id, ilac_id, doz, kullanim, gun)
    VALUES (p_tedavi_id, p_ilac_id, p_doz, p_kullanim, p_gun)
    ON CONFLICT (tedavi_id, ilac_id)
    DO UPDATE SET doz = EXCLUDED.doz, kullanim = EXCLUDED.kullanim, gun = EXCLUDED.gun;
$$;

CREATE PROCEDURE sp_recete_sil(p_tedavi_id INTEGER, p_ilac_id INTEGER)
LANGUAGE sql AS $$
    DELETE FROM recete WHERE tedavi_id = p_tedavi_id AND ilac_id = p_ilac_id;
$$;

-- FATURA VE ODEME ------------------------------------------------------
CREATE PROCEDURE sp_fatura_indirim(p_fatura_id INTEGER, p_oran NUMERIC)
LANGUAGE plpgsql AS $$
BEGIN
    IF p_oran IS NULL OR p_oran NOT BETWEEN 0 AND 100 THEN
        RAISE EXCEPTION 'İndirim oranı 0 ile 100 arasında olmalı.';
    END IF;
    UPDATE fatura SET indirim_orani = p_oran WHERE fatura_id = p_fatura_id;
END;
$$;

CREATE PROCEDURE sp_odeme_al(p_fatura_id INTEGER, p_tutar NUMERIC, p_yontem TEXT, p_aciklama TEXT, INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO odeme (fatura_id, tutar, yontem, aciklama, kullanici_id)
    VALUES (p_fatura_id, p_tutar, p_yontem, p_aciklama, fn_aktif_kullanici())
    RETURNING odeme_id INTO p_id;
END;
$$;

CREATE PROCEDURE sp_odeme_iptal(p_odeme_id INTEGER)
LANGUAGE sql AS $$
    DELETE FROM odeme WHERE odeme_id = p_odeme_id;
$$;
