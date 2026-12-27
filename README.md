# Diş Kliniği Yönetim Sistemi

Diş kliniği için web uygulaması. Hasta kayıtlarını tutar, randevu verir, diş hekiminin hazırladığı tedavi
planlarını hastanın onayına sunar, seanslarda yapılan tedavileri dişe göre kaydeder ve ödemeleri takip eder.
Java 17, Spring Boot, Thymeleaf ve PostgreSQL ile yazıldı.

## Proje isterleri

| İster | Projede karşılığı |
|---|---|
| Oracle veya PostgreSQL | PostgreSQL |
| Java veya C# | Java 17 (Spring Boot 3.5) |
| En az 3 nesne için CRUD | Hasta, diş hekimi, randevu, tedavi planı, tedavi türü (fiyat listesi), kullanıcı |
| Web veya masaüstü | Web |
| Stored procedure | 40 prosedür: [V4__stored_procedureler.sql](src/main/resources/db/migration/V4__stored_procedureler.sql), [V6__hasta_rolu.sql](src/main/resources/db/migration/V6__hasta_rolu.sql) |
| Trigger | 17 trigger: [V3__triggerlar.sql](src/main/resources/db/migration/V3__triggerlar.sql), [V6__hasta_rolu.sql](src/main/resources/db/migration/V6__hasta_rolu.sql) |
| Normalizasyon | 3NF, 16 tablo: [V1__tablolar.sql](src/main/resources/db/migration/V1__tablolar.sql) ve [aşağıdaki açıklama](#normalizasyon) |
| Giriş paneli | Kullanıcı adı ve şifre; şifreler BCrypt özetiyle saklanır |
| En az 2 kullanıcı tipi | Yönetici, diş hekimi, sekreter, hasta |
| Sorgulara arayüzden erişim | Sorgular sayfasında 10 hazır sorgu, çalışan SQL ile birlikte |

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

Projenin genel hastane sürümüyle oluşturulmuş bir `klinik` veritabanı varsa, şema değiştiği için uygulama açılmaz.
Veritabanını silip yeniden oluşturmak için kurulumu bir kez `-Sifirla` ile çalıştırın (bütün kayıtlar silinir):

```powershell
powershell -ExecutionPolicy Bypass -File kurulum.ps1 -Sifirla
```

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
| Diş hekimi | `doktor` (genel diş hekimi; diğerleri: `elif` endodonti, `baris` cerrahi, `nazli` ortodonti) | `doktor123` |
| Hasta | `hasta` (onayını bekleyen bir planı olan örnek hastaya bağlıdır) | `hasta123` |

Klinikte kaydı olan bir hasta, giriş ekranındaki "hesap oluşturun" bağlantısından T.C. kimlik numarası ve doğum tarihiyle kendi hesabını açabilir. Sekreter veya yönetici de hasta sayfasından hesap açıp kapatabilir.

Bu hesaplar ve örnek kişiler uydurmadır. Uygulamayı gerçek kullanıma açmadan önce şifreleri değiştirin.

## Kim ne yapar

| | Hasta | Sekreter | Diş hekimi | Yönetici |
|---|---|---|---|---|
| Hasta kayıtları | Yalnızca kendi bilgilerini görür | Ekler, düzenler, siler | Bütün hastaları görür, ekler ve düzenler; silemez | Ekler, düzenler, siler |
| Hasta hesabı açma ve kapatma | Kendi hesabını açar | Evet | Hayır | Evet |
| Randevu | Kendine alır, iki saat öncesine kadar iptal eder | Herkese verir ve düzenler | Kendi randevusunu iptal eder veya "gelmedi" işaretler | Herkese verir ve düzenler |
| Tedavi planı | Kendi planlarını görür, onaylar veya reddeder | Görür, hasta adına onay alır | Hazırlar, tedavi ekler ve çıkarır, hasta adına onay alır, kapatır; başka hekimin planını yalnızca görür | Görür, onay alır, kapatır |
| Seans (yapılan tedavi, not, reçete) | Kendi seans özetini görür | Göremez | Kendi seansında kaydeder; başka hekimin seansını yalnızca görür | Yalnızca görür |
| Diş şeması | Kendi dişlerini görür | Göremez | Görür | Görür |
| Ödeme | Kendi ödemelerini ve borcunu görür | Ödeme alır, indirim yapar | Ödeme kayıtlarını göremez; planda yalnızca ödenen toplamı görür | Ödeme alır, indirim yapar, ödeme iptal eder |
| Raporlar, sorgular, hekimler, tedavi türleri, kullanıcılar, günlük | Hayır | Hayır | Hayır | Evet |

Tipik akış:

1. Sekreter hastayı kaydeder ve muayene randevusu verir.
2. Hekim muayenede **tedavi planı** hazırlar: tanıyı yazar, yapılacak tedavileri dişleriyle ekler (örneğin 36 numaralı dişe kompozit dolgu, 46'ya çekim). Hekim, bütün hekimlere açık tedavilerle kendi uzmanlık alanının tedavilerini ekleyebilir; kanal tedavisi endodontistin, implant cerrahın planına yazılır. Plan "onay bekliyor" durumundadır.
3. Hasta planı kendi sayfasından onaylar veya sekreter hastanın onayını alıp sisteme işler. Onaylanan plana ön ödeme alınabilir.
4. Sonraki randevularda hekim **seans** ekranını açar, plandaki tedavilerden yaptıklarını "yapıldı" işaretler, not ve reçete yazar, seansı kapatır.
5. Plandaki bütün tedaviler yapılınca plan kendiliğinden tamamlanır. Yapılmış ama ödenmemiş tutar borç olarak görünür; sekreter ödemeyi alır.

## Veritabanı

Örnek ER diyagramındaki varlıklar şu tablolara karşılık gelir: Patient → `hasta`, Dentist → `doktor` (adı `kullanici`da),
Appointment → `randevu`, TreatmentType → `islem`, TreatmentPlan → `tedavi_plani`, Treatment → `tedavi`, Payment → `odeme`.

```mermaid
erDiagram
    rol ||--o{ kullanici : ""
    kullanici ||--o| doktor : ""
    kullanici |o--o| hasta : ""
    brans ||--o{ doktor : ""
    brans |o--o{ islem : ""
    il |o--o{ hasta : ""
    hasta ||--o{ hasta_alerji : ""
    alerji ||--o{ hasta_alerji : ""
    hasta ||--o{ randevu : "alır"
    doktor ||--o{ randevu : "yürütür"
    hasta ||--o{ tedavi_plani : "sahiptir"
    doktor ||--o{ tedavi_plani : "hazırlar"
    tedavi_plani ||--o{ tedavi : "içerir"
    islem ||--o{ tedavi : "tanımlar"
    randevu |o--o{ tedavi : "kapsar"
    randevu ||--o{ recete : ""
    ilac ||--o{ recete : ""
    tedavi_plani ||--o{ odeme : "ödenir"
    kullanici |o--o{ randevu : "kaydeder"
    kullanici |o--o{ odeme : "tahsil eder"
```

`tedavi` planın bir kalemidir: bir dişe (FDI numarası, 11-48 kalıcı, 51-85 süt dişi) yapılacak bir işlem.
Durumu `PLANLANDI`, `YAPILDI` veya `IPTAL` olur; yapıldığında hangi seansta (`randevu_id`) yapıldığı yazılır.
Ödeme hastaya doğrudan değil plana bağlıdır; hasta plandan bulunur.

Örnek diyagramdan iki bilinçli farkı var:

- Örnekte ödeme hastaya bağlı, plana bağlanması isteğe bağlı (Payment PaysFor TreatmentPlan, 0..1). Burada her ödeme bir plana bağlıdır (1). Böylece "bu plan için ne kadar ödendi, ne kadar borç kaldı" hesaplanabilir. Hasta ayrıca ödemede tutulsaydı plandaki hastayla çelişebilirdi.
- Randevuyu oluşturan hesap (sekreter, yönetici veya randevuyu kendisi alan hastanın hesabı) ve ödemeyi alan personel de `kullanici` tablosuna bağlanır. Bu sütunlar boş olabilir: kullanıcı silinince kayıt kalır, yalnızca bağlantı boşalır.

İlişki kurulmayan tek tablo `islem_gunlugu`dur: kayıt silinse bile izi kalsın diye yabancı anahtar taşımaz.

### Normalizasyon

- **1NF:** Her hücrede tek değer var. Bir hastanın birden çok alerjisi, bir planın birden çok tedavisi, bir seansın birden çok ilacı olabildiği için bunlar `hasta_alerji`, `tedavi` ve `recete` tablolarına ayrıldı.
- **2NF:** Bileşik anahtarlı tablolarda (`hasta_alerji`, `recete`) hiçbir sütun anahtarın yalnızca bir parçasına bağlı değil. Örneğin ilacın adı `recete` içinde değil, `ilac` tablosunda.
- **3NF:** Anahtar olmayan sütunlar birbirine bağlı değil. İl, uzmanlık alanı ve rol adları ayrı tablolarda. Hekimin adı yalnızca `kullanici` tablosunda; hastanın adı yalnızca `hasta` tablosunda. Tedavi kaleminde hasta ve hekim tekrar edilmez, plandan bulunur; ödemede hasta tekrar edilmez. Plan tutarı, yapılan tutar, ödenen tutar, borç ve ödeme durumu saklanmaz, `v_plan` görünümü hesaplar. Dişin durumu (sağlam, tedavili, çekilmiş, implant) da saklanmaz, `v_dis_durumu` yapılan tedavilerden hesaplar.

`tedavi.ucret` bilinçli olarak `islem.ucret`ten ayrı tutulur: hastaya önerilen fiyattır. Fiyat listesi değişince hastanın onayladığı plan değişmez.

### Trigger'lar

| Trigger | Görevi |
|---|---|
| `trg_hasta_dogrula` | T.C. kimlik numarasının kontrol basamaklarını ve doğum tarihini denetler |
| `trg_randevu_kontrol` | Geçmiş tarihi, pazar gününü, 09:00-18:00 dışını ve çakışan randevuyu reddeder; tedavi yapılmış seansın iptalini ve saatinin değişmesini engeller |
| `trg_tedavi_kontrol` | Liste fiyatını yazar; diş kurallarını uygular (muayeneye diş seçilmez, dolguya seçilir, çekilmiş dişe dolgu yapılamaz, implant yalnızca eksik dişe); onaysız planda tedavi yapılmasını, başka hastanın veya kapalı seansın kullanılmasını engeller |
| `trg_tedavi_sonrasi` | Bütün tedaviler yapılınca planı tamamlar, geri alınınca yeniden açar; plan tutarının ödemelerin altına düşmesini engeller |
| `trg_plan_kontrol` | Plan durumunun geçişlerini denetler (onay bekliyor → sürüyor → tamamlandı); boş planın onaylanmasını, tedavisi yapılmış veya ödemesi olan planın iptalini engeller |
| `trg_plan_alt_sinir` | İndirimin plan tutarını alınmış ödemelerin altına düşürmesini engeller |
| `trg_odeme_kontrol` | Onaylanmamış plana ödemeyi ve plan tutarından fazla ödemeyi reddeder |
| `trg_hasta_hesap_rol`, `trg_kullanici_hasta_rol` | Hastaya yalnızca hasta rolündeki hesap bağlanır; hasta hesabı yöneticiye veya personele çevrilemez |
| `trg_gunluk_*` (8 tablo) | Kim, neyi, ne zaman değiştirdi kaydını tutar |

### Stored procedure ve fonksiyonlar

Uygulama ana tablolara doğrudan `INSERT`, `UPDATE` veya `DELETE` göndermez, prosedür çağırır. Yalnızca addan oluşan uzmanlık alanı, ilaç ve alerji listeleri bunun dışındadır.

- **Prosedürler:** `sp_hasta_*` (hasta hesabı için `sp_hasta_hesap_ac`, `sp_hasta_kayit_ol`, `sp_hasta_hesap_kapat`, `sp_hasta_randevu_al`, `sp_hasta_randevu_iptal`, `sp_hasta_plan_karar` dahil), `sp_doktor_*`, `sp_kullanici_*`, `sp_sifre_degistir`, `sp_islem_*`, `sp_randevu_*`, `sp_plan_ekle`, `sp_plan_guncelle`, `sp_plan_onayla`, `sp_plan_kapat`, `sp_plan_sil`, `sp_plan_indirim`, `sp_tedavi_ekle`, `sp_tedavi_cikar`, `sp_tedavi_yap`, `sp_tedavi_geri_al`, `sp_seans_islem`, `sp_seans_notu`, `sp_seans_kapat`, `sp_recete_*`, `sp_odeme_al`, `sp_odeme_iptal`
- **Fonksiyonlar:** `fn_bos_saatler` (randevu formundaki saatler), `fn_aylik_gelir` ve `fn_doktor_performansi` (raporlar), `fn_plan_toplam`, `fn_plan_odenen`, `fn_dis_gecerli` (FDI numarası), `fn_dis_cekildi`, `fn_tc_gecerli`, `fn_aktif_kullanici`, `fn_aktif_hasta`
- **Görünümler:** `v_hasta`, `v_doktor`, `v_randevu`, `v_plan`, `v_tedavi`, `v_dis_durumu`; hasta sayfaları için `v_benim_randevularim`, `v_benim_planlarim`, `v_benim_tedavilerim`, `v_benim_dislerim`

Geçmiş kaydı olan hasta, hekim ve tedavi türü silinmek istenirse kayıt silinmez, pasife alınır. Böylece eski planlar bozulmaz.
Onaylanmış plandan çıkarılan tedavi silinmez, iptal edilir.

### Hasta başka hastanın verisini nasıl göremez

Hangi hastanın satırlarının döneceğine Java kodu değil veritabanı karar verir. Uygulama her sorgudan önce oturumdaki kullanıcıyı `set_config('app.kullanici_id', ...)` ile veritabanına bildirir. `fn_aktif_hasta()` bu kullanıcının hastasını bulur, `v_benim_*` görünümleri de yalnızca o hastanın satırlarını döndürür. Hasta sayfalarının hiçbir sorgusu hasta numarası almaz; adres çubuğuna başka bir hastanın plan veya randevu numarası yazılsa da kayıt bulunamaz. Oturum bilgisi verilmezse görünümler boş döner.

Randevu alma, iptal ve plan onayı da aynı yolla çalışır: `sp_hasta_randevu_al` ve `sp_hasta_plan_karar` hasta numarasını parametre olarak almaz, oturumdan bulur. Bir hastanın en fazla 3 ileri tarihli randevusu olabilir ve en fazla 60 gün sonrasına randevu alınabilir; mesai ve çakışma kurallarını yine `trg_randevu_kontrol` uygular.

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
  static/         stil ve yazı tipi (Atkinson Hyperlegible Next, SIL OFL lisansı)
src/test/java/com/klinik
  unit/          unit testleri
  integration/   integration testleri
  e2e/           end-to-end testleri
```

`db/migration` altındaki dosyalar uygulandıktan sonra değiştirilmemeli. Değişiklik için yeni bir `V7__...sql` dosyası ekleyin.

## Testler

Testler `src/test/java/com/klinik` altında, üç klasörde. Hepsini çalıştırmak için:

```powershell
.\mvnw.cmd test
```

Integration ve E2E testleri `yerel.properties` içindeki veritabanını kullanır, yani önce `kurulum.ps1` çalışmış olmalı. Testler veritabanında iz bırakmaz: integration testleri her testin sonunda işlemi geri alır, E2E testi eklediği hastayı ve onun günlük kayıtlarını siler. Uygulama 8080'de açıkken de çalışırlar, çünkü E2E testi kendi sunucusunu boş bir portta başlatır.

| Klasör | Ne dener | Sınıflar |
|---|---|---|
| `unit/` | Tek bir sınıfı tek başına dener; veritabanı ve sunucu gerekmez. | `FormatterTest` (para, tarih, diş adı), `FormValidationTest` (form alan kuralları), `AppointmentRuleTest` (hastanın randevu iptal kuralı) |
| `integration/` | Java kodundan saklı yordamı çağırır; trigger ve kısıtların gerçek PostgreSQL'de çalıştığını gösterir. | `DatabaseRuleTest` (T.C. no, pazar günü, çakışan randevu, diş no, ödeme kuralları), `PatientPortalTest` (hasta başka hastanın verisini göremez) |
| `e2e/` | Uygulamayı web sunucusu olarak başlatır, tarayıcı gibi giriş yapıp sayfaları açar. | `BrowserFlowTest` (giriş, yanlış şifre, rol yetkileri, hazır sorgu, formdan hasta ekleyip silme) |

Tek bir klasörü çalıştırmak için, örneğin `.\mvnw.cmd test "-Dtest=com.klinik.unit.*Test"`. VS Code'da Testing panelinden de her test tek tek çalıştırılabilir.
