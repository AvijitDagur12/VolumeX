package com.avijit.volumex.manager;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Manages device audio streams using Android AudioManager.
 * Observes real-time system and hardware volume adjustments and audio mode changes
 * using legitimate Android APIs.
 * Properly handles Media, Voice Call, Ring, Alarm, and Notification streams.
 */
public class VolumeManager {

    private static final String TAG = "VolumeManager";

    public interface OnVolumeChangeListener {
        void onMediaVolumeChanged(int currentVolume, int maxVolume, int percent);
        void onStreamVolumeChanged(int streamType, int currentVolume, int maxVolume);
    }

    public interface OnCallStateChangeListener {
        void onCallStateChanged(boolean isCallActive);
    }

    private static volatile VolumeManager instance;

    private final Context context;
    private final AudioManager audioManager;
    private final Handler mainHandler;
    private final CopyOnWriteArrayList<OnVolumeChangeListener> listeners = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<OnCallStateChangeListener> callStateListeners = new CopyOnWriteArrayList<>();

    private ContentObserver volumeObserver;
    private BroadcastReceiver volumeBroadcastReceiver;
    private AudioManager.OnModeChangedListener modeChangedListener;

    private int lastKnownMediaVolume = -1;
    private boolean lastKnownMuteState = false;
    private boolean lastKnownCallActive = false;
    private int volumeBeforeMute = -1;

    // Stream cache for detecting external hardware changes
    private int lastKnownRing = -1;
    private int lastKnownAlarm = -1;
    private int lastKnownNotification = -1;
    private int lastKnownCall = -1;

    public static VolumeManager getInstance(Context context) {
        if (instance == null) {
            synchronized (VolumeManager.class) {
                if (instance == null) {
                    instance = new VolumeManager(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private VolumeManager(Context context) {
        this.context = context;
        this.audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        this.mainHandler = new Handler(Looper.getMainLooper());

        this.lastKnownMediaVolume = getMediaVolume();
        this.lastKnownMuteState = isMediaMuted();
        this.lastKnownCallActive = isVoiceCallActive();
        if (lastKnownMediaVolume > 0) {
            this.volumeBeforeMute = lastKnownMediaVolume;
        } else {
            this.volumeBeforeMute = Math.max(1, getMaxMediaVolume() / 3);
        }
        this.lastKnownRing = getStreamVolume(AudioManager.STREAM_RING);
        this.lastKnownAlarm = getStreamVolume(AudioManager.STREAM_ALARM);
        this.lastKnownNotification = getStreamVolume(AudioManager.STREAM_NOTIFICATION);
        this.lastKnownCall = getStreamVolume(AudioManager.STREAM_VOICE_CALL);

        registerVolumeObserver();
        registerAudioModeListener();
    }

    private void registerVolumeObserver() {
        // 1. Observe system settings changes
        volumeObserver = new ContentObserver(mainHandler) {
            @Override
            public void onChange(boolean selfChange) {
                super.onChange(selfChange);
                checkVolumeChanges();
            }
        };

        try {
            context.getContentResolver().registerContentObserver(
                    Settings.System.CONTENT_URI,
                    true,
                    volumeObserver
            );
        } catch (Exception e) {
            Log.w(TAG, "ContentObserver registration failed", e);
        }

        // 2. Broadcast receiver for volume, mute, and ringer mode changes
        volumeBroadcastReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                checkVolumeChanges();
                checkCallStateChange();
            }
        };

        IntentFilter filter = new IntentFilter();
        filter.addAction("android.media.VOLUME_CHANGED_ACTION");
        filter.addAction("android.media.STREAM_MUTE_CHANGED_ACTION");
        filter.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION);

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.registerReceiver(
                        context,
                        volumeBroadcastReceiver,
                        filter,
                        ContextCompat.RECEIVER_EXPORTED
                );
            } else {
                context.registerReceiver(volumeBroadcastReceiver, filter);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to register volume broadcast receiver", e);
        }
    }

    private void registerAudioModeListener() {
        if (audioManager == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                modeChangedListener = mode -> mainHandler.post(() -> {
                    boolean active = (mode == AudioManager.MODE_IN_CALL
                            || mode == AudioManager.MODE_IN_COMMUNICATION);
                    notifyCallStateIfChanged(active);
                });
                audioManager.addOnModeChangedListener(mainHandler::post, modeChangedListener);
            } catch (Exception e) {
                Log.w(TAG, "OnModeChangedListener registration not available", e);
            }
        }
    }

