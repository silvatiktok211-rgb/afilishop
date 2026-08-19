package app.lovable.afilishop.twa;

import android.Manifest;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;

public class LauncherActivity extends com.google.androidbrowserhelper.trusted.LauncherActivity {
    private static final int NOTIFICATION_PERMISSION_REQUEST = 4102;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.O) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        }

        requestNativeNotificationPermission();
    }

    private void requestNativeNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION_REQUEST);
    }

    @Override
    protected Uri getLaunchingUrl() {
        Uri uri = super.getLaunchingUrl();
        if (uri == null) uri = Uri.parse("https://afilishop.lovable.app/?source=android");

        Uri.Builder builder = uri.buildUpon();
        if (uri.getQueryParameter("native_shell") == null) {
            builder.appendQueryParameter("native_shell", "1");
        }

        String token = getSharedPreferences(Application.PUSH_PREFS, Context.MODE_PRIVATE)
                .getString(Application.PUSH_TOKEN_KEY, null);
        if (token != null && !token.trim().isEmpty() && uri.getQueryParameter("native_push_token") == null) {
            builder.appendQueryParameter("native_push_token", token);
        }

        return builder.build();
    }
}
