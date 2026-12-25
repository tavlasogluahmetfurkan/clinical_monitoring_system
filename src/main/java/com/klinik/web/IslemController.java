package com.klinik.web;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.depo.*;
import com.klinik.model.IslemForm;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Tedavi türleri ve fiyat listesi */
@Controller
@RequestMapping("/islemler")
public class IslemController {
    private final IslemDepo islemler;
    private final TanimDepo tanimlar;

    public IslemController(IslemDepo islemler, TanimDepo tanimlar) {
        this.islemler = islemler;
        this.tanimlar = tanimlar;
    }

    @GetMapping
    public String liste(Model m) {
        m.addAttribute("islemler", islemler.hepsi());
        return "yonetim/islemler";
    }

    @GetMapping("/yeni")
    public String yeni(Model m) {
        return form(new IslemForm(), m);
    }

    @GetMapping("/{id}/duzenle")
    public String duzenle(@PathVariable int id, Model m) {
        return form(IslemForm.of(islemler.bul(id).orElseThrow(Bulunamadi::new)), m);
    }

    @PostMapping
    public String ekle(@Valid @ModelAttribute("form") IslemForm form, BindingResult hatalar, Model m, RedirectAttributes r) {
        form.setId(null);
        return kaydet(form, hatalar, m, r);
    }

    @PostMapping("/{id}")
    public String guncelle(@PathVariable int id, @Valid @ModelAttribute("form") IslemForm form, BindingResult hatalar,
                           Model m, RedirectAttributes r) {
        form.setId(id);
        return kaydet(form, hatalar, m, r);
    }

    private String kaydet(IslemForm form, BindingResult hatalar, Model m, RedirectAttributes r) {
        if (hatalar.hasErrors()) return form(form, m);
        try {
            if (form.getId() == null) islemler.ekle(form);
            else islemler.guncelle(form.getId(), form);
        } catch (IsKuraliHatasi e) {
            m.addAttribute("hata", e.getMessage());
            return form(form, m);
        }
        r.addFlashAttribute("mesaj", "Tedavi türü kaydedildi.");
        return "redirect:/islemler";
    }

    @PostMapping("/{id}/sil")
    public String sil(@PathVariable int id, RedirectAttributes r) {
        r.addFlashAttribute("mesaj", "SILINDI".equals(islemler.sil(id))
                ? "Tedavi türü silindi."
                : "Tedavi türü planlarda kullanıldığı için silinmedi, kullanımdan kaldırıldı.");
        return "redirect:/islemler";
    }

    private String form(IslemForm form, Model m) {
        m.addAttribute("form", form);
        m.addAttribute("branslar", tanimlar.hepsi(TanimDepo.Tur.BRANS));
        return "yonetim/islem-form";
    }
}
