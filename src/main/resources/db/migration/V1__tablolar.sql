-- =====================================================================
-- V1: TABLOLAR (3. normal form)
--   1NF: Tekrarlayan gruplar ayri tabloda (hasta_alerji, tedavi, recete)
--   2NF: Bilesik anahtarli tablolarda kismi bagimlilik yok
--   3NF: Gecisli bagimlilik yok (il, brans, rol ayri tablolarda;
--        plan toplami, odenen ve kalan borc saklanmaz, v_plan ile hesaplanir;
--        odemenin hastasi saklanmaz, plandan bulunur)
-- =====================================================================

CREATE TABLE rol (
    rol_id  SMALLINT PRIMARY KEY,
    kod     VARCHAR(20) NOT NULL UNIQUE,
    ad      VARCHAR(50) NOT NULL
);

CREATE TABLE kullanici (
    kullanici_id   INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    kullanici_adi  VARCHAR(50)  NOT NULL CONSTRAINT uq_kullanici_adi UNIQUE
                   CHECK (kullanici_adi ~ '^[a-z0-9._-]{3,50}$'),
    sifre_hash     VARCHAR(100) NOT NULL,
    ad             VARCHAR(50)  NOT NULL,
    soyad          VARCHAR(50)  NOT NULL,
    eposta         VARCHAR(120),
    rol_id         SMALLINT     NOT NULL REFERENCES rol,
    aktif          BOOLEAN      NOT NULL DEFAULT TRUE,
    kayit_tarihi   TIMESTAMP    NOT NULL DEFAULT LOCALTIMESTAMP
);

-- Dis hekimligi uzmanlik alanlari (ortodonti, endodonti, ...)
CREATE TABLE brans (
    brans_id  INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ad        VARCHAR(80) NOT NULL CONSTRAINT uq_brans_ad UNIQUE
);

-- Dis hekimi. Adi ve e-postasi kullanici tablosundadir, burada tekrar edilmez.
CREATE TABLE doktor (
    doktor_id     INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    kullanici_id  INTEGER     NOT NULL UNIQUE REFERENCES kullanici ON DELETE CASCADE,
    brans_id      INTEGER     NOT NULL REFERENCES brans,
    unvan         VARCHAR(30) NOT NULL,
    telefon       VARCHAR(11) CONSTRAINT ck_doktor_telefon CHECK (telefon ~ '^0[0-9]{10}$'),
    oda           VARCHAR(10)
);

CREATE TABLE il (
    plaka  SMALLINT PRIMARY KEY CHECK (plaka BETWEEN 1 AND 81),
    ad     VARCHAR(30) NOT NULL UNIQUE
);

CREATE TABLE hasta (
    hasta_id      INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tc_no         VARCHAR(11) NOT NULL CONSTRAINT uq_hasta_tc UNIQUE,
    ad            VARCHAR(50) NOT NULL,
    soyad         VARCHAR(50) NOT NULL,
    dogum_tarihi  DATE        NOT NULL,
    cinsiyet      CHAR(1)     NOT NULL CHECK (cinsiyet IN ('K', 'E')),
    telefon       VARCHAR(11) NOT NULL CONSTRAINT ck_hasta_telefon CHECK (telefon ~ '^0[0-9]{10}$'),
    eposta        VARCHAR(120),
    adres         VARCHAR(250),
    il_plaka      SMALLINT    REFERENCES il,
    kan_grubu     VARCHAR(3)  CHECK (kan_grubu IN ('A+','A-','B+','B-','AB+','AB-','0+','0-')),
    -- Sistemik hastaliklar, kullandigi ilaclar, gebelik: anestezi ve cekim oncesi okunur
    tibbi_notlar  VARCHAR(1000),
    aktif         BOOLEAN     NOT NULL DEFAULT TRUE,
    kayit_tarihi  TIMESTAMP   NOT NULL DEFAULT LOCALTIMESTAMP
);
CREATE INDEX ix_hasta_soyad ON hasta (soyad, ad);

CREATE TABLE alerji (
    alerji_id  INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ad         VARCHAR(80) NOT NULL CONSTRAINT uq_alerji_ad UNIQUE
);

