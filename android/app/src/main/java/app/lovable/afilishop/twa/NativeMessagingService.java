package app.lovable.afilishop.twa;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

public class NativeMessagingService extends FirebaseMessagingService {
    private static final String ORIGIN = "https://afilishop.lovable.app";

    @Override
    public void onNewToken(String token) {
        if (token == null || token.trim().isEmpty()) return;
        getSharedPreferences(Application.PUSH_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(Application.PUSH_TOKEN_KEY, token)
                .apply();
    }

    @Override
    public void onMessageReceived(RemoteMessage message) {
        String title = message.getData().get("title");
        String body = message.getData().get("body");
        String link = message.getData().get("url");
        if (link == null || link.trim().isEmpty()) link = message.getData().get("link");

        if ((title == null || title.trim().isEmpty()) && message.getNotification() != null) {
            title = message.getNotification().getTitle();
        }
        if ((body == null || body.trim().isEmpty()) && message.getNotification() != null) {
            body = message.getNotification().getBody();
        }

        if (title == null || title.trim().isEmpty()) title = "AfiliShop";
        if (body == null || body.trim().isEmpty()) body = "Você tem uma novidade.";

        showNativeNotification(title, body, sanitizeTarget(link));
    }

    private Uri sanitizeTarget(String link) {
        if (link == null || link.trim().isEmpty()) return Uri.parse(ORIGIN + "/");
        try {
            Uri parsed = Uri.parse(link.trim());
            if (parsed.isRelative()) {
                String relative = link.startsWith("/") ? link : "/" + link;
                return Uri.parse(ORIGIN + relative);
            }
            if ("https".equalsIgnoreCase(parsed.getScheme())
                    && "afilishop.lovable.app".equalsIgnoreCase(parsed.getHost())) {
                return parsed;
            }
        } catch (RuntimeException ignored) {
        }
        return Uri.parse(ORIGIN + "/");
    }

    private void showNativeNotification(String title, String body, Uri target) {
        Intent intent = new Intent(this, LauncherActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .setData(target)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        int requestCode = (int) (System.currentTimeMillis() & 0x0FFFFFFF);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder notification = new NotificationCompat.Builder(this, Application.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_icon)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setColor(0xFFF37335)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_PROMO);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        NotificationManagerCompat.from(this).notify(requestCode, notification.build());
    }
}
