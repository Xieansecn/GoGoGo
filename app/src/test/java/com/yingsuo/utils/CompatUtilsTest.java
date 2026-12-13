package com.yingsuo.utils;

import android.Manifest;
import android.os.Build;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CompatUtilsTest {

    @Test
    public void requiredPermissions_includeFineAndCoarseLocationAcrossSdks() {
        int[] sdks = {
                Build.VERSION_CODES.O_MR1,
                Build.VERSION_CODES.S_V2,
                Build.VERSION_CODES.TIRAMISU,
                Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        };
        for (int sdk : sdks) {
            List<String> permissions = CompatUtils.getRequiredRuntimePermissions(sdk);
            assertEquals(2, permissions.size());
            assertTrue(permissions.contains(Manifest.permission.ACCESS_FINE_LOCATION));
            assertTrue(permissions.contains(Manifest.permission.ACCESS_COARSE_LOCATION));
        }
    }

    @Test
    public void optionalPermissions_onAndroid12AndBelow_useLegacyStorage() {
        List<String> permissions = CompatUtils.getOptionalRuntimePermissions(Build.VERSION_CODES.S_V2);
        assertTrue(permissions.contains(Manifest.permission.READ_EXTERNAL_STORAGE));
        assertTrue(permissions.contains(Manifest.permission.READ_PHONE_STATE));
        assertFalse(permissions.contains(Manifest.permission.POST_NOTIFICATIONS));
    }

    @Test
    public void optionalPermissions_onAndroid13And14_usePostNotificationsWithoutLegacyStorage() {
        int[] sdks = {Build.VERSION_CODES.TIRAMISU, Build.VERSION_CODES.UPSIDE_DOWN_CAKE};
        for (int sdk : sdks) {
            List<String> permissions = CompatUtils.getOptionalRuntimePermissions(sdk);
            assertTrue(permissions.contains(Manifest.permission.POST_NOTIFICATIONS));
            assertTrue(permissions.contains(Manifest.permission.READ_PHONE_STATE));
            assertFalse(permissions.contains(Manifest.permission.READ_EXTERNAL_STORAGE));
        }
    }
}
