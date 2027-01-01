/*
 * Small layout-parameter bridge for imported Telegram Android cell sources.
 */
package org.telegram.ui.Components;

import android.view.Gravity;
import android.widget.FrameLayout;

import org.telegram.messenger.AndroidUtilities;

public final class LayoutHelper {
    public static final int MATCH_PARENT = -1;
    public static final int WRAP_CONTENT = -2;

    private LayoutHelper() {}

    public static FrameLayout.LayoutParams createFrame(int width, int height, int gravity,
            float left, float top, float right, float bottom) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                width < 0 ? width : AndroidUtilities.dp(width),
                height < 0 ? height : AndroidUtilities.dp(height),
                gravity);
        params.setMargins(AndroidUtilities.dp(left), AndroidUtilities.dp(top),
                AndroidUtilities.dp(right), AndroidUtilities.dp(bottom));
        return params;
    }
}
