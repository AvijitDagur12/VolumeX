package com.avijit.volumex.ui;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Build;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.core.content.ContextCompat;

import com.avijit.volumex.R;
import com.avijit.volumex.manager.VolumeManager;
import com.avijit.volumex.utils.PreferenceManager;
import com.google.android.material.button.MaterialButton;

/**
 * Manages the floating overlay assistant on top of other applications using WindowManager.
 * Features:
 * - Dynamic 3D shapes: Circle, Squircle, Capsule / Pill with automatic sizing.
 * - Live instant customization without stopping service or resetting position.
 * - Distinct 3D frosted glassmorphic expanded card style.
 * - Direct 0%, 50%, 100% volume presets with immediate feedback.
 * - Tactile image-based volume controls.
 * - Smooth expansion and collapse animations.
 */
public class FloatingViewManager implements VolumeManager.OnVolumeChangeListener {

    private static final String TAG = "FloatingViewManager";

    public interface OnFloatingViewDismissListener {
        void onDismiss();
    }

    private final Context context;
    private final Context themedContext;
    private final WindowManager windowManager;
    private final VolumeManager volumeManager;
    private final PreferenceManager preferenceManager;

    private View floatingRootView;
    private WindowManager.LayoutParams layoutParams;

    // View Components: Bubble
    private View layoutBubble;
    private ImageView ivBubbleIcon;
    private TextView tvBubblePercent;

    // View Components: Expanded Card
    private View layoutExpanded;
    private View layoutFloatingHeader;
    private View layoutHeaderDragArea;
    private ImageView ivHeaderIcon;
    private ImageButton btnFloatingClose;
    private ImageButton btnFloatingOpenApp;

    // Media Controls
    private TextView tvFloatingPercent;
    private SeekBar seekbarFloatingMedia;
    private MaterialButton btnFloatingMute;
    private ImageButton btnFloatingStepDown;
    private ImageButton btnFloatingStepUp;
    private TextView btnFloatingPreset0;
    private TextView btnFloatingPreset50;
    private TextView btnFloatingPreset100;

    // Voice Call Controls
    private ImageView ivFloatingCallIcon;
    private TextView tvFloatingCallStatus;
    private SeekBar seekbarFloatingCall;
    private TextView tvFloatingCallHint;
    private ImageButton btnFloatingCallStepDown;
    private ImageButton btnFloatingCallStepUp;

    private boolean isExpanded = false;
    private boolean isAttached = false;
    private boolean isUserTrackingMediaSeekBar = false;
    private boolean isUserTrackingCallSeekBar = false;
    private OnFloatingViewDismissListener dismissListener;

    public FloatingViewManager(Context context) {
        this.context = context;
        this.themedContext = new ContextThemeWrapper(context, R.style.Theme_VolumeX);
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        this.volumeManager = VolumeManager.getInstance(context);
        this.preferenceManager = PreferenceManager.getInstance(context);

        initializeView();
    }

    public void setDismissListener(OnFloatingViewDismissListener listener) {
        this.dismissListener = listener;
    }

