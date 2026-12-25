package com.avijit.volumex.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.avijit.volumex.R;
import com.avijit.volumex.VolumeXApp;
import com.avijit.volumex.manager.VolumeManager;
import com.avijit.volumex.ui.FloatingViewManager;
import com.avijit.volumex.ui.MainActivity;
import com.avijit.volumex.utils.PermissionHelper;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Foreground Service hosting the floating edge volume panel.
 * Follows modern Android 14+ foreground service standards and provides quick notification actions.
 * Manages service state listeners and forwards configuration changes cleanly.
 */
public class FloatingVolumeService extends Service implements VolumeManager.OnVolumeChangeListener {

    private static final String TAG = "FloatingVolumeService";

    public interface OnServiceStateChangeListener {
        void onServiceStateChanged(boolean isRunning);
    }

    public static final String ACTION_START = "com.avijit.volumex.action.START";
    public static final String ACTION_STOP = "com.avijit.volumex.action.STOP";
    public static final String ACTION_TOGGLE_MUTE = "com.avijit.volumex.action.TOGGLE_MUTE";
    public static final String ACTION_STEP_UP = "com.avijit.volumex.action.STEP_UP";
    public static final String ACTION_STEP_DOWN = "com.avijit.volumex.action.STEP_DOWN";
    public static final String ACTION_UPDATE_APPEARANCE = "com.avijit.volumex.action.UPDATE_APPEARANCE";

    private static final int NOTIFICATION_ID = 2001;

    private static volatile boolean isRunning = false;
    private static volatile FloatingVolumeService activeInstance;
    private static final CopyOnWriteArrayList<OnServiceStateChangeListener> stateListeners = new CopyOnWriteArrayList<>();

    private FloatingViewManager floatingViewManager;
    private VolumeManager volumeManager;
    private NotificationManager notificationManager;

    public static boolean isServiceRunning() {
        return isRunning;
    }

    public static void addServiceStateListener(OnServiceStateChangeListener listener) {
        if (listener != null && !stateListeners.contains(listener)) {
            stateListeners.add(listener);
            listener.onServiceStateChanged(isRunning);
        }
    }

    public static void removeServiceStateListener(OnServiceStateChangeListener listener) {
        stateListeners.remove(listener);
    }

    private static void notifyStateChanged(boolean running) {
        isRunning = running;
        for (OnServiceStateChangeListener listener : stateListeners) {
            try {
                listener.onServiceStateChanged(running);
            } catch (Exception e) {
                Log.e(TAG, "Error in service state listener", e);
            }
        }
    }

