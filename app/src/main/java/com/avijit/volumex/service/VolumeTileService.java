package com.avijit.volumex.service;

import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import androidx.annotation.RequiresApi;

import com.avijit.volumex.R;
import com.avijit.volumex.ui.MainActivity;
import com.avijit.volumex.utils.PermissionHelper;

/**
 * Quick Settings Tile allowing users to quickly toggle the VolumeX
 * Floating Volume Assistant from their device's notification pull-down shade.
 */
@RequiresApi(api = Build.VERSION_CODES.N)
public class VolumeTileService extends TileService implements FloatingVolumeService.OnServiceStateChangeListener {

    @Override
    public void onStartListening() {
        super.onStartListening();
        FloatingVolumeService.addServiceStateListener(this);
        updateTileState(FloatingVolumeService.isServiceRunning());
    }

    @Override
    public void onStopListening() {
        super.onStopListening();
        FloatingVolumeService.removeServiceStateListener(this);
    }

    @Override
    public void onClick() {
        super.onClick();
        boolean isRunning = FloatingVolumeService.isServiceRunning();

        if (isRunning) {
            FloatingVolumeService.stop(this);
            updateTileState(false);
        } else {
            if (!PermissionHelper.hasOverlayPermission(this)) {
                Intent intent = new Intent(this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startActivityAndCollapse(intent);
                } else {
                    startActivityAndCollapse(intent);
                }
                return;
            }

            FloatingVolumeService.start(this);
            updateTileState(true);
        }
    }

    @Override
    public void onServiceStateChanged(boolean isRunning) {
        updateTileState(isRunning);
    }

    private void updateTileState(boolean isRunning) {
        Tile tile = getQsTile();
        if (tile == null) return;

        tile.setState(isRunning ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel(getString(R.string.app_name));
        tile.setIcon(Icon.createWithResource(this, isRunning ? R.drawable.ic_volume_up : R.drawable.ic_layers));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.setSubtitle(getString(isRunning ? R.string.status_active : R.string.status_inactive));
        }

        tile.updateTile();
    }
}
