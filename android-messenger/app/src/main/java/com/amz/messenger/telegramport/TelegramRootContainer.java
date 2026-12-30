/*
 * Derived from Telegram Android DrawerLayoutContainer.java.
 *
 * Original upstream:
 *   Telegram Android, TMessagesProj/src/main/java/org/telegram/ui/ActionBar/DrawerLayoutContainer.java
 *   Revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 * Licensed under GNU GPL v. 2 or later.
 *
 * Rozhinagram adaptation:
 * - Removes ActionBarLayout, INavigationLayout, AndroidUtilities and Telegram logging/build dependencies.
 * - Keeps the root-container measurement/layout and inset-forwarding role.
 * - The child is the existing Rozhinagram Compose host; navigation and backend remain app-owned.
 */
package com.amz.messenger.telegramport;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Native root host adapted from Telegram's drawer container.
 *
 * It is deliberately presentation-only: it does not create Telegram accounts,
 * fragments, controllers, networking, or protocol state.
 */
public final class TelegramRootContainer extends FrameLayout {
    private boolean inLayout;
    private final Paint internalNavigationBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private @Nullable WindowInsetsCompat lastWindowInsets;
    private @NonNull Insets systemInsets = Insets.NONE;
    private @NonNull Insets systemAndImeInsets = Insets.NONE;

    public TelegramRootContainer(@NonNull Context context) {
        super(context);
        setWillNotDraw(false);
        ViewCompat.setOnApplyWindowInsetsListener(this, this::onApplyWindowInsetsCompat);
        setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        );
    }

    @Override
    public void requestLayout() {
        if (!inLayout) {
            super.requestLayout();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec);
        final int height = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(
            resolveSize(width, widthMeasureSpec),
            resolveSize(height, heightMeasureSpec)
        );

        final int availableWidth = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        final int availableHeight = Math.max(0, height - getPaddingTop() - getPaddingBottom());
        for (int i = 0; i < getChildCount(); i++) {
            final View child = getChildAt(i);
            if (child.getVisibility() == GONE) {
                continue;
            }
            final MarginLayoutParams lp = (MarginLayoutParams) child.getLayoutParams();
            final int childWidth = Math.max(0, availableWidth - lp.leftMargin - lp.rightMargin);
            final int childHeight = lp.height > 0
                ? lp.height
                : Math.max(0, availableHeight - lp.topMargin - lp.bottomMargin);
            child.measure(
                MeasureSpec.makeMeasureSpec(childWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(childHeight, MeasureSpec.EXACTLY)
            );
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        inLayout = true;
        try {
            for (int i = 0; i < getChildCount(); i++) {
                final View child = getChildAt(i);
                if (child.getVisibility() == GONE) {
                    continue;
                }
                final MarginLayoutParams lp = (MarginLayoutParams) child.getLayoutParams();
                final int childLeft = getPaddingLeft() + lp.leftMargin;
                final int childTop = getPaddingTop() + lp.topMargin;
                child.layout(
                    childLeft,
                    childTop,
                    childLeft + child.getMeasuredWidth(),
                    childTop + child.getMeasuredHeight()
                );
            }
        } finally {
            inLayout = false;
        }
    }

    @Override
    public void addView(View child, int index, ViewGroup.LayoutParams params) {
        super.addView(child, index, params);
        if (lastWindowInsets != null) {
            ViewCompat.dispatchApplyWindowInsets(child, lastWindowInsets);
        }
    }

    @NonNull
    private WindowInsetsCompat onApplyWindowInsetsCompat(
        @NonNull View ignored,
        @NonNull WindowInsetsCompat insets
    ) {
        lastWindowInsets = insets;
        systemInsets = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
        );
        final Insets imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime());
        systemAndImeInsets = Insets.of(
            Math.max(systemInsets.left, imeInsets.left),
            systemInsets.top,
            Math.max(systemInsets.right, imeInsets.right),
            Math.max(systemInsets.bottom, imeInsets.bottom)
        );

        for (int i = 0; i < getChildCount(); i++) {
            ViewCompat.dispatchApplyWindowInsets(getChildAt(i), insets);
        }
        requestLayout();
        invalidate();
        return WindowInsetsCompat.CONSUMED;
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        super.dispatchDraw(canvas);
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }

    public Paint getInternalNavigationBarPaint() {
        return internalNavigationBarPaint;
    }

    public void setInternalNavigationBarColor(int color) {
        if (internalNavigationBarPaint.getColor() != color) {
            internalNavigationBarPaint.setColor(color);
            invalidate();
            for (int i = 0; i < getChildCount(); i++) {
                getChildAt(i).invalidate();
            }
        }
    }

    @NonNull
    public Insets getSystemInsets() {
        return systemInsets;
    }

    @NonNull
    public Insets getSystemAndImeInsets() {
        return systemAndImeInsets;
    }
}
