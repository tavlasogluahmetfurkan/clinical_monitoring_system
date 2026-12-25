-- =====================================================================
-- V5: BASLANGIC VE ORNEK VERILER
-- Kisiler, telefonlar ve kimlik numaralari uydurmadir.
-- =====================================================================
CREATE EXTENSION IF NOT EXISTS pgcrypto;   -- BCrypt ozeti uretmek icin

INSERT INTO rol VALUES (1, 'ADMIN', 'Yönetici'), (2, 'DOKTOR', 'Diş hekimi'), (3, 'SEKRETER', 'Sekreter');

INSERT INTO il (plaka, ad)
SELECT sira, ad FROM unnest(ARRAY[
 'Adana','Adıyaman','Afyonkarahisar','Ağrı','Amasya','Ankara','Antalya','Artvin','Aydın','Balıkesir',
 'Bilecik','Bingöl','Bitlis','Bolu','Burdur','Bursa','Çanakkale','Çankırı','Çorum','Denizli',
 'Diyarbakır','Edirne','Elazığ','Erzincan','Erzurum','Eskişehir','Gaziantep','Giresun','Gümüşhane','Hakkari',
 'Hatay','Isparta','Mersin','İstanbul','İzmir','Kars','Kastamonu','Kayseri','Kırklareli','Kırşehir',
 'Kocaeli','Konya','Kütahya','Malatya','Manisa','Kahramanmaraş','Mardin','Muğla','Muş','Nevşehir',
 'Niğde','Ordu','Rize','Sakarya','Samsun','Siirt','Sinop','Sivas','Tekirdağ','Tokat',
 'Trabzon','Tunceli','Şanlıurfa','Uşak','Van','Yozgat','Zonguldak','Aksaray','Bayburt','Karaman',
 'Kırıkkale','Batman','Şırnak','Bartın','Ardahan','Iğdır','Yalova','Karabük','Kilis','Osmaniye','Düzce'
]) WITH ORDINALITY AS t(ad, sira);

INSERT INTO brans (ad) VALUES
 ('Genel Diş Hekimliği'), ('Ortodonti'), ('Endodonti'), ('Periodontoloji'),
 ('Ağız, Diş ve Çene Cerrahisi'), ('Pedodonti'), ('Protetik Diş Tedavisi');

INSERT INTO alerji (ad) VALUES
 ('Penisilin'), ('Lokal anestezik (artikain)'), ('Lateks'), ('Aspirin'), ('İbuprofen'), ('Klorheksidin');

INSERT INTO ilac (ad) VALUES
 ('Amoksisilin + klavulanik asit 1000 mg tablet'), ('Klindamisin 300 mg kapsül'),
 ('Parasetamol 500 mg tablet'), ('İbuprofen 400 mg tablet'), ('Naproksen sodyum 550 mg tablet'),
 ('Deksketoprofen 25 mg tablet'), ('Klorheksidin %0,12 gargara'), ('Benzidamin HCl gargara'),
 ('Metronidazol 500 mg tablet');

-- Tedavi turleri (fiyat listesi). brans_id NULL: her hekim uygulayabilir.
INSERT INTO islem (ad, brans_id, ucret, sure_dk, dis_kurali, aciklama) VALUES
 ('Muayene ve teşhis',                 NULL, 800,   20, 'YOK',   'İlk muayene, ağız içi inceleme ve tedavi planı'),
 ('Panoramik röntgen',                 NULL, 600,   10, 'YOK',   'Bütün dişleri ve çeneyi gösteren film'),
 ('Geçici dolgu',                      NULL, 400,   15, 'DIS',   'Kanal tedavisi seansları arasında'),
 ('Diş taşı temizliği',                NULL, 1500,  30, 'YOK',   'Detartraj ve parlatma'),
 ('Kompozit dolgu',                    NULL, 2200,  30, 'DIS',   'Diş renginde dolgu'),
 ('Kanal tedavisi (tek kanallı)',      3,    4500,  60, 'DIS',   'Ön dişler ve küçük azılar'),
 ('Kanal tedavisi (çok kanallı)',      3,    6500,  90, 'DIS',   'Büyük azı dişleri'),
 ('Diş çekimi',                        NULL, 1500,  30, 'CEKIM', NULL),
 ('Gömülü yirmi yaş dişi çekimi',      5,    4000,  60, 'CEKIM', 'Cerrahi çekim, dikiş dahil'),
 ('İmplant',                           5,    25000, 90, 'EKSIK', 'Eksik diş yerine titanyum vida; üst yapı ayrıca ücretlendirilir'),
 ('Zirkonyum kuron',                   NULL, 9000,  60, 'DIS',   'Tek diş kaplama'),
 ('Diş beyazlatma (muayenehane tipi)', NULL, 5000,  60, 'YOK',   NULL),
 ('Şeffaf plak ile ortodontik tedavi', 2,    60000, 45, 'YOK',   'Bütün tedavi süresi; kontroller dahil değildir'),
 ('Ortodontik kontrol',                2,    1000,  20, 'YOK',   NULL),
 ('Fissür örtücü',                     6,    700,   15, 'DIS',   'Çocuklarda çürük önleyici'),
 ('Flor uygulaması',                   6,    600,   15, 'YOK',   NULL),
 ('Küretaj (bir çene yarımı)',         4,    2500,  45, 'YOK',   'Dişeti altı temizliği');

