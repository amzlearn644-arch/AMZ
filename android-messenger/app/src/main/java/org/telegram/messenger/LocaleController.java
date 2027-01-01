/*
 * Rozhinagram locale bridge for Telegram-derived Android View cells.
 */
package org.telegram.messenger;

import java.util.Locale;

public final class LocaleController {
    public static volatile boolean isRTL = isDefaultRtl();

    private LocaleController() {}

    private static boolean isDefaultRtl() {
        String language = Locale.getDefault().getLanguage();
        return "fa".equals(language) || "ar".equals(language) || "ur".equals(language);
    }
}
