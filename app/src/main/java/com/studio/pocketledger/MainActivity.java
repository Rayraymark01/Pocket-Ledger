package com.studio.pocketledger;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationManagerCompat;
import android.provider.MediaStore;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.view.WindowInsetsControllerCompat;
import java.io.File;
import java.util.concurrent.Executor;
import org.json.JSONObject;

public class MainActivity extends AppCompatActivity {

    private static final String START_URL = "file:///android_asset/www/index.html";
    private WebView webView;
    private ValueCallback<Uri[]> fileUploadCallback;
    private Uri cameraImageUri;
    private WebChromeClient.FileChooserParams pendingFileParams;
    private PermissionRequest pendingWebPermission;

    private final ActivityResultLauncher<Intent> filePickerLauncher =
        registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (fileUploadCallback == null) return;
            Uri[] uris = null;
            if (result.getResultCode() == RESULT_OK) {
                Intent data = result.getData();
                if (data != null && data.getClipData() != null) {
                    int count = data.getClipData().getItemCount();
                    uris = new Uri[count];
                    for (int i = 0; i < count; i++) {
                        uris[i] = data.getClipData().getItemAt(i).getUri();
                    }
                } else if (data != null && data.getData() != null) {
                    uris = new Uri[]{ data.getData() };
                } else if (cameraImageUri != null) {
                    uris = new Uri[]{ cameraImageUri };
                }
            }
            fileUploadCallback.onReceiveValue(uris);
            fileUploadCallback = null;
            cameraImageUri = null;
        });

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
        registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (pendingWebPermission != null) {
                if (granted) {
                    pendingWebPermission.grant(pendingWebPermission.getResources());
                } else {
                    pendingWebPermission.deny();
                }
                pendingWebPermission = null;
                return;
            }
            if (pendingFileParams != null) {
                WebChromeClient.FileChooserParams params = pendingFileParams;
                pendingFileParams = null;
                if (granted) {
                    launchCameraOrChooser(params, true);
                } else {
                    launchCameraOrChooser(params, false);
                }
            }
        });

    private Intent createCameraCaptureIntent() {
        try {
            File photoDir = new File(getCacheDir(), "camera");
            if (!photoDir.exists()) photoDir.mkdirs();
            File photoFile = File.createTempFile("shot_", ".jpg", photoDir);
            cameraImageUri = FileProvider.getUriForFile(
                this,
                getPackageName() + ".fileprovider",
                photoFile
            );
            Intent captureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            captureIntent.putExtra(MediaStore.EXTRA_OUTPUT, cameraImageUri);
            captureIntent.addFlags(
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION
            );
            return captureIntent;
        } catch (Exception e) {
            cameraImageUri = null;
            return null;
        }
    }

    private void launchCameraOrChooser(WebChromeClient.FileChooserParams params, boolean preferCamera) {
        try {
            if (preferCamera) {
                Intent camIntent = createCameraCaptureIntent();
                if (camIntent != null) {
                    filePickerLauncher.launch(camIntent);
                    return;
                }
            }
            Intent galleryIntent = params.createIntent();
            if (true && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                Intent camIntent = createCameraCaptureIntent();
                if (camIntent != null) {
                    Intent chooser = Intent.createChooser(galleryIntent, "Choose photo");
                    chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{ camIntent });
                    filePickerLauncher.launch(chooser);
                    return;
                }
            }
            filePickerLauncher.launch(galleryIntent);
        } catch (Exception e) {
            if (fileUploadCallback != null) {
                fileUploadCallback.onReceiveValue(null);
                fileUploadCallback = null;
            }
            cameraImageUri = null;
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Screen timeout follows system default
        setContentView(R.layout.activity_main);

        configureSystemBars();

        webView = findViewById(R.id.webview);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.addJavascriptInterface(new BiometricBridge(), "AndroidBiometric");
        webView.addJavascriptInterface(new ReminderBridge(), "AndroidReminders");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme();
                if ("file".equals(scheme) || "about".equals(scheme) || "data".equals(scheme)) {
                    return false;
                }
                if ("http".equals(scheme) || "https".equals(scheme)) {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                } catch (Exception e) {
                    return true;
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                callback.invoke(origin, false, false);
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                boolean wantsCamera = false;
                for (String res : request.getResources()) {
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(res)) {
                        wantsCamera = true;
                        break;
                    }
                }
                if (wantsCamera && true && ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                    pendingWebPermission = request;
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
                } else {
                    request.grant(request.getResources());
                }
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileUploadCallback != null) fileUploadCallback.onReceiveValue(null);
                fileUploadCallback = callback;
                cameraImageUri = null;

                boolean wantsCapture = params != null && params.isCaptureEnabled();
                if (wantsCapture && true) {
                    if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        launchCameraOrChooser(params, true);
                    } else {
                        pendingFileParams = params;
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
                    }
                } else {
                    launchCameraOrChooser(params, false);
                }
                return true;
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (true && webView.canGoBack()) {
                    webView.goBack();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(START_URL);
        }
    }

    private void dispatchBiometricResult(boolean success, String message) {
        if (webView == null) return;
        String safeMsg = JSONObject.quote(message != null ? message : "");
        String js = "window.__onBiometricResult && window.__onBiometricResult(" + success + "," + safeMsg + ");";
        runOnUiThread(() -> {
            if (webView != null) {
                webView.evaluateJavascript(js, null);
            }
        });
    }

    private class BiometricBridge {
        @JavascriptInterface
        public boolean isAvailable() {
            int res = BiometricManager.from(MainActivity.this)
                .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.BIOMETRIC_WEAK);
            return res == BiometricManager.BIOMETRIC_SUCCESS;
        }

        @JavascriptInterface
        public boolean canUseDeviceCredential() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false;
            int res = BiometricManager.from(MainActivity.this)
                .canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG
                        | BiometricManager.Authenticators.BIOMETRIC_WEAK
                        | BiometricManager.Authenticators.DEVICE_CREDENTIAL
                );
            return res == BiometricManager.BIOMETRIC_SUCCESS;
        }

        @JavascriptInterface
        public void authenticate(String title, String subtitle, boolean allowDeviceCredential) {
            runOnUiThread(() -> {
                try {
                    Executor executor = ContextCompat.getMainExecutor(MainActivity.this);
                    BiometricPrompt prompt = new BiometricPrompt(MainActivity.this, executor, new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                            super.onAuthenticationSucceeded(result);
                            dispatchBiometricResult(true, "");
                        }

                        @Override
                        public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                            super.onAuthenticationError(errorCode, errString);
                            dispatchBiometricResult(false, errString.toString());
                        }

                        @Override
                        public void onAuthenticationFailed() {
                            super.onAuthenticationFailed();
                        }
                    });

                    BiometricPrompt.PromptInfo.Builder builder = new BiometricPrompt.PromptInfo.Builder()
                        .setTitle(title != null && !title.isEmpty() ? title : "Unlock Pocket Ledger")
                        .setSubtitle(subtitle != null ? subtitle : "Verify your identity");

                    if (allowDeviceCredential && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        builder.setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.BIOMETRIC_WEAK
                                | BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        );
                    } else {
                        builder.setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.BIOMETRIC_WEAK
                        );
                        builder.setNegativeButtonText("Use PIN");
                    }

                    prompt.authenticate(builder.build());
                } catch (Exception e) {
                    dispatchBiometricResult(false, "Biometric unlock unavailable.");
                }
            });
        }
    }

    private class ReminderBridge {
        @JavascriptInterface
        public boolean isSupported() {
            return true;
        }

        @JavascriptInterface
        public boolean isEnabled() {
            try {
                return NotificationManagerCompat.from(MainActivity.this).areNotificationsEnabled();
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void requestPermission() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33) {
                    if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED) {
                        ActivityCompat.requestPermissions(
                            MainActivity.this,
                            new String[]{Manifest.permission.POST_NOTIFICATIONS},
                            1042
                        );
                    }
                }
            });
        }

        @JavascriptInterface
        public void syncReminders(String jsonArray) {
            try {
                DueReminderReceiver.saveAndSchedule(MainActivity.this, jsonArray != null ? jsonArray : "[]");
            } catch (Exception ignored) {
            }
        }

        @JavascriptInterface
        public void testNotification(String title, String body) {
            try {
                DueReminderReceiver.showNotification(
                    MainActivity.this,
                    999001,
                    title != null ? title : "Due Date Reminder",
                    body != null ? body : "Reminders are active on this device."
                );
            } catch (Exception ignored) {
            }
        }
    }

    private void configureSystemBars() {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            window.setStatusBarColor(getColor(R.color.theme_primary));
        }
        WindowInsetsControllerCompat controller =
            new WindowInsetsControllerCompat(window, window.getDecorView());
        controller.setAppearanceLightStatusBars(false);
        
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) webView.saveState(outState);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
        }
        super.onDestroy();
    }
}
