package com.klinik.web;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.config.Oturum;
import com.klinik.depo.KullaniciDepo;
import com.klinik.model.KullaniciForm;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class KullaniciController {
    private final KullaniciDepo kullanicilar;
    private final PasswordEncoder sifreleyici;

    public KullaniciController(KullaniciDepo kullanicilar, PasswordEncoder sifreleyici) {
        this.kullanicilar = kullanicilar;
        this.sifreleyici = sifreleyici;
    }

    @GetMapping("/kullanicilar")
    public String liste(Model m) {
        m.addAttribute("kullanicilar", kullanicilar.hepsi());
        return "yonetim/kullanicilar";
    }

    @GetMapping("/kullanicilar/yeni")
    public String yeni(Model m) {
        m.addAttribute("form", new KullaniciForm());
        return "yonetim/kullanici-form";
    }

    @GetMapping("/kullanicilar/{id}/duzenle")
    public String duzenle(@PathVariable int id, Model m) {
        m.addAttribute("form", KullaniciForm.of(kullanicilar.bul(id).orElseThrow(Bulunamadi::new)));
        return "yonetim/kullanici-form";
    }

    @PostMapping("/kullanicilar")
    public String ekle(@Valid @ModelAttribute("form") KullaniciForm form, BindingResult hatalar, Model m, RedirectAttributes r) {
        form.setId(null);
        if (form.getSifre() == null) hatalar.rejectValue("sifre", "bos", "İlk şifreyi belirleyin");
        return kaydet(form, hatalar, m, r);
    }

    @PostMapping("/kullanicilar/{id}")
    public String guncelle(@PathVariable int id, @Valid @ModelAttribute("form") KullaniciForm form, BindingResult hatalar,
                           Model m, RedirectAttributes r) {
        form.setId(id);
        return kaydet(form, hatalar, m, r);
    }

    private String kaydet(KullaniciForm form, BindingResult hatalar, Model m, RedirectAttributes r) {
        if (hatalar.hasErrors()) return "yonetim/kullanici-form";
        String hash = form.getSifre() == null ? null : sifreleyici.encode(form.getSifre());
        try {
            if (form.getId() == null) kullanicilar.ekle(form, hash);
            else kullanicilar.guncelle(form.getId(), form, hash);
        } catch (IsKuraliHatasi e) {
            m.addAttribute("hata", e.getMessage());
            return "yonetim/kullanici-form";
        }
        r.addFlashAttribute("mesaj", "Kullanıcı kaydedildi.");
        return "redirect:/kullanicilar";
    }

    @PostMapping("/kullanicilar/{id}/sil")
    public String sil(@PathVariable int id, RedirectAttributes r) {
        kullanicilar.sil(id);
        r.addFlashAttribute("mesaj", "Kullanıcı silindi.");
        return "redirect:/kullanicilar";
    }

    @GetMapping("/sifre")
    public String sifre() {
        return "sifre";
    }

    @PostMapping("/sifre")
    public String sifreDegistir(@RequestParam(required = false) String eski, @RequestParam(required = false) String yeni,
                                @RequestParam(required = false) String tekrar,
                                @AuthenticationPrincipal Oturum o, RedirectAttributes r) {
        if (eski == null || !sifreleyici.matches(eski, kullanicilar.sifreHash(o.getKullaniciId()))) {
            throw new IsKuraliHatasi("Şu anki şifreniz doğru değil.");
        }
        if (yeni == null || yeni.length() < 8 || yeni.length() > 72) {
            throw new IsKuraliHatasi("Yeni şifre en az 8 karakter olmalı.");
        }
        if (!yeni.equals(tekrar)) {
            throw new IsKuraliHatasi("Yeni şifreler birbirini tutmuyor.");
        }
        kullanicilar.sifreDegistir(o.getKullaniciId(), sifreleyici.encode(yeni));
        r.addFlashAttribute("mesaj", "Şifreniz değiştirildi.");
        return "redirect:/sifre";
    }
}
