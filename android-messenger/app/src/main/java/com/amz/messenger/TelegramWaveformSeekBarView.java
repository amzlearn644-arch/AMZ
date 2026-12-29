package com.amz.messenger;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/**
 * Focused adaptation of Telegram Android's SeekBarWaveform drawing and touch
 * model. Telegram message/player dependencies are replaced with a small
 * waveform/progress API so it can drive Rozhinagram's Media3 player.
 */
public final class TelegramWaveformSeekBarView extends View {
    public interface Listener {
        void onDragStarted();
        void onProgressChanged(float progress);
        void onDragFinished(float progress);
    }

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
        playedPaint.setStyle(Paint.Style.FILL);
        unplayedPaint.setStyle(Paint.Style.FILL);
    }

    public void setListener(Listener value) {
        listener = value;
    }

    public void setWaveform(int[] values) {
        if (values == null) {
            waveform = new int[0];
        } else {
            waveform = values.clone();
            for (int i = 0; i < waveform.length; i++) {
                waveform[i] = Math.max(0, Math.min(31, waveform[i]));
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
        int height = resolveSize(desiredHeight, heightMeasureSpec);
        int width = resolveSize(getSuggestedMinimumWidth(), widthMeasureSpec);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (waveform.length == 0 || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }

        final float step = getWidth() / (float) waveform.length;
        final float barWidth = Math.max(dp(1), Math.min(dp(2), step * 0.66f));
        final float centerY = getHeight() / 2f;
        final float maxHalfHeight = getHeight() * 0.34f;
        final float minHeight = dp(2);
        final float playedUntil = getWidth() * progress;

        for (int i = 0; i < waveform.length; i++) {
            float normalized = waveform[i] / 31f;
            float barHeight = minHeight + normalized * (maxHalfHeight * 2f - minHeight);
            float x = (i + 0.5f) * step;
            barRect.set(
                x - barWidth / 2f,
                centerY - barHeight / 2f,
                x + barWidth / 2f,
                centerY + barHeight / 2f
            );
            canvas.drawRoundRect(barRect, barWidth / 2f, barWidth / 2f,
                x <= playedUntil ? playedPaint : unplayedPaint);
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
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                if (listener != null) {
                    listener.onDragStarted();
                }
                updateFromTouch(event.getX());
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    updateFromTouch(event.getX());
                    return true;
                }
                return false;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    updateFromTouch(event.getX());
                    dragging = false;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                    if (listener != null) {
                        listener.onDragFinished(progress);
                    }
                    performClick();
                    return true;
                }
                return false;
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
