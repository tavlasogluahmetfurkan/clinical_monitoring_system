package com.klinik.model;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import lombok.Data;

@Data
public class IslemForm {
    private Integer id;

    @NotNull(message = "İşlem adını girin") @Size(max = 120, message = "En fazla 120 karakter")
    private String ad;

    private Integer bransId;

    @NotNull(message = "Ücreti girin") @DecimalMin(value = "0.01", message = "Ücret sıfırdan büyük olmalı")
    @Digits(integer = 8, fraction = 2, message = "Ücret en fazla iki ondalıklı olabilir")
    private BigDecimal ucret;

    @NotNull(message = "Ortalama süreyi girin") @Min(value = 5, message = "En az 5 dakika") @Max(value = 240, message = "En fazla 240 dakika")
    private Integer sureDk = 30;

    @NotNull(message = "Diş kuralını seçin") @Pattern(regexp = "YOK|DIS|CEKIM|EKSIK", message = "Diş kuralını seçin")
    private String disKurali = "DIS";

    @Size(max = 250, message = "En fazla 250 karakter")
    private String aciklama;

    private boolean aktif = true;

    public static IslemForm of(Islem i) {
        IslemForm f = new IslemForm();
        f.id = i.islemId();
        f.ad = i.ad();
        f.bransId = i.bransId();
        f.ucret = i.ucret();
        f.sureDk = i.sureDk();
        f.disKurali = i.disKurali();
        f.aciklama = i.aciklama();
        f.aktif = i.aktif();
        return f;
    }
}
