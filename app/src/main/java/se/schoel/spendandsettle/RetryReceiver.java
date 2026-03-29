package se.schoel.spendandsettle;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.work.Data;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

public class RetryReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String amount = intent.getStringExtra(NotificationProcessWorker.KEY_AMOUNT);
        String purpose = intent.getStringExtra(NotificationProcessWorker.KEY_PURPOSE);

        Data inputData = new Data.Builder()
                .putString(NotificationProcessWorker.KEY_AMOUNT, amount)
                .putString(NotificationProcessWorker.KEY_PURPOSE, purpose)
                .build();

        WorkManager.getInstance(context).enqueue(
                new OneTimeWorkRequest.Builder(NotificationProcessWorker.class)
                        .setInputData(inputData)
                        .build());
    }
}
