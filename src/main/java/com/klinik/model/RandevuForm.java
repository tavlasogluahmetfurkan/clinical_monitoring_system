package com.klinik.model;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

@Data
public class RandevuForm {
    private Integer randevuId;

    @NotNull(message = "Listeden bir hasta seçin")
    private Integer hastaId;

    @NotNull(message = "Doktor seçin")
    private Integer doktorId;

    @NotNull(message = "Tarih seçin")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate tarih;

    @NotNull(message = "Saat seçin")
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime saat;

    @NotNull(message = "Süre seçin") @Min(value = 15, message = "En az 15 dakika") @Max(value = 180, message = "En fazla 180 dakika")
    private Integer sureDk = 30;

    @Size(max = 500, message = "En fazla 500 karakter")
    private String sikayet;

    /** Hasta arama kutusu; kaydedilmez. */
    private String hastaMetin;

    public static RandevuForm of(Randevu r) {
        RandevuForm f = new RandevuForm();
        f.randevuId = r.randevuId();
        f.hastaId = r.hastaId();
        f.doktorId = r.doktorId();
        f.tarih = r.baslangic().toLocalDate();
        f.saat = r.baslangic().toLocalTime();
        f.sureDk = r.sureDk();
        f.sikayet = r.sikayet();
        return f;
    }
}