DO $$
DECLARE
    v_id INTEGER;
BEGIN
    CALL sp_kullanici_ekle('admin',    crypt('admin123',    gen_salt('bf', 10)), 'Selin', 'Arıkan', 'admin@klinik.example',    'ADMIN',    v_id);
    CALL sp_kullanici_ekle('sekreter', crypt('sekreter123', gen_salt('bf', 10)), 'Derya', 'Uysal',  'sekreter@klinik.example', 'SEKRETER', v_id);
    CALL sp_doktor_ekle('doktor', crypt('doktor123', gen_salt('bf', 10)), 'Kerem', 'Aydoğan', 'kerem@klinik.example', 1, 'Dt.',      '05550000101', '101', v_id);
    CALL sp_doktor_ekle('elif',   crypt('doktor123', gen_salt('bf', 10)), 'Elif',  'Sönmez',  'elif@klinik.example',  3, 'Uzm. Dt.', '05550000102', '102', v_id);
    CALL sp_doktor_ekle('baris',  crypt('doktor123', gen_salt('bf', 10)), 'Barış', 'Tekin',   'baris@klinik.example', 5, 'Dr. Dt.',  '05550000103', '201', v_id);
    CALL sp_doktor_ekle('nazli',  crypt('doktor123', gen_salt('bf', 10)), 'Nazlı', 'Güler',   'nazli@klinik.example', 2, 'Uzm. Dt.', '05550000104', '202', v_id);
END;
$$;

-- Kontrol basamaklari dogru, ardisik uydurma kimlik numaralariyla 60 hasta
DO $$
DECLARE
    v_adlar_k  TEXT[] := ARRAY['Ayşe','Zeynep','Merve','Hatice','Gamze','Ebru','Sevgi','Pelin','Nur','Aslı',
                               'Ceren','Filiz','Melis','Tuğba','Yasemin','Derya','İrem','Selda','Buse','Esra'];
    v_adlar_e  TEXT[] := ARRAY['Mehmet','Ali','Emre','Murat','Okan','Serkan','Hakan','Tolga','Yusuf','Kaan',
                               'Onur','Cem','Burak','Volkan','Umut','Barış','Deniz','Eren','Sinan','Taner'];
    v_soyadlar TEXT[] := ARRAY['Yıldız','Kaya','Demir','Şahin','Çelik','Öztürk','Aslan','Koç','Kurt','Polat'];
    v_kan      TEXT[] := ARRAY['A+','0+','B+','AB+','A-','0-','B-','AB-'];
    v_tc TEXT; v_kadin BOOLEAN; v_id INTEGER; t INTEGER; c INTEGER; d INTEGER[]; d10 INTEGER;
