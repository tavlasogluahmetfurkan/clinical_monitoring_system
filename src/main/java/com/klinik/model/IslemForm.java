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

    private boolean aktif = true;

    public static IslemForm of(Islem i) {
        IslemForm f = new IslemForm();
        f.id = i.islemId();
        f.ad = i.ad();
        f.bransId = i.bransId();
        f.ucret = i.ucret();
        f.aktif = i.aktif();
        return f;
    }
}
