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
        IF OLD.durum = 'TAMAMLANDI' THEN
            RAISE EXCEPTION 'Tamamlanmış randevu değiştirilemez.';
        END IF;
        v_yeni_zaman := (NEW.baslangic, NEW.sure_dk, NEW.doktor_id, NEW.hasta_id)
                        IS DISTINCT FROM
                        (OLD.baslangic, OLD.sure_dk, OLD.doktor_id, OLD.hasta_id);
        IF v_yeni_zaman AND OLD.durum <> 'PLANLANDI' THEN
            RAISE EXCEPTION 'Yalnızca planlanmış randevunun bilgileri değiştirilebilir.';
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
            RAISE EXCEPTION 'Bu doktor artık randevu kabul etmiyor.';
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
        RAISE EXCEPTION 'Doktorun bu saatte başka bir randevusu var. Başka bir saat seçin.';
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

-- 3) Tedavi kaydedilince randevuyu tamamla ve faturayi ac ---------------
CREATE FUNCTION trf_tedavi_sonrasi() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE randevu SET durum = 'TAMAMLANDI' WHERE randevu_id = NEW.randevu_id;
    INSERT INTO fatura (tedavi_id, tarih, vade)
    VALUES (NEW.tedavi_id, NEW.tarih::DATE, NEW.tarih::DATE + 30);
    RETURN NULL;
END;
$$;
CREATE TRIGGER trg_tedavi_sonrasi
    AFTER INSERT ON tedavi
    FOR EACH ROW EXECUTE FUNCTION trf_tedavi_sonrasi();

-- 4) Tedaviye eklenen isleme guncel fiyati yaz --------------------------
CREATE FUNCTION trf_tedavi_islem_fiyat() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.birim_fiyat IS NULL THEN
        SELECT ucret INTO NEW.birim_fiyat FROM islem WHERE islem_id = NEW.islem_id;
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_tedavi_islem_fiyat
    BEFORE INSERT ON tedavi_islem
    FOR EACH ROW EXECUTE FUNCTION trf_tedavi_islem_fiyat();

-- 5) Odeme, kalan borctan fazla olamaz ----------------------------------
CREATE FUNCTION trf_odeme_kontrol() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
DECLARE
    v_kalan NUMERIC;
BEGIN
    PERFORM 1 FROM fatura WHERE fatura_id = NEW.fatura_id FOR UPDATE;
    v_kalan := fn_fatura_toplam(NEW.fatura_id) - fn_fatura_odenen(NEW.fatura_id);
    IF TG_OP = 'UPDATE' THEN
        v_kalan := v_kalan + OLD.tutar;
    END IF;
    IF NEW.tutar > v_kalan THEN
        RAISE EXCEPTION 'Ödeme kalan borçtan fazla olamaz. Kalan borç: % TL.',
              replace(v_kalan::TEXT, '.', ',');
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_odeme_kontrol
    BEFORE INSERT OR UPDATE OF tutar ON odeme
    FOR EACH ROW EXECUTE FUNCTION trf_odeme_kontrol();

-- 6) Islem silme veya indirim, faturayi odenenin altina indiremez -------
CREATE FUNCTION trf_fatura_alt_sinir() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
DECLARE
    v_fatura_id INTEGER;
BEGIN
    IF TG_TABLE_NAME = 'fatura' THEN
        v_fatura_id := NEW.fatura_id;
    ELSE
        SELECT fatura_id INTO v_fatura_id FROM fatura WHERE tedavi_id = OLD.tedavi_id FOR UPDATE;
    END IF;
    IF fn_fatura_toplam(v_fatura_id) < fn_fatura_odenen(v_fatura_id) THEN
        RAISE EXCEPTION 'Bu değişiklik faturayı alınmış ödemelerin altına düşürüyor. Önce ödemeyi iptal edin.';
    END IF;
    RETURN NULL;
END;
$$;
CREATE TRIGGER trg_tedavi_islem_alt_sinir
    AFTER UPDATE OR DELETE ON tedavi_islem
    FOR EACH ROW EXECUTE FUNCTION trf_fatura_alt_sinir();
CREATE TRIGGER trg_fatura_alt_sinir
    AFTER UPDATE OF indirim_orani ON fatura
    FOR EACH ROW EXECUTE FUNCTION trf_fatura_alt_sinir();

-- 7) Denetim kaydi: kim, neyi, ne zaman degistirdi ----------------------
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
CREATE TRIGGER trg_gunluk_tedavi    AFTER INSERT OR UPDATE OR DELETE ON tedavi
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('tedavi_id');
CREATE TRIGGER trg_gunluk_fatura    AFTER UPDATE ON fatura
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('fatura_id');
CREATE TRIGGER trg_gunluk_odeme     AFTER INSERT OR UPDATE OR DELETE ON odeme
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('odeme_id');
CREATE TRIGGER trg_gunluk_islem     AFTER INSERT OR UPDATE OR DELETE ON islem
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('islem_id');
CREATE TRIGGER trg_gunluk_doktor    AFTER INSERT OR UPDATE OR DELETE ON doktor
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('doktor_id');
CREATE TRIGGER trg_gunluk_kullanici AFTER INSERT OR UPDATE OR DELETE ON kullanici
    FOR EACH ROW EXECUTE FUNCTION trf_gunluk('kullanici_id');
