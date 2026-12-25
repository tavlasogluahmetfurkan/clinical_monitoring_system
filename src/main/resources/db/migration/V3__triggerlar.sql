-- =====================================================================
-- V3: TRIGGERLAR
-- =====================================================================

-- 1) Hasta: T.C. kimlik no ve dogum tarihi dogrulamasi ------------------
CREATE FUNCTION trf_hasta_dogrula() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
BEGIN
    IF NOT fn_tc_gecerli(NEW.tc_no) THEN
        RAISE EXCEPTION 'T.C. kimlik numarası geçerli değil. Rakamları kontrol edin.';
    END IF;
    IF NEW.dogum_tarihi > CURRENT_DATE THEN
        RAISE EXCEPTION 'Doğum tarihi bugünden ileri olamaz.';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_hasta_dogrula
    BEFORE INSERT OR UPDATE OF tc_no, dogum_tarihi ON hasta
    FOR EACH ROW EXECUTE FUNCTION trf_hasta_dogrula();

-- 2) Randevu: mesai, gecmis tarih, cakisma ve durum kurallari -----------
CREATE FUNCTION trf_randevu_kontrol() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
DECLARE
    v_bitis      TIMESTAMP := NEW.baslangic + make_interval(mins => NEW.sure_dk::INTEGER);
    v_yeni_zaman BOOLEAN   := TRUE;
BEGIN
    IF TG_OP = 'UPDATE' THEN
        -- Kapatilmis seansin yalnizca notu duzeltilebilir
        IF OLD.durum = 'TAMAMLANDI'
           AND (NEW.durum, NEW.baslangic, NEW.sure_dk, NEW.doktor_id, NEW.hasta_id)
               IS DISTINCT FROM (OLD.durum, OLD.baslangic, OLD.sure_dk, OLD.doktor_id, OLD.hasta_id) THEN
            RAISE EXCEPTION 'Tamamlanmış randevu değiştirilemez.';
        END IF;
        v_yeni_zaman := (NEW.baslangic, NEW.sure_dk, NEW.doktor_id, NEW.hasta_id)
                        IS DISTINCT FROM
                        (OLD.baslangic, OLD.sure_dk, OLD.doktor_id, OLD.hasta_id);
        IF v_yeni_zaman AND OLD.durum <> 'PLANLANDI' THEN
            RAISE EXCEPTION 'Yalnızca planlanmış randevunun bilgileri değiştirilebilir.';
        END IF;
        IF v_yeni_zaman AND EXISTS (SELECT 1 FROM tedavi WHERE randevu_id = NEW.randevu_id) THEN
            RAISE EXCEPTION 'Bu seansta tedavi yapılmış; randevunun saati, hekimi veya hastası değiştirilemez.';
        END IF;
        IF NEW.durum IN ('IPTAL', 'GELMEDI')
           AND EXISTS (SELECT 1 FROM tedavi WHERE randevu_id = NEW.randevu_id AND durum = 'YAPILDI') THEN
            RAISE EXCEPTION 'Bu seansta tedavi yapılmış; randevu iptal edilemez veya "gelmedi" işaretlenemez.';
        END IF;
    END IF;

    IF NEW.durum = 'GELMEDI' AND NEW.baslangic > LOCALTIMESTAMP THEN
        RAISE EXCEPTION 'Saati gelmemiş randevu "gelmedi" olarak işaretlenemez.';
    END IF;

    IF NEW.durum <> 'PLANLANDI' THEN
        RETURN NEW;
    END IF;

    IF v_yeni_zaman THEN
        IF NEW.baslangic < LOCALTIMESTAMP - INTERVAL '15 minutes' THEN
            RAISE EXCEPTION 'Geçmiş bir saate randevu verilemez.';
        END IF;
        IF EXTRACT(ISODOW FROM NEW.baslangic) = 7 THEN
            RAISE EXCEPTION 'Klinik pazar günü kapalı. Başka bir gün seçin.';
        END IF;
        IF NEW.baslangic::TIME < TIME '09:00'
           OR v_bitis > NEW.baslangic::DATE + TIME '18:00' THEN
            RAISE EXCEPTION 'Randevu 09:00 ile 18:00 arasında olmalı.';
        END IF;
        IF NOT EXISTS (SELECT 1 FROM v_doktor WHERE doktor_id = NEW.doktor_id AND aktif) THEN
            RAISE EXCEPTION 'Bu hekim artık randevu kabul etmiyor.';
        END IF;
        IF NOT EXISTS (SELECT 1 FROM hasta WHERE hasta_id = NEW.hasta_id AND aktif) THEN
            RAISE EXCEPTION 'Bu hasta arşivde. Randevu için önce kaydını etkinleştirin.';
        END IF;
    END IF;

    -- Ayni anda iki kullanici ayni saati alamasin diye islem sonuna kadar kilit
    PERFORM pg_advisory_xact_lock(1, NEW.doktor_id);
    PERFORM pg_advisory_xact_lock(2, NEW.hasta_id);

    IF EXISTS (SELECT 1 FROM randevu r
                WHERE r.doktor_id = NEW.doktor_id
                  AND r.randevu_id <> NEW.randevu_id
                  AND r.durum IN ('PLANLANDI', 'TAMAMLANDI')
                  AND r.baslangic < v_bitis
                  AND r.baslangic + make_interval(mins => r.sure_dk::INTEGER) > NEW.baslangic) THEN
        RAISE EXCEPTION 'Hekimin bu saatte başka bir randevusu var. Başka bir saat seçin.';
    END IF;
    IF EXISTS (SELECT 1 FROM randevu r
                WHERE r.hasta_id = NEW.hasta_id
                  AND r.randevu_id <> NEW.randevu_id
                  AND r.durum IN ('PLANLANDI', 'TAMAMLANDI')
                  AND r.baslangic < v_bitis
                  AND r.baslangic + make_interval(mins => r.sure_dk::INTEGER) > NEW.baslangic) THEN
        RAISE EXCEPTION 'Hastanın bu saatte başka bir randevusu var. Başka bir saat seçin.';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_randevu_kontrol
    BEFORE INSERT OR UPDATE ON randevu
    FOR EACH ROW EXECUTE FUNCTION trf_randevu_kontrol();

