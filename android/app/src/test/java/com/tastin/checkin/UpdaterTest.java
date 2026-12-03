package com.tastin.checkin;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class UpdaterTest {
    @Test
    public void invalidOrUnreachableManifestsAreNotCurrentVersion() throws Exception {
        try (ManifestServer invalid = new ManifestServer(manifest(9, "missing checksum"))) {
            Updater.CheckResult result = Updater.check(9, invalid.url());
            assertFalse(result.checked);
            assertNull(result.update);
        }
        Updater.CheckResult result = Updater.check(9, "invalid-fixture-url");
        assertFalse(result.checked);
        assertNull(result.update);
    }

    @Test
    public void matchingManifestConfirmsCurrentVersion() throws Exception {
        try (ManifestServer server = new ManifestServer(manifest(9, "0".repeat(64)))) {
            Updater.CheckResult result = Updater.check(9, server.url());
            assertTrue(result.checked);
            assertNull(result.update);
        }
    }

    @Test
    public void fallbackCanReportNewerVersionAfterPrimaryWasChecked() throws Exception {
        try (ManifestServer primary = new ManifestServer(manifest(9, "0".repeat(64)));
             ManifestServer fallback = new ManifestServer(manifest(10, "1".repeat(64)))) {
            Updater.CheckResult result = Updater.check(9, primary.url(), fallback.url());
            assertTrue(result.checked);
            assertEquals(10, result.update.versionCode);
        }
    }

    private static String manifest(int version, String checksum) throws Exception {
        return new JSONObject().put("versionCode", version)
                .put("apkUrl", "https://fixture.invalid/app.apk").put("sha256", checksum).toString();
    }

    private static final class ManifestServer implements AutoCloseable {
        private final ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));

        ManifestServer(String response) throws IOException {
            byte[] payload = response.getBytes(StandardCharsets.UTF_8);
            Thread worker = new Thread(() -> serve(payload), "manifest-test-server");
            worker.setDaemon(true);
            worker.start();
        }

        private void serve(byte[] payload) {
            try (Socket socket = server.accept()) {
                socket.setSoTimeout(3000);
                BufferedReader reader = new BufferedReader(new InputStreamReader(
                        socket.getInputStream(), StandardCharsets.US_ASCII));
                for (String line = reader.readLine(); line != null && !line.isEmpty();
                        line = reader.readLine()) {
                    // Consume request headers before returning the fixture.
                }
                OutputStream output = socket.getOutputStream();
                output.write(("HTTP/1.1 200 OK\r\nContent-Length: " + payload.length
                        + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                output.write(payload);
                output.flush();
            } catch (IOException ignored) {
                // The assertions report a missing response as a test failure.
            }
        }

        String url() {
            return "http://127.0.0.1:" + server.getLocalPort() + "/manifest";
        }

        @Override
        public void close() throws IOException {
            server.close();
        }
    }
}
