package com.avijit.volumex.ui;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.avijit.volumex.R;

/**
 * Lightweight, Android-native vertical volume slider rendered with Canvas.
 * Inspired by system volume overlays: rounded translucent track, smooth
 * bottom-to-top level fill, optional muted state, reduced-motion awareness,
 * and full accessibility RangeInfo support.
 */
public class VerticalVolumeBar extends View {

    public interface OnVolumeBarChangeListener {
        void onProgressChanged(VerticalVolumeBar bar, int progress, boolean fromUser);
        void onStartTrackingTouch(VerticalVolumeBar bar);
        void onStopTrackingTouch(VerticalVolumeBar bar);
    }

    private int min = 0;
    private int max = 15;
    private int progress = 0;
    private float animatedFraction = 0f;
    private boolean muted = false;
    private boolean showIndicatorLine = true;
    private boolean isDragging = false;
    private float cornerRadiusPx = -1f;
    private float activeTrackWidthRatio = 1f;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint indicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final RectF fillRect = new RectF();

    private int trackColor = 0x991C1F24;
    private int trackBorderColor = 0x26FFFFFF;
    private int fillColor = 0xFFE6E9EE;
    private int fillMutedColor = 0x66A0A8B3;
    private int indicatorColor = 0xFF0A0B0D;

    private ValueAnimator fillAnimator;
    private OnVolumeBarChangeListener listener;
    private int touchSlop;
    private float downY;
    private float downX;
    private boolean touchMoved;
    private boolean hapticsEnabled = true;

    public VerticalVolumeBar(Context context) {
        this(context, null);
    }

    public VerticalVolumeBar(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public VerticalVolumeBar(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        if (attrs != null) {
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.VerticalVolumeBar);
            max = Math.max(1, a.getInt(R.styleable.VerticalVolumeBar_vvb_max, 15));
            progress = clamp(a.getInt(R.styleable.VerticalVolumeBar_vvb_progress, 0));
            trackColor = a.getColor(R.styleable.VerticalVolumeBar_vvb_trackColor, trackColor);
            fillColor = a.getColor(R.styleable.VerticalVolumeBar_vvb_fillColor, fillColor);
            fillMutedColor = a.getColor(R.styleable.VerticalVolumeBar_vvb_fillMutedColor, fillMutedColor);
            trackBorderColor = a.getColor(R.styleable.VerticalVolumeBar_vvb_trackBorderColor, trackBorderColor);
            indicatorColor = a.getColor(R.styleable.VerticalVolumeBar_vvb_indicatorColor, indicatorColor);
            showIndicatorLine = a.getBoolean(R.styleable.VerticalVolumeBar_vvb_showIndicator, true);
            cornerRadiusPx = a.getDimension(R.styleable.VerticalVolumeBar_vvb_cornerRadius, -1f);
            activeTrackWidthRatio = Math.max(0.25f, Math.min(1f,
                    a.getFloat(R.styleable.VerticalVolumeBar_vvb_trackWidthRatio, 1f)));
            a.recycle();
        }

        trackPaint.setStyle(Paint.Style.FILL);
        trackPaint.setColor(trackColor);

        trackBorderPaint.setStyle(Paint.Style.STROKE);
        trackBorderPaint.setStrokeWidth(dpToPx(0.8f));
        trackBorderPaint.setColor(trackBorderColor);

        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(fillColor);

        indicatorPaint.setStyle(Paint.Style.FILL);
        indicatorPaint.setColor(indicatorColor);

        animatedFraction = getTargetFraction();

        setFocusable(true);
        setClickable(true);
        if (getImportantForAccessibility() == IMPORTANT_FOR_ACCESSIBILITY_AUTO) {
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }
    }

    public void setOnVolumeBarChangeListener(@Nullable OnVolumeBarChangeListener listener) {
        this.listener = listener;
    }

    public void setHapticsEnabled(boolean enabled) {
        this.hapticsEnabled = enabled;
    }

    public int getMax() {
        return max;
    }

