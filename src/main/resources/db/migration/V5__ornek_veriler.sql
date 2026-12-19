-- =====================================================================
-- V5: BASLANGIC VE ORNEK VERILER
-- Kisiler, telefonlar ve kimlik numaralari uydurmadir.
-- =====================================================================
CREATE EXTENSION IF NOT EXISTS pgcrypto;   -- BCrypt ozeti uretmek icin

INSERT INTO rol VALUES (1, 'ADMIN', 'Yönetici'), (2, 'DOKTOR', 'Doktor'), (3, 'SEKRETER', 'Sekreter');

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
 ('Dahiliye'), ('Kardiyoloji'), ('Ortopedi'), ('Dermatoloji'), ('Göz Hastalıkları'), ('Kulak Burun Boğaz');

INSERT INTO alerji (ad) VALUES
 ('Penisilin'), ('Aspirin'), ('Lateks'), ('Polen'), ('Yer fıstığı'), ('Kontrast madde');

INSERT INTO ilac (ad) VALUES
 ('Parasetamol 500 mg tablet'), ('İbuprofen 400 mg tablet'), ('Amoksisilin 1000 mg tablet'),
 ('Metformin 850 mg tablet'), ('Ramipril 5 mg tablet'), ('Pantoprazol 40 mg tablet'),
 ('Setirizin 10 mg tablet'), ('Hidrokortizon %1 krem'), ('Suni gözyaşı damlası'), ('Diklofenak jel');

INSERT INTO islem (ad, brans_id, ucret) VALUES
 ('Muayene', NULL, 1200), ('Kontrol muayenesi', NULL, 600), ('Tam kan sayımı', NULL, 350),
 ('Biyokimya paneli', 1, 850), ('EKG', 2, 500), ('Ekokardiyografi', 2, 2400),
 ('Röntgen', 3, 700), ('Eklem enjeksiyonu', 3, 1800), ('Alçı uygulaması', 3, 1500),
 ('Dermatoskopi', 4, 950), ('Kriyoterapi', 4, 1300), ('Göz tansiyonu ölçümü', 5, 400),
 ('İşitme testi', 6, 750);

DO $$
DECLARE
    v_id INTEGER;
BEGIN
    CALL sp_kullanici_ekle('admin',    crypt('admin123',    gen_salt('bf', 10)), 'Selin', 'Arıkan', 'admin@klinik.example',    'ADMIN',    v_id);
    CALL sp_kullanici_ekle('sekreter', crypt('sekreter123', gen_salt('bf', 10)), 'Derya', 'Uysal',  'sekreter@klinik.example', 'SEKRETER', v_id);
    CALL sp_doktor_ekle('doktor', crypt('doktor123', gen_salt('bf', 10)), 'Kerem', 'Aydoğan', 'kerem@klinik.example', 1, 'Uzm. Dr.', '05550000101', '101', v_id);
    CALL sp_doktor_ekle('elif',   crypt('doktor123', gen_salt('bf', 10)), 'Elif',  'Sönmez',  'elif@klinik.example',  2, 'Doç. Dr.', '05550000102', '102', v_id);
    CALL sp_doktor_ekle('baris',  crypt('doktor123', gen_salt('bf', 10)), 'Barış', 'Tekin',   'baris@klinik.example', 3, 'Op. Dr.',  '05550000103', '201', v_id);
    CALL sp_doktor_ekle('nazli',  crypt('doktor123', gen_salt('bf', 10)), 'Nazlı', 'Güler',   'nazli@klinik.example', 4, 'Uzm. Dr.', '05550000104', '202', v_id);
END;
$$;

-- Kontrol basamaklari dogru, ardisik uydurma kimlik numaralariyla 30 hasta
DO $$
DECLARE
    v_adlar_k  TEXT[] := ARRAY['Ayşe','Zeynep','Merve','Hatice','Gamze','Ebru','Sevgi','Pelin','Nur','Aslı','Ceren','Filiz','Melis','Tuğba','Yasemin'];
    v_adlar_e  TEXT[] := ARRAY['Mehmet','Ali','Emre','Murat','Okan','Serkan','Hakan','Tolga','Yusuf','Kaan','Onur','Cem','Burak','Volkan','Umut'];
    v_soyadlar TEXT[] := ARRAY['Yıldız','Kaya','Demir','Şahin','Çelik','Öztürk','Aslan','Koç','Kurt','Polat'];
    v_kan      TEXT[] := ARRAY['A+','0+','B+','AB+','A-','0-','B-','AB-'];
    v_tc TEXT; v_kadin BOOLEAN; v_id INTEGER; t INTEGER; c INTEGER; d INTEGER[]; d10 INTEGER;
BEGIN
    FOR i IN 1..30 LOOP
        v_tc := (100000000 + i * 7)::TEXT;
        d := string_to_array(v_tc, NULL)::INTEGER[];
        t := d[1] + d[3] + d[5] + d[7] + d[9];
        c := d[2] + d[4] + d[6] + d[8];
        d10 := ((t * 7 - c) % 10 + 10) % 10;
        v_tc := v_tc || d10 || ((t + c + d10) % 10);
        v_kadin := i % 2 = 1;
        CALL sp_hasta_ekle(v_tc,
            CASE WHEN v_kadin THEN v_adlar_k[(i + 1) / 2] ELSE v_adlar_e[i / 2] END,
            v_soyadlar[1 + (i * 3) % 10],
            DATE '1950-03-14' + (i * 811) % 25500,
            CASE WHEN v_kadin THEN 'K' ELSE 'E' END,
            '0555000' || lpad((1000 + i)::TEXT, 4, '0'),
            'hasta' || i || '@ornek.example',
            'Örnek Mah. ' || i || '. Sok. No: ' || (i % 20 + 1),
            (ARRAY[34, 6, 35, 16, 41])[1 + i % 5],
            v_kan[1 + i % 8],
            CASE WHEN i % 6 = 0 THEN ARRAY[1] WHEN i % 7 = 0 THEN ARRAY[2, 4] END,
            v_id);
    END LOOP;
    UPDATE hasta SET kayit_tarihi = LOCALTIMESTAMP - make_interval(days => 125 + hasta_id);
