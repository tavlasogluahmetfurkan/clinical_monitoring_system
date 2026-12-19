package com.klinik.web;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.depo.*;
import com.klinik.model.DoktorForm;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/doktorlar")
public class DoktorController {
    private final DoktorDepo doktorlar;
    private final TanimDepo tanimlar;
    private final PasswordEncoder sifreleyici;

    public DoktorController(DoktorDepo doktorlar, TanimDepo tanimlar, PasswordEncoder sifreleyici) {
        this.doktorlar = doktorlar;
        this.tanimlar = tanimlar;
        this.sifreleyici = sifreleyici;
    }

    @GetMapping
    public String liste(Model m) {
        m.addAttribute("doktorlar", doktorlar.hepsi());
        return "yonetim/doktorlar";
    }

    @GetMapping("/yeni")
    public String yeni(Model m) {
        return form(new DoktorForm(), m);
    }

    @GetMapping("/{id}/duzenle")
    public String duzenle(@PathVariable int id, Model m) {
        return form(DoktorForm.of(doktorlar.bul(id).orElseThrow(Bulunamadi::new)), m);
    }

    @PostMapping
    public String ekle(@Valid @ModelAttribute("form") DoktorForm form, BindingResult hatalar, Model m, RedirectAttributes r) {
        form.setId(null);
        if (form.getSifre() == null) hatalar.rejectValue("sifre", "bos", "İlk şifreyi belirleyin");
        return kaydet(form, hatalar, m, r);
    }

    @PostMapping("/{id}")
    public String guncelle(@PathVariable int id, @Valid @ModelAttribute("form") DoktorForm form, BindingResult hatalar,
                           Model m, RedirectAttributes r) {
        form.setId(id);
        return kaydet(form, hatalar, m, r);
    }

    private String kaydet(DoktorForm form, BindingResult hatalar, Model m, RedirectAttributes r) {
        if (hatalar.hasErrors()) return form(form, m);
        String hash = form.getSifre() == null ? null : sifreleyici.encode(form.getSifre());
        try {
            if (form.getId() == null) doktorlar.ekle(form, hash);
            else doktorlar.guncelle(form.getId(), form, hash);
        } catch (IsKuraliHatasi e) {
            m.addAttribute("hata", e.getMessage());
            return form(form, m);
        }
        r.addFlashAttribute("mesaj", "Doktor kaydedildi.");
        return "redirect:/doktorlar";
    }

    @PostMapping("/{id}/sil")
    public String sil(@PathVariable int id, RedirectAttributes r) {
        r.addFlashAttribute("mesaj", "SILINDI".equals(doktorlar.sil(id))
                ? "Doktor silindi."
                : "Doktorun geçmiş kayıtları olduğu için silinmedi, hesabı kapatıldı.");
        return "redirect:/doktorlar";
    }

    private String form(DoktorForm form, Model m) {
        m.addAttribute("form", form);
        m.addAttribute("branslar", tanimlar.hepsi(TanimDepo.Tur.BRANS));
        m.addAttribute("unvanlar", List.of("Dr.", "Uzm. Dr.", "Op. Dr.", "Doç. Dr.", "Prof. Dr."));
        return "yonetim/doktor-form";
    }
}