    public void setMax(int max) {
        int safeMax = Math.max(min + 1, max);
        if (this.max != safeMax) {
            this.max = safeMax;
            this.progress = clamp(this.progress);
            updateAnimatedFraction(false);
            invalidate();
        }
    }

    public int getMin() {
        return min;
    }

    public int getProgress() {
        return progress;
    }

    public void setProgress(int value) {
        setProgress(value, true);
    }

    public void setProgress(int value, boolean animate) {
        int clamped = clamp(value);
        if (this.progress == clamped && Math.abs(animatedFraction - getTargetFraction()) < 0.001f) {
            return;
        }
        this.progress = clamped;
        updateAnimatedFraction(animate && !isDragging && areAnimationsEnabled());
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED);
    }

    public boolean isMuted() {
        return muted;
    }

    public void setMuted(boolean muted) {
        if (this.muted != muted) {
            this.muted = muted;
            invalidate();
        }
    }

    public boolean isDragging() {
        return isDragging;
    }

    public void setFillColor(int color) {
        if (this.fillColor != color) {
            this.fillColor = color;
            invalidate();
        }
    }

    public void setTrackColor(int color) {
        if (this.trackColor != color) {
            this.trackColor = color;
            trackPaint.setColor(color);
            invalidate();
        }
    }

    private int clamp(int value) {
        return Math.max(min, Math.min(max, value));
    }

    private float getTargetFraction() {
        int span = Math.max(1, max - min);
        return (float) (progress - min) / span;
    }

    private void updateAnimatedFraction(boolean animate) {
        float target = getTargetFraction();
        if (fillAnimator != null) {
            fillAnimator.cancel();
            fillAnimator = null;
        }
        if (!animate || Math.abs(animatedFraction - target) < 0.002f) {
            animatedFraction = target;
            invalidate();
            return;
        }
        fillAnimator = ValueAnimator.ofFloat(animatedFraction, target);
        fillAnimator.setDuration(120);
        fillAnimator.setInterpolator(new DecelerateInterpolator());
        fillAnimator.addUpdateListener(anim -> {
            animatedFraction = (float) anim.getAnimatedValue();
            invalidate();
        });
        fillAnimator.start();
    }

    private boolean areAnimationsEnabled() {
        try {
            float scale = Settings.Global.getFloat(
                    getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1.0f
            );
            return scale > 0f;
        } catch (Exception e) {
            return true;
        }
    }

    private float dpToPx(float dp) {
        return dp * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (fillAnimator != null) {
            fillAnimator.cancel();
            fillAnimator = null;
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        int padL = getPaddingLeft();
        int padT = getPaddingTop();
        int padR = getPaddingRight();
        int padB = getPaddingBottom();

        float availW = Math.max(0f, getWidth() - padL - padR);
        float availH = Math.max(0f, getHeight() - padT - padB);
        if (availW <= 0f || availH <= 0f) return;

        float trackW = availW * activeTrackWidthRatio;
        float trackLeft = padL + (availW - trackW) * 0.5f;
        float trackRight = trackLeft + trackW;
        float trackTop = padT;
        float trackBottom = padT + availH;

        trackRect.set(trackLeft, trackTop, trackRight, trackBottom);
        float radius = (cornerRadiusPx >= 0f)
                ? Math.min(cornerRadiusPx, trackW * 0.5f)
                : trackW * 0.5f;

        // Draw track background
        trackPaint.setColor(trackColor);
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

        // Subtle clipped pill fill rising from bottom
        float clampedFraction = Math.max(0f, Math.min(1f, animatedFraction));
        if (clampedFraction > 0f) {
            int saveCount = canvas.save();
            android.graphics.Path clipPath = new android.graphics.Path();
            clipPath.addRoundRect(trackRect, radius, radius, android.graphics.Path.Direction.CW);
            canvas.clipPath(clipPath);

            float fillTop = trackBottom - (availH * clampedFraction);
            fillRect.set(trackLeft, fillTop, trackRight, trackBottom);
            fillPaint.setColor(muted ? fillMutedColor : fillColor);
            canvas.drawRect(fillRect, fillPaint);

            // Minimal crisp indicator line near top of fill when active
            if (showIndicatorLine && !muted && clampedFraction > 0.14f) {
                float barW = Math.min(trackW * 0.44f, dpToPx(16f));
                float barH = dpToPx(2.2f);
                float barY = fillTop + dpToPx(7f);
                if (barY + barH < trackBottom - dpToPx(6f)) {
                    float barLeft = (trackLeft + trackRight - barW) * 0.5f;
                    RectF ind = new RectF(barLeft, barY, barLeft + barW, barY + barH);
                    indicatorPaint.setColor(indicatorColor);
                    canvas.drawRoundRect(ind, barH * 0.5f, barH * 0.5f, indicatorPaint);
                }
            }

            canvas.restoreToCount(saveCount);
        }

        // Hairline translucent edge stroke for depth without heavy boxes
        if ((trackBorderColor >>> 24) != 0) {
            float inset = trackBorderPaint.getStrokeWidth() * 0.5f;
            trackRect.inset(inset, inset);
            canvas.drawRoundRect(trackRect, Math.max(0f, radius - inset), Math.max(0f, radius - inset), trackBorderPaint);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                touchMoved = false;
                isDragging = true;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (listener != null) {
                    listener.onStartTrackingTouch(this);
                }
                updateFromTouchY(event.getY(), true);
                return true;

            case MotionEvent.ACTION_MOVE:
                if (!touchMoved) {
                    float dy = Math.abs(event.getY() - downY);
                    float dx = Math.abs(event.getX() - downX);
                    if (dy > touchSlop || dx > touchSlop) {
                        touchMoved = true;
                    }
                }
                updateFromTouchY(event.getY(), true);
                return true;

            case MotionEvent.ACTION_UP:
                updateFromTouchY(event.getY(), true);
                isDragging = false;
                if (!touchMoved) {
                    performClick();
                }
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                if (listener != null) {
                    listener.onStopTrackingTouch(this);
                }
                return true;

            case MotionEvent.ACTION_CANCEL:
                isDragging = false;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                if (listener != null) {
                    listener.onStopTrackingTouch(this);
                }
                return true;
        }
        return super.onTouchEvent(event);
    }

    private void updateFromTouchY(float y, boolean fromUser) {
        int padT = getPaddingTop();
        int padB = getPaddingBottom();
        float availH = Math.max(1f, getHeight() - padT - padB);

        float ratio = 1f - ((y - padT) / availH);
        ratio = Math.max(0f, Math.min(1f, ratio));

        int newProgress = min + Math.round(ratio * (max - min));
        boolean changed = (newProgress != progress);

        if (fillAnimator != null) {
            fillAnimator.cancel();
            fillAnimator = null;
        }
        animatedFraction = ratio;
        progress = newProgress;
        invalidate();

        if (changed) {
            if (hapticsEnabled && fromUser) {
                if (newProgress == min || newProgress == max) {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
            }
            if (listener != null) {
                listener.onProgressChanged(this, newProgress, fromUser);
            }
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(@NonNull AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.SeekBar.class.getName());
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,
                min,
                max,
                progress
        ));
        if (isEnabled()) {
            if (progress < max) {
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
            }
            if (progress > min) {
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
            }
        }
    }

    @Override
    public boolean performAccessibilityAction(int action, @Nullable Bundle arguments) {
        if (super.performAccessibilityAction(action, arguments)) {
            return true;
        }
        if (!isEnabled()) return false;

        int target = progress;
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) {
            target = clamp(progress + 1);
        } else if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            target = clamp(progress - 1);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                && action == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId()
                && arguments != null
                && arguments.containsKey(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)) {
            target = clamp(Math.round(arguments.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)));
        } else {
            return false;
        }

        if (target != progress) {
            setProgress(target, true);
            if (listener != null) {
                listener.onProgressChanged(this, target, true);
            }
            return true;
        }
        return false;
    }
}
