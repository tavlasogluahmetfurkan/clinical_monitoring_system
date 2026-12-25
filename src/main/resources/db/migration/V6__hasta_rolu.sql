-- =====================================================================
-- V6: HASTA ROLU
--   Hasta kendi hesabiyla girer; yalnizca kendi randevu, tedavi plani,
--   dis semasi ve odemelerini gorur, kendine randevu alir ve iptal eder,
--   hekimin onerdigi tedavi planini onaylar veya reddeder.
--   Hangi hastanin verisinin donecegine Java degil veritabani karar verir:
--   v_benim_* gorunumleri satirlari fn_aktif_hasta() ile suzer.
--   Oturum bilgisi verilmezse bu gorunumler bos doner.
-- =====================================================================

INSERT INTO rol VALUES (4, 'HASTA', 'Hasta');

-- Hasta ile hesabi arasinda istege bagli bire bir iliski (doktor tablosundaki gibi).
ALTER TABLE hasta ADD COLUMN kullanici_id INTEGER
    CONSTRAINT uq_hasta_kullanici UNIQUE REFERENCES kullanici ON DELETE SET NULL;

-- Hastanin adi, soyadi ve e-postasi hasta tablosundadir; hesabinda tekrar
-- edilmez (3NF). Personel hesaplarinda ad ve soyad zorunludur.
ALTER TABLE kullanici ALTER COLUMN ad DROP NOT NULL, ALTER COLUMN soyad DROP NOT NULL;
ALTER TABLE kullanici ADD CONSTRAINT ck_kullanici_ad CHECK (
    (rol_id = 4 AND ad IS NULL AND soyad IS NULL AND eposta IS NULL)
    OR (rol_id <> 4 AND ad IS NOT NULL AND soyad IS NOT NULL));

-- FONKSIYON VE GORUNUMLER ---------------------------------------------

-- Oturumu acik hastanin numarasi; hasta degilse veya oturum bilgisi yoksa NULL.
CREATE FUNCTION fn_aktif_hasta() RETURNS INTEGER
LANGUAGE sql STABLE AS $$
    SELECT hasta_id FROM hasta WHERE kullanici_id = fn_aktif_kullanici();
$$;

CREATE VIEW v_benim_randevularim AS
SELECT * FROM v_randevu WHERE hasta_id = fn_aktif_hasta();

CREATE VIEW v_benim_planlarim AS
SELECT * FROM v_plan WHERE hasta_id = fn_aktif_hasta();

CREATE VIEW v_benim_tedavilerim AS
SELECT * FROM v_tedavi WHERE hasta_id = fn_aktif_hasta();

CREATE VIEW v_benim_dislerim AS
SELECT * FROM v_dis_durumu WHERE hasta_id = fn_aktif_hasta();

-- TRIGGER: hasta hesabi ile rol her zaman tutarli -------------------------
-- Hastaya yalnizca HASTA rolundeki hesap baglanir; hastaya bagli bir hesabin
-- rolu de degistirilemez (hasta hesabi yoneticiye cevrilemez).
CREATE FUNCTION trf_hasta_hesap_rol() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_TABLE_NAME = 'hasta' THEN
        IF NEW.kullanici_id IS NOT NULL AND NOT EXISTS (
               SELECT 1 FROM kullanici k JOIN rol r ON r.rol_id = k.rol_id
                WHERE k.kullanici_id = NEW.kullanici_id AND r.kod = 'HASTA') THEN
            RAISE EXCEPTION 'Hastaya yalnızca hasta rolündeki bir hesap bağlanabilir.';
        END IF;
    ELSIF EXISTS (SELECT 1 FROM hasta WHERE kullanici_id = NEW.kullanici_id)
          AND NEW.rol_id IS DISTINCT FROM (SELECT rol_id FROM rol WHERE kod = 'HASTA') THEN
        RAISE EXCEPTION 'Hasta hesabının rolü değiştirilemez.';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_hasta_hesap_rol
    BEFORE INSERT OR UPDATE OF kullanici_id ON hasta
    FOR EACH ROW EXECUTE FUNCTION trf_hasta_hesap_rol();
CREATE TRIGGER trg_kullanici_hasta_rol
    BEFORE UPDATE OF rol_id ON kullanici
    FOR EACH ROW EXECUTE FUNCTION trf_hasta_hesap_rol();

-- STORED PROCEDURE'LER ----------------------------------------------------

