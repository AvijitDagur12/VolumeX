package com.avijit.volumex.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.core.content.ContextCompat;

import com.avijit.volumex.R;
import com.avijit.volumex.manager.VolumeManager;
import com.avijit.volumex.utils.PreferenceManager;

/**
 * Ultra-compact, Android-native vertical floating volume controller.
 * - Collapsed: minimal translucent edge handle (or compact circle / rounded icon).
 * - Expanded: narrow vertical Media pill (no branding, no title, no heavy box).
 * - Active call: adds a companion vertical Call pill ONLY when AudioManager
 *   reports MODE_IN_CALL or MODE_IN_COMMUNICATION.
 * - Supports left and right screen edges, swipe-inward open, swipe-outward dismiss,
 *   drag-to-reposition, auto-hide inactivity timer, display cutout insets,
 *   and system reduced-motion preferences.
 */
public class FloatingViewManager implements
        VolumeManager.OnVolumeChangeListener,
        VolumeManager.OnCallStateChangeListener {

    private static final String TAG = "FloatingViewManager";
    private static final long AUTO_HIDE_DELAY_MS = 4500L;

    public interface OnFloatingViewDismissListener {
        void onDismiss();
    }

    private final Context context;
    private final Context themedContext;
    private final WindowManager windowManager;
    private final VolumeManager volumeManager;
    private final PreferenceManager preferenceManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private View floatingRootView;
    private WindowManager.LayoutParams layoutParams;
    private ValueAnimator snapAnimator;

    // Collapsed Edge Handle
    private View layoutBubble;
    private View layoutEdgeHandleContent;
    private View layoutBubbleContent;
    private ImageView ivBubbleIcon;
    private TextView tvBubblePercent;

    // Expanded Vertical Pills
    private LinearLayout layoutExpanded;
    private View layoutFloatingMediaSection;
    private VerticalVolumeBar vbarFloatingMedia;
    private ImageButton btnFloatingMute;
    private ImageButton btnFloatingStepDown;
    private ImageButton btnFloatingStepUp;
    private ImageButton btnFloatingClose;

    // Companion Vertical Call Pill (revealed strictly during real active calls)
    private View layoutFloatingCallSection;
    private VerticalVolumeBar vbarFloatingCall;
    private ImageButton btnFloatingCallStepDown;
    private ImageButton btnFloatingCallStepUp;

    private boolean isExpanded = false;
    private boolean isAttached = false;
    private boolean isAnimating = false;
    private boolean isDockedLeft = false;
    private boolean isCallModeVisible = false;
    private boolean isUserTrackingMedia = false;
    private boolean isUserTrackingCall = false;
    private OnFloatingViewDismissListener dismissListener;

    private final Runnable autoHideRunnable;

    public FloatingViewManager(Context context) {
        this.context = context;
        this.themedContext = new ContextThemeWrapper(context, R.style.Theme_VolumeX);
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        this.volumeManager = VolumeManager.getInstance(context);
        this.preferenceManager = PreferenceManager.getInstance(context);
        this.isDockedLeft = preferenceManager.isDockedLeft();
        this.autoHideRunnable = () -> {
            if (isExpanded && !isUserTrackingMedia && !isUserTrackingCall
                    && preferenceManager.isAutoHideEnabled()) {
                collapse();
            }
        };

        initializeView();
    }

    public void setDismissListener(OnFloatingViewDismissListener listener) {
        this.dismissListener = listener;
    }

    private void initializeView() {
        try {
            floatingRootView = LayoutInflater.from(themedContext).inflate(R.layout.layout_floating_volume, null);

            // Collapsed Handle
            layoutBubble = floatingRootView.findViewById(R.id.layout_bubble);
            layoutEdgeHandleContent = floatingRootView.findViewById(R.id.layout_edge_handle_content);
            layoutBubbleContent = floatingRootView.findViewById(R.id.layout_bubble_content);
            ivBubbleIcon = floatingRootView.findViewById(R.id.iv_bubble_icon);
            tvBubblePercent = floatingRootView.findViewById(R.id.tv_bubble_percent);

            // Expanded Vertical Controls
            layoutExpanded = floatingRootView.findViewById(R.id.layout_expanded);
            layoutFloatingMediaSection = floatingRootView.findViewById(R.id.layout_floating_media_section);
            vbarFloatingMedia = floatingRootView.findViewById(R.id.vbar_floating_media);
            btnFloatingMute = floatingRootView.findViewById(R.id.btn_floating_mute_toggle);
            btnFloatingStepDown = floatingRootView.findViewById(R.id.btn_floating_step_down);
            btnFloatingStepUp = floatingRootView.findViewById(R.id.btn_floating_step_up);
            btnFloatingClose = floatingRootView.findViewById(R.id.btn_floating_close);

            // Optional Call Pill
            layoutFloatingCallSection = floatingRootView.findViewById(R.id.layout_floating_call_section);
            vbarFloatingCall = floatingRootView.findViewById(R.id.vbar_floating_call);
            btnFloatingCallStepDown = floatingRootView.findViewById(R.id.btn_floating_call_step_down);
            btnFloatingCallStepUp = floatingRootView.findViewById(R.id.btn_floating_call_step_up);

            int layoutType = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;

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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutParams.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }

            int screenWidth = getScreenWidth();
            int screenHeight = getScreenHeight();
            int defaultY = Math.round(screenHeight * 0.42f);

            if (preferenceManager.hasSavedPosition()) {
                int savedX = preferenceManager.getFloatingPositionX(screenWidth);
                int savedY = preferenceManager.getFloatingPositionY(defaultY);
                isDockedLeft = savedX < (screenWidth / 2);
                layoutParams.x = getEdgeTargetX(isDockedLeft, screenWidth, bubbleWidthPx);
                layoutParams.y = clampY(savedY, screenHeight, bubbleHeightPx);
            } else {
                isDockedLeft = false;
                preferenceManager.setDockedLeft(false);
                layoutParams.x = getEdgeTargetX(false, screenWidth, bubbleWidthPx);
                layoutParams.y = clampY(defaultY, screenHeight, bubbleHeightPx);
            }

            applyAppearanceInternal();
            setupBubbleTouchListener();
            setupSwipeDismissListener();
            setupMediaControls();
            setupCallControls();

            updateCallModeVisibility(volumeManager.isVoiceCallActive(), false);
            updateMediaUIState(
                    volumeManager.getMediaVolume(),
                    volumeManager.getMaxMediaVolume(),
                    volumeManager.getMediaVolumePercent()
            );
            updateCallUIState(volumeManager.getVoiceCallVolume(), volumeManager.getMaxVoiceCallVolume());
        } catch (Exception e) {
            Log.e(TAG, "Error initializing vertical floating overlay", e);
        }
    }

    public void applyAppearance() {
        if (floatingRootView == null) return;
        floatingRootView.post(this::applyAppearanceInternal);
    }

    private void applyAppearanceInternal() {
        try {
            int shape = preferenceManager.getBubbleShape();
            boolean isEdgeMode = (shape == PreferenceManager.SHAPE_PILL);
            int widthPx = dpToPx(preferenceManager.getBubbleWidthDp());
            int heightPx = dpToPx(preferenceManager.getBubbleHeightDp());
            float opacity = preferenceManager.getBubbleOpacity();
            boolean haptics = preferenceManager.isVibrationEnabled();

            if (vbarFloatingMedia != null) vbarFloatingMedia.setHapticsEnabled(haptics);
            if (vbarFloatingCall != null) vbarFloatingCall.setHapticsEnabled(haptics);

            if (layoutBubble != null) {
                layoutBubble.setBackgroundResource(preferenceManager.getBubbleDrawableRes());
                ViewGroup.LayoutParams lp = layoutBubble.getLayoutParams();
                if (lp != null) {
                    lp.width = widthPx;
                    lp.height = heightPx;
                    layoutBubble.setLayoutParams(lp);
                }
                layoutBubble.setAlpha(opacity);
            }

            if (layoutEdgeHandleContent != null && layoutBubbleContent != null) {
                layoutEdgeHandleContent.setVisibility(isEdgeMode ? View.VISIBLE : View.GONE);
                layoutBubbleContent.setVisibility(isEdgeMode ? View.GONE : View.VISIBLE);
            }

            if (!isExpanded && isAttached && layoutParams != null) {
                int screenWidth = getScreenWidth();
                int screenHeight = getScreenHeight();
                layoutParams.width = widthPx;
                layoutParams.height = heightPx;
                layoutParams.x = getEdgeTargetX(isDockedLeft, screenWidth, widthPx);
                layoutParams.y = clampY(layoutParams.y, screenHeight, heightPx);
                updateLayout();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error applying handle appearance", e);
        }
    }

    public void onConfigurationChanged() {
        if (!isAttached || floatingRootView == null || layoutParams == null) return;
        floatingRootView.post(() -> {
            if (!isAttached) return;
            int screenWidth = getScreenWidth();
            int screenHeight = getScreenHeight();
            if (isExpanded) {
                updateExpandedWindowBounds(screenWidth, screenHeight);
            } else {
                int widthPx = dpToPx(preferenceManager.getBubbleWidthDp());
                int heightPx = dpToPx(preferenceManager.getBubbleHeightDp());
                layoutParams.width = widthPx;
                layoutParams.height = heightPx;
                layoutParams.x = getEdgeTargetX(isDockedLeft, screenWidth, widthPx);
                layoutParams.y = clampY(layoutParams.y, screenHeight, heightPx);
                updateLayout();
            }
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupBubbleTouchListener() {
        if (layoutBubble == null) return;
        final int touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        final int swipeOpenThreshold = dpToPx(18);

        layoutBubble.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private boolean isMoving = false;
            private boolean openedBySwipe = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        cancelSnapAnimator();
                        initialX = layoutParams.x;
                        initialY = layoutParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        isMoving = false;
                        openedBySwipe = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        if (openedBySwipe) return true;
                        float dx = event.getRawX() - initialTouchX;
                        float dy = event.getRawY() - initialTouchY;

                        boolean swipingInward = (isDockedLeft && dx >= swipeOpenThreshold)
                                || (!isDockedLeft && dx <= -swipeOpenThreshold);
                        if (!isMoving && swipingInward && Math.abs(dx) > Math.abs(dy) * 1.15f) {
                            openedBySwipe = true;
                            preferenceManager.performHapticFeedback(layoutBubble, context);
                            expand();
                            return true;
                        }

                        if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) {
                            isMoving = true;
                        }

                        if (isMoving) {
                            int screenWidth = getScreenWidth();
                            int screenHeight = getScreenHeight();
                            int bubbleW = Math.max(1, layoutParams.width);
                            int bubbleH = Math.max(1, layoutParams.height);
                            layoutParams.x = Math.max(0, Math.min(screenWidth - bubbleW, initialX + (int) dx));
                            layoutParams.y = clampY(initialY + (int) dy, screenHeight, bubbleH);
                            updateLayout();
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (openedBySwipe) return true;
                        if (!isMoving) {
                            preferenceManager.performHapticFeedback(layoutBubble, context);
                            v.performClick();
                            expand();
                        } else {
                            snapToEdge();
                        }
                        return true;

                    case MotionEvent.ACTION_CANCEL:
                        if (!openedBySwipe && isMoving) {
                            snapToEdge();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupSwipeDismissListener() {
        if (layoutExpanded == null) return;
        final int dismissThreshold = dpToPx(38);

        layoutExpanded.setOnTouchListener(new View.OnTouchListener() {
            private float startX;
            private float startY;
            private boolean dismissed = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        resetAutoHideTimer();
                        startX = event.getRawX();
                        startY = event.getRawY();
                        dismissed = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        if (dismissed || isUserTrackingMedia || isUserTrackingCall) return true;
                        float dx = event.getRawX() - startX;
                        float dy = event.getRawY() - startY;
                        boolean swipingOutward = (isDockedLeft && dx <= -dismissThreshold)
                                || (!isDockedLeft && dx >= dismissThreshold);
                        if (swipingOutward && Math.abs(dx) > Math.abs(dy) * 1.3f) {
                            dismissed = true;
                            preferenceManager.performHapticFeedback(layoutExpanded, context);
                            collapse();
                            return true;
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        resetAutoHideTimer();
                        return true;
                }
                return false;
            }
        });
    }

    private void snapToEdge() {
        if (layoutParams == null || !isAttached) return;
        cancelSnapAnimator();

        int screenWidth = getScreenWidth();
        int bubbleWidth = dpToPx(preferenceManager.getBubbleWidthDp());
        isDockedLeft = (layoutParams.x + (bubbleWidth / 2)) < (screenWidth / 2);
        preferenceManager.setDockedLeft(isDockedLeft);

        if (layoutBubble != null) {
            layoutBubble.setBackgroundResource(preferenceManager.getBubbleDrawableRes());
        }

        int targetX = getEdgeTargetX(isDockedLeft, screenWidth, bubbleWidth);
        if (!areAnimationsEnabled() || layoutParams.x == targetX) {
            layoutParams.x = targetX;
            updateLayout();
            preferenceManager.saveFloatingPosition(layoutParams.x, layoutParams.y);
            return;
        }

        snapAnimator = ValueAnimator.ofInt(layoutParams.x, targetX);
        snapAnimator.setDuration(200);
        snapAnimator.setInterpolator(new DecelerateInterpolator());
        snapAnimator.addUpdateListener(anim -> {
            if (isAttached && !isExpanded && layoutParams != null) {
                layoutParams.x = (int) anim.getAnimatedValue();
                updateLayout();
            }
        });
        snapAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (layoutParams != null) {
                    preferenceManager.saveFloatingPosition(layoutParams.x, layoutParams.y);
                }
                snapAnimator = null;
            }
        });
        snapAnimator.start();
    }

    private void cancelSnapAnimator() {
        if (snapAnimator != null) {
            snapAnimator.cancel();
            snapAnimator = null;
        }
    }

    private void resetAutoHideTimer() {
        mainHandler.removeCallbacks(autoHideRunnable);
        if (isExpanded && preferenceManager.isAutoHideEnabled()
                && !isUserTrackingMedia && !isUserTrackingCall) {
            mainHandler.postDelayed(autoHideRunnable, AUTO_HIDE_DELAY_MS);
        }
    }

    private void cancelAutoHideTimer() {
        mainHandler.removeCallbacks(autoHideRunnable);
    }

    private int getEdgeTargetX(boolean dockLeft, int screenWidth, int handleWidth) {
        boolean isEdgeMode = (preferenceManager.getBubbleShape() == PreferenceManager.SHAPE_PILL);
        int edgeMargin = isEdgeMode ? 0 : dpToPx(8);
        return dockLeft ? edgeMargin : Math.max(0, screenWidth - handleWidth - edgeMargin);
    }

    private int clampY(int y, int screenHeight, int viewHeight) {
        int topSafe = getTopSafeInset() + dpToPx(8);
        int bottomSafe = getBottomSafeInset() + dpToPx(12);
        int maxY = Math.max(topSafe, screenHeight - viewHeight - bottomSafe);
        return Math.max(topSafe, Math.min(y, maxY));
    }

    private int getTopSafeInset() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && windowManager != null) {
            try {
                WindowMetrics metrics = windowManager.getCurrentWindowMetrics();
                Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                        WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout()
                );
                return insets.top;
            } catch (Exception ignored) {
            }
        }
        return dpToPx(24);
    }

    private int getBottomSafeInset() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && windowManager != null) {
            try {
                WindowMetrics metrics = windowManager.getCurrentWindowMetrics();
                Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                        WindowInsets.Type.navigationBars()
                );
                return insets.bottom;
            } catch (Exception ignored) {
            }
        }
        return dpToPx(16);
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

    private boolean areAnimationsEnabled() {
        try {
            float scale = Settings.Global.getFloat(
                    context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1.0f
            );
            return scale > 0f;
        } catch (Exception e) {
            return true;
        }
    }

    private void setupMediaControls() {
        if (vbarFloatingMedia != null) {
            vbarFloatingMedia.setMax(volumeManager.getMaxMediaVolume());
            vbarFloatingMedia.setProgress(volumeManager.getMediaVolume(), false);

            vbarFloatingMedia.setOnVolumeBarChangeListener(new VerticalVolumeBar.OnVolumeBarChangeListener() {
                @Override
                public void onProgressChanged(VerticalVolumeBar bar, int progress, boolean fromUser) {
                    if (fromUser) {
                        volumeManager.setMediaVolume(progress, false);
                        resetAutoHideTimer();
                    }
                }

                @Override
                public void onStartTrackingTouch(VerticalVolumeBar bar) {
                    isUserTrackingMedia = true;
                    cancelAutoHideTimer();
                }

                @Override
                public void onStopTrackingTouch(VerticalVolumeBar bar) {
                    isUserTrackingMedia = false;
                    resetAutoHideTimer();
                }
            });
        }

        if (btnFloatingStepUp != null) {
            btnFloatingStepUp.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                volumeManager.stepMediaVolumeUp();
                resetAutoHideTimer();
            });
        }

        if (btnFloatingStepDown != null) {
            btnFloatingStepDown.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                volumeManager.stepMediaVolumeDown();
                resetAutoHideTimer();
            });
        }

        if (btnFloatingMute != null) {
            btnFloatingMute.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                volumeManager.toggleMediaMute();
                resetAutoHideTimer();
            });
        }

        if (btnFloatingClose != null) {
            btnFloatingClose.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                collapse();
            });
        }
    }

    private void setupCallControls() {
        if (vbarFloatingCall != null) {
            vbarFloatingCall.setMax(volumeManager.getMaxVoiceCallVolume());
            vbarFloatingCall.setProgress(volumeManager.getVoiceCallVolume(), false);

            vbarFloatingCall.setOnVolumeBarChangeListener(new VerticalVolumeBar.OnVolumeBarChangeListener() {
                @Override
                public void onProgressChanged(VerticalVolumeBar bar, int progress, boolean fromUser) {
                    if (fromUser) {
                        boolean ok = volumeManager.setVoiceCallVolume(progress);
                        if (!ok) {
                            bar.setProgress(volumeManager.getVoiceCallVolume(), true);
                            showCallRestrictionToast();
                        }
                        resetAutoHideTimer();
                    }
                }

                @Override
                public void onStartTrackingTouch(VerticalVolumeBar bar) {
                    isUserTrackingCall = true;
                    cancelAutoHideTimer();
                }

                @Override
                public void onStopTrackingTouch(VerticalVolumeBar bar) {
                    isUserTrackingCall = false;
                    resetAutoHideTimer();
                }
            });
        }

        if (btnFloatingCallStepUp != null) {
            btnFloatingCallStepUp.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                if (!volumeManager.stepVoiceCallVolumeUp()) {
                    showCallRestrictionToast();
                }
                resetAutoHideTimer();
            });
        }

        if (btnFloatingCallStepDown != null) {
            btnFloatingCallStepDown.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, context);
                if (!volumeManager.stepVoiceCallVolumeDown()) {
                    showCallRestrictionToast();
                }
                resetAutoHideTimer();
            });
        }
    }

    private void showCallRestrictionToast() {
        int msgRes = volumeManager.isVoiceCallActive()
                ? R.string.call_restricted_hint
                : R.string.call_inactive_hint;
        Toast.makeText(context, msgRes, Toast.LENGTH_SHORT).show();
    }

    /**
     * Keeps the primary Media pill closest to the docked screen edge so it is
     * always easiest to reach with one hand when the companion Call pill appears.
     */
    private void applyPillEdgeOrdering() {
        if (layoutExpanded == null || layoutFloatingCallSection == null || layoutFloatingMediaSection == null) {
            return;
        }
        int gapPx = context.getResources().getDimensionPixelSize(R.dimen.floating_pill_gap);
        LinearLayout.LayoutParams callLp = (LinearLayout.LayoutParams) layoutFloatingCallSection.getLayoutParams();
        LinearLayout.LayoutParams mediaLp = (LinearLayout.LayoutParams) layoutFloatingMediaSection.getLayoutParams();

        layoutExpanded.removeAllViews();
        if (isDockedLeft) {
            // Left edge: [Media] [Call]
            mediaLp.setMargins(0, 0, isCallModeVisible ? gapPx : 0, 0);
            callLp.setMargins(0, 0, 0, 0);
            layoutExpanded.addView(layoutFloatingMediaSection, mediaLp);
            layoutExpanded.addView(layoutFloatingCallSection, callLp);
        } else {
            // Right edge: [Call] [Media]
            callLp.setMargins(0, 0, isCallModeVisible ? gapPx : 0, 0);
            mediaLp.setMargins(0, 0, 0, 0);
            layoutExpanded.addView(layoutFloatingCallSection, callLp);
            layoutExpanded.addView(layoutFloatingMediaSection, mediaLp);
        }
    }

    public void expand() {
        if (!isAttached || isExpanded || isAnimating || layoutBubble == null || layoutExpanded == null) return;
        cancelSnapAnimator();
        isExpanded = true;

        volumeManager.checkVolumeChanges();
        volumeManager.checkCallStateChange();
        updateCallModeVisibility(volumeManager.isVoiceCallActive(), false);
        applyPillEdgeOrdering();
        updateMediaUIState(
                volumeManager.getMediaVolume(),
                volumeManager.getMaxMediaVolume(),
                volumeManager.getMediaVolumePercent()
        );
        updateCallUIState(volumeManager.getVoiceCallVolume(), volumeManager.getMaxVoiceCallVolume());

        int screenWidth = getScreenWidth();
        int screenHeight = getScreenHeight();

        layoutBubble.animate().cancel();
        layoutExpanded.animate().cancel();
        layoutBubble.setVisibility(View.GONE);
        layoutExpanded.setVisibility(View.VISIBLE);

        updateExpandedWindowBounds(screenWidth, screenHeight);

        if (areAnimationsEnabled()) {
            float startX = isDockedLeft ? -dpToPx(20) : dpToPx(20);
            layoutExpanded.setAlpha(0f);
            layoutExpanded.setTranslationX(startX);
            layoutExpanded.setScaleX(0.95f);
            layoutExpanded.setScaleY(0.95f);
            isAnimating = true;
            layoutExpanded.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(180)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> {
                        isAnimating = false;
                        resetAutoHideTimer();
                    })
                    .start();
        } else {
            layoutExpanded.setAlpha(1f);
            layoutExpanded.setTranslationX(0f);
            layoutExpanded.setScaleX(1f);
            layoutExpanded.setScaleY(1f);
            resetAutoHideTimer();
        }
    }

    private void updateExpandedWindowBounds(int screenWidth, int screenHeight) {
        if (floatingRootView == null || layoutParams == null) return;

        applyPillEdgeOrdering();
        floatingRootView.measure(
                View.MeasureSpec.makeMeasureSpec(screenWidth, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(screenHeight, View.MeasureSpec.AT_MOST)
        );
        int pillW = floatingRootView.getMeasuredWidth();
        int pillH = floatingRootView.getMeasuredHeight();
        if (pillW <= 0) {
            pillW = context.getResources().getDimensionPixelSize(R.dimen.floating_pill_width);
        }
        if (pillH <= 0) {
            pillH = dpToPx(270);
        }

        int edgePad = dpToPx(10);
        layoutParams.width = pillW;
        layoutParams.height = pillH;
        layoutParams.x = isDockedLeft
                ? edgePad
                : Math.max(edgePad, screenWidth - pillW - edgePad);
        layoutParams.y = clampY(layoutParams.y, screenHeight, pillH);

        floatingRootView.requestLayout();
        updateLayout();
    }

    public void collapse() {
        cancelAutoHideTimer();
        if (!isAttached || !isExpanded || isAnimating || layoutBubble == null || layoutExpanded == null) return;
        isExpanded = false;

        final int bubbleWidth = dpToPx(preferenceManager.getBubbleWidthDp());
        final int bubbleHeight = dpToPx(preferenceManager.getBubbleHeightDp());

        Runnable finishCollapse = () -> {
            isAnimating = false;
            if (!isAttached || layoutParams == null) return;

            layoutExpanded.setVisibility(View.GONE);
            layoutExpanded.setTranslationX(0f);
            layoutBubble.setBackgroundResource(preferenceManager.getBubbleDrawableRes());
            layoutBubble.setVisibility(View.VISIBLE);

            int screenWidth = getScreenWidth();
            int screenHeight = getScreenHeight();
            layoutParams.width = bubbleWidth;
            layoutParams.height = bubbleHeight;
            layoutParams.x = getEdgeTargetX(isDockedLeft, screenWidth, bubbleWidth);
            layoutParams.y = clampY(layoutParams.y, screenHeight, bubbleHeight);

            floatingRootView.requestLayout();
            updateLayout();

            if (areAnimationsEnabled()) {
                layoutBubble.setAlpha(0f);
                layoutBubble.setScaleX(0.9f);
                layoutBubble.setScaleY(0.9f);
                layoutBubble.animate()
                        .alpha(preferenceManager.getBubbleOpacity())
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(140)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            } else {
                layoutBubble.setAlpha(preferenceManager.getBubbleOpacity());
                layoutBubble.setScaleX(1f);
                layoutBubble.setScaleY(1f);
            }
        };

        layoutExpanded.animate().cancel();
        if (areAnimationsEnabled()) {
            float endX = isDockedLeft ? -dpToPx(18) : dpToPx(18);
            isAnimating = true;
            layoutExpanded.animate()
                    .alpha(0f)
                    .translationX(endX)
                    .scaleX(0.95f)
                    .scaleY(0.95f)
                    .setDuration(140)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(finishCollapse)
                    .start();
        } else {
            finishCollapse.run();
        }
    }

    private void updateCallModeVisibility(boolean callActive, boolean resizeIfExpanded) {
        isCallModeVisible = callActive;
        if (layoutFloatingCallSection != null) {
            layoutFloatingCallSection.setVisibility(callActive ? View.VISIBLE : View.GONE);
        }
        if (resizeIfExpanded && isExpanded && isAttached) {
            updateExpandedWindowBounds(getScreenWidth(), getScreenHeight());
        }
    }

    public void show() {
        if (!isAttached && floatingRootView != null && windowManager != null) {
            try {
                windowManager.addView(floatingRootView, layoutParams);
                isAttached = true;
                volumeManager.addListener(this);
                volumeManager.addCallStateListener(this);
            } catch (Exception e) {
                Log.e(TAG, "Failed to add floating view to WindowManager", e);
                isAttached = false;
            }
        }
    }

    public void hide() {
        cancelAutoHideTimer();
        cancelSnapAnimator();
        if (layoutExpanded != null) layoutExpanded.animate().cancel();
        if (layoutBubble != null) layoutBubble.animate().cancel();

        if (isAttached && floatingRootView != null && windowManager != null) {
            try {
                volumeManager.removeListener(this);
                volumeManager.removeCallStateListener(this);
                windowManager.removeView(floatingRootView);
            } catch (Exception e) {
                Log.e(TAG, "Failed to remove floating view from WindowManager", e);
            } finally {
                isAttached = false;
                isAnimating = false;
                isExpanded = false;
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
        if (isAttached && floatingRootView != null && windowManager != null && layoutParams != null) {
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
        int iconRes = isMuted
                ? R.drawable.ic_volume_mute
                : (displayPercent > 55 ? R.drawable.ic_volume_up : R.drawable.ic_volume_down);

        if (tvBubblePercent != null) {
            tvBubblePercent.setText(String.valueOf(displayPercent));
        }
        if (ivBubbleIcon != null) {
            ivBubbleIcon.setImageResource(iconRes);
            ivBubbleIcon.setColorFilter(
                    ContextCompat.getColor(themedContext, isMuted ? R.color.danger : R.color.text_primary)
            );
        }
        if (vbarFloatingMedia != null) {
            vbarFloatingMedia.setMax(max);
            vbarFloatingMedia.setMuted(isMuted);
            if (!isUserTrackingMedia) {
                vbarFloatingMedia.setProgress(displayVolume, isExpanded);
            }
        }
        if (btnFloatingMute != null) {
            btnFloatingMute.setImageResource(iconRes);
            btnFloatingMute.setContentDescription(
                    context.getString(isMuted ? R.string.btn_unmute : R.string.btn_mute)
            );
            btnFloatingMute.setBackgroundResource(
                    isMuted ? R.drawable.bg_floating_icon_muted : R.drawable.bg_floating_icon_circle
            );
            btnFloatingMute.setColorFilter(
                    ContextCompat.getColor(themedContext, isMuted ? R.color.danger : R.color.text_primary)
            );
        }
        if (layoutBubble != null) {
            String desc = context.getString(R.string.floating_handle_desc)
                    + " " + (isMuted ? context.getString(R.string.state_muted) : (displayPercent + "%"));
            layoutBubble.setContentDescription(desc);
        }
    }

    private void updateCallUIState(int current, int max) {
        if (vbarFloatingCall != null) {
            vbarFloatingCall.setMax(max);
            if (!isUserTrackingCall) {
                vbarFloatingCall.setProgress(current, isExpanded);
            }
        }
    }

    @Override
    public void onMediaVolumeChanged(int currentVolume, int maxVolume, int percent) {
        if (floatingRootView != null) {
            floatingRootView.post(() -> {
                updateMediaUIState(currentVolume, maxVolume, percent);
                if (isExpanded) resetAutoHideTimer();
            });
        }
    }

    @Override
    public void onStreamVolumeChanged(int streamType, int currentVolume, int maxVolume) {
        if (streamType == AudioManager.STREAM_VOICE_CALL && floatingRootView != null) {
            floatingRootView.post(() -> {
                updateCallUIState(currentVolume, maxVolume);
                if (isExpanded) resetAutoHideTimer();
            });
        }
    }

    @Override
    public void onCallStateChanged(boolean isCallActive) {
        if (floatingRootView != null) {
            floatingRootView.post(() -> {
                updateCallModeVisibility(isCallActive, true);
                updateCallUIState(volumeManager.getVoiceCallVolume(), volumeManager.getMaxVoiceCallVolume());
                if (isExpanded) resetAutoHideTimer();
            });
        }
    }

    public void destroy() {
        hide();
    }
}
