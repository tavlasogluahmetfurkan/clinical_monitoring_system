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
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Şablonlarda @bicim adıyla kullanılan Türkçe gösterim yardımcıları. */
@Component("bicim")
public class Bicim {
    private static final Locale TR = Locale.forLanguageTag("tr-TR");
    private static final Map<String, String> ETIKETLER = Map.ofEntries(
            Map.entry("PLANLANDI", "Planlandı"), Map.entry("TAMAMLANDI", "Tamamlandı"),
            Map.entry("IPTAL", "İptal"), Map.entry("GELMEDI", "Gelmedi"),
            Map.entry("ODENDI", "Ödendi"), Map.entry("GECIKTI", "Vadesi geçti"),
            Map.entry("KISMI", "Kısmen ödendi"), Map.entry("BEKLIYOR", "Bekliyor"), Map.entry("BOS", "İşlem girilmedi"),
            Map.entry("NAKIT", "Nakit"), Map.entry("KART", "Kart"), Map.entry("HAVALE", "Havale"),
            Map.entry("EKLEME", "Ekleme"), Map.entry("GUNCELLEME", "Güncelleme"), Map.entry("SILME", "Silme"),
            Map.entry("K", "Kadın"), Map.entry("E", "Erkek"));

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

    public String etiket(String kod) {
        return kod == null ? "" : ETIKETLER.getOrDefault(kod, kod);
    }

    /** Durumun renk sınıfı; metin etiketi her zaman yanında gösterilir. */
    public String ton(String kod) {
        return switch (kod) {
            case "TAMAMLANDI", "ODENDI", "EKLEME" -> "iyi";
            case "GELMEDI", "KISMI" -> "uyari";
            case "GECIKTI", "SILME" -> "kotu";
            case "PLANLANDI", "BEKLIYOR", "GUNCELLEME" -> "bilgi";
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