-- Personel, kayitli bir hasta icin giris hesabi acar.
CREATE PROCEDURE sp_hasta_hesap_ac(p_hasta_id INTEGER, p_kullanici_adi TEXT, p_sifre_hash TEXT,
                                   INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
DECLARE
    v_hasta hasta%ROWTYPE;
BEGIN
    SELECT * INTO v_hasta FROM hasta WHERE hasta_id = p_hasta_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Hasta bulunamadı.';
    END IF;
    IF NOT v_hasta.aktif THEN
        RAISE EXCEPTION 'Arşivdeki hasta için hesap açılamaz.';
    END IF;
    IF v_hasta.kullanici_id IS NOT NULL THEN
        RAISE EXCEPTION 'Bu hastanın zaten bir hesabı var.';
    END IF;
    INSERT INTO kullanici (kullanici_adi, sifre_hash, rol_id)
    VALUES (p_kullanici_adi, p_sifre_hash, (SELECT rol_id FROM rol WHERE kod = 'HASTA'))
    RETURNING kullanici_id INTO p_id;
    UPDATE hasta SET kullanici_id = p_id WHERE hasta_id = p_hasta_id;
END;
$$;

-- Hasta, klinikte kayitli T.C. kimlik no ve dogum tarihiyle kendi hesabini olusturur.
CREATE PROCEDURE sp_hasta_kayit_ol(p_tc TEXT, p_dogum DATE, p_kullanici_adi TEXT, p_sifre_hash TEXT,
                                   INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
DECLARE
    v_hasta hasta%ROWTYPE;
BEGIN
    SELECT * INTO v_hasta FROM hasta WHERE tc_no = p_tc AND dogum_tarihi = p_dogum AND aktif;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Bu T.C. kimlik no ve doğum tarihiyle kayıtlı hasta bulunamadı. İlk kaydınızı klinikte yaptırın.';
    END IF;
    IF v_hasta.kullanici_id IS NOT NULL THEN
        RAISE EXCEPTION 'Bu hasta için zaten bir hesap var. Şifrenizi unuttuysanız kliniğe başvurun.';
    END IF;
    CALL sp_hasta_hesap_ac(v_hasta.hasta_id, p_kullanici_adi, p_sifre_hash, p_id);
END;
$$;

CREATE PROCEDURE sp_hasta_hesap_kapat(p_hasta_id INTEGER)
LANGUAGE plpgsql AS $$
DECLARE
    v_kullanici_id INTEGER;
BEGIN
    SELECT kullanici_id INTO v_kullanici_id FROM hasta WHERE hasta_id = p_hasta_id;
    IF v_kullanici_id IS NULL THEN
        RAISE EXCEPTION 'Bu hastanın hesabı yok.';
    END IF;
    DELETE FROM kullanici WHERE kullanici_id = v_kullanici_id;   -- hasta.kullanici_id: SET NULL
END;
$$;

-- Hasta kendine randevu alir. Hasta numarasi parametre olarak alinmaz,
-- oturumdan bulunur; boylece kimse baskasi adina randevu alamaz.
-- Mesai, cakisma ve gecmis saat kurallarini trg_randevu_kontrol uygular.
CREATE PROCEDURE sp_hasta_randevu_al(p_doktor_id INTEGER, p_baslangic TIMESTAMP, p_sikayet TEXT,
                                     INOUT p_id INTEGER)
LANGUAGE plpgsql AS $$
DECLARE
    v_hasta INTEGER := fn_aktif_hasta();
BEGIN
    IF v_hasta IS NULL THEN
        RAISE EXCEPTION 'Bu işlem yalnızca hasta hesabıyla yapılabilir.';
    END IF;
    IF p_baslangic::DATE > CURRENT_DATE + 60 THEN
        RAISE EXCEPTION 'En fazla 60 gün sonrasına randevu alabilirsiniz.';
    END IF;
    PERFORM pg_advisory_xact_lock(2, v_hasta);   -- ayni anda iki istekle sinir asilmasin
    IF (SELECT COUNT(*) FROM randevu
         WHERE hasta_id = v_hasta AND durum = 'PLANLANDI' AND baslangic > LOCALTIMESTAMP) >= 3 THEN
        RAISE EXCEPTION 'En fazla 3 ileri tarihli randevunuz olabilir. Yeni randevu için birini iptal edin.';
    END IF;
    INSERT INTO randevu (hasta_id, doktor_id, baslangic, sure_dk, sikayet, olusturan_id)
    VALUES (v_hasta, p_doktor_id, p_baslangic, 30, p_sikayet, fn_aktif_kullanici())
    RETURNING randevu_id INTO p_id;
END;
$$;

CREATE PROCEDURE sp_hasta_randevu_iptal(p_randevu_id INTEGER)
LANGUAGE plpgsql AS $$
DECLARE
    v_randevu randevu%ROWTYPE;
BEGIN
    SELECT * INTO v_randevu FROM randevu
     WHERE randevu_id = p_randevu_id AND hasta_id = fn_aktif_hasta() FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Randevu bulunamadı.';
    END IF;
    IF v_randevu.durum <> 'PLANLANDI' THEN
        RAISE EXCEPTION 'Yalnızca planlanmış randevu iptal edilebilir.';
    END IF;
    IF v_randevu.baslangic < LOCALTIMESTAMP + INTERVAL '2 hours' THEN
        RAISE EXCEPTION 'Randevuya iki saatten az kaldı. İptal için kliniği arayın.';
    END IF;
    UPDATE randevu SET durum = 'IPTAL' WHERE randevu_id = p_randevu_id;
END;
$$;

-- Hasta, hekimin onerdigi plani kendi hesabindan onaylar veya reddeder.
-- Plan numarasi disinda bir sey alinmaz; plan oturumdaki hastaya ait degilse bulunamaz.
CREATE PROCEDURE sp_hasta_plan_karar(p_plan_id INTEGER, p_onay BOOLEAN)
LANGUAGE plpgsql AS $$
DECLARE
    v_sonuc TEXT;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM tedavi_plani
                    WHERE plan_id = p_plan_id AND hasta_id = fn_aktif_hasta() AND durum = 'TEKLIF') THEN
        RAISE EXCEPTION 'Onayınızı bekleyen böyle bir plan yok.';
    END IF;
    IF p_onay THEN
        CALL sp_plan_onayla(p_plan_id);
    ELSE
        CALL sp_plan_kapat(p_plan_id, v_sonuc);
    END IF;
END;
$$;

-- Var olan prosedurler: hasta hesaplari kullanici ekranindan yonetilmez,
-- silinen hastanin hesabi da silinir.
CREATE OR REPLACE PROCEDURE sp_kullanici_guncelle(
    p_id INTEGER, p_kullanici_adi TEXT, p_sifre_hash TEXT, p_ad TEXT, p_soyad TEXT, p_eposta TEXT,
    p_rol TEXT, p_aktif BOOLEAN)
LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM hasta WHERE kullanici_id = p_id) THEN
        RAISE EXCEPTION 'Hasta hesapları hastanın sayfasından yönetilir.';
    END IF;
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