-- 3) Tedavi kalemi: fiyat, dis kurali, plan ve seans kurallari ----------
CREATE FUNCTION trf_tedavi_kontrol() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
DECLARE
    v_plan    tedavi_plani%ROWTYPE;
    v_islem   islem%ROWTYPE;
    v_randevu randevu%ROWTYPE;
    v_icerik  BOOLEAN;
BEGIN
    -- Ayni planin kalemleri ve odemeleri sirayla islensin
    SELECT * INTO v_plan FROM tedavi_plani WHERE plan_id = NEW.plan_id FOR UPDATE;
    SELECT * INTO v_islem FROM islem WHERE islem_id = NEW.islem_id;

    IF TG_OP = 'INSERT' AND NEW.durum = 'IPTAL' THEN
        RAISE EXCEPTION 'İptal edilmiş kalem eklenemez.';
    END IF;

    IF TG_OP = 'UPDATE' THEN
        IF NEW.plan_id <> OLD.plan_id THEN
            RAISE EXCEPTION 'Tedavi kalemi başka bir plana taşınamaz.';
        END IF;
        IF OLD.durum = 'IPTAL' THEN
            RAISE EXCEPTION 'İptal edilmiş tedavi kalemi değiştirilemez.';
        END IF;
        IF OLD.durum = 'YAPILDI' THEN
            -- Yapilmis is yalnizca seans acikken, yanlislikla isaretlendiyse geri alinir
            IF NEW.durum <> 'PLANLANDI'
               OR (NEW.islem_id, NEW.dis_no, NEW.ucret) IS DISTINCT FROM (OLD.islem_id, OLD.dis_no, OLD.ucret) THEN
                RAISE EXCEPTION 'Yapılmış tedavi değiştirilemez.';
            END IF;
            IF (SELECT durum FROM randevu WHERE randevu_id = OLD.randevu_id) <> 'PLANLANDI' THEN
                RAISE EXCEPTION 'Seansı kapatılmış tedavi geri alınamaz.';
            END IF;
            NEW.randevu_id := NULL;
            NEW.yapilma_tarihi := NULL;
            RETURN NEW;
        END IF;
    END IF;

    v_icerik := TG_OP = 'INSERT'
             OR (NEW.islem_id, NEW.dis_no, NEW.ucret) IS DISTINCT FROM (OLD.islem_id, OLD.dis_no, OLD.ucret);
    IF v_icerik THEN
        IF v_plan.durum NOT IN ('TEKLIF', 'ONAYLANDI') THEN
            RAISE EXCEPTION 'Tamamlanmış veya iptal edilmiş planın kalemleri değiştirilemez.';
        END IF;
        IF NOT v_islem.aktif AND (TG_OP = 'INSERT' OR NEW.islem_id <> OLD.islem_id) THEN
            RAISE EXCEPTION 'Bu işlem artık fiyat listesinde değil.';
        END IF;
        IF NEW.ucret IS NULL THEN
            NEW.ucret := v_islem.ucret;            -- o gunku liste fiyati
        END IF;
        IF v_islem.dis_kurali = 'YOK' AND NEW.dis_no IS NOT NULL THEN
            RAISE EXCEPTION '"%" için diş seçilmez.', v_islem.ad;
        END IF;
        IF v_islem.dis_kurali <> 'YOK' AND NEW.dis_no IS NULL THEN
            RAISE EXCEPTION '"%" için diş numarasını seçin.', v_islem.ad;
        END IF;
    END IF;

    IF NEW.durum = 'YAPILDI' THEN
        IF v_plan.durum <> 'ONAYLANDI' THEN
            RAISE EXCEPTION 'Hasta planı onaylamadan tedavi yapılamaz.';
        END IF;
        SELECT * INTO v_randevu FROM randevu WHERE randevu_id = NEW.randevu_id;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'Tedavinin yapıldığı seans bulunamadı.';
        END IF;
        IF v_randevu.hasta_id <> v_plan.hasta_id THEN
            RAISE EXCEPTION 'Bu seans planın hastasına ait değil.';
        END IF;
        IF v_randevu.durum <> 'PLANLANDI' THEN
            RAISE EXCEPTION 'Tedavi yalnızca açık bir seansta yapılabilir.';
        END IF;
        IF v_randevu.baslangic::DATE > CURRENT_DATE THEN
            RAISE EXCEPTION 'Günü gelmemiş randevuda tedavi yapılamaz.';
        END IF;
        NEW.yapilma_tarihi := COALESCE(NEW.yapilma_tarihi, LOCALTIMESTAMP);
    END IF;

    -- Cekilmis dise dolgu, kanal tedavisi veya yeniden cekim yapilamaz.
    IF v_islem.dis_kurali IN ('DIS', 'CEKIM') AND NEW.durum <> 'IPTAL'
       AND (v_icerik OR NEW.durum = 'YAPILDI')
       AND fn_dis_cekildi(v_plan.hasta_id, NEW.dis_no) THEN
        RAISE EXCEPTION '% numaralı diş çekilmiş; bu dişe "%" yapılamaz.', NEW.dis_no, v_islem.ad;
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_tedavi_kontrol
    BEFORE INSERT OR UPDATE ON tedavi
    FOR EACH ROW EXECUTE FUNCTION trf_tedavi_kontrol();

