package com.klinik.web;

import com.klinik.config.IsKuraliHatasi;
import com.klinik.depo.*;
import com.klinik.model.*;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Hasta hesabıyla girenlerin sayfaları. Adreslerde hasta numarası yoktur; başka birinin
 * tedavi veya fatura numarası yazılırsa veritabanı satır döndürmez ve sayfa "bulunamadı" der.
 */
@Controller
@RequestMapping("/benim")
public class PortalController {
    private final PortalDepo portal;
    private final RandevuDepo randevular;
    private final DoktorDepo doktorlar;

    public PortalController(PortalDepo portal, RandevuDepo randevular, DoktorDepo doktorlar) {
        this.portal = portal;
        this.randevular = randevular;
        this.doktorlar = doktorlar;
    }

    @GetMapping
    public String ozet(Model m) {
        m.addAttribute("h", portal.ben().orElseThrow(Bulunamadi::new));
        m.addAttribute("alerjiler", portal.alerjilerim());
        m.addAttribute("yaklasanlar", portal.yaklasanlar());
        List<Fatura> faturalar = portal.faturalarim();
        m.addAttribute("acikFaturalar", faturalar.stream().filter(f -> f.kalan().signum() > 0).toList());
        m.addAttribute("borc", faturalar.stream().map(Fatura::kalan).reduce(BigDecimal.ZERO, BigDecimal::add));
        m.addAttribute("sonTedaviler", portal.tedavilerim().stream().limit(3).toList());
        return "benim/ozet";
    }

    @GetMapping("/randevular")
    public String randevularim(Model m) {
        m.addAttribute("randevular", portal.randevularim());
        return "benim/randevular";
    }

    @GetMapping("/randevular/yeni")
    public String randevuAlFormu(Model m) {
        HastaRandevuForm f = new HastaRandevuForm();
        f.setTarih(LocalDate.now());
        return form(f, m);
    }

    /** "Boş saatleri göster" (adim=saatler) yalnızca saat listesini yeniler; düğme adı yoksa randevu alınır. */
    @PostMapping("/randevular")
    public String randevuAl(@Valid @ModelAttribute("form") HastaRandevuForm form, BindingResult hatalar,
                            @RequestParam(required = false) String adim, Model m, RedirectAttributes r) {
        if (adim != null) {
            m.asMap().remove(BindingResult.MODEL_KEY_PREFIX + "form");
            return form(form, m);
        }
        if (hatalar.hasErrors()) return form(form, m);
        try {
            portal.randevuAl(form.getDoktorId(), form.getTarih().atTime(form.getSaat()), form.getSikayet());
        } catch (IsKuraliHatasi e) {
            m.addAttribute("hata", e.getMessage());
            return form(form, m);
        }
        r.addFlashAttribute("mesaj", "Randevunuz alındı.");
        return "redirect:/benim";
    }

    @PostMapping("/randevular/{id}/iptal")
    public String randevuIptal(@PathVariable int id, RedirectAttributes r) {
        portal.randevuIptal(id);
        r.addFlashAttribute("mesaj", "Randevunuz iptal edildi.");
        return "redirect:/benim/randevular";
    }

    @GetMapping("/tedaviler")
    public String tedavilerim(Model m) {
        m.addAttribute("tedaviler", portal.tedavilerim());
        return "benim/tedaviler";
    }

    @GetMapping("/tedaviler/{id}")
    public String tedavi(@PathVariable int id, Model m) {
        m.addAttribute("t", portal.tedavi(id).orElseThrow(Bulunamadi::new));
        m.addAttribute("kalemler", portal.tedaviKalemleri(id));
        m.addAttribute("recete", portal.recete(id));
        return "benim/tedavi";
    }

    @GetMapping("/faturalar")
    public String faturalarim(Model m) {
        m.addAttribute("faturalar", portal.faturalarim());
        return "benim/faturalar";
    }

    @GetMapping("/faturalar/{id}")
    public String fatura(@PathVariable int id, Model m) {
        Fatura f = portal.fatura(id).orElseThrow(Bulunamadi::new);
        m.addAttribute("f", f);
        m.addAttribute("kalemler", portal.tedaviKalemleri(f.tedaviId()));
        m.addAttribute("odemeler", portal.odemeler(id));
        return "benim/fatura";
    }

    private String form(HastaRandevuForm form, Model m) {
        m.addAttribute("form", form);
        m.addAttribute("doktorlar", doktorlar.aktifler());
        boolean saatlerHazir = form.getDoktorId() != null && form.getTarih() != null;
        List<LocalTime> saatler = new ArrayList<>();
        if (saatlerHazir) {
            saatler.addAll(randevular.bosSaatler(form.getDoktorId(), form.getTarih(), HastaRandevuForm.SURE_DK, null));
        }
        if (form.getSaat() != null && !saatler.contains(form.getSaat())) form.setSaat(null);
        m.addAttribute("saatler", saatler);
        m.addAttribute("saatlerHazir", saatlerHazir);
        m.addAttribute("sonGun", LocalDate.now().plusDays(60));
        return "benim/randevu-al";
    }
}
