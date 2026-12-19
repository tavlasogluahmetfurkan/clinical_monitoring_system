package com.klinik.config;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Bütün sayfalarda geçerli ortak davranışlar. */
@ControllerAdvice
public class WebAyarlari {

    /** Boş bırakılan metin alanları veritabanına NULL olarak gider. */
    @InitBinder
    void metinleriKirp(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @ModelAttribute("oturum")
    Oturum oturum(@AuthenticationPrincipal Oturum oturum) {
        return oturum;
    }

    /** Menüde açık sayfayı işaretlemek için */
    @ModelAttribute("yol")
    String yol(HttpServletRequest istek) {
        return istek.getRequestURI();
    }

    /** Trigger veya prosedür işlemi reddederse kullanıcı geldiği sayfada nedenini görür. */
    @ExceptionHandler(IsKuraliHatasi.class)
    String isKurali(IsKuraliHatasi e, HttpServletRequest istek, RedirectAttributes r) {
        r.addFlashAttribute("hata", e.getMessage());
        return "redirect:" + geldigiSayfa(istek);
    }

    /** Yalnızca yol kısmı kullanılır; böylece başka bir siteye yönlendirme yapılamaz. */
    private static String geldigiSayfa(HttpServletRequest istek) {
        try {
            URI u = URI.create(istek.getHeader("Referer"));
            String yol = u.getRawPath();
            if (yol == null || !yol.startsWith("/") || yol.startsWith("//")) return "/";
            return u.getRawQuery() == null ? yol : yol + "?" + u.getRawQuery();
        } catch (RuntimeException e) {
            return "/";
        }
    }
}
