package com.klinik.web;

import com.klinik.config.Oturum;
import com.klinik.depo.*;
import com.klinik.model.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

/** Giriş ve günlük randevu çizelgesi. */
@Controller
public class PanelController {
    private final RandevuDepo randevular;
    private final DoktorDepo doktorlar;
    private final PlanDepo planlar;
    private final SeansDepo seanslar;

    public PanelController(RandevuDepo randevular, DoktorDepo doktorlar, PlanDepo planlar, SeansDepo seanslar) {
        this.randevular = randevular;
        this.doktorlar = doktorlar;
        this.planlar = planlar;
        this.seanslar = seanslar;
    }

    /** Çizelgede bir randevunun yeri; birim, saat 09:00'dan itibaren dakikadır. */
    public record Kutu(Randevu r, int bas, int sure) {}

    @GetMapping("/giris")
    public String giris(@AuthenticationPrincipal Oturum oturum) {
        return oturum != null ? "redirect:/" : "giris";
    }

    @GetMapping("/")
    public String panel(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tarih,
                        @AuthenticationPrincipal Oturum oturum, Model m) {
        if (oturum.hastaMu()) return "redirect:/benim";
        LocalDate gun = tarih == null ? LocalDate.now() : tarih;
        List<Randevu> liste = randevular.gunun(gun).stream()
                .filter(r -> !oturum.doktorMu() || r.doktorId().equals(oturum.getDoktorId())).toList();

        Map<Integer, List<Kutu>> kutular = liste.stream()
                .filter(r -> !"IPTAL".equals(r.durum()))
                .map(r -> new Kutu(r, r.baslangic().getHour() * 60 + r.baslangic().getMinute() - 540, r.sureDk()))
                .collect(Collectors.groupingBy(k -> k.r().doktorId()));
        // Pasif hekim, yalnızca o gün randevusu varsa sütun alır.
        List<Doktor> sutunlar = doktorlar.hepsi().stream()
                .filter(d -> d.aktif() || kutular.containsKey(d.doktorId()))
                .filter(d -> !oturum.doktorMu() || d.doktorId().equals(oturum.getDoktorId())).toList();

        int simdi = LocalTime.now().toSecondOfDay() / 60 - 540;
        m.addAttribute("gun", gun);
        m.addAttribute("bugunMu", gun.equals(LocalDate.now()));
        m.addAttribute("simdi", gun.equals(LocalDate.now()) && simdi >= 0 && simdi <= 540 ? simdi : null);
        m.addAttribute("sutunlar", sutunlar);
        m.addAttribute("kutular", kutular);
        m.addAttribute("toplam", liste.size());
        m.addAttribute("sayilar", liste.stream().collect(Collectors.groupingBy(Randevu::durum, Collectors.counting())));
        m.addAttribute("onayBekleyenler", planlar.onayBekleyenler(oturum.doktorMu() ? oturum.getDoktorId() : null));
        if (oturum.doktorMu()) {
            m.addAttribute("eksikler", seanslar.kapatilmamislar(oturum.getDoktorId()));
        } else {
            m.addAttribute("borclular", planlar.borclular(6));
            m.addAttribute("borcToplami", planlar.borcToplami());
        }
        return "panel";
    }
}
