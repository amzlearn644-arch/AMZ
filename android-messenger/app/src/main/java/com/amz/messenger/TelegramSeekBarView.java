/*
 * Rozhinagram adaptation of Telegram Android's SeekBar.java.
 *
 * Upstream: https://github.com/TelegramMessenger/Telegram-Android
 * Upstream file: TMessagesProj/src/main/java/org/telegram/ui/Components/SeekBar.java
 * Pinned upstream revision: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7
 * Upstream project license: GNU GPL v2 or later.
 * Copyright (C) Nikolai Kudashov, 2013-2018.
 *
 * This adaptation retains Telegram's custom thumb geometry, buffered/progress
 * track drawing, drag hit-area and animated thumb radius. Telegram-only
 * timestamp/caption parsing and message-model dependencies are intentionally
 * excluded; playback is controlled by Rozhinagram's Media3 player.
 */
package com.amz.messenger;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

public final class TelegramSeekBarView extends View {
    public interface Listener {
        void onDragStarted();
        void onProgressChanged(float progress);
        void onDragFinished(float progress);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private final int thumbWidth;
    private int lineHeight;
    private int backgroundColor = 0x557A8A99;
    private int bufferedColor = 0x887A8A99;
    private int progressColor = 0xFF55A9E8;
    private int thumbColor = 0xFFFFFFFF;
    private int selectedBackgroundColor = 0x557A8A99;
    private float progress;
    private float bufferedProgress;
    private float draggingX;
    private float touchOffset;
    private float radius;
    private long lastFrameTime;
    private boolean dragging;
    private boolean selected;
    private Listener listener;

    public TelegramSeekBarView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        thumbWidth = dp(24);
        lineHeight = dp(2);
        radius = dp(6);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setFocusable(true);
        setContentDescription("Audio playback position");
    }

    private int dp(float value) {
        return (int) (value * density + 0.5f);
    }

    public void setListener(Listener value) {
        listener = value;
    }

    public void setColors(int background, int buffered, int played, int thumb, int selectedTrack) {
        backgroundColor = background;
        bufferedColor = buffered;
        progressColor = played;
        thumbColor = thumb;
        selectedBackgroundColor = selectedTrack;
        invalidate();
    }

    public void setSelectedTrack(boolean value) {
        selected = value;
        invalidate();
    }

    public void setProgress(float value) {
        progress = clamp(value);
        if (!dragging) invalidate();
    }

    public float getProgress() {
        return progress;
    }

    public void setBufferedProgress(float value) {
        bufferedProgress = clamp(value);
        invalidate();
    }

    private float trackWidth() {
        return Math.max(1, getWidth() - thumbWidth);
    }

    private float thumbX() {
        return progress * trackWidth();
    }

    private float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        float left = thumbWidth / 2f;
        float right = width - thumbWidth / 2f;
        float centerY = height / 2f;
        float activeX = dragging ? draggingX : thumbX();
        float radiusTrack = thumbWidth / 2f;

        rect.set(left, centerY - lineHeight / 2f, right, centerY + lineHeight / 2f);
        paint.setColor(selected ? selectedBackgroundColor : backgroundColor);
        canvas.drawRoundRect(rect, radiusTrack, radiusTrack, paint);

        if (bufferedProgress > 0f) {
            rect.set(left, centerY - lineHeight / 2f,
                    left + bufferedProgress * trackWidth(), centerY + lineHeight / 2f);
            paint.setColor(selected ? selectedBackgroundColor : bufferedColor);
            canvas.drawRoundRect(rect, radiusTrack, radiusTrack, paint);
        }

        rect.set(left, centerY - lineHeight / 2f, left + activeX,
                centerY + lineHeight / 2f);
        paint.setColor(progressColor);
        canvas.drawRoundRect(rect, radiusTrack, radiusTrack, paint);

        float targetRadius = dp(dragging ? 8 : 6);
        if (Math.abs(radius - targetRadius) > 0.1f) {
            long now = SystemClock.elapsedRealtime();
            long delta = lastFrameTime == 0 ? 16 : Math.min(32, Math.max(1, now - lastFrameTime));
            float step = dp(1) * (delta / 60f);
            radius += radius < targetRadius ? step : -step;
            if ((targetRadius - radius) * (targetRadius - (radius + (radius < targetRadius ? step : -step))) < 0) {
                radius = targetRadius;
            }
            radius = radius < targetRadius ? Math.min(radius, targetRadius) : Math.max(radius, targetRadius);
            postInvalidateOnAnimation();
            lastFrameTime = now;
        }
        paint.setColor(thumbColor);
        canvas.drawCircle(left + activeX, centerY, radius, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        float addition = (getHeight() - thumbWidth) / 2f;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (x < -addition || x > getWidth() + addition || y < 0 || y > getHeight()) return false;
                float thumbCenter = thumbWidth / 2f + thumbX();
                float hitRadius = thumbWidth / 2f + addition;
                if (x < thumbCenter - hitRadius || x > thumbCenter + hitRadius) {
                    progress = clamp((x - thumbWidth / 2f) / trackWidth());
                }
                dragging = true;
                draggingX = progress * trackWidth();
                touchOffset = x - (thumbWidth / 2f + draggingX);
                if (listener != null) {
                    listener.onDragStarted();
                    listener.onProgressChanged(progress);
                }
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) return false;
                float moveCenterX = Math.max(thumbWidth / 2f,
                        Math.min(getWidth() - thumbWidth / 2f, x - touchOffset));
                draggingX = moveCenterX - thumbWidth / 2f;
                progress = clamp(draggingX / trackWidth());
                if (listener != null) listener.onProgressChanged(progress);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!dragging) return false;
                if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                    float upCenterX = Math.max(thumbWidth / 2f,
                            Math.min(getWidth() - thumbWidth / 2f, x - touchOffset));
                    draggingX = upCenterX - thumbWidth / 2f;
                    progress = clamp(draggingX / trackWidth());
                    if (listener != null) listener.onProgressChanged(progress);
                }
                dragging = false;
                if (listener != null) listener.onDragFinished(progress);
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                invalidate();
                performClick();
                return true;
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredHeight = dp(32);
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = resolveSize(desiredHeight, heightMeasureSpec);
        setMeasuredDimension(width, height);
    }
}
