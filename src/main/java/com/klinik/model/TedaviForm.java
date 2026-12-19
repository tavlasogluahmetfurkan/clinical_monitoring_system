package com.klinik.model;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class TedaviForm {
    @NotNull(message = "Tanıyı girin") @Size(max = 250, message = "En fazla 250 karakter")
    private String tani;

    @Size(max = 5000, message = "En fazla 5000 karakter")
    private String notlar;
}