BEGIN
    FOR i IN 1..60 LOOP
        v_tc := (100000000 + i * 7)::TEXT;
        d := string_to_array(v_tc, NULL)::INTEGER[];
        t := d[1] + d[3] + d[5] + d[7] + d[9];
        c := d[2] + d[4] + d[6] + d[8];
        d10 := ((t * 7 - c) % 10 + 10) % 10;
        v_tc := v_tc || d10 || ((t + c + d10) % 10);
        v_kadin := i % 2 = 1;
        CALL sp_hasta_ekle(v_tc,
            CASE WHEN v_kadin THEN v_adlar_k[1 + ((i + 1) / 2 - 1) % 20] ELSE v_adlar_e[1 + (i / 2 - 1) % 20] END,
            v_soyadlar[1 + (i * 3 + i / 40) % 10],
            DATE '1955-03-14' + (i * 811) % 24000,
            CASE WHEN v_kadin THEN 'K' ELSE 'E' END,
            '0555000' || lpad((1000 + i)::TEXT, 4, '0'),
            'hasta' || i || '@ornek.example',
            'Örnek Mah. ' || i || '. Sok. No: ' || (i % 20 + 1),
            (ARRAY[34, 6, 35, 16, 41])[1 + i % 5],
            v_kan[1 + i % 8],
            CASE WHEN i % 8 = 0 THEN 'Kan sulandırıcı (varfarin) kullanıyor; çekim öncesi INR değerine bakılmalı.'
                 WHEN i % 9 = 0 THEN 'Tip 2 diyabet; metformin kullanıyor. Yara iyileşmesi yavaş olabilir.'
                 WHEN i % 5 = 0 THEN 'Hipertansiyon; ramipril kullanıyor. Adrenalinli anestezik dikkatli kullanılmalı.' END,
            CASE WHEN i % 6 = 0 THEN ARRAY[1] WHEN i % 7 = 0 THEN ARRAY[5, 3] WHEN i % 11 = 0 THEN ARRAY[2] END,
            v_id);
    END LOOP;
    UPDATE hasta SET kayit_tarihi = LOCALTIMESTAMP - make_interval(days => 125 + hasta_id);
END;
$$;

-- Ornek veri icin yardimci fonksiyonlar (oturum sonunda kendiliginden silinir) -----

-- Hekim ve hasta icin, verilen gunden baslayarak bos ilk saat (pazar atlanir)
CREATE FUNCTION pg_temp.bos_saat(p_doktor INTEGER, p_hasta INTEGER, p_gun DATE, p_sure INTEGER)
RETURNS TIMESTAMP LANGUAGE plpgsql AS $$
DECLARE
    v_bas TIMESTAMP := p_gun + TIME '09:00' + make_interval(mins => 30 * floor(random() * 8)::INTEGER);
BEGIN
    LOOP
        IF EXTRACT(ISODOW FROM v_bas) = 7 OR v_bas + make_interval(mins => p_sure) > v_bas::DATE + TIME '18:00' THEN
            v_bas := (v_bas::DATE + 1) + TIME '09:00';
            CONTINUE;
        END IF;
        EXIT WHEN NOT EXISTS (
            SELECT 1 FROM randevu r
             WHERE (r.doktor_id = p_doktor OR r.hasta_id = p_hasta)
               AND r.durum IN ('PLANLANDI', 'TAMAMLANDI')
               AND r.baslangic < v_bas + make_interval(mins => p_sure)
               AND r.baslangic + make_interval(mins => r.sure_dk::INTEGER) > v_bas);
        v_bas := v_bas + INTERVAL '30 minutes';
    END LOOP;
    RETURN v_bas;
END;
$$;

-- Hastanin agzinda olan ve bu planda kullanilmamis rastgele bir dis
CREATE FUNCTION pg_temp.dis_sec(p_hasta INTEGER, p_plan INTEGER, p_yirmilik BOOLEAN)
RETURNS SMALLINT LANGUAGE plpgsql AS $$
DECLARE
    v_dis SMALLINT;
BEGIN
    FOR deneme IN 1..50 LOOP
        v_dis := (1 + floor(random() * 4)::INTEGER) * 10
               + CASE WHEN p_yirmilik THEN 8 ELSE 1 + floor(random() * 7)::INTEGER END;
        IF NOT fn_dis_cekildi(p_hasta, v_dis)
           AND NOT EXISTS (SELECT 1 FROM tedavi WHERE plan_id = p_plan AND dis_no = v_dis) THEN
            RETURN v_dis;
        END IF;
    END LOOP;
    RETURN NULL;
END;
$$;

