# Klinik Yönetim Sistemi

Hasta kayıtlarını tutan, randevu veren, tedavileri kaydeden ve hasta ödemelerini takip eden web uygulaması.
Java 17, Spring Boot, Thymeleaf ve PostgreSQL ile yazıldı.

## Proje isterleri

| İster | Projede karşılığı |
|---|---|
| Oracle veya PostgreSQL | PostgreSQL |
| Java veya C# | Java 17 (Spring Boot 3.5) |
| En az 3 nesne için CRUD | Hasta, doktor, randevu, işlem (fiyat listesi), kullanıcı |
| Web veya masaüstü | Web |
| Stored procedure | 26 prosedür: [V4__stored_procedureler.sql](src/main/resources/db/migration/V4__stored_procedureler.sql) |
| Trigger | 15 trigger: [V3__triggerlar.sql](src/main/resources/db/migration/V3__triggerlar.sql) |
| Normalizasyon | 3NF, 17 tablo: [V1__tablolar.sql](src/main/resources/db/migration/V1__tablolar.sql) ve [aşağıdaki açıklama](#normalizasyon) |
| Giriş paneli | Kullanıcı adı ve şifre; şifreler BCrypt özetiyle saklanır |
| En az 2 kullanıcı tipi | Yönetici, doktor, sekreter |
| Sorgulara arayüzden erişim | Sorgular sayfasında 8 hazır sorgu, çalışan SQL ile birlikte |

## Çalıştırma

Gerekenler: JDK 17 veya üstü, PostgreSQL 15 veya üstü. Maven kurmak gerekmez.

Windows'ta proje klasöründe:

```powershell
# Bir kez: veritabanını ve uygulamanın veritabanı kullanıcısını oluşturur, postgres şifresini sorar
powershell -ExecutionPolicy Bypass -File kurulum.ps1

# Her seferinde: uygulamayı başlatır
powershell -ExecutionPolicy Bypass -File baslat.ps1
```

Sonra tarayıcıda <http://localhost:8080> adresini açın. Tablolar, prosedürler, trigger'lar ve örnek veriler ilk açılışta kendiliğinden kurulur.

<details>
<summary>Betik kullanmadan kurulum (pgAdmin, Linux, macOS)</summary>

```sql
CREATE ROLE klinik_app LOGIN PASSWORD 'bir-sifre';
CREATE DATABASE klinik OWNER klinik_app ENCODING 'UTF8'
    TEMPLATE template0 LOCALE_PROVIDER icu ICU_LOCALE 'tr-TR';
```

Proje klasöründe `yerel.properties` dosyası oluşturun:

```properties
DB_URL=jdbc:postgresql://localhost:5432/klinik
DB_USER=klinik_app
DB_PASSWORD=bir-sifre
```

`./mvnw spring-boot:run` ile başlatın.
</details>

### Deneme hesapları

| Rol | Kullanıcı adı | Şifre |
|---|---|---|
| Yönetici | `admin` | `admin123` |
| Sekreter | `sekreter` | `sekreter123` |
| Doktor | `doktor` (diğerleri: `elif`, `baris`, `nazli`) | `doktor123` |

Bu hesaplar ve örnek kişiler uydurmadır. Uygulamayı gerçek kullanıma açmadan önce şifreleri değiştirin.

## Kim ne yapar

| | Sekreter | Doktor | Yönetici |
|---|---|---|---|
| Hasta ekleme, düzenleme, silme | Evet | Yalnızca görür | Evet |
| Randevu verme ve düzenleme | Evet | Kendi randevusunu iptal eder veya "gelmedi" işaretler | Evet |
| Tanı, tedavi, reçete | Göremez | Kendi hastalarına yazar | Yalnızca görür |
| Fatura, ödeme, indirim | Evet | Göremez | Evet, ödeme iptali dahil |
| Raporlar, sorgular, doktorlar, fiyatlar, kullanıcılar, günlük | Hayır | Hayır | Evet |

Tipik akış: sekreter hastayı kaydeder ve boş saatlerden randevu verir. Doktor tedaviyi kaydeder; randevu tamamlanır ve fatura kendiliğinden açılır. Doktor yapılan işlemleri ekledikçe fatura tutarı oluşur, sekreter ödemeyi alır.

## Veritabanı

```mermaid
erDiagram
    rol ||--o{ kullanici : ""
    kullanici ||--o| doktor : ""
    brans ||--o{ doktor : ""
    brans |o--o{ islem : ""
    il |o--o{ hasta : ""
    hasta ||--o{ hasta_alerji : ""
    alerji ||--o{ hasta_alerji : ""
    hasta ||--o{ randevu : ""
    doktor ||--o{ randevu : ""
    randevu ||--o| tedavi : ""
    tedavi ||--o{ tedavi_islem : ""
    islem ||--o{ tedavi_islem : ""
    tedavi ||--o{ recete : ""
    ilac ||--o{ recete : ""
    tedavi ||--|| fatura : ""
    fatura ||--o{ odeme : ""
```

İlişki kurulmayan tek tablo `islem_gunlugu`dur: kayıt silinse bile izi kalsın diye yabancı anahtar taşımaz.

### Normalizasyon

- **1NF:** Her hücrede tek değer var. Bir hastanın birden çok alerjisi, bir tedavinin birden çok işlemi ve ilacı olabildiği için bunlar `hasta_alerji`, `tedavi_islem` ve `recete` tablolarına ayrıldı.
- **2NF:** Bileşik anahtarlı tablolarda hiçbir sütun anahtarın yalnızca bir parçasına bağlı değil. Örneğin işlemin adı `tedavi_islem` içinde değil, `islem` tablosunda.
- **3NF:** Anahtar olmayan sütunlar birbirine bağlı değil. İl, branş ve rol adları ayrı tablolarda. Doktorun adı yalnızca `kullanici` tablosunda. Tedavide hasta ve doktor tekrar edilmez, randevudan bulunur. Fatura toplamı, ödenen tutar ve ödeme durumu saklanmaz, `v_fatura` görünümü hesaplar.

`tedavi_islem.birim_fiyat` bilinçli olarak `islem.ucret`ten ayrı tutulur. İşlemin yapıldığı günkü fiyattır; fiyat listesi değişince eski faturalar değişmez.

### Trigger'lar

| Trigger | Görevi |
|---|---|
| `trg_hasta_dogrula` | T.C. kimlik numarasının kontrol basamaklarını ve doğum tarihini denetler |
| `trg_randevu_kontrol` | Geçmiş tarihi, pazar gününü, 09:00-18:00 dışını ve çakışan randevuyu reddeder |
| `trg_tedavi_sonrasi` | Tedavi kaydedilince randevuyu tamamlar ve faturayı açar |
| `trg_tedavi_islem_fiyat` | Eklenen işleme o günkü fiyatı yazar |
| `trg_odeme_kontrol` | Kalan borçtan fazla ödemeyi reddeder |
| `trg_tedavi_islem_alt_sinir`, `trg_fatura_alt_sinir` | Faturanın, alınmış ödemelerin altına düşmesini engeller |
| `trg_gunluk_*` (8 tablo) | Kim, neyi, ne zaman değiştirdi kaydını tutar |

### Stored procedure ve fonksiyonlar

Uygulama ana tablolara doğrudan `INSERT`, `UPDATE` veya `DELETE` göndermez, prosedür çağırır. Yalnızca addan oluşan branş, ilaç ve alerji listeleri bunun dışındadır.

- **Prosedürler:** `sp_hasta_*`, `sp_doktor_*`, `sp_kullanici_*`, `sp_sifre_degistir`, `sp_islem_*`, `sp_randevu_*`, `sp_tedavi_*`, `sp_recete_*`, `sp_fatura_indirim`, `sp_odeme_al`, `sp_odeme_iptal`
- **Fonksiyonlar:** `fn_bos_saatler` (randevu formundaki saatler), `fn_aylik_gelir` ve `fn_doktor_performansi` (raporlar), `fn_tc_gecerli`, `fn_fatura_toplam`, `fn_fatura_odenen`
- **Görünümler:** `v_hasta`, `v_doktor`, `v_randevu`, `v_fatura`

Geçmiş kaydı olan hasta, doktor ve işlem silinmek istenirse kayıt silinmez, pasife alınır. Böylece eski tedavi ve faturalar bozulmaz.

## Kod düzeni

```
src/main/java/com/klinik
  config/   güvenlik, oturum, hata iletileri, Türkçe biçimlendirme
  depo/     SQL sorguları ve prosedür çağrıları (Veritabani.java bütün yazmaların geçtiği yer)
  model/    veri kayıtları ve form sınıfları
  web/      sayfa denetleyicileri
src/main/resources
  db/migration/   tablolar, fonksiyonlar, trigger'lar, prosedürler, örnek veriler
  templates/      Thymeleaf sayfaları
  static/         stil, betik ve yazı tipi (Atkinson Hyperlegible Next, SIL OFL lisansı)
```

`db/migration` altındaki dosyalar uygulandıktan sonra değiştirilmemeli. Değişiklik için yeni bir `V6__...sql` dosyası ekleyin.