    public void checkCallStateChange() {
        notifyCallStateIfChanged(isVoiceCallActive());
    }

    private void notifyCallStateIfChanged(boolean callActive) {
        if (callActive != lastKnownCallActive) {
            lastKnownCallActive = callActive;
            for (OnCallStateChangeListener listener : callStateListeners) {
                try {
                    listener.onCallStateChanged(callActive);
                } catch (Exception e) {
                    Log.w(TAG, "Error notifying call state listener", e);
                }
            }
        }
    }

    public void checkVolumeChanges() {
        int currentMedia = getMediaVolume();
        int maxMedia = getMaxMediaVolume();
        int percentMedia = getMediaVolumePercent();
        boolean currentMuted = isMediaMuted();

        if (currentMedia != lastKnownMediaVolume || currentMuted != lastKnownMuteState) {
            lastKnownMediaVolume = currentMedia;
            lastKnownMuteState = currentMuted;
            for (OnVolumeChangeListener listener : listeners) {
                listener.onMediaVolumeChanged(currentMedia, maxMedia, percentMedia);
            }
        }

        checkAndNotifyStream(AudioManager.STREAM_RING, lastKnownRing, val -> lastKnownRing = val);
        checkAndNotifyStream(AudioManager.STREAM_ALARM, lastKnownAlarm, val -> lastKnownAlarm = val);
        checkAndNotifyStream(AudioManager.STREAM_NOTIFICATION, lastKnownNotification, val -> lastKnownNotification = val);
        checkAndNotifyStream(AudioManager.STREAM_VOICE_CALL, lastKnownCall, val -> lastKnownCall = val);
    }

    private interface ValueSetter {
        void set(int value);
    }

    private void checkAndNotifyStream(int streamType, int lastVal, ValueSetter setter) {
        int cur = getStreamVolume(streamType);
        if (cur != lastVal) {
            setter.set(cur);
            int max = getMaxStreamVolume(streamType);
            for (OnVolumeChangeListener listener : listeners) {
                listener.onStreamVolumeChanged(streamType, cur, max);
            }
        }
    }

