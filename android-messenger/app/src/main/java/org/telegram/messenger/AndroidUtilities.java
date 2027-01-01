/*
 * Minimal Rozhinagram compatibility bridge for upstream Telegram UI cells.
 * This is integration support, not Telegram source.
 */
package org.telegram.messenger;

import android.content.res.Resources;

public final class AndroidUtilities {
    private AndroidUtilities() {}
    public static int dp(float value) {
        return (int) (value * Resources.getSystem().getDisplayMetrics().density + 0.5f);
    }
    public static int dp(int value) {
        return dp((float) value);
    }
}
