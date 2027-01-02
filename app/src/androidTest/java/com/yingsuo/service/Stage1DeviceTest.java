package com.yingsuo.service;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.FileInputStream;
import java.io.InputStream;

@RunWith(AndroidJUnit4.class)
public class Stage1DeviceTest {

    private static void runShell(String command) throws Exception {
        try (android.os.ParcelFileDescriptor pfd = InstrumentationRegistry.getInstrumentation()
                .getUiAutomation().executeShellCommand(command);
             InputStream in = new FileInputStream(pfd.getFileDescriptor())) {
            byte[] buf = new byte[256];
            while (in.read(buf) != -1) {
                // 等待命令执行完毕
            }
        }
    }

    @Test
    public void gatewayRegistersInjectsAndRemovesProvidersOnDevice() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String pkg = context.getPackageName();
        runShell("appops set " + pkg + " android:mock_location allow");
        try {
            MockLocationGateway gateway = new MockLocationGateway(context);
            // 清理可能残留的测试 Provider，保持用例可重复运行
            gateway.removeProvider(LocationInjector.PROVIDER_GPS);
            gateway.removeProvider(LocationInjector.PROVIDER_NETWORK);

            ProviderHealth health = new ProviderHealth();
            assertTrue(health.register(gateway, LocationInjector.PROVIDER_GPS));
            assertTrue(health.register(gateway, LocationInjector.PROVIDER_NETWORK));
            assertTrue(health.isGpsOk());
            assertTrue(health.isNetworkOk());

            assertTrue(health.inject(gateway, LocationInjector.PROVIDER_GPS,
                    116.40, 39.90, 50.0, 0f, 1.2));
            assertTrue(health.inject(gateway, LocationInjector.PROVIDER_NETWORK,
                    116.40, 39.90, 50.0, 0f, 1.2));
            assertTrue(health.getStatus() == ProviderHealth.Status.HEALTHY);

            gateway.removeProvider(LocationInjector.PROVIDER_GPS);
            gateway.removeProvider(LocationInjector.PROVIDER_NETWORK);
            // 重复移除必须幂等且不抛出
            gateway.removeProvider(LocationInjector.PROVIDER_GPS);
            gateway.removeProvider(LocationInjector.PROVIDER_NETWORK);
        } finally {
            runShell("appops set " + pkg + " android:mock_location default");
        }
    }

    @Test
    public void gatewayWithoutMockAppOpFailsSafelyAndNeverReportsHealthy() {
        MockLocationGateway gateway = new MockLocationGateway(
                InstrumentationRegistry.getInstrumentation().getTargetContext());
        ProviderHealth health = new ProviderHealth();
        assertFalse(health.register(gateway, LocationInjector.PROVIDER_GPS));
        assertFalse(health.inject(gateway, LocationInjector.PROVIDER_GPS,
                116.40, 39.90, 50.0, 0f, 1.2));
        assertFalse(health.isGpsOk());
        assertTrue(health.getStatus() == ProviderHealth.Status.DEGRADED
                || health.getStatus() == ProviderHealth.Status.FAILED);
        assertFalse(health.getStatus() == ProviderHealth.Status.HEALTHY);
        gateway.removeProvider(LocationInjector.PROVIDER_GPS);
    }

    @Test
    public void overlayControllerWithoutPermissionSkipsOverlaySafely() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertFalse(android.provider.Settings.canDrawOverlays(context));
        OverlayController controller = new OverlayController();
        assertNull(controller.ensureCreated(context, null));
        controller.syncPermission(context);
        controller.destroy();
    }
}
