/*
 * Rozhinagram compatibility bridge. The app's text pipeline already handles
 * Unicode emoji; this method preserves upstream cell API compatibility.
 */
package org.telegram.messenger;

import android.graphics.Paint;

public final class Emoji {
    private Emoji() {}
    public static CharSequence replaceEmoji(CharSequence value, Paint.FontMetricsInt metrics, boolean createNew) {
        return value == null ? "" : value;
    }
}
