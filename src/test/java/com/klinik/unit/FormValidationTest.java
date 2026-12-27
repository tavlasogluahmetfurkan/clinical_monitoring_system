package com.klinik.unit;

import static org.assertj.core.api.Assertions.assertThat;

import com.klinik.model.HastaForm;
import com.klinik.model.KayitForm;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Unit test: formlardaki alan kuralları (Bean Validation). Veritabanı ve sunucu gerekmez. */
@DisplayName("Unit: form doğrulama")
class FormValidationTest {
    private final Validator dogrulayici = Validation.buildDefaultValidatorFactory().getValidator();

    private static HastaForm gecerliHasta() {
        HastaForm f = new HastaForm();
        f.setTcNo("10000000146");
        f.setAd("Ayşe");
        f.setSoyad("Yılmaz");
        f.setDogumTarihi(LocalDate.of(1990, 5, 4));
        f.setCinsiyet("K");
        f.setTelefon("05551234567");
        return f;
    }

    private Set<String> hataliAlanlar(Object form) {
        return dogrulayici.validate(form).stream()
                .map(ConstraintViolation::getPropertyPath).map(Object::toString)
                .collect(java.util.stream.Collectors.toSet());
    }

    @Test
    @DisplayName("Eksiksiz hasta formu geçer")
    void gecerliHastaFormu() {
        assertThat(hataliAlanlar(gecerliHasta())).isEmpty();
    }

    @Test
    @DisplayName("Telefon 0 ile başlayan 11 rakam değilse reddedilir")
    void hataliTelefon() {
        HastaForm f = gecerliHasta();
        f.setTelefon("5551234567");
        assertThat(hataliAlanlar(f)).containsExactly("telefon");
    }

    @Test
    @DisplayName("Doğum tarihi gelecekte olamaz")
    void gelecekDogumTarihi() {
        HastaForm f = gecerliHasta();
        f.setDogumTarihi(LocalDate.now().plusDays(1));
        assertThat(hataliAlanlar(f)).containsExactly("dogumTarihi");
    }

    @Test
    @DisplayName("Kayıt formunda kullanıcı adı küçük harfe çevrilir (Türkçe İ dahil)")
    void kullaniciAdiKucukHarf() {
        KayitForm f = new KayitForm();
        f.setKullaniciAdi("AHMET");
        assertThat(f.getKullaniciAdi()).isEqualTo("ahmet");
        f.setKullaniciAdi("İLKER");
        assertThat(f.getKullaniciAdi()).isEqualTo("ilker");
    }

    @Test
    @DisplayName("Kayıt formunda kısa şifre ve hatalı T.C. reddedilir")
    void kayitFormuHatalari() {
        KayitForm f = new KayitForm();
        f.setTcNo("01234567890");
        f.setDogumTarihi(LocalDate.of(1990, 1, 1));
        f.setKullaniciAdi("ahmet");
        f.setSifre("1234");
        assertThat(hataliAlanlar(f)).containsExactlyInAnyOrder("tcNo", "sifre");
    }
}
