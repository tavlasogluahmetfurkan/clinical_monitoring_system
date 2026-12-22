package com.klinik.model;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

/** Hastanın kendine aldığı randevu. Hasta seçilmez (oturumdan bulunur), süre her zaman 30 dakikadır. */
@Data
public class HastaRandevuForm {
    public static final int SURE_DK = 30;

    @NotNull(message = "Doktor seçin")
    private Integer doktorId;

    @NotNull(message = "Tarih seçin")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate tarih;

    @NotNull(message = "Saat seçin")
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime saat;

    @Size(max = 500, message = "En fazla 500 karakter")
    private String sikayet;
}