    public void addListener(OnVolumeChangeListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
            // Immediately notify listener of current state
            listener.onMediaVolumeChanged(getMediaVolume(), getMaxMediaVolume(), getMediaVolumePercent());
            listener.onStreamVolumeChanged(AudioManager.STREAM_VOICE_CALL, getVoiceCallVolume(), getMaxVoiceCallVolume());
        }
    }

    public void removeListener(OnVolumeChangeListener listener) {
        listeners.remove(listener);
    }

    public void addCallStateListener(OnCallStateChangeListener listener) {
        if (listener != null && !callStateListeners.contains(listener)) {
            callStateListeners.add(listener);
            boolean active = isVoiceCallActive();
            lastKnownCallActive = active;
            listener.onCallStateChanged(active);
        }
    }

    public void removeCallStateListener(OnCallStateChangeListener listener) {
        callStateListeners.remove(listener);
    }

    // =========================================================================
    // --- MEDIA VOLUME CONTROL METHODS ---
    // =========================================================================

    public int getMediaVolume() {
        if (audioManager == null) return 0;
        try {
            return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        } catch (Exception e) {
            return 0;
        }
    }

    public int getMaxMediaVolume() {
        if (audioManager == null) return 15;
        try {
            return audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        } catch (Exception e) {
            return 15;
        }
    }

    public int getMinMediaVolume() {
        if (audioManager == null) return 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                return audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC);
            } catch (Exception ignored) {
            }
        }
        return 0;
    }

    public int getMediaVolumePercent() {
        if (isMediaMuted()) {
            return 0;
        }
        int max = getMaxMediaVolume();
        if (max == 0) return 0;
        return (int) Math.round(((double) getMediaVolume() / max) * 100);
    }

    public void setMediaVolume(int volume, boolean showSystemUI) {
        if (audioManager == null) {
            Log.e(TAG, "[ERROR] setMediaVolume: AudioManager is null");
            return;
        }
        int max = getMaxMediaVolume();
        int min = getMinMediaVolume();
        int clamped = Math.max(min, Math.min(volume, max));
        int before = getMediaVolume();

        if (clamped > min) {
            volumeBeforeMute = clamped;
        } else if (clamped == min && before > min) {
            volumeBeforeMute = before;
        }

        int flags = showSystemUI ? AudioManager.FLAG_SHOW_UI : 0;
        try {
            if (clamped > 0 && isMediaMuted()) {
                try {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
                } catch (Exception e) {
                    Log.w(TAG, "[UNMUTE] adjustStreamVolume ADJUST_UNMUTE failed", e);
                }
            }
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, flags);
            int after = getMediaVolume();

            // Fallback: If setStreamVolume was ignored by the system, try relative adjustStreamVolume
            if (after != clamped && clamped != before) {
                int direction = (clamped > before) ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, flags);
                after = getMediaVolume();
            }

            lastKnownMediaVolume = after;
            lastKnownMuteState = isMediaMuted();
            notifyMediaChanged(after);
        } catch (Exception e) {
            Log.e(TAG, "[ERROR] Failed to set media volume", e);
        }
    }

    public void setMediaVolumePercent(int percent) {
        int max = getMaxMediaVolume();
        int volume = (int) Math.round((percent / 100.0) * max);
        if (percent == 0 && getMediaVolume() > 0) {
            volumeBeforeMute = getMediaVolume();
        }
        setMediaVolume(volume, false);
    }

    public void stepMediaVolumeUp() {
        if (audioManager == null) return;
        int before = getMediaVolume();
        int max = getMaxMediaVolume();

        if (isMediaMuted()) {
            try {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
            } catch (Exception e) {
                Log.w(TAG, "[UNMUTE] adjustStreamVolume ADJUST_UNMUTE failed", e);
            }
        }

        int target = Math.min(max, before + 1);
        try {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0);
            int after = getMediaVolume();
            if (after == before && before < max) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
                after = getMediaVolume();
            }
            lastKnownMediaVolume = after;
            lastKnownMuteState = isMediaMuted();
            notifyMediaChanged(after);
        } catch (Exception e) {
            Log.e(TAG, "[ERROR] stepMediaVolumeUp failed", e);
            setMediaVolume(target, false);
        }
    }

    public void stepMediaVolumeDown() {
        if (audioManager == null) return;
        int before = getMediaVolume();
        int min = getMinMediaVolume();

        int target = Math.max(min, before - 1);
        try {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0);
            int after = getMediaVolume();
            if (after == before && before > min) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
                after = getMediaVolume();
            }
            lastKnownMediaVolume = after;
            lastKnownMuteState = isMediaMuted();
            notifyMediaChanged(after);
        } catch (Exception e) {
            Log.e(TAG, "[ERROR] stepMediaVolumeDown failed", e);
            setMediaVolume(target, false);
        }
    }

    public boolean isMediaMuted() {
        if (audioManager == null) return false;
        int currentVolume = getMediaVolume();
        if (currentVolume <= getMinMediaVolume()) {
            return true;
        }
        try {
            if (audioManager.isStreamMute(AudioManager.STREAM_MUSIC)) {
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public synchronized void toggleMediaMute() {
        if (audioManager == null) return;
        int currentVolume = getMediaVolume();
        boolean shouldMute = !isMediaMuted();

        try {
            if (shouldMute) {
                if (currentVolume > getMinMediaVolume()) {
                    volumeBeforeMute = currentVolume;
                }
                try {
                    audioManager.adjustStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            AudioManager.ADJUST_MUTE,
                            0
                    );
                } catch (Exception e) {
                    Log.w(TAG, "[MUTE] adjustStreamVolume ADJUST_MUTE ignored/restricted by OS", e);
                }
                setMediaVolume(getMinMediaVolume(), false);
            } else {
                int restore = (volumeBeforeMute > getMinMediaVolume())
                        ? volumeBeforeMute
                        : Math.max(1, getMaxMediaVolume() / 3);
                try {
                    audioManager.adjustStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            AudioManager.ADJUST_UNMUTE,
                            0
                    );
                } catch (Exception e) {
                    Log.w(TAG, "[UNMUTE] adjustStreamVolume ADJUST_UNMUTE ignored/restricted by OS", e);
                }
                setMediaVolume(restore, false);
            }
        } catch (Exception e) {
            Log.e(TAG, "[ERROR] Error toggling media mute", e);
        }

        int after = getMediaVolume();
        lastKnownMediaVolume = after;
        lastKnownMuteState = isMediaMuted();
        notifyMediaChanged(after);
    }

    private void notifyMediaChanged(int current) {
        int max = getMaxMediaVolume();
        int percent = getMediaVolumePercent();
        for (OnVolumeChangeListener listener : listeners) {
            listener.onMediaVolumeChanged(current, max, percent);
        }
    }

    // =========================================================================
    // --- VOICE CALL VOLUME CONTROL METHODS ---
    // =========================================================================

    /**
     * Checks if a phone call or VoIP audio communication session is active
     * using AudioManager.getMode().
     */
    public boolean isVoiceCallActive() {
        if (audioManager == null) return false;
        try {
            int mode = audioManager.getMode();
            return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION;
        } catch (Exception e) {
            return false;
        }
    }

    public int getVoiceCallVolume() {
        return getStreamVolume(AudioManager.STREAM_VOICE_CALL);
    }

    public int getMaxVoiceCallVolume() {
        return getMaxStreamVolume(AudioManager.STREAM_VOICE_CALL);
    }

    public int getMinVoiceCallVolume() {
        return getMinStreamVolume(AudioManager.STREAM_VOICE_CALL);
    }

    public int getVoiceCallVolumePercent() {
        int max = getMaxVoiceCallVolume();
        if (max == 0) return 0;
        return (int) Math.round(((double) getVoiceCallVolume() / max) * 100);
    }

    /**
     * Attempts to set the Voice Call volume index.
     * Verifies whether Android permitted the change.
     */
    public boolean setVoiceCallVolume(int volume) {
        if (audioManager == null) return false;
        int min = getMinVoiceCallVolume();
        int max = getMaxVoiceCallVolume();
        int clamped = Math.max(min, Math.min(volume, max));

        int prev = getVoiceCallVolume();
        if (prev == clamped) {
            return true;
        }

        try {
            audioManager.setStreamVolume(AudioManager.STREAM_VOICE_CALL, clamped, 0);
        } catch (Exception e) {
            Log.w(TAG, "Voice call volume change rejected by Android audio policy", e);
            return false;
        }

        int after = getVoiceCallVolume();
        boolean changed = (after == clamped);
        if (changed) {
            lastKnownCall = after;
            for (OnVolumeChangeListener listener : listeners) {
                listener.onStreamVolumeChanged(AudioManager.STREAM_VOICE_CALL, after, max);
            }
        }
        return changed;
    }

    public boolean stepVoiceCallVolumeUp() {
        if (audioManager == null) return false;
        int prev = getVoiceCallVolume();
        try {
            audioManager.adjustStreamVolume(
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.ADJUST_RAISE,
                    0
            );
        } catch (Exception e) {
            return setVoiceCallVolume(prev + 1);
        }

        int after = getVoiceCallVolume();
        boolean changed = (after != prev);
        if (changed) {
            lastKnownCall = after;
            for (OnVolumeChangeListener listener : listeners) {
                listener.onStreamVolumeChanged(AudioManager.STREAM_VOICE_CALL, after, getMaxVoiceCallVolume());
            }
        }
        return changed;
    }

    public boolean stepVoiceCallVolumeDown() {
        if (audioManager == null) return false;
        int prev = getVoiceCallVolume();
        try {
            audioManager.adjustStreamVolume(
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.ADJUST_LOWER,
                    0
            );
        } catch (Exception e) {
            return setVoiceCallVolume(prev - 1);
        }

        int after = getVoiceCallVolume();
        boolean changed = (after != prev);
        if (changed) {
            lastKnownCall = after;
            for (OnVolumeChangeListener listener : listeners) {
                listener.onStreamVolumeChanged(AudioManager.STREAM_VOICE_CALL, after, getMaxVoiceCallVolume());
            }
        }
        return changed;
    }

    // =========================================================================
    // --- GENERIC AUDIO STREAM CONTROLS ---
    // =========================================================================

    public int getStreamVolume(int streamType) {
        if (audioManager == null) return 0;
        try {
            return audioManager.getStreamVolume(streamType);
        } catch (Exception e) {
            return 0;
        }
    }

    public int getMaxStreamVolume(int streamType) {
        if (audioManager == null) return 7;
        try {
            return audioManager.getStreamMaxVolume(streamType);
        } catch (Exception e) {
            return 7;
        }
    }

    public int getMinStreamVolume(int streamType) {
        if (audioManager == null) return 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                return audioManager.getStreamMinVolume(streamType);
            } catch (Exception ignored) {
            }
        }
        return 0;
    }

    public void setStreamVolume(int streamType, int volume) {
        if (audioManager == null) return;
        int min = getMinStreamVolume(streamType);
        int max = getMaxStreamVolume(streamType);
        int clamped = Math.max(min, Math.min(volume, max));

        try {
            audioManager.setStreamVolume(streamType, clamped, 0);
            for (OnVolumeChangeListener listener : listeners) {
                listener.onStreamVolumeChanged(streamType, clamped, max);
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed to set volume for stream: " + streamType, e);
        }
    }
}
