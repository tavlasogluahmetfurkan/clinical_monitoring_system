package com.klinik.config;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.Month;
import java.time.temporal.TemporalAccessor;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;

/** Şablonlarda @bicim adıyla kullanılan Türkçe gösterim yardımcıları. */
@Component("bicim")
public class Bicim {
    private static final Locale TR = Locale.forLanguageTag("tr-TR");
    private static final Map<String, String> ETIKETLER = Map.ofEntries(
            // randevu, plan ve tedavi durumu
            Map.entry("PLANLANDI", "Planlandı"), Map.entry("TAMAMLANDI", "Tamamlandı"),
            Map.entry("IPTAL", "İptal"), Map.entry("GELMEDI", "Gelmedi"),
            Map.entry("TEKLIF", "Onay bekliyor"), Map.entry("ONAYLANDI", "Sürüyor"), Map.entry("YAPILDI", "Yapıldı"),
            // ödeme durumu
            Map.entry("ODENDI", "Ödendi"), Map.entry("BORCLU", "Borcu var"), Map.entry("KISMI", "Ön ödeme alındı"),
            Map.entry("BEKLIYOR", "Ödeme yok"), Map.entry("BOS", "Tutar yok"),
            Map.entry("NAKIT", "Nakit"), Map.entry("KART", "Kart"), Map.entry("HAVALE", "Havale"),
            // diş
            Map.entry("SAGLAM", "Kayıt yok"), Map.entry("TEDAVILI", "Tedavi edildi"),
            Map.entry("CEKILDI", "Çekildi"), Map.entry("PROTEZ", "İmplant veya protez"),
            Map.entry("YOK", "Diş seçilmez"), Map.entry("DIS", "Var olan dişe"),
            Map.entry("CEKIM", "Çekim"), Map.entry("EKSIK", "Eksik diş yerine"),
            // günlük
            Map.entry("EKLEME", "Ekleme"), Map.entry("GUNCELLEME", "Güncelleme"), Map.entry("SILME", "Silme"),
            Map.entry("K", "Kadın"), Map.entry("E", "Erkek"));

    private static final String[] CEYREK = {"", "sağ üst", "sol üst", "sol alt", "sağ alt",
                                            "sağ üst süt", "sol üst süt", "sol alt süt", "sağ alt süt"};
    private static final String[] KALICI = {"", "orta kesici", "yan kesici", "köpek dişi", "1. küçük azı",
                                            "2. küçük azı", "1. büyük azı", "2. büyük azı", "yirmi yaş dişi"};
    private static final String[] SUT = {"", "orta kesici", "yan kesici", "köpek dişi", "1. azı", "2. azı"};

    /** Formlardaki diş listesi, FDI sırasıyla: önce kalıcı, sonra süt dişleri. */
    public static final List<Integer> DISLER = IntStream.of(1, 2, 3, 4, 5, 6, 7, 8)
            .flatMap(c -> IntStream.rangeClosed(1, c <= 4 ? 8 : 5).map(d -> c * 10 + d)).boxed().toList();

    public String para(Number tutar) {
        if (tutar == null) return "";
        return new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(TR)).format(tutar) + " ₺";
    }

    public String tarih(TemporalAccessor t) {
        return t == null ? "" : DateTimeFormatter.ofPattern("dd.MM.yyyy", TR).format(t);
    }

    public String uzunTarih(LocalDate t) {
        return DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", TR).format(t);
    }

    public String saat(TemporalAccessor t) {
        return DateTimeFormatter.ofPattern("HH:mm").format(t);
    }

    public String tarihSaat(LocalDateTime t) {
        return t == null ? "" : DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", TR).format(t);
    }

    public String ay(int ay) {
        return Month.of(ay).getDisplayName(TextStyle.SHORT_STANDALONE, TR);
    }

    public List<Integer> disler() {
        return DISLER;
    }

    /** Çeyreğin adı: 1 → "Sağ üst, kalıcı dişler" */
    public String ceyrek(int c) {
        String ad = CEYREK[c].replace(" süt", "");
        return Character.toUpperCase(ad.charAt(0)) + ad.substring(1) + (c <= 4 ? ", kalıcı dişler" : ", süt dişleri");
    }

    /** FDI numarası ve adı: 36 → "36, sol alt 1. büyük azı" */
    public String dis(Integer no) {
        if (no == null) return "";
        int c = no / 10, d = no % 10;
        return no + ", " + CEYREK[c] + " " + (c <= 4 ? KALICI[d] : SUT[d]);
    }

    public String etiket(String kod) {
        return kod == null ? "" : ETIKETLER.getOrDefault(kod, kod);
    }

    /** Durumun renk sınıfı; metin etiketi her zaman yanında gösterilir. */
    public String ton(String kod) {
        return switch (kod) {
            case "TAMAMLANDI", "ODENDI", "YAPILDI", "EKLEME" -> "iyi";
            case "GELMEDI", "TEKLIF", "KISMI" -> "uyari";
            case "BORCLU", "SILME" -> "kotu";
            case "PLANLANDI", "ONAYLANDI", "BEKLIYOR", "GUNCELLEME" -> "bilgi";
            default -> "sonuk";
        };
    }

    /** Listelerde kimlik numarasının tamamı gösterilmez. */
    public String tcMaskeli(String tc) {
        return tc.substring(0, 3) + "******" + tc.substring(9);
    }

    /** Sorgu ekranındaki hücreler: türüne göre biçimlenir. */
    public String hucre(Object o) {
        if (o == null) return "";
        if (o instanceof BigDecimal b) return new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(TR)).format(b);
        if (o instanceof java.sql.Timestamp t) return tarihSaat(t.toLocalDateTime());
        if (o instanceof java.sql.Date d) return tarih(d.toLocalDate());
        return o.toString();
    }

    public boolean sayiMi(Object o) {
        return o instanceof Number;
    }
}