CREATE OR REPLACE PROCEDURE sp_kullanici_sil(p_id INTEGER)
LANGUAGE plpgsql AS $$
BEGIN
    IF p_id = fn_aktif_kullanici() THEN
        RAISE EXCEPTION 'Kendi hesabınızı silemezsiniz.';
    END IF;
    IF EXISTS (SELECT 1 FROM doktor WHERE kullanici_id = p_id) THEN
        RAISE EXCEPTION 'Hekim hesapları Hekimler sayfasından silinir.';
    END IF;
    IF EXISTS (SELECT 1 FROM hasta WHERE kullanici_id = p_id) THEN
        RAISE EXCEPTION 'Hasta hesapları hastanın sayfasından kapatılır.';
    END IF;
    DELETE FROM kullanici WHERE kullanici_id = p_id;
END;
$$;

CREATE OR REPLACE PROCEDURE sp_hasta_sil(p_id INTEGER, INOUT p_sonuc TEXT)
LANGUAGE plpgsql AS $$
DECLARE
    v_kullanici_id INTEGER;
BEGIN
    IF EXISTS (SELECT 1 FROM randevu
                WHERE hasta_id = p_id AND durum = 'PLANLANDI' AND baslangic > LOCALTIMESTAMP) THEN
        RAISE EXCEPTION 'Hastanın ileri tarihli randevusu var. Önce randevuyu iptal edin.';
    END IF;
    IF EXISTS (SELECT 1 FROM randevu WHERE hasta_id = p_id)
       OR EXISTS (SELECT 1 FROM tedavi_plani WHERE hasta_id = p_id) THEN
        UPDATE hasta SET aktif = FALSE WHERE hasta_id = p_id;   -- arsivdeki hasta giris yapamaz
        p_sonuc := 'ARSIVLENDI';
    ELSE
        DELETE FROM hasta WHERE hasta_id = p_id RETURNING kullanici_id INTO v_kullanici_id;
        DELETE FROM kullanici WHERE kullanici_id = v_kullanici_id;
        p_sonuc := 'SILINDI';
    END IF;
END;
$$;

-- ORNEK HASTA HESABI: hasta / hasta123 --------------------------------
-- Onay bekleyen plani olan, en cok randevusu olan aktif hastaya baglanir.
DO $$
DECLARE
    v_son_gunluk BIGINT := (SELECT COALESCE(MAX(gunluk_id), 0) FROM islem_gunlugu);
    v_hasta      INTEGER;
    v_id         INTEGER;
BEGIN
    SELECT h.hasta_id INTO v_hasta
      FROM hasta h JOIN randevu r ON r.hasta_id = h.hasta_id
     WHERE h.aktif AND h.kullanici_id IS NULL
     GROUP BY h.hasta_id
     ORDER BY EXISTS (SELECT 1 FROM tedavi_plani p WHERE p.hasta_id = h.hasta_id AND p.durum = 'TEKLIF') DESC,
              COUNT(*) DESC, h.hasta_id LIMIT 1;
    IF v_hasta IS NOT NULL AND NOT EXISTS (SELECT 1 FROM kullanici WHERE kullanici_adi = 'hasta') THEN
        CALL sp_hasta_hesap_ac(v_hasta, 'hasta', crypt('hasta123', gen_salt('bf', 10)), v_id);
    END IF;
    DELETE FROM islem_gunlugu WHERE gunluk_id > v_son_gunluk;   -- ornek veri gunluge yazilmasin
END;
$$;
