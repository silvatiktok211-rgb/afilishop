package app.lovable.afilishop.twa;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;

public class Application extends android.app.Application {
    public static final String PUSH_PREFS = "afilishop_native_push";
    public static final String PUSH_TOKEN_KEY = "fcm_token";
    public static final String CHANNEL_ID = "afilishop_updates";

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        initializeFirebase();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) return;

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "AfiliShop",
                NotificationManager.IMPORTANCE_DEFAULT
        );
        channel.setDescription("Ofertas, mensagens e novidades da AfiliShop");
        manager.createNotificationChannel(channel);
    }

    private void initializeFirebase() {
        if (BuildConfig.FIREBASE_API_KEY.isBlank()
                || BuildConfig.FIREBASE_APP_ID.isBlank()
                || BuildConfig.FIREBASE_PROJECT_ID.isBlank()
                || BuildConfig.FIREBASE_SENDER_ID.isBlank()) {
            return;
        }

        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseOptions options = new FirebaseOptions.Builder()
                        .setApiKey(BuildConfig.FIREBASE_API_KEY)
                        .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                        .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                        .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                        .build();
                FirebaseApp.initializeApp(this, options);
            }

            FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token -> {
                if (token == null || token.isBlank()) return;
                getSharedPreferences(PUSH_PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putString(PUSH_TOKEN_KEY, token)
                        .apply();
            });
        } catch (RuntimeException ignored) {
            // O app continua funcionando mesmo se o Firebase ainda não estiver configurado no build.
        }
    }
}
