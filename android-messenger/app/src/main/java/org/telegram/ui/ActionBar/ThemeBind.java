/*
 * Rozhinagram compatibility binding for imported Telegram Android cells.
 */
package org.telegram.ui.ActionBar;

import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.widget.ImageView;
import android.widget.TextView;

public final class ThemeBind {
    private ThemeBind() {}

    public static void textColor(TextView view, int key) {
        if (view != null) view.setTextColor(Theme.getColor(view, key));
    }

    public static void colorFilter(ImageView view, int key, PorterDuff.Mode mode) {
        if (view != null) view.setColorFilter(new PorterDuffColorFilter(Theme.getColor(view, key), mode));
    }
}