-- 4) Kalem degisince plani tamamla veya yeniden ac; tutar odenenin altina inmesin
CREATE FUNCTION trf_tedavi_sonrasi() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
DECLARE
    v_plan_id INTEGER := CASE WHEN TG_OP = 'DELETE' THEN OLD.plan_id ELSE NEW.plan_id END;
    v_durum   VARCHAR;
    v_bekleyen BOOLEAN;
BEGIN
    SELECT durum INTO v_durum FROM tedavi_plani WHERE plan_id = v_plan_id;
    IF NOT FOUND THEN
        RETURN NULL;                         -- plan silindi, kalemler CASCADE ile gidiyor
    END IF;
    v_bekleyen := EXISTS (SELECT 1 FROM tedavi WHERE plan_id = v_plan_id AND durum = 'PLANLANDI');

    IF v_durum = 'ONAYLANDI' AND NOT v_bekleyen
       AND EXISTS (SELECT 1 FROM tedavi WHERE plan_id = v_plan_id AND durum = 'YAPILDI') THEN
        UPDATE tedavi_plani
           SET durum = 'TAMAMLANDI',
               bitis = GREATEST(baslangic, (SELECT MAX(yapilma_tarihi)::DATE FROM tedavi
                                             WHERE plan_id = v_plan_id AND durum = 'YAPILDI'))
         WHERE plan_id = v_plan_id;
    ELSIF v_durum = 'TAMAMLANDI' AND v_bekleyen THEN
        UPDATE tedavi_plani SET durum = 'ONAYLANDI', bitis = NULL WHERE plan_id = v_plan_id;
    END IF;

    IF fn_plan_toplam(v_plan_id) < fn_plan_odenen(v_plan_id) THEN
        RAISE EXCEPTION 'Bu değişiklik plan tutarını alınmış ödemelerin altına düşürüyor. Önce ödemeyi iptal edin.';
    END IF;
    RETURN NULL;
