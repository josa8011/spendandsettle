package se.schoel.spendandsettle;

import android.app.Application;
import android.util.Log;

public class SpendAndSettleApplication extends Application {

    private static final String TAG = "SpendAndSettleApplication";

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "Application created");

        // The NotificationListenerService is bound by the system
        // No need to explicitly start it
    }
}
