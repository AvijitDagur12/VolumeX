package com.avijit.volumex.ui;

import android.content.Intent;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.avijit.volumex.R;
import com.avijit.volumex.manager.VolumeManager;
import com.avijit.volumex.service.FloatingVolumeService;
import com.avijit.volumex.utils.PermissionHelper;
import com.avijit.volumex.utils.PreferenceManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;

/**
 * Main dashboard activity providing:
 * - Floating Volume Assistant management and real-time status.
 * - Master Media volume control with 3D image-based buttons and highlighted presets.
 * - Multi-stream volume management (Ringtone, Alarm, Notification, Voice Call).
 * - Dynamic Assistant customization (shape, size, opacity, vibration) applied live.
 */
public class MainActivity extends AppCompatActivity implements
        VolumeManager.OnVolumeChangeListener,
        FloatingVolumeService.OnServiceStateChangeListener {

    private VolumeManager volumeManager;
    private PreferenceManager preferenceManager;

    // Service Status Card
    private TextView tvServiceStatusBadge;
    private View layoutPermissionWarning;
    private Button btnGrantPermission;
    private View layoutServiceToggleRow;
    private TextView tvSwitchStatusDesc;
    private MaterialSwitch switchFloatingService;
    private boolean isUpdatingSwitchProgrammatically = false;
    private boolean isUserTrackingMediaSeekBar = false;

    // Media Volume Card
    private ImageView ivMediaIcon;
    private TextView tvMediaSteps;
    private TextView tvMediaPercent;
    private ImageButton btnMediaStepDown;
    private ImageButton btnMediaStepUp;
    private SeekBar seekbarMedia;
    private MaterialButton btnMediaMuteToggle;

    // Presets
    private TextView btnPreset0;
    private TextView btnPreset25;
    private TextView btnPreset50;
    private TextView btnPreset75;
    private TextView btnPreset100;

    // Other Streams
    private SeekBar seekbarRing;
    private TextView tvRingPercent;
    private SeekBar seekbarAlarm;
    private TextView tvAlarmPercent;
    private SeekBar seekbarNotification;
    private TextView tvNotificationPercent;
    private SeekBar seekbarVoice;
    private TextView tvVoicePercent;

    // Customization & Preferences (Dynamic Shapes & Live Styling)
    private TextView btnShapeCircle;
    private TextView btnShapeSquircle;
    private TextView btnShapePill;
    private TextView btnSizeSmall;
    private TextView btnSizeMedium;
    private TextView btnSizeLarge;
    private TextView btnOpacity100;
    private TextView btnOpacity85;
    private TextView btnOpacity70;
    private View layoutVibrationRow;
    private MaterialSwitch switchVibration;
    private MaterialButton btnResetPosition;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        volumeManager = VolumeManager.getInstance(this);
        preferenceManager = PreferenceManager.getInstance(this);

        initViews();
        setupServiceControls();
        setupMediaControls();
        setupOtherStreamControls();
        setupPreferencesControls();
    }

    @Override
    protected void onResume() {
        super.onResume();
        volumeManager.addListener(this);
        FloatingVolumeService.addServiceStateListener(this);
        refreshUI();
    }

    @Override
    protected void onPause() {
        super.onPause();
        volumeManager.removeListener(this);
        FloatingVolumeService.removeServiceStateListener(this);
    }

    private void initViews() {
        // Service views
        tvServiceStatusBadge = findViewById(R.id.tv_service_status_badge);
        layoutPermissionWarning = findViewById(R.id.layout_permission_warning);
        btnGrantPermission = findViewById(R.id.btn_grant_permission);
        layoutServiceToggleRow = findViewById(R.id.layout_service_toggle_row);
        tvSwitchStatusDesc = findViewById(R.id.tv_switch_status_desc);
        switchFloatingService = findViewById(R.id.switch_floating_service);

        // Media views
        ivMediaIcon = findViewById(R.id.iv_media_icon);
        tvMediaSteps = findViewById(R.id.tv_media_steps);
        tvMediaPercent = findViewById(R.id.tv_media_percent);
        btnMediaStepDown = findViewById(R.id.btn_media_step_down);
        btnMediaStepUp = findViewById(R.id.btn_media_step_up);
        seekbarMedia = findViewById(R.id.seekbar_media);
        btnMediaMuteToggle = findViewById(R.id.btn_media_mute_toggle);

        // Presets
        btnPreset0 = findViewById(R.id.btn_preset_0);
        btnPreset25 = findViewById(R.id.btn_preset_25);
        btnPreset50 = findViewById(R.id.btn_preset_50);
        btnPreset75 = findViewById(R.id.btn_preset_75);
        btnPreset100 = findViewById(R.id.btn_preset_100);

        // Other stream views
        seekbarRing = findViewById(R.id.seekbar_ring);
        tvRingPercent = findViewById(R.id.tv_ring_percent);
        seekbarAlarm = findViewById(R.id.seekbar_alarm);
        tvAlarmPercent = findViewById(R.id.tv_alarm_percent);
        seekbarNotification = findViewById(R.id.seekbar_notification);
        tvNotificationPercent = findViewById(R.id.tv_notification_percent);
        seekbarVoice = findViewById(R.id.seekbar_voice);
        tvVoicePercent = findViewById(R.id.tv_voice_percent);

        // Dynamic Customization views
        btnShapeCircle = findViewById(R.id.btn_shape_circle);
        btnShapeSquircle = findViewById(R.id.btn_shape_squircle);
        btnShapePill = findViewById(R.id.btn_shape_pill);

        btnSizeSmall = findViewById(R.id.btn_size_small);
        btnSizeMedium = findViewById(R.id.btn_size_medium);
        btnSizeLarge = findViewById(R.id.btn_size_large);

        btnOpacity100 = findViewById(R.id.btn_opacity_100);
        btnOpacity85 = findViewById(R.id.btn_opacity_85);
        btnOpacity70 = findViewById(R.id.btn_opacity_70);

        layoutVibrationRow = findViewById(R.id.layout_vibration_row);
        switchVibration = findViewById(R.id.switch_vibration);
        btnResetPosition = findViewById(R.id.btn_reset_position);
    }

    private void setupServiceControls() {
        btnGrantPermission.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            PermissionHelper.requestOverlayPermission(this);
        });

        if (layoutServiceToggleRow != null) {
            layoutServiceToggleRow.setOnClickListener(v -> {
                preferenceManager.performHapticFeedback(v, this);
                if (switchFloatingService != null) {
                    switchFloatingService.toggle();
                }
            });
        }

        switchFloatingService.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isUpdatingSwitchProgrammatically) return;

            if (isChecked) {
                if (!PermissionHelper.hasOverlayPermission(this)) {
                    Toast.makeText(this, R.string.overlay_permission_needed, Toast.LENGTH_SHORT).show();
                    isUpdatingSwitchProgrammatically = true;
                    switchFloatingService.setChecked(false);
                    isUpdatingSwitchProgrammatically = false;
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
        });
    }

    private void setupMediaControls() {
        seekbarMedia.setMax(volumeManager.getMaxMediaVolume());
        seekbarMedia.setProgress(volumeManager.getMediaVolume());

        seekbarMedia.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    volumeManager.setMediaVolume(progress, false);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                isUserTrackingMediaSeekBar = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                isUserTrackingMediaSeekBar = false;
                volumeManager.setMediaVolume(seekBar.getProgress(), false);
            }
        });

        // Image-based Volume Down (-) Button
        btnMediaStepDown.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            volumeManager.stepMediaVolumeDown();
        });

        // Image-based Volume Up (+) Button
        btnMediaStepUp.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            volumeManager.stepMediaVolumeUp();
        });

        btnMediaMuteToggle.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            volumeManager.toggleMediaMute();
        });

        // Presets with tactile vibration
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

    private void setupOtherStreamControls() {
        setupStreamSeekbar(seekbarRing, tvRingPercent, AudioManager.STREAM_RING);
        setupStreamSeekbar(seekbarAlarm, tvAlarmPercent, AudioManager.STREAM_ALARM);
        setupStreamSeekbar(seekbarNotification, tvNotificationPercent, AudioManager.STREAM_NOTIFICATION);
        setupVoiceCallSeekbar();
    }

    private void setupVoiceCallSeekbar() {
        int max = volumeManager.getMaxVoiceCallVolume();
        int current = volumeManager.getVoiceCallVolume();

        seekbarVoice.setMax(max);
        seekbarVoice.setProgress(current);
        updateStreamPercentText(tvVoicePercent, current, max);

        seekbarVoice.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser) {
                    boolean success = volumeManager.setVoiceCallVolume(progress);
                    if (!success) {
                        sb.setProgress(volumeManager.getVoiceCallVolume());
                        if (!volumeManager.isVoiceCallActive()) {
                            Toast.makeText(MainActivity.this, R.string.call_inactive_hint, Toast.LENGTH_SHORT).show();
                        }
                    }
                }
                updateStreamPercentText(tvVoicePercent, volumeManager.getVoiceCallVolume(), max);
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {}

            @Override
            public void onStopTrackingTouch(SeekBar sb) {}
        });
    }

    private void setupStreamSeekbar(SeekBar seekBar, TextView percentView, int streamType) {
        int max = volumeManager.getMaxStreamVolume(streamType);
        int current = volumeManager.getStreamVolume(streamType);

        seekBar.setMax(max);
        seekBar.setProgress(current);
        updateStreamPercentText(percentView, current, max);

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser) {
                    volumeManager.setStreamVolume(streamType, progress);
                }
                updateStreamPercentText(percentView, progress, max);
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {}

            @Override
            public void onStopTrackingTouch(SeekBar sb) {}
        });
    }

    private void setupPreferencesControls() {
        // Shape selectors with immediate live update (Requirement 3)
        updateShapeSelectionUI(preferenceManager.getBubbleShape());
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
        btnShapePill.setOnClickListener(v -> {
            preferenceManager.performHapticFeedback(v, this);
            preferenceManager.setBubbleShape(PreferenceManager.SHAPE_PILL);
            updateShapeSelectionUI(PreferenceManager.SHAPE_PILL);
            FloatingVolumeService.updateAppearance(this);
        });

        // Size selectors with immediate live update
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

        // Opacity selectors with immediate live update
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

        // Tactile vibration toggle
        if (switchVibration != null) {
            switchVibration.setChecked(preferenceManager.isVibrationEnabled());
            switchVibration.setOnCheckedChangeListener((buttonView, isChecked) -> {
                preferenceManager.setVibrationEnabled(isChecked);
                if (isChecked) {
                    preferenceManager.performHapticFeedback(buttonView, this);
                }
            });
        }
        if (layoutVibrationRow != null) {
            layoutVibrationRow.setOnClickListener(v -> {
                if (switchVibration != null) {
                    switchVibration.toggle();
                }
            });
        }

        // Reset position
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

    private void updateShapeSelectionUI(int shape) {
        highlightChip(btnShapeCircle, shape == PreferenceManager.SHAPE_CIRCLE);
        highlightChip(btnShapeSquircle, shape == PreferenceManager.SHAPE_SQUIRCLE);
        highlightChip(btnShapePill, shape == PreferenceManager.SHAPE_PILL);
    }

    private void updateSizeSelectionUI(int tier) {
        highlightChip(btnSizeSmall, tier == PreferenceManager.SIZE_SMALL);
        highlightChip(btnSizeMedium, tier == PreferenceManager.SIZE_MEDIUM);
        highlightChip(btnSizeLarge, tier == PreferenceManager.SIZE_LARGE);
    }

    private void updateOpacitySelectionUI(float opacity) {
        highlightChip(btnOpacity100, Math.abs(opacity - 1.0f) < 0.05f);
        highlightChip(btnOpacity85, Math.abs(opacity - 0.85f) < 0.05f);
        highlightChip(btnOpacity70, Math.abs(opacity - 0.70f) < 0.05f);
    }

    private void highlightChip(TextView chip, boolean isSelected) {
        if (chip == null) return;
        if (isSelected) {
            chip.setBackgroundResource(R.drawable.bg_preset_button_active);
            chip.setTextColor(ContextCompat.getColor(this, R.color.white));
        } else {
            chip.setBackgroundResource(R.drawable.bg_preset_button);
            chip.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }
    }

    private void updateStreamPercentText(TextView tv, int current, int max) {
        int percent = (max > 0) ? (int) Math.round(((double) current / max) * 100) : 0;
        tv.setText(percent + "%");
    }

    private void refreshUI() {
        updateServiceUIState(FloatingVolumeService.isServiceRunning());
        updateMediaUIState(volumeManager.getMediaVolume(), volumeManager.getMaxMediaVolume(), volumeManager.getMediaVolumePercent());
        refreshOtherStreams();
    }

    private void updateServiceUIState(boolean isRunning) {
        boolean hasOverlay = PermissionHelper.hasOverlayPermission(this);
        layoutPermissionWarning.setVisibility(hasOverlay ? View.GONE : View.VISIBLE);

        isUpdatingSwitchProgrammatically = true;
        if (switchFloatingService != null) {
            switchFloatingService.setChecked(isRunning);
        }
        isUpdatingSwitchProgrammatically = false;

        if (isRunning) {
            tvServiceStatusBadge.setText(R.string.status_active);
            tvServiceStatusBadge.setBackgroundResource(R.drawable.bg_badge_active);
            tvServiceStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.primary_light));
            if (tvSwitchStatusDesc != null) {
                tvSwitchStatusDesc.setText(R.string.floating_switch_on_desc);
            }
        } else {
            tvServiceStatusBadge.setText(R.string.status_inactive);
            tvServiceStatusBadge.setBackgroundResource(R.drawable.bg_badge_inactive);
            tvServiceStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            if (tvSwitchStatusDesc != null) {
                tvSwitchStatusDesc.setText(R.string.floating_switch_off_desc);
            }
        }
    }

    private void updateMediaUIState(int current, int max, int percent) {
        boolean isMuted = volumeManager.isMediaMuted();
        int displayPercent = isMuted ? 0 : percent;
        int displayVolume = isMuted ? 0 : current;

        tvMediaPercent.setText(displayPercent + "%");
        tvMediaSteps.setText(isMuted ? "Muted" : ("Level " + current + " / " + max));

        if (!isUserTrackingMediaSeekBar && seekbarMedia.getProgress() != displayVolume) {
            seekbarMedia.setProgress(displayVolume);
        }

        int iconRes = isMuted ? R.drawable.ic_volume_mute : (displayPercent > 60 ? R.drawable.ic_volume_up : R.drawable.ic_volume_down);
        ivMediaIcon.setImageResource(iconRes);

        if (isMuted) {
            btnMediaMuteToggle.setText(R.string.btn_unmute);
            btnMediaMuteToggle.setIcon(ContextCompat.getDrawable(this, R.drawable.ic_volume_up));
            btnMediaMuteToggle.setStrokeColorResource(R.color.danger);
            btnMediaMuteToggle.setTextColor(ContextCompat.getColor(this, R.color.danger));
            btnMediaMuteToggle.setIconTintResource(R.color.danger);
        } else {
            btnMediaMuteToggle.setText(R.string.btn_mute);
            btnMediaMuteToggle.setIcon(ContextCompat.getDrawable(this, R.drawable.ic_volume_mute));
            btnMediaMuteToggle.setStrokeColorResource(R.color.card_stroke);
            btnMediaMuteToggle.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            btnMediaMuteToggle.setIconTintResource(R.color.text_secondary);
        }

        // Highlight matching preset with 3D glowing active style
        highlightChip(btnPreset0, displayPercent == 0);
        highlightChip(btnPreset25, !isMuted && percent >= 23 && percent <= 27);
        highlightChip(btnPreset50, !isMuted && percent >= 48 && percent <= 52);
        highlightChip(btnPreset75, !isMuted && percent >= 73 && percent <= 77);
        highlightChip(btnPreset100, !isMuted && percent == 100);
    }

    private void refreshOtherStreams() {
        syncStreamUI(seekbarRing, tvRingPercent, AudioManager.STREAM_RING);
        syncStreamUI(seekbarAlarm, tvAlarmPercent, AudioManager.STREAM_ALARM);
        syncStreamUI(seekbarNotification, tvNotificationPercent, AudioManager.STREAM_NOTIFICATION);
        syncStreamUI(seekbarVoice, tvVoicePercent, AudioManager.STREAM_VOICE_CALL);
    }

    private void syncStreamUI(SeekBar sb, TextView tv, int streamType) {
        int max = volumeManager.getMaxStreamVolume(streamType);
        int current = volumeManager.getStreamVolume(streamType);
        sb.setMax(max);
        sb.setProgress(current);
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
        if (requestCode == PermissionHelper.NOTIFICATION_PERMISSION_REQUEST_CODE) {
            // Notification permission result handled
        }
    }
}
