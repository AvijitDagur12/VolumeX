package com.avijit.volumex.ui;

import android.content.Intent;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.avijit.volumex.R;
import com.avijit.volumex.manager.VolumeManager;
import com.avijit.volumex.service.FloatingVolumeService;
import com.avijit.volumex.utils.PermissionHelper;
import com.avijit.volumex.utils.PreferenceManager;
import com.google.android.material.materialswitch.MaterialSwitch;

/**
 * Main activity for VolumeX with a clean, Android-native two-tab architecture:
 * - Controls: compact 5-channel vertical fader mixer with live hardware button sync.
 * - Settings: flat native preference rows for overlay, handle appearance, and interaction.
 */
public class MainActivity extends AppCompatActivity implements
        VolumeManager.OnVolumeChangeListener,
        VolumeManager.OnCallStateChangeListener,
        FloatingVolumeService.OnServiceStateChangeListener {

    private static final String STATE_SELECTED_TAB = "selected_tab";
    private static final int TAB_CONTROLS = 0;
    private static final int TAB_SETTINGS = 1;

    private VolumeManager volumeManager;
    private PreferenceManager preferenceManager;
    private int currentTab = TAB_CONTROLS;

    // Header Status
    private View layoutHeaderStatus;
    private View viewServiceStatusDot;
    private TextView tvServiceStatusBadge;

    // Tabs & Bottom Navigation
    private View pageControls;
    private View pageSettings;
    private View navTabControls;
    private View navTabSettings;
    private View navIndicatorControls;
    private View navIndicatorSettings;
    private ImageView navIconControls;
    private ImageView navIconSettings;
    private TextView navLabelControls;
    private TextView navLabelSettings;

    // Controls Tab: Media Hero & Mixer
    private View layoutPermissionWarning;
    private Button btnGrantPermission;
    private TextView tvMediaPercent;
    private TextView tvMediaSteps;
    private ImageButton btnMediaStepDown;
    private ImageButton btnMediaMuteToggle;
    private ImageButton btnMediaStepUp;
    private ImageView ivMediaIcon;

    private VerticalVolumeBar vbarMedia;
    private TextView tvMixerMediaPct;
    private VerticalVolumeBar vbarRing;
    private TextView tvRingPercent;
    private VerticalVolumeBar vbarAlarm;
    private TextView tvAlarmPercent;
    private VerticalVolumeBar vbarNotification;
    private TextView tvNotificationPercent;
    private VerticalVolumeBar vbarVoice;
    private TextView tvVoicePercent;
    private ImageView ivVoiceIcon;
    private View viewVoiceCallDot;

    private TextView btnPreset0;
    private TextView btnPreset25;
    private TextView btnPreset50;
    private TextView btnPreset75;
    private TextView btnPreset100;

    // Settings Tab
    private View layoutServiceToggleRow;
    private TextView tvSwitchStatusDesc;
    private MaterialSwitch switchFloatingService;
    private View rowOverlayPermission;
    private TextView tvPermissionStatus;

    private TextView btnShapePill;
    private TextView btnShapeCircle;
    private TextView btnShapeSquircle;
    private TextView btnSizeSmall;
    private TextView btnSizeMedium;
    private TextView btnSizeLarge;
    private TextView btnOpacity100;
    private TextView btnOpacity85;
    private TextView btnOpacity70;

    private View layoutAutoHideRow;
    private MaterialSwitch switchAutoHide;
    private View layoutVibrationRow;
    private MaterialSwitch switchVibration;
    private View btnResetPosition;

    private boolean isUpdatingSwitchProgrammatically = false;
    private boolean isUserTrackingMedia = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);

        applyEdgeToEdgeInsets();

        volumeManager = VolumeManager.getInstance(this);
        preferenceManager = PreferenceManager.getInstance(this);

        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt(STATE_SELECTED_TAB, TAB_CONTROLS);
        }

        initViews();
        setupNavigation();
        setupServiceControls();
        setupMediaControls();
        setupMixerStreamControls();
        setupSettingsControls();
        selectTab(currentTab);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_SELECTED_TAB, currentTab);
    }

    private void applyEdgeToEdgeInsets() {
        View root = findViewById(R.id.root_coordinator);
        if (root == null) return;

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            v.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        volumeManager.addListener(this);
        volumeManager.addCallStateListener(this);
        FloatingVolumeService.addServiceStateListener(this);
        volumeManager.checkVolumeChanges();
        volumeManager.checkCallStateChange();
        refreshUI();
    }

    @Override
    protected void onPause() {
        super.onPause();
        volumeManager.removeListener(this);
        volumeManager.removeCallStateListener(this);
        FloatingVolumeService.removeServiceStateListener(this);
    }

    private void initViews() {
        // Header
        layoutHeaderStatus = findViewById(R.id.layout_header_status);
        viewServiceStatusDot = findViewById(R.id.view_service_status_dot);
        tvServiceStatusBadge = findViewById(R.id.tv_service_status_badge);

        // Tabs
        pageControls = findViewById(R.id.page_controls);
        pageSettings = findViewById(R.id.page_settings);
        navTabControls = findViewById(R.id.nav_tab_controls);
        navTabSettings = findViewById(R.id.nav_tab_settings);
        navIndicatorControls = findViewById(R.id.nav_indicator_controls);
        navIndicatorSettings = findViewById(R.id.nav_indicator_settings);
        navIconControls = findViewById(R.id.nav_icon_controls);
        navIconSettings = findViewById(R.id.nav_icon_settings);
        navLabelControls = findViewById(R.id.nav_label_controls);
        navLabelSettings = findViewById(R.id.nav_label_settings);

        // Controls
        layoutPermissionWarning = findViewById(R.id.layout_permission_warning);
        btnGrantPermission = findViewById(R.id.btn_grant_permission);
        tvMediaPercent = findViewById(R.id.tv_media_percent);
        tvMediaSteps = findViewById(R.id.tv_media_steps);
        btnMediaStepDown = findViewById(R.id.btn_media_step_down);
        btnMediaMuteToggle = findViewById(R.id.btn_media_mute_toggle);
        btnMediaStepUp = findViewById(R.id.btn_media_step_up);
        ivMediaIcon = findViewById(R.id.iv_media_icon);

        vbarMedia = findViewById(R.id.vbar_media);
        tvMixerMediaPct = findViewById(R.id.tv_mixer_media_pct);
        vbarRing = findViewById(R.id.vbar_ring);
        tvRingPercent = findViewById(R.id.tv_ring_percent);
        vbarAlarm = findViewById(R.id.vbar_alarm);
        tvAlarmPercent = findViewById(R.id.tv_alarm_percent);
        vbarNotification = findViewById(R.id.vbar_notification);
        tvNotificationPercent = findViewById(R.id.tv_notification_percent);
        vbarVoice = findViewById(R.id.vbar_voice);
        tvVoicePercent = findViewById(R.id.tv_voice_percent);
        ivVoiceIcon = findViewById(R.id.iv_voice_icon);
        viewVoiceCallDot = findViewById(R.id.view_voice_call_dot);

        btnPreset0 = findViewById(R.id.btn_preset_0);
        btnPreset25 = findViewById(R.id.btn_preset_25);
        btnPreset50 = findViewById(R.id.btn_preset_50);
        btnPreset75 = findViewById(R.id.btn_preset_75);
        btnPreset100 = findViewById(R.id.btn_preset_100);

        // Settings
        layoutServiceToggleRow = findViewById(R.id.layout_service_toggle_row);
        tvSwitchStatusDesc = findViewById(R.id.tv_switch_status_desc);
        switchFloatingService = findViewById(R.id.switch_floating_service);
        rowOverlayPermission = findViewById(R.id.row_overlay_permission);
        tvPermissionStatus = findViewById(R.id.tv_permission_status);

        btnShapePill = findViewById(R.id.btn_shape_pill);
        btnShapeCircle = findViewById(R.id.btn_shape_circle);
        btnShapeSquircle = findViewById(R.id.btn_shape_squircle);
        btnSizeSmall = findViewById(R.id.btn_size_small);
        btnSizeMedium = findViewById(R.id.btn_size_medium);
        btnSizeLarge = findViewById(R.id.btn_size_large);
        btnOpacity100 = findViewById(R.id.btn_opacity_100);
        btnOpacity85 = findViewById(R.id.btn_opacity_85);
        btnOpacity70 = findViewById(R.id.btn_opacity_70);

        layoutAutoHideRow = findViewById(R.id.layout_autohide_row);
        switchAutoHide = findViewById(R.id.switch_autohide);
        layoutVibrationRow = findViewById(R.id.layout_vibration_row);
        switchVibration = findViewById(R.id.switch_vibration);
        btnResetPosition = findViewById(R.id.btn_reset_position);
    }

    private void setupNavigation() {
        if (navTabControls != null) {
            navTabControls.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, this);
                selectTab(TAB_CONTROLS);
            });
        }
        if (navTabSettings != null) {
            navTabSettings.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, this);
                selectTab(TAB_SETTINGS);
            });
        }
    }

    private void selectTab(int tab) {
        currentTab = tab;
        boolean controlsSelected = (tab == TAB_CONTROLS);

        if (pageControls != null) pageControls.setVisibility(controlsSelected ? View.VISIBLE : View.GONE);
        if (pageSettings != null) pageSettings.setVisibility(controlsSelected ? View.GONE : View.VISIBLE);

        int activeColor = ContextCompat.getColor(this, R.color.text_primary);
        int inactiveColor = ContextCompat.getColor(this, R.color.text_muted);

        if (navIndicatorControls != null) {
            navIndicatorControls.setBackgroundResource(controlsSelected ? R.drawable.bg_nav_indicator : 0);
        }
        if (navIndicatorSettings != null) {
            navIndicatorSettings.setBackgroundResource(controlsSelected ? 0 : R.drawable.bg_nav_indicator);
        }
        if (navIconControls != null) navIconControls.setColorFilter(controlsSelected ? activeColor : inactiveColor);
        if (navIconSettings != null) navIconSettings.setColorFilter(controlsSelected ? inactiveColor : activeColor);
        if (navLabelControls != null) navLabelControls.setTextColor(controlsSelected ? activeColor : inactiveColor);
        if (navLabelSettings != null) navLabelSettings.setTextColor(controlsSelected ? inactiveColor : activeColor);
    }

    private void setupServiceControls() {
        if (layoutHeaderStatus != null) {
            layoutHeaderStatus.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, this);
                toggleFloatingService(!FloatingVolumeService.isServiceRunning());
            });
        }

        if (btnGrantPermission != null) {
            btnGrantPermission.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, this);
                PermissionHelper.requestOverlayPermission(this);
            });
        }

        if (rowOverlayPermission != null) {
            rowOverlayPermission.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, this);
                if (!PermissionHelper.hasOverlayPermission(this)) {
                    PermissionHelper.requestOverlayPermission(this);
                } else {
                    Toast.makeText(this, R.string.overlay_permission_granted, Toast.LENGTH_SHORT).show();
                }
            });
        }

        if (layoutServiceToggleRow != null) {
            layoutServiceToggleRow.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, this);
                if (switchFloatingService != null) {
                    switchFloatingService.toggle();
                }
            });
        }

        if (switchFloatingService != null) {
            switchFloatingService.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isUpdatingSwitchProgrammatically) return;
                toggleFloatingService(isChecked);
            });
        }
    }

    private void toggleFloatingService(boolean enable) {
        if (enable) {
            if (!PermissionHelper.hasOverlayPermission(this)) {
                Toast.makeText(this, R.string.overlay_permission_needed, Toast.LENGTH_SHORT).show();
                syncServiceSwitch(false);
                PermissionHelper.requestOverlayPermission(this);
                return;
            }
            if (!PermissionHelper.hasNotificationPermission(this)) {
                PermissionHelper.requestNotificationPermission(this);
            }
            FloatingVolumeService.start(this);
            Toast.makeText(this, R.string.service_started, Toast.LENGTH_SHORT).show();
        } else {
            FloatingVolumeService.stop(this);
            Toast.makeText(this, R.string.service_stopped, Toast.LENGTH_SHORT).show();
        }
    }

    private void syncServiceSwitch(boolean checked) {
        isUpdatingSwitchProgrammatically = true;
        if (switchFloatingService != null) {
            switchFloatingService.setChecked(checked);
        }
        isUpdatingSwitchProgrammatically = false;
    }

    private void setupMediaControls() {
        if (vbarMedia != null) {
            vbarMedia.setMax(volumeManager.getMaxMediaVolume());
            vbarMedia.setProgress(volumeManager.getMediaVolume(), false);
            vbarMedia.setHapticsEnabled(preferenceManager.isVibrationEnabled());

            vbarMedia.setOnVolumeBarChangeListener(new VerticalVolumeBar.OnVolumeBarChangeListener() {
                @Override
                public void onProgressChanged(VerticalVolumeBar bar, int progress, boolean fromUser) {
                    if (fromUser) {
                        volumeManager.setMediaVolume(progress, false);
                    }
                }

                @Override
                public void onStartTrackingTouch(VerticalVolumeBar bar) {
                    isUserTrackingMedia = true;
                }

                @Override
                public void onStopTrackingTouch(VerticalVolumeBar bar) {
                    isUserTrackingMedia = false;
                }
            });
        }

        btnMediaStepDown.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            volumeManager.stepMediaVolumeDown();
        });

        btnMediaStepUp.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            volumeManager.stepMediaVolumeUp();
        });

        btnMediaMuteToggle.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            volumeManager.toggleMediaMute();
        });

        btnPreset0.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            volumeManager.setMediaVolumePercent(0);
        });
        btnPreset25.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            volumeManager.setMediaVolumePercent(25);
        });
        btnPreset50.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            volumeManager.setMediaVolumePercent(50);
        });
        btnPreset75.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            volumeManager.setMediaVolumePercent(75);
        });
        btnPreset100.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            volumeManager.setMediaVolumePercent(100);
        });
    }

    private void setupMixerStreamControls() {
        setupStreamBar(vbarRing, tvRingPercent, AudioManager.STREAM_RING);
        setupStreamBar(vbarAlarm, tvAlarmPercent, AudioManager.STREAM_ALARM);
        setupStreamBar(vbarNotification, tvNotificationPercent, AudioManager.STREAM_NOTIFICATION);
        setupVoiceCallBar();
    }

    private void setupStreamBar(VerticalVolumeBar bar, TextView percentView, int streamType) {
        if (bar == null) return;
        int max = volumeManager.getMaxStreamVolume(streamType);
        bar.setMax(max);
        bar.setProgress(volumeManager.getStreamVolume(streamType), false);
        bar.setHapticsEnabled(preferenceManager.isVibrationEnabled());

        bar.setOnVolumeBarChangeListener(new VerticalVolumeBar.OnVolumeBarChangeListener() {
            @Override
            public void onProgressChanged(VerticalVolumeBar b, int progress, boolean fromUser) {
                if (fromUser) {
                    volumeManager.setStreamVolume(streamType, progress);
                }
                updateStreamPercentText(percentView, progress, max);
            }

            @Override
            public void onStartTrackingTouch(VerticalVolumeBar b) {}

            @Override
            public void onStopTrackingTouch(VerticalVolumeBar b) {}
        });
    }

    private void setupVoiceCallBar() {
        if (vbarVoice == null) return;
        int max = volumeManager.getMaxVoiceCallVolume();
        vbarVoice.setMax(max);
        vbarVoice.setProgress(volumeManager.getVoiceCallVolume(), false);
        vbarVoice.setHapticsEnabled(preferenceManager.isVibrationEnabled());

        vbarVoice.setOnVolumeBarChangeListener(new VerticalVolumeBar.OnVolumeBarChangeListener() {
            @Override
            public void onProgressChanged(VerticalVolumeBar b, int progress, boolean fromUser) {
                if (fromUser) {
                    boolean success = volumeManager.setVoiceCallVolume(progress);
                    if (!success) {
                        b.setProgress(volumeManager.getVoiceCallVolume(), true);
                        int msgRes = volumeManager.isVoiceCallActive()
                                ? R.string.call_restricted_hint
                                : R.string.call_inactive_hint;
                        Toast.makeText(MainActivity.this, msgRes, Toast.LENGTH_SHORT).show();
                    }
                }
                updateStreamPercentText(tvVoicePercent, volumeManager.getVoiceCallVolume(), max);
            }

            @Override
            public void onStartTrackingTouch(VerticalVolumeBar b) {}

            @Override
            public void onStopTrackingTouch(VerticalVolumeBar b) {}
        });
    }

    private void setupSettingsControls() {
        updateShapeSelectionUI(preferenceManager.getBubbleShape());
        btnShapePill.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            preferenceManager.setBubbleShape(PreferenceManager.SHAPE_PILL);
            updateShapeSelectionUI(PreferenceManager.SHAPE_PILL);
            FloatingVolumeService.updateAppearance(this);
        });
        btnShapeCircle.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            preferenceManager.setBubbleShape(PreferenceManager.SHAPE_CIRCLE);
            updateShapeSelectionUI(PreferenceManager.SHAPE_CIRCLE);
            FloatingVolumeService.updateAppearance(this);
        });
        btnShapeSquircle.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            preferenceManager.setBubbleShape(PreferenceManager.SHAPE_SQUIRCLE);
            updateShapeSelectionUI(PreferenceManager.SHAPE_SQUIRCLE);
            FloatingVolumeService.updateAppearance(this);
        });

        updateSizeSelectionUI(preferenceManager.getSizeTier());
        btnSizeSmall.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            preferenceManager.setSizeTier(PreferenceManager.SIZE_SMALL);
            updateSizeSelectionUI(PreferenceManager.SIZE_SMALL);
            FloatingVolumeService.updateAppearance(this);
        });
        btnSizeMedium.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            preferenceManager.setSizeTier(PreferenceManager.SIZE_MEDIUM);
            updateSizeSelectionUI(PreferenceManager.SIZE_MEDIUM);
            FloatingVolumeService.updateAppearance(this);
        });
        btnSizeLarge.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            preferenceManager.setSizeTier(PreferenceManager.SIZE_LARGE);
            updateSizeSelectionUI(PreferenceManager.SIZE_LARGE);
            FloatingVolumeService.updateAppearance(this);
        });

        updateOpacitySelectionUI(preferenceManager.getBubbleOpacity());
        btnOpacity100.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            preferenceManager.setBubbleOpacity(1.0f);
            updateOpacitySelectionUI(1.0f);
            FloatingVolumeService.updateAppearance(this);
        });
        btnOpacity85.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            preferenceManager.setBubbleOpacity(0.85f);
            updateOpacitySelectionUI(0.85f);
            FloatingVolumeService.updateAppearance(this);
        });
        btnOpacity70.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            preferenceManager.setBubbleOpacity(0.70f);
            updateOpacitySelectionUI(0.70f);
            FloatingVolumeService.updateAppearance(this);
        });

        if (switchAutoHide != null) {
            switchAutoHide.setChecked(preferenceManager.isAutoHideEnabled());
            switchAutoHide.setOnCheckedChangeListener((buttonView, isChecked) -> {
                preferenceManager.setAutoHideEnabled(isChecked);
                preferenceManager.performHapticFeedback(buttonView, this);
            });
        }
        if (layoutAutoHideRow != null) {
            layoutAutoHideRow.setOnClickListener(v -> {
                if (switchAutoHide != null) switchAutoHide.toggle();
            });
        }

        if (switchVibration != null) {
            switchVibration.setChecked(preferenceManager.isVibrationEnabled());
            switchVibration.setOnCheckedChangeListener((buttonView, isChecked) -> {
                preferenceManager.setVibrationEnabled(isChecked);
                applyHapticsToBars(isChecked);
                FloatingVolumeService.updateAppearance(this);
                if (isChecked) preferenceManager.performHapticFeedback(buttonView, this);
            });
        }
        if (layoutVibrationRow != null) {
            layoutVibrationRow.setOnClickListener(v -> {
                if (switchVibration != null) switchVibration.toggle();
            });
        }

        if (btnResetPosition != null) {
            btnResetPosition.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, this);
                preferenceManager.resetFloatingPosition();
                Toast.makeText(this, R.string.position_reset_toast, Toast.LENGTH_SHORT).show();
                if (FloatingVolumeService.isServiceRunning()) {
                    FloatingVolumeService.stop(this);
                    FloatingVolumeService.start(this);
                }
            });
        }
    }

    private void applyHapticsToBars(boolean enabled) {
        if (vbarMedia != null) vbarMedia.setHapticsEnabled(enabled);
        if (vbarRing != null) vbarRing.setHapticsEnabled(enabled);
        if (vbarAlarm != null) vbarAlarm.setHapticsEnabled(enabled);
        if (vbarNotification != null) vbarNotification.setHapticsEnabled(enabled);
        if (vbarVoice != null) vbarVoice.setHapticsEnabled(enabled);
    }

    private void updateShapeSelectionUI(int shape) {
        highlightSegment(btnShapePill, shape == PreferenceManager.SHAPE_PILL);
        highlightSegment(btnShapeCircle, shape == PreferenceManager.SHAPE_CIRCLE);
        highlightSegment(btnShapeSquircle, shape == PreferenceManager.SHAPE_SQUIRCLE);
    }

    private void updateSizeSelectionUI(int tier) {
        highlightSegment(btnSizeSmall, tier == PreferenceManager.SIZE_SMALL);
        highlightSegment(btnSizeMedium, tier == PreferenceManager.SIZE_MEDIUM);
        highlightSegment(btnSizeLarge, tier == PreferenceManager.SIZE_LARGE);
    }

    private void updateOpacitySelectionUI(float opacity) {
        highlightSegment(btnOpacity100, Math.abs(opacity - 1.0f) < 0.05f);
        highlightSegment(btnOpacity85, Math.abs(opacity - 0.85f) < 0.05f);
        highlightSegment(btnOpacity70, Math.abs(opacity - 0.70f) < 0.05f);
    }

    private void highlightSegment(TextView segment, boolean isSelected) {
        if (segment == null) return;
        segment.setSelected(isSelected);
        if (isSelected) {
            segment.setBackgroundResource(R.drawable.bg_segment_active);
            segment.setTextColor(ContextCompat.getColor(this, R.color.text_on_silver));
        } else {
            segment.setBackground(null);
            segment.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }
    }

    private void highlightPreset(TextView chip, boolean isSelected) {
        if (chip == null) return;
        chip.setSelected(isSelected);
        if (isSelected) {
            chip.setBackgroundResource(R.drawable.bg_preset_button_active);
            chip.setTextColor(ContextCompat.getColor(this, R.color.text_on_silver));
        } else {
            chip.setBackgroundResource(R.drawable.bg_preset_button);
            chip.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }
    }

    private void updateStreamPercentText(TextView tv, int current, int max) {
        if (tv == null) return;
        int percent = (max > 0) ? (int) Math.round(((double) current / max) * 100) : 0;
        tv.setText(percent + "%");
    }

    private void refreshUI() {
        updateServiceUIState(FloatingVolumeService.isServiceRunning());
        updateMediaUIState(
                volumeManager.getMediaVolume(),
                volumeManager.getMaxMediaVolume(),
                volumeManager.getMediaVolumePercent()
        );
        updateCallIndicatorUI(volumeManager.isVoiceCallActive());
        refreshOtherStreams();
    }

    private void updateServiceUIState(boolean isRunning) {
        boolean hasOverlay = PermissionHelper.hasOverlayPermission(this);
        if (layoutPermissionWarning != null) {
            layoutPermissionWarning.setVisibility(hasOverlay ? View.GONE : View.VISIBLE);
        }
        if (tvPermissionStatus != null) {
            tvPermissionStatus.setText(hasOverlay ? R.string.permission_granted : R.string.grant_permission);
            tvPermissionStatus.setTextColor(
                    ContextCompat.getColor(this, hasOverlay ? R.color.text_secondary : R.color.warning)
            );
        }

        syncServiceSwitch(isRunning);

        if (isRunning) {
            tvServiceStatusBadge.setText(R.string.status_active);
            tvServiceStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            if (layoutHeaderStatus != null) layoutHeaderStatus.setBackgroundResource(R.drawable.bg_badge_active);
            if (viewServiceStatusDot != null) viewServiceStatusDot.setBackgroundResource(R.drawable.bg_status_dot_active);
            if (tvSwitchStatusDesc != null) tvSwitchStatusDesc.setText(R.string.floating_switch_on_desc);
        } else {
            tvServiceStatusBadge.setText(R.string.status_inactive);
            tvServiceStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            if (layoutHeaderStatus != null) layoutHeaderStatus.setBackgroundResource(R.drawable.bg_badge_inactive);
            if (viewServiceStatusDot != null) viewServiceStatusDot.setBackgroundResource(R.drawable.bg_status_dot_inactive);
            if (tvSwitchStatusDesc != null) tvSwitchStatusDesc.setText(R.string.floating_switch_off_desc);
        }
    }

    private void updateMediaUIState(int current, int max, int percent) {
        boolean isMuted = volumeManager.isMediaMuted();
        int displayPercent = isMuted ? 0 : percent;
        int displayVolume = isMuted ? 0 : current;

        if (tvMediaPercent != null) {
            tvMediaPercent.setText(displayPercent + "%");
            tvMediaPercent.setTextColor(
                    ContextCompat.getColor(this, isMuted ? R.color.text_muted : R.color.text_primary)
            );
        }
        if (tvMixerMediaPct != null) {
            tvMixerMediaPct.setText(displayPercent + "%");
            tvMixerMediaPct.setTextColor(
                    ContextCompat.getColor(this, isMuted ? R.color.text_muted : R.color.text_primary)
            );
        }
        if (tvMediaSteps != null) {
            tvMediaSteps.setText(isMuted
                    ? getString(R.string.state_muted)
                    : (getString(R.string.media_volume_title) + " · " + current + " / " + max));
        }

        if (vbarMedia != null) {
            vbarMedia.setMax(max);
            vbarMedia.setMuted(isMuted);
            if (!isUserTrackingMedia) {
                vbarMedia.setProgress(displayVolume, true);
            }
        }

        int iconRes = isMuted
                ? R.drawable.ic_volume_mute
                : (displayPercent > 55 ? R.drawable.ic_volume_up : R.drawable.ic_volume_down);
        if (ivMediaIcon != null) {
            ivMediaIcon.setColorFilter(
                    ContextCompat.getColor(this, isMuted ? R.color.danger : R.color.text_primary)
            );
        }
        if (btnMediaMuteToggle != null) {
            btnMediaMuteToggle.setImageResource(iconRes);
            btnMediaMuteToggle.setContentDescription(
                    getString(isMuted ? R.string.btn_unmute : R.string.btn_mute)
            );
            btnMediaMuteToggle.setBackgroundResource(
                    isMuted ? R.drawable.bg_floating_icon_muted : R.drawable.bg_floating_icon_circle
            );
            btnMediaMuteToggle.setColorFilter(
                    ContextCompat.getColor(this, isMuted ? R.color.danger : R.color.text_primary)
            );
        }

        highlightPreset(btnPreset0, displayPercent == 0);
        highlightPreset(btnPreset25, !isMuted && percent >= 23 && percent <= 27);
        highlightPreset(btnPreset50, !isMuted && percent >= 48 && percent <= 52);
        highlightPreset(btnPreset75, !isMuted && percent >= 73 && percent <= 77);
        highlightPreset(btnPreset100, !isMuted && percent == 100);
    }

    private void updateCallIndicatorUI(boolean callActive) {
        if (viewVoiceCallDot != null) {
            viewVoiceCallDot.setVisibility(callActive ? View.VISIBLE : View.GONE);
        }
        if (ivVoiceIcon != null) {
            ivVoiceIcon.setColorFilter(
                    ContextCompat.getColor(this, callActive ? R.color.text_primary : R.color.text_secondary)
            );
        }
        if (vbarVoice != null) {
            vbarVoice.setFillColor(ContextCompat.getColor(
                    this, callActive ? R.color.vbar_fill : R.color.vbar_fill_secondary
            ));
        }
    }

    private void refreshOtherStreams() {
        syncStreamUI(vbarRing, tvRingPercent, AudioManager.STREAM_RING);
        syncStreamUI(vbarAlarm, tvAlarmPercent, AudioManager.STREAM_ALARM);
        syncStreamUI(vbarNotification, tvNotificationPercent, AudioManager.STREAM_NOTIFICATION);
        syncStreamUI(vbarVoice, tvVoicePercent, AudioManager.STREAM_VOICE_CALL);
    }

    private void syncStreamUI(VerticalVolumeBar bar, TextView tv, int streamType) {
        int max = volumeManager.getMaxStreamVolume(streamType);
        int current = volumeManager.getStreamVolume(streamType);
        if (bar != null) {
            bar.setMax(max);
            if (!bar.isDragging()) {
                bar.setProgress(current, true);
            }
        }
        updateStreamPercentText(tv, current, max);
    }

    @Override
    public void onMediaVolumeChanged(int currentVolume, int maxVolume, int percent) {
        runOnUiThread(() -> updateMediaUIState(currentVolume, maxVolume, percent));
    }

    @Override
    public void onStreamVolumeChanged(int streamType, int currentVolume, int maxVolume) {
        runOnUiThread(this::refreshOtherStreams);
    }

    @Override
    public void onCallStateChanged(boolean isCallActive) {
        runOnUiThread(() -> updateCallIndicatorUI(isCallActive));
    }

    @Override
    public void onServiceStateChanged(boolean isRunning) {
        runOnUiThread(() -> updateServiceUIState(isRunning));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PermissionHelper.OVERLAY_PERMISSION_REQUEST_CODE) {
            if (PermissionHelper.hasOverlayPermission(this)) {
                Toast.makeText(this, R.string.overlay_permission_granted, Toast.LENGTH_SHORT).show();
            }
            updateServiceUIState(FloatingVolumeService.isServiceRunning());
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }
}