-- Son 120 gunun planlari, seanslari, receteleri ve odemeleri; onumuzdeki 14 gunun randevulari.
-- Gecmis tarihli randevu eklenebilmesi icin randevu kontrol trigger'i gecici olarak kapatilir.
ALTER TABLE randevu DISABLE TRIGGER trg_randevu_kontrol;
SELECT setseed(0.42);
DO $$
DECLARE
    -- Hekim basina: tanilar, sikayetler ve plana eklenecek islemler (islem_id)
    v_tanilar  TEXT[][] := ARRAY[
        ['Çoklu diş çürüğü',              'Diş taşı ve dişeti iltihabı', 'Derin çürük, soğuk hassasiyeti', 'Renklenme, estetik beklenti'],
        ['Pulpitis (diş sinirinde iltihap)', 'Kök ucunda iltihap (periapikal lezyon)', 'Derin çürük, sinire yakın', 'Eski kanal tedavisinde iltihap'],
        ['Gömülü yirmi yaş dişi',         'Kurtarılamayacak kırık diş',  'Diş eksikliği',                  'Kök kalıntısı'],
        ['Çapraşıklık',                   'Derin kapanış',               'Dişler arasında boşluk',         'Alt çene geride']];
    v_sikayet  TEXT[][] := ARRAY[
        ['Soğuk ve tatlıda hassasiyet', 'Dişeti kanaması', 'Dolgu düştü', 'Dişlerde renklenme'],
        ['Gece uyandıran diş ağrısı', 'Çiğnerken ağrı', 'Yanakta şişlik', 'Sıcakta zonklama'],
        ['Yirmi yaş dişinde ağrı', 'Kırık diş', 'Eksik diş yerine implant', 'Çekim sonrası kontrol'],
        ['Dişlerde çapraşıklık', 'Ortodonti kontrolü', 'Plak takmak istiyor', 'Çenede tık sesi']];
    v_havuz    INTEGER[][] := ARRAY[
        [5, 5, 4, 8, 11, 12, 3],
        [6, 7, 5, 3, 11, 7, 6],
        [9, 8, 10, 2, 9, 8, 10],
        [13, 14, 14, 2, 4, 14, 13]];
    v_hasta INTEGER; v_dr INTEGER; v_gun DATE; v_bas TIMESTAMP; v_randevu INTEGER; v_plan INTEGER;
    v_tedavi INTEGER; v_islem INTEGER; v_dis SMALLINT; v_cekilen SMALLINT; v_zar DOUBLE PRECISION;
    v_sure INTEGER; v_kalem RECORD; v_tutar NUMERIC; v_penisilin BOOLEAN; v_nsaii BOOLEAN;
    v_yapilan INTEGER; v_ilk BOOLEAN; v_k INTEGER;