END;
$$;
CREATE TRIGGER trg_tedavi_sonrasi
    AFTER INSERT OR UPDATE OR DELETE ON tedavi
    FOR EACH ROW EXECUTE FUNCTION trf_tedavi_sonrasi();

-- 5) Plan: durum gecisleri ----------------------------------------------
--   TEKLIF -> ONAYLANDI | IPTAL,  ONAYLANDI -> TAMAMLANDI | IPTAL,
--   TAMAMLANDI -> ONAYLANDI (son yapilan is geri alinirsa)
CREATE FUNCTION trf_plan_kontrol() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
BEGIN
    IF (NEW.hasta_id, NEW.doktor_id) IS DISTINCT FROM (OLD.hasta_id, OLD.doktor_id) THEN
        RAISE EXCEPTION 'Planın hastası ve hekimi değiştirilemez. Yeni bir plan açın.';
    END IF;
    IF NEW.durum = OLD.durum THEN
        RETURN NEW;
    END IF;
    IF NOT ((OLD.durum = 'TEKLIF'     AND NEW.durum IN ('ONAYLANDI', 'IPTAL'))
         OR (OLD.durum = 'ONAYLANDI'  AND NEW.durum IN ('TAMAMLANDI', 'IPTAL'))
         OR (OLD.durum = 'TAMAMLANDI' AND NEW.durum = 'ONAYLANDI')) THEN
        RAISE EXCEPTION 'Plan bu durumdan "%" durumuna geçemez.', NEW.durum;
    END IF;
    IF NEW.durum = 'ONAYLANDI' AND OLD.durum = 'TEKLIF'
       AND NOT EXISTS (SELECT 1 FROM tedavi WHERE plan_id = NEW.plan_id AND durum = 'PLANLANDI') THEN
        RAISE EXCEPTION 'Planda işlem yok. Önce plana tedavi ekleyin.';
    END IF;
    IF NEW.durum = 'IPTAL' THEN
        IF EXISTS (SELECT 1 FROM tedavi WHERE plan_id = NEW.plan_id AND durum = 'YAPILDI') THEN
            RAISE EXCEPTION 'Yapılmış tedavisi olan plan iptal edilemez; planı kapatın.';
        END IF;
        IF fn_plan_odenen(NEW.plan_id) > 0 THEN
            RAISE EXCEPTION 'Ödeme alınmış plan iptal edilemez. Önce ödemeyi iptal edin.';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_plan_kontrol
    BEFORE UPDATE ON tedavi_plani
    FOR EACH ROW EXECUTE FUNCTION trf_plan_kontrol();

-- 6) Indirim, plan tutarini alinmis odemelerin altina indiremez -----------
CREATE FUNCTION trf_plan_alt_sinir() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
BEGIN
    IF fn_plan_toplam(NEW.plan_id) < fn_plan_odenen(NEW.plan_id) THEN
        RAISE EXCEPTION 'Bu indirim plan tutarını alınmış ödemelerin altına düşürüyor. Önce ödemeyi iptal edin.';
    END IF;
    RETURN NULL;