CREATE TABLE hasta_alerji (
    hasta_id   INTEGER NOT NULL REFERENCES hasta ON DELETE CASCADE,
    alerji_id  INTEGER NOT NULL REFERENCES alerji,
    PRIMARY KEY (hasta_id, alerji_id)
);

-- Tedavi turu: klinigin fiyat listesi.
-- dis_kurali, islemin hangi dise yapilabilecegini soyler:
--   YOK   : dis numarasi almaz (muayene, dis tasi temizligi, beyazlatma)
--   DIS   : agizda bulunan bir dise yapilir (dolgu, kanal tedavisi, kuron)
--   CEKIM : disi ceker; cekilen dise artik DIS veya CEKIM islemi yapilamaz
--   EKSIK : eksik dis yerine yapilir (implant)
CREATE TABLE islem (
    islem_id    INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ad          VARCHAR(120)  NOT NULL CONSTRAINT uq_islem_ad UNIQUE,
    brans_id    INTEGER       REFERENCES brans,          -- NULL: tum hekimler
    ucret       NUMERIC(10,2) NOT NULL CHECK (ucret > 0),
    sure_dk     SMALLINT      NOT NULL DEFAULT 30 CHECK (sure_dk BETWEEN 5 AND 240),
    dis_kurali  VARCHAR(5)    NOT NULL DEFAULT 'DIS' CHECK (dis_kurali IN ('YOK', 'DIS', 'CEKIM', 'EKSIK')),
    aciklama    VARCHAR(250),
    aktif       BOOLEAN       NOT NULL DEFAULT TRUE
);

CREATE TABLE randevu (
    randevu_id    INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    hasta_id      INTEGER     NOT NULL REFERENCES hasta,
    doktor_id     INTEGER     NOT NULL REFERENCES doktor,
    baslangic     TIMESTAMP   NOT NULL,
    sure_dk       SMALLINT    NOT NULL DEFAULT 30 CHECK (sure_dk BETWEEN 15 AND 180),
    durum         VARCHAR(12) NOT NULL DEFAULT 'PLANLANDI'
                  CHECK (durum IN ('PLANLANDI', 'TAMAMLANDI', 'IPTAL', 'GELMEDI')),
    sikayet       VARCHAR(500),
    notlar        TEXT,          -- hekimin seans notu
    olusturan_id  INTEGER     REFERENCES kullanici ON DELETE SET NULL,
    kayit_tarihi  TIMESTAMP   NOT NULL DEFAULT LOCALTIMESTAMP
);
CREATE INDEX ix_randevu_doktor ON randevu (doktor_id, baslangic);
CREATE INDEX ix_randevu_hasta  ON randevu (hasta_id, baslangic);
CREATE INDEX ix_randevu_zaman  ON randevu (baslangic);

-- Tedavi plani: hekimin hasta icin hazirladigi, birden cok seansa yayilan is listesi.
-- Toplam tutar, odenen ve kalan borc saklanmaz; v_plan hesaplar.
CREATE TABLE tedavi_plani (
    plan_id        INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    hasta_id       INTEGER      NOT NULL REFERENCES hasta,
    doktor_id      INTEGER      NOT NULL REFERENCES doktor,     -- plandan sorumlu hekim
    tani           VARCHAR(250) NOT NULL,
    notlar         TEXT,
    durum          VARCHAR(10)  NOT NULL DEFAULT 'TEKLIF'
                   CHECK (durum IN ('TEKLIF', 'ONAYLANDI', 'TAMAMLANDI', 'IPTAL')),
    baslangic      DATE         NOT NULL DEFAULT CURRENT_DATE,
    bitis          DATE,                                        -- son islemin yapildigi gun
    indirim_orani  NUMERIC(5,2) NOT NULL DEFAULT 0 CHECK (indirim_orani BETWEEN 0 AND 100),
    kayit_tarihi   TIMESTAMP    NOT NULL DEFAULT LOCALTIMESTAMP,
    CHECK (bitis IS NULL OR bitis >= baslangic),
    CHECK ((durum = 'TAMAMLANDI') = (bitis IS NOT NULL))
);
CREATE INDEX ix_plan_hasta  ON tedavi_plani (hasta_id);
CREATE INDEX ix_plan_doktor ON tedavi_plani (doktor_id);

