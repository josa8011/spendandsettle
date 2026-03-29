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
        CharSequence name = "Example Channel";
        String description = "Channel for example notifications";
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
        // Implement your reaction logic here
        Log.d(TAG, "Performing action for notification: " + title);

        showNotification(text);
    }

    @SuppressLint("MissingPermission")
    private void showNotification(String text) {
        // Create an intent for the activity you want to open in the notification
        Intent intent = new Intent(this, NotificationActivity.class);
        intent.putExtra(NotificationActivity.EXTRA_NOTIFICATION_TEXT, text);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE);

        // Build the notification
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("SpendAndSettle")
                .setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                // Set the intent that will fire when the user taps the notification
                .setContentIntent(pendingIntent)
                .setAutoCancel(true);

        // Show the notification
        NotificationManagerCompat notificationManager = NotificationManagerCompat.from(this);
        notificationManager.notify((int)(Math.random() * Integer.MAX_VALUE), builder.build());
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
