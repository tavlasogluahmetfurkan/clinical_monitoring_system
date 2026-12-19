-- =====================================================================
-- V1: TABLOLAR (3. normal form)
--   1NF: Tekrarlayan gruplar ayri tabloda (hasta_alerji, tedavi_islem, recete)
--   2NF: Bilesik anahtarli tablolarda kismi bagimlilik yok
--   3NF: Gecisli bagimlilik yok (il, brans, rol ayri tablolarda;
--        fatura toplami ve odeme durumu saklanmaz, v_fatura ile hesaplanir)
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

CREATE TABLE brans (
    brans_id  INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ad        VARCHAR(80) NOT NULL CONSTRAINT uq_brans_ad UNIQUE
);

-- Doktorun adi ve e-postasi kullanici tablosundadir, burada tekrar edilmez.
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

-- Klinigin fiyat listesi
CREATE TABLE islem (
    islem_id  INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ad        VARCHAR(120)  NOT NULL CONSTRAINT uq_islem_ad UNIQUE,
    brans_id  INTEGER       REFERENCES brans,          -- NULL: tum branslar
    ucret     NUMERIC(10,2) NOT NULL CHECK (ucret > 0),
    aktif     BOOLEAN       NOT NULL DEFAULT TRUE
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
    olusturan_id  INTEGER     REFERENCES kullanici ON DELETE SET NULL,
    kayit_tarihi  TIMESTAMP   NOT NULL DEFAULT LOCALTIMESTAMP
);
CREATE INDEX ix_randevu_doktor ON randevu (doktor_id, baslangic);
CREATE INDEX ix_randevu_hasta  ON randevu (hasta_id, baslangic);
CREATE INDEX ix_randevu_zaman  ON randevu (baslangic);

-- Hasta ve doktor randevudan bulunur, burada tekrar edilmez.
CREATE TABLE tedavi (
    tedavi_id   INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    randevu_id  INTEGER      NOT NULL CONSTRAINT uq_tedavi_randevu UNIQUE REFERENCES randevu,
    tani        VARCHAR(250) NOT NULL,
    notlar      TEXT,
    tarih       TIMESTAMP    NOT NULL DEFAULT LOCALTIMESTAMP
);

-- birim_fiyat, islemin yapildigi gunku fiyattir. Fiyat listesi sonradan
-- degisse de eski faturalar degismemelidir; bu yuzden tekrar sayilmaz.
CREATE TABLE tedavi_islem (
    tedavi_id    INTEGER       NOT NULL REFERENCES tedavi ON DELETE CASCADE,
    islem_id     INTEGER       NOT NULL REFERENCES islem,
    adet         SMALLINT      NOT NULL DEFAULT 1 CHECK (adet BETWEEN 1 AND 99),
    birim_fiyat  NUMERIC(10,2) NOT NULL CHECK (birim_fiyat >= 0),
    PRIMARY KEY (tedavi_id, islem_id)
);
CREATE INDEX ix_tedavi_islem_islem ON tedavi_islem (islem_id);

CREATE TABLE ilac (
    ilac_id  INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ad       VARCHAR(120) NOT NULL CONSTRAINT uq_ilac_ad UNIQUE
);

CREATE TABLE recete (
    tedavi_id  INTEGER      NOT NULL REFERENCES tedavi ON DELETE CASCADE,
    ilac_id    INTEGER      NOT NULL REFERENCES ilac,
    doz        VARCHAR(60)  NOT NULL,
    kullanim   VARCHAR(160) NOT NULL,
    gun        SMALLINT     NOT NULL CHECK (gun BETWEEN 1 AND 365),
    PRIMARY KEY (tedavi_id, ilac_id)
);

CREATE TABLE fatura (
    fatura_id       INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tedavi_id       INTEGER      NOT NULL UNIQUE REFERENCES tedavi,
    tarih           DATE         NOT NULL DEFAULT CURRENT_DATE,
    vade            DATE         NOT NULL,
    indirim_orani   NUMERIC(5,2) NOT NULL DEFAULT 0 CHECK (indirim_orani BETWEEN 0 AND 100),
    CHECK (vade >= tarih)
);

CREATE TABLE odeme (
    odeme_id      INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    fatura_id     INTEGER       NOT NULL REFERENCES fatura,
    tutar         NUMERIC(10,2) NOT NULL CONSTRAINT ck_odeme_tutar CHECK (tutar > 0),
    yontem        VARCHAR(10)   NOT NULL CHECK (yontem IN ('NAKIT', 'KART', 'HAVALE')),
    tarih         TIMESTAMP     NOT NULL DEFAULT LOCALTIMESTAMP,
    aciklama      VARCHAR(200),
    kullanici_id  INTEGER       REFERENCES kullanici ON DELETE SET NULL
);
CREATE INDEX ix_odeme_fatura ON odeme (fatura_id);
CREATE INDEX ix_odeme_tarih  ON odeme (tarih);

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
