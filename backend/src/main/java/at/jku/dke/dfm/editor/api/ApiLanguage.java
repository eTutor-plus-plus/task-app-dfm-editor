package at.jku.dke.dfm.editor.api;

import java.util.List;
import java.util.Locale;

/**
 * The language of the texts the API returns, taken from the {@code Accept-Language} header. English is the default.
 */
final class ApiLanguage {
    private static final List<Locale> SUPPORTED = List.of(Locale.ENGLISH, Locale.GERMAN);

    private ApiLanguage() {
    }

    /**
     * @param acceptLanguage the value of the {@code Accept-Language} header, may be {@code null}
     * @return German or English; English if the header is absent, invalid or asks for another language only
     */
    static Locale resolve(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return Locale.ENGLISH;
        }
        try {
            var match = Locale.lookup(Locale.LanguageRange.parse(acceptLanguage), SUPPORTED);
            return match == null ? Locale.ENGLISH : match;
        } catch (IllegalArgumentException exception) {
            return Locale.ENGLISH;
        }
    }

    static boolean isGerman(Locale locale) {
        return Locale.GERMAN.getLanguage().equals(locale.getLanguage());
    }
}