BEGIN
    FOR v_hasta IN 1..60 LOOP
        v_dr  := 1 + v_hasta % 4;
        v_gun := CURRENT_DATE - 120 + (v_hasta * 7) % 20;
        v_penisilin := EXISTS (SELECT 1 FROM hasta_alerji WHERE hasta_id = v_hasta AND alerji_id = 1);
        v_nsaii     := EXISTS (SELECT 1 FROM hasta_alerji WHERE hasta_id = v_hasta AND alerji_id = 5);

        <<planlar>>
        WHILE v_gun <= CURRENT_DATE LOOP
            -- Ilk muayene
            v_bas := pg_temp.bos_saat(v_dr, v_hasta, v_gun, 30);
            INSERT INTO randevu (hasta_id, doktor_id, baslangic, sure_dk, durum, sikayet, olusturan_id, kayit_tarihi)
            VALUES (v_hasta, v_dr, v_bas, 30, 'PLANLANDI', v_sikayet[v_dr][1 + floor(random() * 4)::INTEGER], 2,
                    LEAST(v_bas - INTERVAL '3 days', LOCALTIMESTAMP))
            RETURNING randevu_id INTO v_randevu;
            EXIT planlar WHEN v_bas + INTERVAL '30 minutes' >= LOCALTIMESTAMP;   -- henuz yapilmadi

            INSERT INTO tedavi_plani (hasta_id, doktor_id, tani, baslangic, kayit_tarihi)
            VALUES (v_hasta, v_dr, v_tanilar[v_dr][1 + floor(random() * 4)::INTEGER], v_bas::DATE, v_bas + INTERVAL '20 minutes')
            RETURNING plan_id INTO v_plan;
            INSERT INTO tedavi (plan_id, islem_id) VALUES (v_plan, 1);                       -- muayene
            v_cekilen := NULL;
            FOR k IN 1..(1 + floor(random() * 4)::INTEGER) LOOP
                v_islem := v_havuz[v_dr][1 + floor(random() * 7)::INTEGER];
                CONTINUE WHEN v_islem IN (2, 4, 12, 13) AND EXISTS (SELECT 1 FROM tedavi WHERE plan_id = v_plan AND islem_id = v_islem);
                v_dis := CASE (SELECT dis_kurali FROM islem WHERE islem_id = v_islem)
                             WHEN 'YOK' THEN NULL
                             WHEN 'EKSIK' THEN COALESCE(v_cekilen, pg_temp.dis_sec(v_hasta, v_plan, FALSE))
                             ELSE pg_temp.dis_sec(v_hasta, v_plan, v_islem = 9) END;
                CONTINUE WHEN v_dis IS NULL AND v_islem NOT IN (2, 4, 12, 13, 14);
                INSERT INTO tedavi (plan_id, islem_id, dis_no) VALUES (v_plan, v_islem, v_dis);
                IF v_islem IN (8, 9) THEN v_cekilen := v_dis; END IF;
            END LOOP;
            IF v_hasta % 6 = 0 THEN
                UPDATE tedavi_plani SET indirim_orani = 10 WHERE plan_id = v_plan;
            END IF;

            -- Hasta plani onaylar mi?
            v_zar := random();
            IF v_zar < 0.15 AND v_gun > CURRENT_DATE - 25 THEN
                UPDATE randevu SET durum = 'TAMAMLANDI',
                       notlar = 'Muayene edildi, tedavi planı hazırlandı. Hasta düşünüp haber verecek.'
                 WHERE randevu_id = v_randevu;
                EXIT planlar;                                                                -- onay bekliyor
            ELSIF v_zar >= 0.15 AND v_zar < 0.21 THEN
                UPDATE tedavi SET durum = 'IPTAL' WHERE plan_id = v_plan;
                UPDATE tedavi_plani SET durum = 'IPTAL' WHERE plan_id = v_plan;
                UPDATE randevu SET durum = 'TAMAMLANDI', notlar = 'Muayene edildi. Hasta planı kabul etmedi.'
                 WHERE randevu_id = v_randevu;
                v_gun := v_bas::DATE + 15 + floor(random() * 30)::INTEGER;
                CONTINUE planlar;
            END IF;
            UPDATE tedavi_plani SET durum = 'ONAYLANDI' WHERE plan_id = v_plan;
            UPDATE tedavi SET durum = 'YAPILDI', randevu_id = v_randevu, yapilma_tarihi = v_bas + INTERVAL '20 minutes'
             WHERE plan_id = v_plan AND islem_id = 1;
            UPDATE randevu SET durum = 'TAMAMLANDI', notlar = 'Muayene edildi, tedavi planı anlatıldı ve onaylandı.'
             WHERE randevu_id = v_randevu;
            IF random() < 0.75 THEN
                INSERT INTO odeme (plan_id, tutar, yontem, tarih, kullanici_id)
                VALUES (v_plan, LEAST(fn_plan_toplam(v_plan), 800), (ARRAY['KART','NAKIT','HAVALE'])[1 + floor(random() * 3)::INTEGER],
                        v_bas + INTERVAL '30 minutes', 2);
            END IF;

            -- Planin geri kalani icin seanslar
            v_gun := v_bas::DATE + 5 + floor(random() * 9)::INTEGER;
            WHILE EXISTS (SELECT 1 FROM tedavi WHERE plan_id = v_plan AND durum = 'PLANLANDI') LOOP
                EXIT planlar WHEN v_gun > CURRENT_DATE + 14;
                SELECT LEAST(GREATEST(30, SUM(i.sure_dk)), 120) INTO v_sure
                  FROM (SELECT t.islem_id FROM tedavi t WHERE t.plan_id = v_plan AND t.durum = 'PLANLANDI'
                         ORDER BY t.tedavi_id LIMIT 2) x JOIN islem i USING (islem_id);
                v_sure := ceil(v_sure / 15.0)::INTEGER * 15;
                v_bas := pg_temp.bos_saat(v_dr, v_hasta, v_gun, v_sure);
                INSERT INTO randevu (hasta_id, doktor_id, baslangic, sure_dk, durum, sikayet, olusturan_id, kayit_tarihi)
                VALUES (v_hasta, v_dr, v_bas, v_sure, 'PLANLANDI', 'Tedavi planı devamı', 2,
                        LEAST(v_bas - INTERVAL '5 days', LOCALTIMESTAMP))
                RETURNING randevu_id INTO v_randevu;
                EXIT planlar WHEN v_bas + make_interval(mins => v_sure) >= LOCALTIMESTAMP;   -- ileri tarihli

                v_zar := random();
                IF v_zar < 0.10 THEN
                    UPDATE randevu SET durum = CASE WHEN v_zar < 0.06 THEN 'GELMEDI' ELSE 'IPTAL' END
                     WHERE randevu_id = v_randevu;
                    v_gun := v_bas::DATE + 3 + floor(random() * 5)::INTEGER;
                    CONTINUE;
                END IF;

                v_tutar := 0; v_yapilan := 0; v_k := 0;
                FOR v_kalem IN SELECT t.tedavi_id, t.ucret, i.sure_dk, i.dis_kurali, i.islem_id
                                 FROM tedavi t JOIN islem i USING (islem_id)
                                WHERE t.plan_id = v_plan AND t.durum = 'PLANLANDI'
                                ORDER BY t.tedavi_id LIMIT 2 LOOP
                    v_k := v_k + v_kalem.sure_dk;
                    UPDATE tedavi SET durum = 'YAPILDI', randevu_id = v_randevu,
                           yapilma_tarihi = v_bas + make_interval(mins => LEAST(v_k, v_sure) - 5)
                     WHERE tedavi_id = v_kalem.tedavi_id;
                    v_tutar := v_tutar + v_kalem.ucret;
                    IF v_kalem.dis_kurali IN ('CEKIM', 'EKSIK') OR v_kalem.islem_id IN (6, 7) THEN
                        v_yapilan := v_yapilan + 1;
                    END IF;
                END LOOP;
                UPDATE randevu SET durum = 'TAMAMLANDI',
                       notlar = CASE WHEN v_yapilan > 0
                                     THEN 'İşlem sorunsuz tamamlandı. Lokal anestezi uygulandı. Bir hafta sonra kontrol.'
                                     ELSE 'İşlem tamamlandı. Hasta bilgilendirildi.' END
                 WHERE randevu_id = v_randevu;

                -- Cekim, implant ve kanal tedavisinden sonra recete
                IF v_yapilan > 0 THEN
                    INSERT INTO recete (randevu_id, ilac_id, doz, kullanim, gun)
                    VALUES (v_randevu, CASE WHEN v_penisilin THEN 2 ELSE 1 END,
                            CASE WHEN v_penisilin THEN '3x1' ELSE '2x1' END, 'Tok karnına', 7),
                           (v_randevu, CASE WHEN v_nsaii THEN 3 ELSE 4 END, '2x1', 'Ağrı olduğunda, tok karnına', 5);
                    IF random() < 0.5 THEN
                        INSERT INTO recete (randevu_id, ilac_id, doz, kullanim, gun)
                        VALUES (v_randevu, 7, '2x1', 'Yemeklerden sonra 30 saniye çalkalayın', 7);
                    END IF;
                END IF;

                v_zar := random();
                v_tutar := LEAST(ROUND(v_tutar * (1 - (SELECT indirim_orani FROM tedavi_plani WHERE plan_id = v_plan) / 100), 2),
                                 fn_plan_toplam(v_plan) - fn_plan_odenen(v_plan));
                IF v_tutar > 0 AND v_zar < 0.82 THEN
                    INSERT INTO odeme (plan_id, tutar, yontem, tarih, kullanici_id)
                    VALUES (v_plan, v_tutar, (ARRAY['KART','NAKIT','HAVALE'])[1 + floor(random() * 3)::INTEGER],
                            v_bas + make_interval(mins => v_sure), 2);
                ELSIF v_tutar > 0 AND v_zar < 0.92 THEN
                    INSERT INTO odeme (plan_id, tutar, yontem, tarih, aciklama, kullanici_id)
                    VALUES (v_plan, ROUND(v_tutar / 2, 0), 'KART', v_bas + make_interval(mins => v_sure), 'Taksit', 2);
                END IF;
                v_gun := v_bas::DATE + 7 + floor(random() * 10)::INTEGER;
            END LOOP;
            v_gun := v_gun + 10 + floor(random() * 35)::INTEGER;                    -- sonraki plan
        END LOOP;
    END LOOP;

    -- Dun ve bugun icin acik seanslar: hekim, bekleyen isleri ekrandan "yapildi" isaretleyebilsin.
    v_ilk := TRUE;
    FOR v_kalem IN SELECT DISTINCT ON (p.hasta_id) p.hasta_id, p.doktor_id
                     FROM tedavi_plani p
                    WHERE p.durum = 'ONAYLANDI'
                    ORDER BY p.hasta_id LIMIT 10 LOOP
        v_bas := pg_temp.bos_saat(v_kalem.doktor_id, v_kalem.hasta_id,
                                  CASE WHEN v_ilk THEN CURRENT_DATE - 1 ELSE CURRENT_DATE END, 60);
        IF v_bas::DATE <= CURRENT_DATE THEN
            INSERT INTO randevu (hasta_id, doktor_id, baslangic, sure_dk, durum, sikayet, olusturan_id, kayit_tarihi)
            VALUES (v_kalem.hasta_id, v_kalem.doktor_id, v_bas, 60, 'PLANLANDI', 'Tedavi planı devamı', 2, v_bas - INTERVAL '6 days');
        END IF;
        v_ilk := FALSE;
    END LOOP;

    -- Bugun ilk kez muayene olacak hastalar: hekim yeni tedavi plani hazirlar.
    FOR v_kalem IN SELECT h.hasta_id FROM hasta h
                    WHERE NOT EXISTS (SELECT 1 FROM tedavi_plani p WHERE p.hasta_id = h.hasta_id
                                         AND p.durum IN ('TEKLIF', 'ONAYLANDI'))
                      AND NOT EXISTS (SELECT 1 FROM randevu r WHERE r.hasta_id = h.hasta_id
                                         AND r.durum = 'PLANLANDI')
                    ORDER BY h.hasta_id DESC LIMIT 8 LOOP
        v_dr := 1 + v_kalem.hasta_id % 4;
        v_bas := pg_temp.bos_saat(v_dr, v_kalem.hasta_id, CURRENT_DATE, 30);
        IF v_bas::DATE = CURRENT_DATE THEN
            INSERT INTO randevu (hasta_id, doktor_id, baslangic, sure_dk, durum, sikayet, olusturan_id, kayit_tarihi)
            VALUES (v_kalem.hasta_id, v_dr, v_bas, 30, 'PLANLANDI', v_sikayet[v_dr][1 + floor(random() * 4)::INTEGER], 2,
                    v_bas - INTERVAL '2 days');
        END IF;
    END LOOP;

    -- Onumuzdeki iki haftanin alti aylik kontrolleri
    FOR v_kalem IN SELECT h.hasta_id FROM hasta h
                    WHERE NOT EXISTS (SELECT 1 FROM randevu r WHERE r.hasta_id = h.hasta_id
                                         AND r.durum = 'PLANLANDI')
                    ORDER BY h.hasta_id LIMIT 30 LOOP
        v_dr := 1 + v_kalem.hasta_id % 4;
        v_bas := pg_temp.bos_saat(v_dr, v_kalem.hasta_id, CURRENT_DATE + 1 + floor(random() * 14)::INTEGER, 30);
        INSERT INTO randevu (hasta_id, doktor_id, baslangic, sure_dk, durum, sikayet, olusturan_id, kayit_tarihi)
        VALUES (v_kalem.hasta_id, v_dr, v_bas, 30, 'PLANLANDI', 'Altı aylık kontrol', 2, LOCALTIMESTAMP - INTERVAL '1 day');
    END LOOP;
END;
$$;
ALTER TABLE randevu ENABLE TRIGGER trg_randevu_kontrol;
DROP FUNCTION pg_temp.bos_saat(INTEGER, INTEGER, DATE, INTEGER);
DROP FUNCTION pg_temp.dis_sec(INTEGER, INTEGER, BOOLEAN);

-- Ornek veri kayitlari denetim gunlugunu doldurmasin
DELETE FROM islem_gunlugu;
