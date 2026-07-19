package se.schoel.spendandsettle;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;



public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    private static final String ENABLED_NOTIFICATION_LISTENERS = "enabled_notification_listeners";

    private TextView statusTextView;

    private static final String CHANNEL_ID = "example_channel";
    private static final int NOTIFICATION_ID = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusTextView = findViewById(R.id.status_text_view);
        Button permissionButton = findViewById(R.id.permission_button);

        // Check if notification access is enabled
        updateStatus();

        // Set up button to request notification access
        permissionButton.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            startActivity(intent);
        });

        // Create a notification channel (required for Android 8.0 and higher)
        createNotificationChannel();

        // Find the button in the layout
        Button notifyButton = findViewById(R.id.notify_button);

        // Set a click listener for the button
        notifyButton.setOnClickListener(v -> showNotification());

        Button listButton = findViewById(R.id.list_button);
        listButton.setOnClickListener(v ->
                startActivity(new Intent(this, NotificationListActivity.class)));


ImageButton settingsButton = findViewById(R.id.settings_button);
        settingsButton.setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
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

    @SuppressLint("MissingPermission")
    private void showNotification() {
        // Create an intent for the activity you want to open in the notification
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE);

        // Build the notification
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Exempelnotifikation")
                .setContentText("1 310,00 kr hos Tv211003 Folktandvården")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                // Set the intent that will fire when the user taps the notification
                .setContentIntent(pendingIntent)
                .setAutoCancel(true);

        // Show the notification
        NotificationManagerCompat notificationManager = NotificationManagerCompat.from(this);
        notificationManager.notify(NOTIFICATION_ID, builder.build());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Update status when returning to the app
        updateStatus();
    }

    private void updateStatus() {
        if (isNotificationServiceEnabled()) {
            statusTextView.setText("Notifikationsåtkomst: Aktiverad\nTjänsten övervakar nu notifikationer");

            // Toggle the service to ensure it's properly connected
            toggleNotificationListenerService();
        } else {
            statusTextView.setText("Notifikationsåtkomst: Inaktiverad\nAktivera åtkomst nedan");
        }
    }

    private boolean isNotificationServiceEnabled() {
        String packageName = getPackageName();
        String flat = Settings.Secure.getString(getContentResolver(), ENABLED_NOTIFICATION_LISTENERS);

        if (!TextUtils.isEmpty(flat)) {
            String[] names = flat.split(":");
            for (String name : names) {
                ComponentName componentName = ComponentName.unflattenFromString(name);
                if (componentName != null && TextUtils.equals(packageName, componentName.getPackageName())) {
                    return true;
                }
            }
        }
        return false;
    }

    private void toggleNotificationListenerService() {
        // This is a common trick to rebind the notification listener service
        // by toggling it off and on again
        ComponentName thisComponent = new ComponentName(this, SpendwiseNotificationListener.class);
        PackageManager pm = getPackageManager();

        pm.setComponentEnabledSetting(thisComponent,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);

        pm.setComponentEnabledSetting(thisComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
    }
}
