package com.klinik.web;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.config.Oturum;
import com.klinik.depo.*;
import com.klinik.model.*;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/hastalar")
public class HastaController {
    private final HastaDepo hastalar;
    private final RandevuDepo randevular;
    private final TedaviDepo tedaviler;
    private final FaturaDepo faturalar;
    private final TanimDepo tanimlar;

    public HastaController(HastaDepo hastalar, RandevuDepo randevular, TedaviDepo tedaviler,
                           FaturaDepo faturalar, TanimDepo tanimlar) {
        this.hastalar = hastalar;
        this.randevular = randevular;
        this.tedaviler = tedaviler;
        this.faturalar = faturalar;
        this.tanimlar = tanimlar;
    }

    @GetMapping
    public String liste(@RequestParam(required = false) String q, @RequestParam(defaultValue = "false") boolean arsiv,
                        @RequestParam(defaultValue = "0") int sayfa, Model m) {
        m.addAttribute("sayfa", hastalar.ara(q, arsiv, sayfa));
        m.addAttribute("q", q);
        m.addAttribute("arsiv", arsiv);
        return "hasta/liste";
    }

    /** Randevu formundaki hasta arama kutusu için */
    @GetMapping("/ara")
    @ResponseBody
    public List<Secenek> ara(@RequestParam(required = false) String q) {
        return hastalar.ara(q, false, 0).icerik().stream().map(HastaController::etiketli).toList();
    }

    static Secenek etiketli(Hasta h) {
        return new Secenek(h.hastaId(), h.tamAd() + ", " + h.telefon());
    }

    @GetMapping("/{id}")
    public String ayrinti(@PathVariable int id, @AuthenticationPrincipal Oturum oturum, Model m) {
        m.addAttribute("h", hastalar.bul(id).orElseThrow(Bulunamadi::new));
        m.addAttribute("alerjiler", hastalar.alerjileri(id));
        m.addAttribute("randevular", randevular.hastanin(id));
        // Tıbbi kayıtları sekreter, mali kayıtları doktor görmez.
        if (!"SEKRETER".equals(oturum.getRol())) m.addAttribute("tedaviler", tedaviler.hastanin(id));
        if (!oturum.doktorMu()) m.addAttribute("faturalar", faturalar.hastanin(id));
        return "hasta/ayrinti";
    }

    @GetMapping("/yeni")
    public String yeni(Model m) {
        return form(new HastaForm(), m);
    }

    @GetMapping("/{id}/duzenle")
    public String duzenle(@PathVariable int id, Model m) {
        Hasta h = hastalar.bul(id).orElseThrow(Bulunamadi::new);
        return form(HastaForm.of(h, hastalar.alerjileri(id).stream().map(Secenek::id).toList()), m);
    }

    @PostMapping
    public String ekle(@Valid @ModelAttribute("form") HastaForm form, BindingResult hatalar, Model m, RedirectAttributes r) {
        if (hatalar.hasErrors()) return form(form, m);
        try {
            int id = hastalar.ekle(form);
            r.addFlashAttribute("mesaj", "Hasta kaydedildi.");
            return "redirect:/hastalar/" + id;
        } catch (IsKuraliHatasi e) {
            m.addAttribute("hata", e.getMessage());
            return form(form, m);
        }
    }

    @PostMapping("/{id}")
    public String guncelle(@PathVariable int id, @Valid @ModelAttribute("form") HastaForm form, BindingResult hatalar,
                           Model m, RedirectAttributes r) {
        form.setHastaId(id);
        if (hatalar.hasErrors()) return form(form, m);
        try {
            hastalar.guncelle(id, form);
            r.addFlashAttribute("mesaj", "Hasta bilgileri güncellendi.");
            return "redirect:/hastalar/" + id;
        } catch (IsKuraliHatasi e) {
            m.addAttribute("hata", e.getMessage());
            return form(form, m);
        }
    }

    @PostMapping("/{id}/sil")
    public String sil(@PathVariable int id, RedirectAttributes r) {
        r.addFlashAttribute("mesaj", "SILINDI".equals(hastalar.sil(id))
                ? "Hasta silindi."
                : "Hastanın geçmiş kayıtları olduğu için silinmedi, arşive taşındı.");
        return "redirect:/hastalar";
    }

    private String form(HastaForm form, Model m) {
        m.addAttribute("form", form);
        m.addAttribute("iller", tanimlar.iller());
        m.addAttribute("alerjiler", tanimlar.hepsi(TanimDepo.Tur.ALERJI));
        m.addAttribute("kanGruplari", List.of("A+", "A-", "B+", "B-", "AB+", "AB-", "0+", "0-"));
        return "hasta/form";
    }
}
