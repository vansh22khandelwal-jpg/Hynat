package dev.hynat.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Notification;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

public class MainActivity extends Activity {
    private static final String CHANNEL_ID = "hynat_local_notifications";
    private static final int REQUEST_NOTIFICATIONS = 4102;

    private WebView webView;
    private String websiteUrl;
    private String allowedOrigin;
    private String pendingNotificationTitle;
    private String pendingNotificationMessage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        websiteUrl = readWebsiteUrl();
        if (!isValidHttpsUrl(websiteUrl)) {
            Toast.makeText(this, "Invalid Hynat website URL", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        allowedOrigin = originOf(websiteUrl);

        webView = new WebView(this);
        webView.setBackgroundColor(android.graphics.Color.WHITE);

        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setAllowFileAccess(false);
        webView.getSettings().setAllowContentAccess(false);
        webView.getSettings().setMixedContentMode(
            android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        );
        webView.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
        webView.getSettings().setSupportMultipleWindows(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.getSettings().setSafeBrowsingEnabled(true);
        }

        configureBridge();

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) return true;

                String targetOrigin = originOf(uri.toString());
                if (allowedOrigin.equals(targetOrigin)) {
                    return false;
                }

                if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Exception ignored) {
                        Toast.makeText(MainActivity.this, "Cannot open this link", Toast.LENGTH_SHORT).show();
                    }
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (allowedOrigin.equals(originOf(url))) {
                    injectSdk();
                }
            }
        });

        setContentView(webView);
        webView.loadUrl(websiteUrl);
    }

    private String readWebsiteUrl() {
        try (InputStream input = getAssets().open("config.json");
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            JSONObject config = new JSONObject(
                output.toString(StandardCharsets.UTF_8.name())
            );
            return config.optString("website_url", "");
        } catch (Exception e) {
            return "";
        }
    }

    private boolean isValidHttpsUrl(String value) {
        try {
            URI uri = new URI(value);
            return "https".equalsIgnoreCase(uri.getScheme())
                && uri.getHost() != null
                && uri.getUserInfo() == null;
        } catch (Exception e) {
            return false;
        }
    }

    private String originOf(String value) {
        try {
            URI uri = new URI(value);
            if (uri.getScheme() == null || uri.getHost() == null) return "";
            int port = uri.getPort();
            boolean defaultPort =
                ("https".equalsIgnoreCase(uri.getScheme()) && port == 443)
                || ("http".equalsIgnoreCase(uri.getScheme()) && port == 80);

            return uri.getScheme().toLowerCase()
                + "://" + uri.getHost().toLowerCase()
                + (port == -1 || defaultPort ? "" : ":" + port);
        } catch (Exception e) {
            return "";
        }
    }

    private void configureBridge() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            Toast.makeText(this, "Update Android System WebView to use Hynat", Toast.LENGTH_LONG).show();
            return;
        }

        WebViewCompat.addWebMessageListener(
            webView,
            "HynatBridge",
            Collections.singleton("https://" + new URIHost(allowedOrigin).hostPattern()),
            (view, message, sourceOrigin, isMainFrame, replyProxy) -> {
                if (!isMainFrame) return;
                if (!allowedOrigin.equals(originOf(sourceOrigin.toString()))) return;
                handleBridgeMessage(message.getData());
            }
        );
    }

    private void injectSdk() {
        if (webView == null) return;

        try (InputStream input = getAssets().open("hynat.js");
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);

            String sdk = output.toString(StandardCharsets.UTF_8.name());
            String escaped = JSONObject.quote(sdk);
            webView.evaluateJavascript(
                "(function(){var s=document.createElement('script');s.textContent=" +
                    escaped + ";document.documentElement.appendChild(s);})();",
                null
            );
        } catch (Exception ignored) {
            Toast.makeText(this, "Could not load Hynat SDK", Toast.LENGTH_SHORT).show();
        }
    }

    private void handleBridgeMessage(String raw) {
        runOnUiThread(() -> {
            try {
                JSONObject root = new JSONObject(raw);
                String action = root.optString("action", "");
                JSONObject data = root.optJSONObject("data");
                if (data == null) data = new JSONObject();

                switch (action) {
                    case "toast":
                        Toast.makeText(this, data.optString("message"), Toast.LENGTH_SHORT).show();
                        break;
                    case "alert":
                        new AlertDialog.Builder(this)
                            .setTitle(data.optString("title"))
                            .setMessage(data.optString("message"))
                            .setPositiveButton("OK", null)
                            .show();
                        break;
                    case "vibrate":
                        vibrate(data.optLong("duration", 200));
                        break;
                    case "share":
                        share(data.optString("text"), data.optString("url"));
                        break;
                    case "notify":
                        showLocalNotification(
                            data.optString("title", "Hynat"),
                            data.optString("message", "")
                        );
                        break;
                    case "exit":
                        finish();
                        break;
                    default:
                        break;
                }
            } catch (Exception ignored) {
                // Ignore malformed messages from the webpage.
            }
        });
    }

    private void vibrate(long duration) {
        long safeDuration = Math.max(1, Math.min(5000, duration));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager manager =
                (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            if (manager != null) {
                manager.getDefaultVibrator().vibrate(
                    VibrationEffect.createOneShot(
                        safeDuration, VibrationEffect.DEFAULT_AMPLITUDE
                    )
                );
            }
        } else {
            Vibrator vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(
                        VibrationEffect.createOneShot(
                            safeDuration, VibrationEffect.DEFAULT_AMPLITUDE
                        )
                    );
                } else {
                    vibrator.vibrate(safeDuration);
                }
            }
        }
    }

    private void share(String text, String url) {
        String content = text == null ? "" : text;
        if (url != null && !url.trim().isEmpty()) {
            content = content.isEmpty() ? url : content + "\n" + url;
        }

        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, content);
        startActivity(Intent.createChooser(intent, "Share using"));
    }

    private void showLocalNotification(String title, String message) {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            pendingNotificationTitle = title;
            pendingNotificationMessage = message;
            requestPermissions(
                new String[]{Manifest.permission.POST_NOTIFICATIONS},
                REQUEST_NOTIFICATIONS
            );
            return;
        }
        postNotification(title, message);
    }

    private void postNotification(String title, String message) {
        NotificationManager manager =
            (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Hynat notifications",
                NotificationManager.IMPORTANCE_DEFAULT
            );
            manager.createNotificationChannel(channel);
        }

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);

        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true);

        manager.notify((int) (System.currentTimeMillis() & 0x7fffffff), builder.build());
    }

    @Override
    public void onRequestPermissionsResult(
        int requestCode, String[] permissions, int[] grantResults
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQUEST_NOTIFICATIONS) {
            if (grantResults.length > 0 &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                postNotification(pendingNotificationTitle, pendingNotificationMessage);
            }
            pendingNotificationTitle = null;
            pendingNotificationMessage = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    private static class URIHost {
        private final String origin;

        URIHost(String origin) {
            this.origin = origin;
        }

        String hostPattern() {
            try {
                URI uri = new URI(origin);
                String host = uri.getHost();
                int port = uri.getPort();
                if (port == -1) return host;
                return host + ":" + port;
            } catch (Exception e) {
                return "";
            }
        }
    }
}