END;
$$;

-- Son 120 gunun randevu, tedavi ve odemeleri ile onumuzdeki 14 gunun randevulari.
-- Gecmis tarihli kayit eklenebilmesi icin kontrol trigger'i gecici olarak kapatilir.
ALTER TABLE randevu DISABLE TRIGGER trg_randevu_kontrol;
SELECT setseed(0.42);
DO $$
DECLARE
    v_taniler   TEXT[] := ARRAY['Üst solunum yolu enfeksiyonu','Hipertansiyon','Diz osteoartriti','Atopik dermatit'];
    v_sikayet   TEXT[] := ARRAY['Öksürük ve halsizlik','Çarpıntı, baş dönmesi','Merdiven çıkarken diz ağrısı','Kolda kaşıntılı döküntü'];
    v_ek_islem  INTEGER[] := ARRAY[4, 5, 7, 10];
    v_ilac      INTEGER[] := ARRAY[1, 5, 10, 8];
    v_saat TIME; v_bas TIMESTAMP; v_gun DATE; v_randevu INTEGER; v_tedavi INTEGER; v_fatura INTEGER;
    v_durum TEXT; v_zar DOUBLE PRECISION; v_toplam NUMERIC; v_sayac INTEGER := 0; v_hasta INTEGER; v_acik BOOLEAN;
BEGIN
    FOR g IN -120..14 LOOP
        v_gun := CURRENT_DATE + g;
        CONTINUE WHEN EXTRACT(ISODOW FROM v_gun) = 7;
        FOR dr IN 1..4 LOOP
            v_saat := TIME '09:00' + make_interval(mins => 30 * (dr - 1));
            FOR n IN 1..(CASE WHEN g BETWEEN 0 AND 1 THEN 4 ELSE 1 + floor(random() * 2)::INTEGER END) LOOP
                v_sayac := v_sayac + 1;
                -- 7 ile 30 aralarinda asal: ayni gun ayni hastaya iki randevu denk gelmez
                v_hasta := 1 + (v_sayac * 7) % 30;
                v_bas := v_gun + v_saat;
                v_saat := v_saat + make_interval(mins => 60 + 30 * floor(random() * 2)::INTEGER);
                v_zar := random();
                v_durum := CASE WHEN v_zar < 0.06 THEN 'IPTAL'
                                WHEN v_bas + INTERVAL '30 minutes' >= LOCALTIMESTAMP THEN 'PLANLANDI'
                                WHEN v_zar < 0.14 THEN 'GELMEDI'
                                ELSE 'PLANLANDI' END;
                -- Dun ve bugunun ilk randevulari acik kalir: doktor tedavi kaydini ekrandan deneyebilsin
                v_acik := n = 1 AND v_gun BETWEEN CURRENT_DATE - 1 AND CURRENT_DATE;
                IF v_acik THEN v_durum := 'PLANLANDI'; END IF;
                INSERT INTO randevu (hasta_id, doktor_id, baslangic, sure_dk, durum, sikayet, olusturan_id, kayit_tarihi)
                VALUES (v_hasta, dr, v_bas, 30, v_durum, v_sikayet[dr], 2, LEAST(v_bas - INTERVAL '3 days', LOCALTIMESTAMP))
                RETURNING randevu_id INTO v_randevu;

                CONTINUE WHEN v_acik OR v_durum <> 'PLANLANDI' OR v_bas + INTERVAL '30 minutes' >= LOCALTIMESTAMP;

                INSERT INTO tedavi (randevu_id, tani, notlar, tarih)
                VALUES (v_randevu, v_taniler[dr], 'Genel durumu iyi. İki hafta sonra kontrol önerildi.',
                        v_bas + INTERVAL '25 minutes')
                RETURNING tedavi_id INTO v_tedavi;
                CALL sp_tedavi_islem_ekle(v_tedavi, CASE WHEN random() < 0.7 THEN 1 ELSE 2 END, 1);
                IF random() < 0.55 THEN
                    CALL sp_tedavi_islem_ekle(v_tedavi, v_ek_islem[dr], 1);
                END IF;
                CALL sp_recete_ekle(v_tedavi, v_ilac[dr], '1x1', 'Yemekten sonra', 14);

                SELECT fatura_id INTO v_fatura FROM fatura WHERE tedavi_id = v_tedavi;
                v_toplam := fn_fatura_toplam(v_fatura);
                v_zar := random();
                IF v_zar < 0.78 THEN
                    INSERT INTO odeme (fatura_id, tutar, yontem, tarih, kullanici_id)
                    VALUES (v_fatura, v_toplam, (ARRAY['KART','NAKIT','HAVALE'])[1 + floor(random() * 3)::INTEGER],
                            v_bas + INTERVAL '30 minutes', 2);
                ELSIF v_zar < 0.90 THEN
                    INSERT INTO odeme (fatura_id, tutar, yontem, tarih, aciklama, kullanici_id)
                    VALUES (v_fatura, ROUND(v_toplam / 2, 0), 'KART', v_bas + INTERVAL '30 minutes', 'İlk taksit', 2);
                END IF;
            END LOOP;
        END LOOP;
    END LOOP;
END;
$$;
ALTER TABLE randevu ENABLE TRIGGER trg_randevu_kontrol;

-- Ornek veri kayitlari denetim gunlugunu doldurmasin
DELETE FROM islem_gunlugu;
