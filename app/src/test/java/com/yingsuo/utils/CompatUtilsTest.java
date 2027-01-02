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
    public void optionalPermissions_noLongerBundleLegacyStorageOrPhoneState() {
        List<String> pre13 = CompatUtils.getOptionalRuntimePermissions(Build.VERSION_CODES.S_V2);
        assertTrue(pre13.isEmpty());

        for (int sdk : new int[]{Build.VERSION_CODES.TIRAMISU, Build.VERSION_CODES.UPSIDE_DOWN_CAKE}) {
            List<String> permissions = CompatUtils.getOptionalRuntimePermissions(sdk);
            assertEquals(1, permissions.size());
            assertTrue(permissions.contains(Manifest.permission.POST_NOTIFICATIONS));
            assertFalse(permissions.contains(Manifest.permission.READ_PHONE_STATE));
            assertFalse(permissions.contains(Manifest.permission.READ_EXTERNAL_STORAGE));
        }
    }
}
