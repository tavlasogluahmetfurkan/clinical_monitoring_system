package com.klinik.web;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.config.Oturum;
import com.klinik.depo.HastaDepo;
import com.klinik.model.KayitForm;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

/** Klinikte kaydı olan hastanın kendi giriş hesabını oluşturması. */
@Controller
@RequestMapping("/kayit")
public class KayitController {
    private final HastaDepo hastalar;
    private final PasswordEncoder sifreleyici;

    public KayitController(HastaDepo hastalar, PasswordEncoder sifreleyici) {
        this.hastalar = hastalar;
        this.sifreleyici = sifreleyici;
    }

    @GetMapping
    public String form(@AuthenticationPrincipal Oturum oturum, Model m) {
        if (oturum != null) return "redirect:/";
        m.addAttribute("form", new KayitForm());
        return "kayit";
    }

    @PostMapping
    public String kaydet(@Valid @ModelAttribute("form") KayitForm form, BindingResult hatalar, Model m) {
        if (form.getSifre() != null && !form.getSifre().equals(form.getSifreTekrar())) {
            hatalar.rejectValue("sifreTekrar", "farkli", "Şifreler birbirini tutmuyor");
        }
        if (hatalar.hasErrors()) return "kayit";
        try {
            hastalar.kayitOl(form.getTcNo(), form.getDogumTarihi(), form.getKullaniciAdi(), sifreleyici.encode(form.getSifre()));
        } catch (IsKuraliHatasi e) {
            m.addAttribute("hata", e.getMessage());
            return "kayit";
        }
        return "redirect:/giris?kayit";
    }
}
