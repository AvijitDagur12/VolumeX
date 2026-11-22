package com.avijit.volumex;

import org.junit.Test;
import static org.junit.Assert.*;

import com.avijit.volumex.utils.PreferenceManager;

public class VolumeMathTest {

    @Test
    public void testPercentCalculation() {
        int max = 15;
        int current = 0;
        int percent0 = (int) Math.round(((double) current / max) * 100);
        assertEquals(0, percent0);

        current = 7;
        int percentMid = (int) Math.round(((double) current / max) * 100);
        assertEquals(47, percentMid);

        current = 15;
        int percentMax = (int) Math.round(((double) current / max) * 100);
        assertEquals(100, percentMax);
    }

    @Test
    public void testPreferenceConstants() {
        assertEquals(0, PreferenceManager.SHAPE_CIRCLE);
        assertEquals(1, PreferenceManager.SHAPE_SQUIRCLE);
        assertEquals(2, PreferenceManager.SHAPE_PILL);

        assertEquals(0, PreferenceManager.SIZE_SMALL);
        assertEquals(1, PreferenceManager.SIZE_MEDIUM);
        assertEquals(2, PreferenceManager.SIZE_LARGE);

        assertEquals(62, PreferenceManager.DEFAULT_SIZE_DP);
        assertEquals(1.0f, PreferenceManager.DEFAULT_OPACITY, 0.001f);
    }

    @Test
    public void testMuteLogicAndRestoreCalculations() {
        int max = 15;
        int min = 0;

        // Test restore volume calculation
        int volumeBeforeMute = 10;
        int restore = (volumeBeforeMute > min) ? volumeBeforeMute : Math.max(1, max / 3);
        assertEquals(10, restore);

        // Test restore default when volumeBeforeMute was unset
        int unsetVolumeBeforeMute = -1;
        int defaultRestore = (unsetVolumeBeforeMute > min) ? unsetVolumeBeforeMute : Math.max(1, max / 3);
        assertEquals(5, defaultRestore);

        // Test preset percentage to volume mapping
        int preset0Vol = (int) Math.round((0 / 100.0) * max);
        assertEquals(0, preset0Vol);

        int preset50Vol = (int) Math.round((50 / 100.0) * max);
        assertEquals(8, preset50Vol);

        int preset100Vol = (int) Math.round((100 / 100.0) * max);
        assertEquals(15, preset100Vol);
    }
}
