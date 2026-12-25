package com.klinik.model;

import jakarta.validation.constraints.*;
import lombok.Data;

/** Tedavi planının hekimin yazdığı kısmı. Hasta ve hekim oluşturulurken belirlenir, sonra değişmez. */
@Data
public class PlanForm {
    @NotNull(message = "Tanıyı girin") @Size(max = 250, message = "En fazla 250 karakter")
    private String tani;

    @Size(max = 5000, message = "En fazla 5000 karakter")
    private String notlar;

    public static PlanForm of(Plan p) {
        PlanForm f = new PlanForm();
        f.tani = p.tani();
        f.notlar = p.notlar();
        return f;
    }
}
