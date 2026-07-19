package se.schoel.spendandsettle;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Intent;
import android.os.IBinder;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SpendwiseNotificationListener extends NotificationListenerService {


    private static final String CHANNEL_ID = "notification_listener_channel";
    private static final int NOTIFICATION_ID = 2;

    private static final String TAG = "NotificationListener";

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "Notification listener service created");
        createNotificationChannel();
    }

    private void createNotificationChannel() {
        CharSequence name = "Exempelkanal";
        String description = "Kanal för exempelnotifikationer";
        int importance = NotificationManager.IMPORTANCE_DEFAULT;
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, name, importance);
        channel.setDescription(description);

        // Register the channel with the system
        NotificationManager notificationManager = getSystemService(NotificationManager.class);
        notificationManager.createNotificationChannel(channel);
    }

    @Override
    public IBinder onBind(Intent intent) {
        Log.d(TAG, "Notification listener service bound");
        return super.onBind(intent);
    }

    @Override
    public boolean onUnbind(Intent intent) {
        Log.d(TAG, "Notification listener service unbound");
        return super.onUnbind(intent);
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        // This method is called when a notification is posted
        Log.d(TAG, "Notification posted from: " + sbn.getPackageName());

        // Get notification details
        String packageName = sbn.getPackageName();
        Notification notification = sbn.getNotification();

        // Extract notification information if needed
        CharSequence title = null;
        CharSequence text = null;

        if (notification.extras != null) {
            title = notification.extras.getCharSequence(Notification.EXTRA_TITLE);
            text = notification.extras.getCharSequence(Notification.EXTRA_TEXT);
        }

        Log.d(TAG, "Notification: " + packageName + " - " + title + " - " + text);

        // React to specific notifications
        processNotification(packageName, title, text, notification);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        // This method is called when a notification is removed
        Log.d(TAG, "Notification removed from: " + sbn.getPackageName());

        // Get notification details
        String packageName = sbn.getPackageName();
        Notification notification = sbn.getNotification();

        // Extract notification information if needed
        CharSequence title = null;
        CharSequence text = null;

        if (notification.extras != null) {
            title = notification.extras.getCharSequence(Notification.EXTRA_TITLE);
            text = notification.extras.getCharSequence(Notification.EXTRA_TEXT);
        }

        Log.d(TAG, "Notification: " + packageName + " - " + title + " - " + text);
    }

    private void processNotification(String packageName, CharSequence title, CharSequence text, Notification notification) {
        // Example: React to notifications from specific apps
        if ("se.schoel.spendandsettle".equals(packageName) || "com.sebkort.multibrand".equals(packageName)) {
            Log.d(TAG, "Processing notification from target app");

            // Check for specific content
            if (title != null && !title.toString().equals("SpendAndSettle")) {
                performActionForTargetNotification(title.toString(), text != null ? text.toString() : "");
            }
        }
    }

    private void performActionForTargetNotification(String title, String text) {
        Log.d(TAG, "Performing action for notification: " + title);
        saveToDatabase(title, text);
        showListNotification(text);
    }

    private void saveToDatabase(String title, String text) {
        Float amount = parseAmount(text);

        SavedNotification n = new SavedNotification();
        n.title = title;
        n.text = extractMerchant(text);
        n.parsedAmount = amount != null ? String.valueOf((int) Math.ceil(amount)) : null;
        n.timestamp = System.currentTimeMillis();
        n.isSent = false;

        Executors.newSingleThreadExecutor().execute(() ->
                AppDatabase.getInstance(this).notificationDao().insert(n));
    }

    private String extractMerchant(String text) {
        int idx = text.indexOf(" hos ");
        return idx >= 0 ? text.substring(idx + 5).trim() : text;
    }

    private Float parseAmount(String text) {
        Matcher matcher = Pattern.compile("(\\d[\\d\\s]*,\\d{2})\\s*kr").matcher(text);
        if (matcher.find()) {
            try {
                return Float.valueOf(matcher.group(1).replace(" ", "").replace(",", "."));
            } catch (Exception ignored) {}
        }
        return null;
    }

    @SuppressLint("MissingPermission")
    private void showListNotification(String text) {
        int notificationId = (int) (Math.random() * Integer.MAX_VALUE);
        Intent intent = new Intent(this, NotificationListActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, notificationId, intent, PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("SpendAndSettle")
                .setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true);

        NotificationManagerCompat.from(this).notify(notificationId, builder.build());
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        Log.d(TAG, "Notification listener connected");
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        Log.d(TAG, "Notification listener disconnected");

        // Request to be reconnected
        requestRebind(new ComponentName(this, SpendwiseNotificationListener.class));
    }
}
