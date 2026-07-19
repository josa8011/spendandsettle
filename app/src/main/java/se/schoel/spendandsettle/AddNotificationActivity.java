package se.schoel.spendandsettle;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.concurrent.Executors;

public class AddNotificationActivity extends AppCompatActivity {

    private final Calendar selectedDateTime = Calendar.getInstance();
    private Button dateButton;
    private Button timeButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_notification);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Lägg till kvitto");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        EditText messageInput = findViewById(R.id.messageInput);
        EditText amountInput = findViewById(R.id.amountInput);
        dateButton = findViewById(R.id.dateButton);
        timeButton = findViewById(R.id.timeButton);
        Button saveButton = findViewById(R.id.saveButton);

        updateDateButton();
        updateTimeButton();

        dateButton.setOnClickListener(v -> {
            int y = selectedDateTime.get(Calendar.YEAR);
            int m = selectedDateTime.get(Calendar.MONTH);
            int d = selectedDateTime.get(Calendar.DAY_OF_MONTH);
            new DatePickerDialog(this, (view, year, month, day) -> {
                selectedDateTime.set(Calendar.YEAR, year);
                selectedDateTime.set(Calendar.MONTH, month);
                selectedDateTime.set(Calendar.DAY_OF_MONTH, day);
                updateDateButton();
            }, y, m, d).show();
        });

        timeButton.setOnClickListener(v -> {
            int h = selectedDateTime.get(Calendar.HOUR_OF_DAY);
            int min = selectedDateTime.get(Calendar.MINUTE);
            new TimePickerDialog(this, (view, hour, minute) -> {
                selectedDateTime.set(Calendar.HOUR_OF_DAY, hour);
                selectedDateTime.set(Calendar.MINUTE, minute);
                updateTimeButton();
            }, h, min, true).show();
        });

        saveButton.setOnClickListener(v -> {
            String message = messageInput.getText().toString().trim();
            String amount = amountInput.getText().toString().trim();

            if (message.isEmpty()) {
                Toast.makeText(this, "Ange ett meddelande", Toast.LENGTH_SHORT).show();
                return;
            }

            SavedNotification n = new SavedNotification();
            n.text = message;
            n.parsedAmount = amount.isEmpty() ? null : amount;
            n.title = "Manuellt";
            n.timestamp = selectedDateTime.getTimeInMillis();
            n.isSent = false;
            n.isDone = false;

            Executors.newSingleThreadExecutor().execute(() -> {
                AppDatabase.getInstance(this).notificationDao().insert(n);
                runOnUiThread(() -> {
                    Toast.makeText(this, "Kvitto sparat", Toast.LENGTH_SHORT).show();
                    finish();
                });
            });
        });
    }

    private void updateDateButton() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        dateButton.setText(sdf.format(selectedDateTime.getTime()));
    }

    private void updateTimeButton() {
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm", Locale.getDefault());
        timeButton.setText(sdf.format(selectedDateTime.getTime()));
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
