package com.avijit.volumex.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.HapticFeedbackConstants;
import android.view.View;

import com.avijit.volumex.R;

/**
 * Manages user preferences and settings for VolumeX:
 * - Floating assistant screen position (X, Y)
 * - Floating assistant shape (Circle, Squircle, Pill)
 * - Floating assistant size and opacity
 * - Tactile vibration preferences
 */
public class PreferenceManager {

    private static final String PREF_NAME = "volumex_prefs";

    // Shape constants
    public static final int SHAPE_CIRCLE = 0;
    public static final int SHAPE_SQUIRCLE = 1;
    public static final int SHAPE_PILL = 2;

    // Size tiers
    public static final int SIZE_SMALL = 0;
    public static final int SIZE_MEDIUM = 1;
    public static final int SIZE_LARGE = 2;

    // Preference Keys
    private static final String KEY_POS_X = "floating_pos_x";
    private static final String KEY_POS_Y = "floating_pos_y";
    private static final String KEY_HAS_SAVED_POS = "has_saved_pos";
    private static final String KEY_BUBBLE_SHAPE = "floating_bubble_shape";
    private static final String KEY_BUBBLE_SIZE_TIER = "floating_bubble_size_tier";
    private static final String KEY_BUBBLE_SIZE_DP = "floating_bubble_size_dp";
    private static final String KEY_BUBBLE_OPACITY = "floating_bubble_opacity";
    private static final String KEY_VIBRATION_ENABLED = "vibration_enabled";

    // Defaults
    public static final int DEFAULT_SIZE_DP = 62;
    public static final float DEFAULT_OPACITY = 1.0f;

    private static volatile PreferenceManager instance;
    private final SharedPreferences prefs;

    public static PreferenceManager getInstance(Context context) {
        if (instance == null) {
            synchronized (PreferenceManager.class) {
                if (instance == null) {
                    instance = new PreferenceManager(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private PreferenceManager(Context context) {
        this.prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public boolean hasSavedPosition() {
        return prefs.getBoolean(KEY_HAS_SAVED_POS, false);
    }

    public int getFloatingPositionX(int defaultX) {
        return prefs.getInt(KEY_POS_X, defaultX);
    }

    public int getFloatingPositionY(int defaultY) {
        return prefs.getInt(KEY_POS_Y, defaultY);
    }

    public void saveFloatingPosition(int x, int y) {
        prefs.edit()
                .putInt(KEY_POS_X, x)
                .putInt(KEY_POS_Y, y)
                .putBoolean(KEY_HAS_SAVED_POS, true)
                .apply();
    }

    public void resetFloatingPosition() {
        prefs.edit()
                .remove(KEY_POS_X)
                .remove(KEY_POS_Y)
                .putBoolean(KEY_HAS_SAVED_POS, false)
                .apply();
    }

    // Shape
    public int getBubbleShape() {
        return prefs.getInt(KEY_BUBBLE_SHAPE, SHAPE_CIRCLE);
    }

    public void setBubbleShape(int shape) {
        prefs.edit().putInt(KEY_BUBBLE_SHAPE, shape).apply();
    }

    public int getBubbleDrawableRes() {
        int shape = getBubbleShape();
        switch (shape) {
            case SHAPE_SQUIRCLE:
                return R.drawable.bg_floating_bubble_squircle;
            case SHAPE_PILL:
                return R.drawable.bg_floating_bubble_pill;
            case SHAPE_CIRCLE:
            default:
                return R.drawable.bg_floating_bubble_circle;
        }
    }

    // Size Tier (Small, Medium, Large)
    public int getSizeTier() {
        return prefs.getInt(KEY_BUBBLE_SIZE_TIER, SIZE_MEDIUM);
    }

    public void setSizeTier(int tier) {
        prefs.edit().putInt(KEY_BUBBLE_SIZE_TIER, tier).apply();
    }

    public int getBubbleWidthDp() {
        int shape = getBubbleShape();
        int tier = getSizeTier();

        switch (shape) {
            case SHAPE_SQUIRCLE:
                if (tier == SIZE_SMALL) return 50;
                if (tier == SIZE_LARGE) return 70;
                return 60;

            case SHAPE_PILL:
                if (tier == SIZE_SMALL) return 62;
                if (tier == SIZE_LARGE) return 84;
                return 72;

            case SHAPE_CIRCLE:
            default:
                if (tier == SIZE_SMALL) return 52;
                if (tier == SIZE_LARGE) return 72;
                return 62;
        }
    }

    public int getBubbleHeightDp() {
        int shape = getBubbleShape();
        int tier = getSizeTier();

        switch (shape) {
            case SHAPE_SQUIRCLE:
                if (tier == SIZE_SMALL) return 50;
                if (tier == SIZE_LARGE) return 70;
                return 60;

            case SHAPE_PILL:
                if (tier == SIZE_SMALL) return 44;
                if (tier == SIZE_LARGE) return 60;
                return 52;

            case SHAPE_CIRCLE:
            default:
                if (tier == SIZE_SMALL) return 52;
                if (tier == SIZE_LARGE) return 72;
                return 62;
        }
    }

    // Backward compatibility for size dp
    public int getBubbleSizeDp() {
        return getBubbleWidthDp();
    }

    public void setBubbleSizeDp(int sizeDp) {
        prefs.edit().putInt(KEY_BUBBLE_SIZE_DP, sizeDp).apply();
    }

    public float getBubbleOpacity() {
        return prefs.getFloat(KEY_BUBBLE_OPACITY, DEFAULT_OPACITY);
    }

    public void setBubbleOpacity(float opacity) {
        prefs.edit().putFloat(KEY_BUBBLE_OPACITY, opacity).apply();
    }

    // Tactile Vibration (Renamed to remove "feedback")
    public boolean isVibrationEnabled() {
        return prefs.getBoolean(KEY_VIBRATION_ENABLED, true);
    }

    public void setVibrationEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_VIBRATION_ENABLED, enabled).apply();
    }

    public boolean isHapticFeedbackEnabled() {
        return isVibrationEnabled();
    }

    public void setHapticFeedbackEnabled(boolean enabled) {
        setVibrationEnabled(enabled);
    }

    /**
     * Triggers a subtle tactile vibration for button taps if enabled.
     */
    public void performHapticFeedback(View view, Context context) {
        if (!isVibrationEnabled()) return;

        if (view != null) {
            view.performHapticFeedback(
                    HapticFeedbackConstants.KEYBOARD_TAP,
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            );
        } else if (context != null) {
            try {
                Vibrator vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
                if (vibrator != null && vibrator.hasVibrator()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK));
                    } else {
                        vibrator.vibrate(15);
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }
}