    public static void start(Context context) {
        Intent intent = new Intent(context, FloatingVolumeService.class);
        intent.setAction(ACTION_START);
        try {
            ContextCompat.startForegroundService(context, intent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to start foreground service", e);
        }
    }

    public static void stop(Context context) {
        Intent intent = new Intent(context, FloatingVolumeService.class);
        intent.setAction(ACTION_STOP);
        try {
            context.startService(intent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to stop service", e);
        }
    }

    public static void updateAppearance(Context context) {
        if (activeInstance != null && activeInstance.floatingViewManager != null) {
            activeInstance.floatingViewManager.applyAppearance();
        } else {
            Intent intent = new Intent(context, FloatingVolumeService.class);
            intent.setAction(ACTION_UPDATE_APPEARANCE);
            try {
                context.startService(intent);
            } catch (Exception e) {
                Log.e(TAG, "Failed to send update appearance action", e);
            }
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        activeInstance = this;
        volumeManager = VolumeManager.getInstance(this);
        notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        ensureNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForegroundNotification();

        if (intent != null && intent.getAction() != null) {
            String action = intent.getAction();

            switch (action) {
                case ACTION_STOP:
                    notifyStateChanged(false);
                    stopSelf();
                    return START_NOT_STICKY;

                case ACTION_TOGGLE_MUTE:
                    volumeManager.toggleMediaMute();
                    return START_STICKY;

                case ACTION_STEP_UP:
                    volumeManager.stepMediaVolumeUp();
                    return START_STICKY;

                case ACTION_STEP_DOWN:
                    volumeManager.stepMediaVolumeDown();
                    return START_STICKY;

                case ACTION_UPDATE_APPEARANCE:
                    if (floatingViewManager != null) {
                        floatingViewManager.applyAppearance();
                    }
                    return START_STICKY;

                case ACTION_START:
                default:
                    startOverlay();
                    break;
            }
        } else {
            startOverlay();
        }

        return START_STICKY;
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (floatingViewManager != null) {
            floatingViewManager.onConfigurationChanged();
        }
    }

    private void ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (notificationManager == null) {
                notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            }
            if (notificationManager != null) {
                NotificationChannel channel = notificationManager.getNotificationChannel(VolumeXApp.NOTIFICATION_CHANNEL_ID);
                if (channel == null) {
                    channel = new NotificationChannel(
                            VolumeXApp.NOTIFICATION_CHANNEL_ID,
                            getString(R.string.notification_channel_name),
                            NotificationManager.IMPORTANCE_LOW
                    );
                    channel.setDescription(getString(R.string.notification_channel_desc));
                    channel.setShowBadge(false);
                    notificationManager.createNotificationChannel(channel);
                }
            }
        }
    }

    private void startForegroundNotification() {
        ensureNotificationChannel();
        Notification notification = buildNotification();

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                );
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed startForeground with type specialUse, falling back", e);
            try {
                startForeground(NOTIFICATION_ID, notification);
            } catch (Exception fatal) {
                Log.e(TAG, "Fatal failure starting foreground service notification", fatal);
            }
        }
    }

    private void startOverlay() {
        if (!PermissionHelper.hasOverlayPermission(this)) {
            Log.w(TAG, "Overlay permission not granted, stopping service");
            notifyStateChanged(false);
            stopSelf();
            return;
        }

        try {
            if (floatingViewManager == null) {
                floatingViewManager = new FloatingViewManager(this);
                floatingViewManager.setDismissListener(() -> {
                    notifyStateChanged(false);
                    stopSelf();
                });
            }

            if (!floatingViewManager.isShowing()) {
                floatingViewManager.show();
            }

            volumeManager.addListener(this);
            notifyStateChanged(true);
        } catch (Exception e) {
            Log.e(TAG, "Failed to initialize or show floating overlay", e);
            notifyStateChanged(false);
            stopSelf();
        }
    }

    private Notification buildNotification() {
        Intent openAppIntent = new Intent(this, MainActivity.class);
        openAppIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openAppPendingIntent = PendingIntent.getActivity(
                this, 0, openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent stepDownIntent = new Intent(this, FloatingVolumeService.class);
        stepDownIntent.setAction(ACTION_STEP_DOWN);
        PendingIntent stepDownPendingIntent = PendingIntent.getService(
                this, 1, stepDownIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent muteIntent = new Intent(this, FloatingVolumeService.class);
        muteIntent.setAction(ACTION_TOGGLE_MUTE);
        PendingIntent mutePendingIntent = PendingIntent.getService(
                this, 2, muteIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent stepUpIntent = new Intent(this, FloatingVolumeService.class);
        stepUpIntent.setAction(ACTION_STEP_UP);
        PendingIntent stepUpPendingIntent = PendingIntent.getService(
                this, 3, stepUpIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent stopIntent = new Intent(this, FloatingVolumeService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPendingIntent = PendingIntent.getService(
                this, 4, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        int percent = volumeManager.getMediaVolumePercent();
        boolean isMuted = volumeManager.isMediaMuted();

        String title = getString(R.string.notification_title);
        String content = isMuted
                ? getString(R.string.notification_content_muted)
                : getString(R.string.notification_content_level, percent);
        String muteActionLabel = getString(isMuted ? R.string.notification_action_unmute : R.string.notification_action_mute);

        return new NotificationCompat.Builder(this, VolumeXApp.NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(isMuted ? R.drawable.ic_volume_mute : R.drawable.ic_volume_up)
                .setContentTitle(title)
                .setContentText(content)
                .setColor(ContextCompat.getColor(this, R.color.fog_silver))
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(openAppPendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(R.drawable.ic_volume_down, getString(R.string.notification_action_step_down), stepDownPendingIntent)
                .addAction(isMuted ? R.drawable.ic_volume_up : R.drawable.ic_volume_mute, muteActionLabel, mutePendingIntent)
                .addAction(R.drawable.ic_volume_up, getString(R.string.notification_action_step_up), stepUpPendingIntent)
                .addAction(R.drawable.ic_close, getString(R.string.notification_action_stop), stopPendingIntent)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    private void updateNotification() {
        if (notificationManager != null && isRunning) {
            try {
                notificationManager.notify(NOTIFICATION_ID, buildNotification());
            } catch (Exception e) {
                Log.e(TAG, "Failed to update ongoing notification", e);
            }
        }
    }

    @Override
    public void onMediaVolumeChanged(int currentVolume, int maxVolume, int percent) {
        updateNotification();
    }

    @Override
    public void onStreamVolumeChanged(int streamType, int currentVolume, int maxVolume) {
        // Handled by active listeners
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        activeInstance = null;
        notifyStateChanged(false);
        if (volumeManager != null) {
            volumeManager.removeListener(this);
        }
        if (floatingViewManager != null) {
            floatingViewManager.destroy();
            floatingViewManager = null;
        }
        try {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } catch (Exception ignored) {
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
