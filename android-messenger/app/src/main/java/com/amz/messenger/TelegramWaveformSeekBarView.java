/*
 * Rozhinagram adaptation of Telegram Android's SeekBarWaveform.java.
 *
 * Upstream: https://github.com/TelegramMessenger/Telegram-Android
 * Pinned upstream revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 * Upstream path: TMessagesProj/src/main/java/org/telegram/ui/Components/SeekBarWaveform.java
 * Copyright (C) Nikolai Kudashov, 2013-2018.
 * Licensed under GNU GPL v2 or later.
 *
 * Retains Telegram's 5-bit amplitude scale, width-dependent 3dp bar sampling,
 * rounded waveform bars, played/unplayed coloring and drag-to-seek behavior.
 * The upstream MessageObject/MediaController/Theme dependencies are replaced
 * with a small API backed by Rozhinagram's Media3 player and Supabase message
 * metadata. Keep the upstream license and notices when redistributing.
 */
package com.amz.messenger;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

public final class TelegramWaveformSeekBarView extends View {
    public interface Listener {
        void onDragStarted();
        void onProgressChanged(float progress);
        void onDragFinished(float progress);
    }

    private static final int MAX_SAMPLE = 31;
    private static final float BAR_STEP_DP = 3f;
    private static final float BAR_WIDTH_DP = 2f;
    private static final float MAX_HALF_HEIGHT_DP = 7f;

    private final Paint playedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unplayedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF barRect = new RectF();
    private int[] waveform = new int[0];
    private float progress;
    private boolean dragging;
    private Listener listener;

    public TelegramWaveformSeekBarView(Context context) {
        super(context);
        setFocusable(true);
        setClickable(true);
        setContentDescription("Audio waveform playback position");
        playedPaint.setStyle(Paint.Style.FILL);
        unplayedPaint.setStyle(Paint.Style.FILL);
    }

    public void setListener(Listener value) {
        listener = value;
    }

    public void setWaveform(int[] values) {
        if (values == null || values.length == 0) {
            waveform = new int[0];
        } else {
            waveform = values.clone();
            for (int i = 0; i < waveform.length; i++) {
                waveform[i] = Math.max(0, Math.min(MAX_SAMPLE, waveform[i]));
            }
        }
        invalidate();
    }

    public void setColors(int played, int unplayed) {
        playedPaint.setColor(played);
        unplayedPaint.setColor(unplayed);
        invalidate();
    }

    public void setProgress(float value) {
        progress = clamp(value);
        invalidate();
    }

    public float getProgress() {
        return progress;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredHeight = dp(38);
        int desiredWidth = getSuggestedMinimumWidth();
        int width = resolveSize(desiredWidth, widthMeasureSpec);
        int height = resolveSize(desiredHeight, heightMeasureSpec);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (waveform.length == 0 || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }

        // Telegram recalculates the number of bars from the available width.
        // Resampling this way preserves the upstream 3dp rhythm on narrow and
        // wide message bubbles instead of stretching a fixed 64-bar bitmap.
        final int barCount = Math.max(1, (int) (getWidth() / dp(BAR_STEP_DP)));
        final float step = getWidth() / (float) barCount;
        final float barWidth = Math.min(dp(BAR_WIDTH_DP), step);
        final float centerY = getHeight() / 2f;
        final float maxHalfHeight = Math.min(dp(MAX_HALF_HEIGHT_DP), getHeight() * 0.42f);
        final float minHeight = Math.max(1f, dp(1f));
        final float playedUntil = getWidth() * progress;

        for (int i = 0; i < barCount; i++) {
            // Match Telegram's width-dependent sample-to-bar mapping: samples
            // are distributed across the available bar slots, repeating a
            // sample when the view is wider than the stored waveform.
            int sampleIndex = Math.min(
                waveform.length - 1,
                (int) (((long) i * waveform.length) / barCount)
            );
            float normalized = waveform[sampleIndex] / (float) MAX_SAMPLE;
            float halfHeight = Math.max(minHeight / 2f, normalized * maxHalfHeight);
            float x = (i + 0.5f) * step;

            barRect.set(
                x - barWidth / 2f,
                centerY - halfHeight,
                x + barWidth / 2f,
                centerY + halfHeight
            );
            canvas.drawRoundRect(
                barRect,
                barWidth / 2f,
                barWidth / 2f,
                x <= playedUntil ? playedPaint : unplayedPaint
            );
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (waveform.length == 0 || getWidth() <= 0) {
                    return false;
                }
                dragging = true;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (listener != null) {
                    listener.onDragStarted();
                }
                updateFromTouch(event.getX());
                return true;

            case MotionEvent.ACTION_MOVE:
                if (!dragging) return false;
                updateFromTouch(event.getX());
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!dragging) return false;
                if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                    updateFromTouch(event.getX());
                }
                dragging = false;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                if (listener != null) {
                    listener.onDragFinished(progress);
                }
                performClick();
                return true;

            default:
                return dragging;
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private void updateFromTouch(float x) {
        progress = clamp(x / Math.max(1f, getWidth()));
        if (listener != null) {
            listener.onProgressChanged(progress);
        }
        invalidate();
    }

    private float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