-- FDI dis numaralama: ilk rakam ceyrek (1-4 kalici, 5-8 sut disi), ikinci rakam dis
-- (kalici dislerde 1-8, sut dislerinde 1-5). Ornek: 36 = sol alt birinci buyuk azi.
CREATE FUNCTION fn_dis_gecerli(p_dis INTEGER) RETURNS BOOLEAN
LANGUAGE sql IMMUTABLE AS $$
    SELECT (p_dis / 10 BETWEEN 1 AND 4 AND p_dis % 10 BETWEEN 1 AND 8)
        OR (p_dis / 10 BETWEEN 5 AND 8 AND p_dis % 10 BETWEEN 1 AND 5);
$$;

-- Tedavi: plandaki tek bir is kalemi (bir dise bir islem).
-- ucret, planlandigi gunku fiyattir. Fiyat listesi sonradan degisse de
-- onaylanmis planlar degismemelidir; bu yuzden tekrar sayilmaz.
CREATE TABLE tedavi (
    tedavi_id       INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    plan_id         INTEGER       NOT NULL REFERENCES tedavi_plani ON DELETE CASCADE,
    islem_id        INTEGER       NOT NULL REFERENCES islem,
    dis_no          SMALLINT      CONSTRAINT ck_tedavi_dis CHECK (fn_dis_gecerli(dis_no)),
    ucret           NUMERIC(10,2) NOT NULL CHECK (ucret >= 0),
    durum           VARCHAR(10)   NOT NULL DEFAULT 'PLANLANDI'
                    CHECK (durum IN ('PLANLANDI', 'YAPILDI', 'IPTAL')),
    randevu_id      INTEGER       REFERENCES randevu,       -- yapildigi seans
    yapilma_tarihi  TIMESTAMP,
    CHECK ((durum = 'YAPILDI') = (randevu_id IS NOT NULL AND yapilma_tarihi IS NOT NULL))
);
CREATE INDEX ix_tedavi_plan    ON tedavi (plan_id);
CREATE INDEX ix_tedavi_islem   ON tedavi (islem_id);
CREATE INDEX ix_tedavi_randevu ON tedavi (randevu_id);

CREATE TABLE ilac (
    ilac_id  INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ad       VARCHAR(120) NOT NULL CONSTRAINT uq_ilac_ad UNIQUE
);

-- Recete seansta yazilir.
CREATE TABLE recete (
    randevu_id  INTEGER      NOT NULL REFERENCES randevu ON DELETE CASCADE,
    ilac_id     INTEGER      NOT NULL REFERENCES ilac,
    doz         VARCHAR(60)  NOT NULL,
    kullanim    VARCHAR(160) NOT NULL,
    gun         SMALLINT     NOT NULL CHECK (gun BETWEEN 1 AND 365),
    PRIMARY KEY (randevu_id, ilac_id)
);

-- Odeme bir tedavi planina alinir; hasta plandan bulunur (3NF).
CREATE TABLE odeme (
    odeme_id      INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    plan_id       INTEGER       NOT NULL REFERENCES tedavi_plani,
    tutar         NUMERIC(10,2) NOT NULL CONSTRAINT ck_odeme_tutar CHECK (tutar > 0),
    yontem        VARCHAR(10)   NOT NULL CHECK (yontem IN ('NAKIT', 'KART', 'HAVALE')),
    tarih         TIMESTAMP     NOT NULL DEFAULT LOCALTIMESTAMP,
    aciklama      VARCHAR(200),
    kullanici_id  INTEGER       REFERENCES kullanici ON DELETE SET NULL
);
CREATE INDEX ix_odeme_plan  ON odeme (plan_id);
CREATE INDEX ix_odeme_tarih ON odeme (tarih);

-- Denetim kaydi. Trigger doldurur, uygulama yalnizca okur.
CREATE TABLE islem_gunlugu (
    gunluk_id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tablo          VARCHAR(40) NOT NULL,
    islem          VARCHAR(10) NOT NULL,
    kayit_id       INTEGER     NOT NULL,
    eski           JSONB,
    yeni           JSONB,
    kullanici_adi  VARCHAR(50),   -- kullanici silinse de iz kalsin diye metin
    zaman          TIMESTAMP   NOT NULL DEFAULT LOCALTIMESTAMP
);
CREATE INDEX ix_gunluk_zaman ON islem_gunlugu (zaman DESC);
