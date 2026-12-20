package com.qureo.webapp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

/** Shows Qureo's push messages even when the app is closed. */
public class PushService extends FirebaseMessagingService {

    static final String CHANNEL_ID = "qureo_updates";

    @Override
    public void onNewToken(String token) {
        Log.i(PushTokens.TAG, "token " + token);
        PushTokens.register(this, token);
    }

    @Override
    public void onMessageReceived(RemoteMessage message) {
        String title = null;
        String body = null;
        String openUrl = null;

        if (message.getNotification() != null) {
            title = message.getNotification().getTitle();
            body = message.getNotification().getBody();
        }
        Map<String, String> data = message.getData();
        if (data != null) {
            if (title == null) {
                title = data.get("title");
            }
            if (body == null) {
                body = data.get("body");
            }
            openUrl = data.get("url");
        }
        if (title == null && body == null) {
            return;
        }
        show(title == null ? getString(R.string.app_name) : title, body == null ? "" : body, openUrl);
    }

    private void show(String title, String body, String openUrl) {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, getString(R.string.app_name), NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(getString(R.string.app_tagline));
        manager.createNotificationChannel(channel);

        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (openUrl != null) {
            intent.putExtra("open_url", openUrl);
        }
        PendingIntent pending = PendingIntent.getActivity(
                this, (int) System.currentTimeMillis(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setColor(getColor(R.color.brand_purple))
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build();
        manager.notify((int) (System.currentTimeMillis() % 100000), notification);
    }
}
