/*
 * Rozhinagram theme bridge consumed by imported Telegram Android cells.
 * Theme values are resolved from Rozhinagram's persisted appearance settings.
 * This is not Telegram's original theme engine.
 */
package org.telegram.ui.ActionBar;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

public final class Theme {
    public static final int key_windowBackgroundWhiteBlackText = 1;
    public static final int key_windowBackgroundWhiteGrayText2 = 2;
    public static final int key_windowBackgroundWhiteGrayIcon = 3;
    public static final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    static {
        dividerPaint.setColor(0x1F888888);
        dividerPaint.setStrokeWidth(1f);
    }

    private Theme() {}

    public static int getColor(int key) {
        return resolve(null, key);
    }

    public static int getColor(int key, Object ignored) {
        return resolve(null, key);
    }

    public static int getColor(View view, int key) {
        return resolve(view == null ? null : view.getContext(), key);
    }

    private static int resolve(Context context, int key) {
        boolean dark = false;
        if (context != null) {
            dark = context.getSharedPreferences("amz_ui_preferences", Context.MODE_PRIVATE)
                    .getBoolean("dark_theme", true);
        }
        switch (key) {
            case key_windowBackgroundWhiteBlackText:
                return dark ? Color.WHITE : Color.rgb(32, 32, 32);
            case key_windowBackgroundWhiteGrayText2:
                return dark ? 0xFFA8B2BC : 0xFF777777;
            case key_windowBackgroundWhiteGrayIcon:
                return dark ? 0xFF9AA8B5 : 0xFF7A858F;
            default:
                return dark ? Color.WHITE : Color.BLACK;
        }
    }
}
