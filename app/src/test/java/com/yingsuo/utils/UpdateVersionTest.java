package com.yingsuo.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UpdateVersionTest {

    @Test
    public void detectsStrictlyNewerRemoteVersion() {
        assertTrue(UpdateVersion.isRemoteNewer("1.13.0", "v1.13.1", "v1.13.1"));
        assertTrue(UpdateVersion.isRemoteNewer("1.13.0", "v1.14.0", null));
        assertTrue(UpdateVersion.isRemoteNewer("1.9.0", "v1.10.0", null));
        assertTrue(UpdateVersion.isRemoteNewer("1.13.0", "v2.0.0", null));
    }

    @Test
    public void doesNotReportCurrentOrOlderVersions() {
        assertFalse(UpdateVersion.isRemoteNewer("1.13.0", "v1.13.0", "v1.13.0"));
        assertFalse(UpdateVersion.isRemoteNewer("1.13.0", "v1.12.9", null));
        assertFalse(UpdateVersion.isRemoteNewer("1.10.0", "v1.1", "影梭 1.1"));
        assertFalse(UpdateVersion.isRemoteNewer("1.13.0", "v1.13.0.0", null));
    }

    @Test
    public void fallsBackToReleaseNameWhenTagUnparseable() {
        assertTrue(UpdateVersion.isRemoteNewer("1.13.0", "latest", "影梭 v1.14.0 发布"));
        assertFalse(UpdateVersion.isRemoteNewer("1.13.0", "", "影梭 1.13.0"));
    }

    @Test
    public void extractsNormalizedVersionString() {
        org.junit.Assert.assertEquals("1.14.0", UpdateVersion.extractVersionString("v1.14.0"));
        org.junit.Assert.assertEquals("1.14.0", UpdateVersion.extractVersionString("影梭 v1.14.0 发布"));
        org.junit.Assert.assertNull(UpdateVersion.extractVersionString("latest"));
        org.junit.Assert.assertNull(UpdateVersion.extractVersionString(null));
    }

    @Test
    public void unparseableInputsNeverTriggerUpdate() {
        assertFalse(UpdateVersion.isRemoteNewer(null, "v1.14.0", null));
        assertFalse(UpdateVersion.isRemoteNewer("1.13.0", "latest", "release"));
        assertFalse(UpdateVersion.isRemoteNewer("1.13.0", null, null));
        assertFalse(UpdateVersion.isRemoteNewer("1.13.0", "v", ""));
        assertFalse(UpdateVersion.isRemoteNewer("1.13.0", "v99999999999999999999", null));
    }
}