END;
$$;
CREATE TRIGGER trg_plan_alt_sinir
    AFTER UPDATE OF indirim_orani ON tedavi_plani
    FOR EACH ROW EXECUTE FUNCTION trf_plan_alt_sinir();

-- 7) Odeme: onaylanmamis plana alinmaz, plan tutarini asamaz --------------
CREATE FUNCTION trf_odeme_kontrol() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
DECLARE
    v_durum VARCHAR;
    v_kalan NUMERIC;
BEGIN
    SELECT durum INTO v_durum FROM tedavi_plani WHERE plan_id = NEW.plan_id FOR UPDATE;
    IF v_durum NOT IN ('ONAYLANDI', 'TAMAMLANDI') THEN
        RAISE EXCEPTION 'Hasta planı onaylamadan ödeme alınamaz.';
    END IF;
    v_kalan := fn_plan_toplam(NEW.plan_id) - fn_plan_odenen(NEW.plan_id);
    IF TG_OP = 'UPDATE' THEN
        v_kalan := v_kalan + OLD.tutar;
    END IF;
    IF NEW.tutar > v_kalan THEN
        RAISE EXCEPTION 'Ödeme plan tutarından fazla olamaz. Kalan: % TL.',
              replace(v_kalan::TEXT, '.', ',');
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_odeme_kontrol
    BEFORE INSERT OR UPDATE OF tutar, plan_id ON odeme
    FOR EACH ROW EXECUTE FUNCTION trf_odeme_kontrol();

-- 8) Denetim kaydi: kim, neyi, ne zaman degistirdi ----------------------
CREATE FUNCTION trf_gunluk() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
DECLARE
    v_eski  JSONB;
    v_yeni  JSONB;
    v_id    INTEGER;
    v_kim   VARCHAR(50);
BEGIN
    IF TG_OP <> 'INSERT' THEN v_eski := to_jsonb(OLD) - 'sifre_hash'; END IF;
    IF TG_OP <> 'DELETE' THEN v_yeni := to_jsonb(NEW) - 'sifre_hash'; END IF;
    v_id := (COALESCE(v_yeni, v_eski) ->> TG_ARGV[0])::INTEGER;
    SELECT kullanici_adi INTO v_kim FROM kullanici WHERE kullanici_id = fn_aktif_kullanici();

    INSERT INTO islem_gunlugu (tablo, islem, kayit_id, eski, yeni, kullanici_adi)
    VALUES (TG_TABLE_NAME,
            CASE TG_OP WHEN 'INSERT' THEN 'EKLEME' WHEN 'UPDATE' THEN 'GUNCELLEME' ELSE 'SILME' END,
            v_id, v_eski, v_yeni, v_kim);
    RETURN NULL;
END;
$$;
CREATE TRIGGER trg_gunluk_hasta     AFTER INSERT OR UPDATE OR DELETE ON hasta
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('hasta_id');
CREATE TRIGGER trg_gunluk_randevu   AFTER INSERT OR UPDATE OR DELETE ON randevu
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('randevu_id');
CREATE TRIGGER trg_gunluk_plan      AFTER INSERT OR UPDATE OR DELETE ON tedavi_plani
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('plan_id');
CREATE TRIGGER trg_gunluk_tedavi    AFTER INSERT OR UPDATE OR DELETE ON tedavi
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('tedavi_id');
CREATE TRIGGER trg_gunluk_odeme     AFTER INSERT OR UPDATE OR DELETE ON odeme
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('odeme_id');
CREATE TRIGGER trg_gunluk_islem     AFTER INSERT OR UPDATE OR DELETE ON islem
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('islem_id');
CREATE TRIGGER trg_gunluk_doktor    AFTER INSERT OR UPDATE OR DELETE ON doktor
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('doktor_id');
CREATE TRIGGER trg_gunluk_kullanici AFTER INSERT OR UPDATE OR DELETE ON kullanici
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('kullanici_id');