    private void initializeView() {
        try {
            floatingRootView = LayoutInflater.from(themedContext).inflate(R.layout.layout_floating_volume, null);

            layoutBubble = floatingRootView.findViewById(R.id.layout_bubble);
            ivBubbleIcon = floatingRootView.findViewById(R.id.iv_bubble_icon);
            tvBubblePercent = floatingRootView.findViewById(R.id.tv_bubble_percent);

            layoutExpanded = floatingRootView.findViewById(R.id.layout_expanded);
            layoutFloatingHeader = floatingRootView.findViewById(R.id.layout_floating_header);
            layoutHeaderDragArea = floatingRootView.findViewById(R.id.layout_header_drag_area);
            ivHeaderIcon = floatingRootView.findViewById(R.id.iv_floating_header_icon);
            btnFloatingClose = floatingRootView.findViewById(R.id.btn_floating_close);
            btnFloatingOpenApp = floatingRootView.findViewById(R.id.btn_floating_open_app);

            // Media
            tvFloatingPercent = floatingRootView.findViewById(R.id.tv_floating_percent);
            seekbarFloatingMedia = floatingRootView.findViewById(R.id.seekbar_floating_media);
            btnFloatingMute = floatingRootView.findViewById(R.id.btn_floating_mute_toggle);
            btnFloatingStepDown = floatingRootView.findViewById(R.id.btn_floating_step_down);
            btnFloatingStepUp = floatingRootView.findViewById(R.id.btn_floating_step_up);
            btnFloatingPreset0 = floatingRootView.findViewById(R.id.btn_floating_preset_0);
            btnFloatingPreset50 = floatingRootView.findViewById(R.id.btn_floating_preset_50);
            btnFloatingPreset100 = floatingRootView.findViewById(R.id.btn_floating_preset_100);

            // Voice Call
            ivFloatingCallIcon = floatingRootView.findViewById(R.id.iv_floating_call_icon);
            tvFloatingCallStatus = floatingRootView.findViewById(R.id.tv_floating_call_status);
            seekbarFloatingCall = floatingRootView.findViewById(R.id.seekbar_floating_call);
            tvFloatingCallHint = floatingRootView.findViewById(R.id.tv_floating_call_hint);
            btnFloatingCallStepDown = floatingRootView.findViewById(R.id.btn_floating_call_step_down);
            btnFloatingCallStepUp = floatingRootView.findViewById(R.id.btn_floating_call_step_up);

            int layoutType;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                layoutType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
            } else {
                layoutType = WindowManager.LayoutParams.TYPE_PHONE;
            }

            int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;

            int bubbleWidthPx = dpToPx(preferenceManager.getBubbleWidthDp());
            int bubbleHeightPx = dpToPx(preferenceManager.getBubbleHeightDp());

            layoutParams = new WindowManager.LayoutParams(
                    bubbleWidthPx,
                    bubbleHeightPx,
                    layoutType,
                    flags,
                    PixelFormat.TRANSLUCENT
            );

            layoutParams.gravity = Gravity.TOP | Gravity.START;

            // Restore remembered position if available
            int defaultX = dpToPx(16);
            int defaultY = dpToPx(120);
            if (preferenceManager.hasSavedPosition()) {
                layoutParams.x = preferenceManager.getFloatingPositionX(defaultX);
                layoutParams.y = preferenceManager.getFloatingPositionY(defaultY);
            } else {
                layoutParams.x = defaultX;
                layoutParams.y = defaultY;
            }

            // Apply dynamic shape, size and opacity
            applyAppearanceInternal();

            setupBubbleTouchListener();
            setupHeaderDragListener();
            setupMediaControls();
            setupCallControls();

            updateMediaUIState(volumeManager.getMediaVolume(), volumeManager.getMaxMediaVolume(), volumeManager.getMediaVolumePercent());
            updateCallUIState(volumeManager.getVoiceCallVolume(), volumeManager.getMaxVoiceCallVolume());
        } catch (Exception e) {
            Log.e(TAG, "Error initializing floating overlay view", e);
        }
    }

    /**
     * Dynamically updates floating assistant shape, size, and opacity immediately
     * without stopping the service or resetting its position.
     */
    public void applyAppearance() {
        if (floatingRootView == null) return;
        floatingRootView.post(this::applyAppearanceInternal);
    }

    private void applyAppearanceInternal() {
        try {
            int widthPx = dpToPx(preferenceManager.getBubbleWidthDp());
            int heightPx = dpToPx(preferenceManager.getBubbleHeightDp());
            int bgRes = preferenceManager.getBubbleDrawableRes();
            float opacity = preferenceManager.getBubbleOpacity();

            if (layoutBubble != null) {
                layoutBubble.setBackgroundResource(bgRes);
                ViewGroup.LayoutParams lp = layoutBubble.getLayoutParams();
                if (lp != null) {
                    lp.width = widthPx;
                    lp.height = heightPx;
                    layoutBubble.setLayoutParams(lp);
                }
                layoutBubble.setAlpha(opacity);
            }

            if (!isExpanded && isAttached && layoutParams != null) {
                layoutParams.width = widthPx;
                layoutParams.height = heightPx;
                updateLayout();
                snapToEdge();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error applying appearance", e);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupBubbleTouchListener() {
        if (layoutBubble == null) return;
        final int touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        layoutBubble.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private boolean isMoving = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = layoutParams.x;
                        initialY = layoutParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        isMoving = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        int diffX = (int) (event.getRawX() - initialTouchX);
                        int diffY = (int) (event.getRawY() - initialTouchY);

                        if (Math.abs(diffX) > touchSlop || Math.abs(diffY) > touchSlop) {
                            isMoving = true;
                        }

                        if (isMoving) {
                            layoutParams.x = initialX + diffX;
                            layoutParams.y = initialY + diffY;
                            updateLayout();
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (!isMoving) {
                            preferenceManager.performHapticFeedback(layoutBubble, context);
                            expand();
                        } else {
                            snapToEdge();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupHeaderDragListener() {
        if (layoutHeaderDragArea == null) return;
        final int touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        layoutHeaderDragArea.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = layoutParams.x;
                        initialY = layoutParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        int diffX = (int) (event.getRawX() - initialTouchX);
                        int diffY = (int) (event.getRawY() - initialTouchY);

                        if (Math.abs(diffX) > touchSlop || Math.abs(diffY) > touchSlop) {
                            layoutParams.x = initialX + diffX;
                            layoutParams.y = initialY + diffY;
                            updateLayout();
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        preferenceManager.saveFloatingPosition(layoutParams.x, layoutParams.y);
                        return true;
                }
                return false;
            }
        });
    }

    private void snapToEdge() {
        if (layoutParams == null) return;
        int screenWidth = getScreenWidth();
        int bubbleWidth = (layoutBubble != null && layoutBubble.getWidth() > 0)
                ? layoutBubble.getWidth()
                : dpToPx(preferenceManager.getBubbleWidthDp());

        int middle = screenWidth / 2;
        int targetX = (layoutParams.x < middle) ? dpToPx(8) : (screenWidth - bubbleWidth - dpToPx(8));

        ValueAnimator animator = ValueAnimator.ofInt(layoutParams.x, targetX);
        animator.setDuration(220);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(animation -> {
            if (isAttached && !isExpanded) {
                layoutParams.x = (int) animation.getAnimatedValue();
                updateLayout();
            }
        });
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                preferenceManager.saveFloatingPosition(layoutParams.x, layoutParams.y);
            }
        });
        animator.start();
    }

    private int getScreenWidth() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && windowManager != null) {
            try {
                return windowManager.getCurrentWindowMetrics().getBounds().width();
            } catch (Exception ignored) {
            }
        }
        return context.getResources().getDisplayMetrics().widthPixels;
    }

    private int getScreenHeight() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && windowManager != null) {
            try {
                return windowManager.getCurrentWindowMetrics().getBounds().height();
            } catch (Exception ignored) {
            }
        }
        return context.getResources().getDisplayMetrics().heightPixels;
    }

    private int dpToPx(int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    private void setupMediaControls() {
        if (seekbarFloatingMedia != null) {
            seekbarFloatingMedia.setMax(volumeManager.getMaxMediaVolume());
            seekbarFloatingMedia.setProgress(volumeManager.getMediaVolume());

            seekbarFloatingMedia.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser) {
                        volumeManager.setMediaVolume(progress, false);
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                    isUserTrackingMediaSeekBar = true;
                    if (seekBar.getParent() != null) {
                        seekBar.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    isUserTrackingMediaSeekBar = false;
                    if (seekBar.getParent() != null) {
                        seekBar.getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    volumeManager.setMediaVolume(seekBar.getProgress(), false);
                }
            });
        }

        if (btnFloatingStepDown != null) {
            btnFloatingStepDown.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                volumeManager.stepMediaVolumeDown();
            });
        }
        if (btnFloatingStepUp != null) {
            btnFloatingStepUp.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                volumeManager.stepMediaVolumeUp();
            });
        }
        if (btnFloatingMute != null) {
            btnFloatingMute.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                volumeManager.toggleMediaMute();
            });
        }

        // Direct 0%, 50%, 100% volume presets (Requirement 4)
        if (btnFloatingPreset0 != null) {
            btnFloatingPreset0.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                volumeManager.setMediaVolumePercent(0);
            });
        }
        if (btnFloatingPreset50 != null) {
            btnFloatingPreset50.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                volumeManager.setMediaVolumePercent(50);
            });
        }
        if (btnFloatingPreset100 != null) {
            btnFloatingPreset100.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                volumeManager.setMediaVolumePercent(100);
            });
        }

        if (btnFloatingClose != null) {
            btnFloatingClose.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                collapse();
            });
        }

        if (btnFloatingOpenApp != null) {
            btnFloatingOpenApp.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                collapse();
                Intent intent = new Intent(context, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                context.startActivity(intent);
            });
        }
    }

    private void setupCallControls() {
        if (seekbarFloatingCall != null) {
            int max = volumeManager.getMaxVoiceCallVolume();
            int cur = volumeManager.getVoiceCallVolume();
            seekbarFloatingCall.setMax(max);
            seekbarFloatingCall.setProgress(cur);

            seekbarFloatingCall.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser) {
                        boolean success = volumeManager.setVoiceCallVolume(progress);
                        if (!success) {
                            seekBar.setProgress(volumeManager.getVoiceCallVolume());
                            if (!volumeManager.isVoiceCallActive()) {
                                Toast.makeText(context, R.string.call_inactive_hint, Toast.LENGTH_SHORT).show();
                            }
                        }
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                    isUserTrackingCallSeekBar = true;
                    if (seekBar.getParent() != null) {
                        seekBar.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    isUserTrackingCallSeekBar = false;
                    if (seekBar.getParent() != null) {
                        seekBar.getParent().requestDisallowInterceptTouchEvent(false);
                    }
                }
            });
        }

        if (btnFloatingCallStepDown != null) {
            btnFloatingCallStepDown.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                boolean success = volumeManager.stepVoiceCallVolumeDown();
                if (!success && !volumeManager.isVoiceCallActive()) {
                    Toast.makeText(context, R.string.call_inactive_hint, Toast.LENGTH_SHORT).show();
                }
            });
        }

        if (btnFloatingCallStepUp != null) {
            btnFloatingCallStepUp.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                boolean success = volumeManager.stepVoiceCallVolumeUp();
                if (!success && !volumeManager.isVoiceCallActive()) {
                    Toast.makeText(context, R.string.call_inactive_hint, Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    public void expand() {
        if (!isAttached || isExpanded || layoutBubble == null || layoutExpanded == null) return;
        isExpanded = true;

        int screenWidth = getScreenWidth();
        int screenHeight = getScreenHeight();
        int cardWidth = dpToPx(310);

        layoutBubble.setVisibility(View.GONE);
        layoutExpanded.setVisibility(View.VISIBLE);

        // Smooth 3D scale and fade transition
        layoutExpanded.setAlpha(0f);
        layoutExpanded.setScaleX(0.88f);
        layoutExpanded.setScaleY(0.88f);
        layoutExpanded.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(180)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        // Measure card dimensions
        floatingRootView.measure(
                View.MeasureSpec.makeMeasureSpec(cardWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        );
        int cardHeight = floatingRootView.getMeasuredHeight();
        if (cardHeight <= 0) {
            cardHeight = dpToPx(400);
        }

        layoutParams.width = cardWidth;
        layoutParams.height = cardHeight;

        // Horizontally clamp to screen
        if (layoutParams.x + cardWidth > screenWidth - dpToPx(10)) {
            layoutParams.x = Math.max(dpToPx(10), screenWidth - cardWidth - dpToPx(10));
        }
        // Vertically clamp to screen
        if (layoutParams.y + cardHeight > screenHeight - dpToPx(20)) {
            layoutParams.y = Math.max(dpToPx(20), screenHeight - cardHeight - dpToPx(20));
        }

        if (floatingRootView != null) {
            floatingRootView.requestLayout();
        }
        updateLayout();

        updateMediaUIState(volumeManager.getMediaVolume(), volumeManager.getMaxMediaVolume(), volumeManager.getMediaVolumePercent());
        updateCallUIState(volumeManager.getVoiceCallVolume(), volumeManager.getMaxVoiceCallVolume());
    }

    public void collapse() {
        if (!isAttached || !isExpanded || layoutBubble == null || layoutExpanded == null) return;
        isExpanded = false;

        final int bubbleWidth = dpToPx(preferenceManager.getBubbleWidthDp());
        final int bubbleHeight = dpToPx(preferenceManager.getBubbleHeightDp());

        layoutExpanded.animate()
                .alpha(0f)
                .scaleX(0.88f)
                .scaleY(0.88f)
                .setDuration(150)
                .withEndAction(() -> {
                    layoutExpanded.setVisibility(View.GONE);
                    layoutBubble.setVisibility(View.VISIBLE);
                    layoutBubble.setAlpha(0f);
                    layoutBubble.setScaleX(0.85f);
                    layoutBubble.setScaleY(0.85f);
                    layoutBubble.animate()
                            .alpha(preferenceManager.getBubbleOpacity())
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(160)
                            .start();

                    layoutParams.width = bubbleWidth;
                    layoutParams.height = bubbleHeight;

                    if (floatingRootView != null) {
                        floatingRootView.requestLayout();
                    }
                    updateLayout();
                    snapToEdge();
                })
                .start();

        updateMediaUIState(volumeManager.getMediaVolume(), volumeManager.getMaxMediaVolume(), volumeManager.getMediaVolumePercent());
    }

    public void show() {
        if (!isAttached && floatingRootView != null && windowManager != null) {
            try {
                windowManager.addView(floatingRootView, layoutParams);
                isAttached = true;
                volumeManager.addListener(this);
            } catch (Exception e) {
                Log.e(TAG, "Failed to add floating view to WindowManager", e);
                isAttached = false;
            }
        }
    }

    public void hide() {
        if (isAttached && floatingRootView != null && windowManager != null) {
            try {
                volumeManager.removeListener(this);
                windowManager.removeView(floatingRootView);
            } catch (Exception e) {
                Log.e(TAG, "Failed to remove floating view from WindowManager", e);
            } finally {
                isAttached = false;
                if (dismissListener != null) {
                    dismissListener.onDismiss();
                }
            }
        }
    }

    public boolean isShowing() {
        return isAttached;
    }

    private void updateLayout() {
        if (isAttached && floatingRootView != null && windowManager != null) {
            try {
                windowManager.updateViewLayout(floatingRootView, layoutParams);
            } catch (Exception e) {
                Log.e(TAG, "Failed to update floating view layout", e);
            }
        }
    }

    private void updateMediaUIState(int current, int max, int percent) {
        boolean isMuted = volumeManager.isMediaMuted();
        int displayPercent = isMuted ? 0 : percent;
        int displayVolume = isMuted ? 0 : current;

        if (tvBubblePercent != null) {
            tvBubblePercent.setText(displayPercent + "%");
        }
        int iconRes = isMuted ? R.drawable.ic_volume_mute : (displayPercent > 60 ? R.drawable.ic_volume_up : R.drawable.ic_volume_down);

        if (ivBubbleIcon != null) {
            ivBubbleIcon.setImageResource(iconRes);
        }
        if (ivHeaderIcon != null) {
            ivHeaderIcon.setImageResource(iconRes);
        }

        if (tvFloatingPercent != null) {
            tvFloatingPercent.setText(displayPercent + "%");
        }
        if (seekbarFloatingMedia != null) {
            seekbarFloatingMedia.setMax(max);
            if (!isUserTrackingMediaSeekBar && seekbarFloatingMedia.getProgress() != displayVolume) {
                seekbarFloatingMedia.setProgress(displayVolume);
            }
        }
        if (btnFloatingMute != null) {
            if (isMuted) {
                btnFloatingMute.setText(R.string.btn_unmute);
                btnFloatingMute.setIcon(ContextCompat.getDrawable(themedContext, R.drawable.ic_volume_up));
                btnFloatingMute.setStrokeColorResource(R.color.danger);
                btnFloatingMute.setTextColor(ContextCompat.getColor(themedContext, R.color.danger));
                btnFloatingMute.setIconTintResource(R.color.danger);
            } else {
                btnFloatingMute.setText(R.string.btn_mute);
                btnFloatingMute.setIcon(ContextCompat.getDrawable(themedContext, R.drawable.ic_volume_mute));
                btnFloatingMute.setStrokeColorResource(R.color.card_stroke);
                btnFloatingMute.setTextColor(ContextCompat.getColor(themedContext, R.color.text_primary));
                btnFloatingMute.setIconTintResource(R.color.text_secondary);
            }
        }

        // Highlight active direct preset in floating card
        updateFloatingPresetHighlight(displayPercent);
    }

    private void updateFloatingPresetHighlight(int percent) {
        highlightPreset(btnFloatingPreset0, percent == 0);
        highlightPreset(btnFloatingPreset50, percent >= 48 && percent <= 52);
        highlightPreset(btnFloatingPreset100, percent == 100);
    }

    private void highlightPreset(TextView btn, boolean active) {
        if (btn == null) return;
        if (active) {
            btn.setBackgroundResource(R.drawable.bg_preset_button_active);
            btn.setTextColor(ContextCompat.getColor(themedContext, R.color.white));
        } else {
            btn.setBackgroundResource(R.drawable.bg_preset_button);
            btn.setTextColor(ContextCompat.getColor(themedContext, R.color.text_secondary));
        }
    }

    private void updateCallUIState(int current, int max) {
        boolean callActive = volumeManager.isVoiceCallActive();
        int percent = (max > 0) ? (int) Math.round(((double) current / max) * 100) : 0;

        if (tvFloatingCallStatus != null) {
            if (callActive) {
                tvFloatingCallStatus.setText(context.getString(R.string.call_in_progress) + " (" + percent + "%)");
                tvFloatingCallStatus.setTextColor(ContextCompat.getColor(themedContext, R.color.secondary));
            } else {
                tvFloatingCallStatus.setText(percent + "%");
                tvFloatingCallStatus.setTextColor(ContextCompat.getColor(themedContext, R.color.text_secondary));
            }
        }

        if (tvFloatingCallHint != null) {
            if (callActive) {
                tvFloatingCallHint.setText(R.string.call_in_progress);
                tvFloatingCallHint.setTextColor(ContextCompat.getColor(themedContext, R.color.secondary));
            } else {
                tvFloatingCallHint.setText(R.string.call_inactive_label);
                tvFloatingCallHint.setTextColor(ContextCompat.getColor(themedContext, R.color.text_muted));
            }
        }

        if (seekbarFloatingCall != null) {
            seekbarFloatingCall.setMax(max);
            if (!isUserTrackingCallSeekBar && seekbarFloatingCall.getProgress() != current) {
                seekbarFloatingCall.setProgress(current);
            }
        }
    }

    @Override
    public void onMediaVolumeChanged(int currentVolume, int maxVolume, int percent) {
        if (floatingRootView != null) {
            floatingRootView.post(() -> updateMediaUIState(currentVolume, maxVolume, percent));
        }
    }

    @Override
    public void onStreamVolumeChanged(int streamType, int currentVolume, int maxVolume) {
        if (streamType == AudioManager.STREAM_VOICE_CALL && floatingRootView != null) {
            floatingRootView.post(() -> updateCallUIState(currentVolume, maxVolume));
        }
    }

    public void destroy() {
        hide();
    }
}
