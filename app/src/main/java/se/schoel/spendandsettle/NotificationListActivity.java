package se.schoel.spendandsettle;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.Intent;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.work.Data;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

import net.objecthunter.exp4j.ExpressionBuilder;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

import static com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL;

public class NotificationListActivity extends AppCompatActivity {

    private static final String TAG = "NotificationList";

    private NotificationAdapter adapter;
    private TextView emptyView;

    private long pendingSendId = -1;
    private long pendingDateTime;
    private String pendingAmount;
    private String pendingPurpose;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notification_list);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Sparade kvitton");
        }

        findViewById(R.id.add_button).setOnClickListener(v ->
                startActivity(new Intent(this, AddNotificationActivity.class)));

        emptyView = findViewById(R.id.emptyView);
        RecyclerView recyclerView = findViewById(R.id.recyclerView);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        adapter = new NotificationAdapter(new ArrayList<>(),
                (id, timestamp, amount, purpose) -> onSendClicked(id, timestamp, amount, purpose),
                this::confirmDelete,
                (id, text, amount) -> Executors.newSingleThreadExecutor().execute(() ->
                        AppDatabase.getInstance(this).notificationDao().updateFields(id, text, amount)),
                (id, currentlyDone, text, amount) -> Executors.newSingleThreadExecutor().execute(() -> {
                    NotificationDao dao = AppDatabase.getInstance(this).notificationDao();
                    dao.updateFields(id, text, amount);
                    dao.setDone(id, !currentlyDone);
                    loadNotifications();
                }));
        recyclerView.setAdapter(adapter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadNotifications();
    }

    private void loadNotifications() {
        Executors.newSingleThreadExecutor().execute(() -> {
            List<SavedNotification> list = AppDatabase.getInstance(this).notificationDao().getAll();
            runOnUiThread(() -> {
                adapter.setItems(list);
                emptyView.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
            });
        });
    }

    private void onSendClicked(long id, long timestamp, String amountStr, String purpose) {
        if (amountStr.isEmpty()) {
            Toast.makeText(this, "Ange ett belopp", Toast.LENGTH_SHORT).show();
            return;
        }

        String evaluated = evaluateAmount(amountStr);
        if (evaluated == null) return;

        pendingSendId = id;
        pendingDateTime = timestamp;
        pendingAmount = evaluated;
        pendingPurpose = purpose.isEmpty() ? "Köp" : purpose;

        if (isSignedIn()) {
            submitTransaction();
        } else {
            signIn();
        }
    }

    private String evaluateAmount(String input) {
        if (input.matches("[0-9]+(\\.[0-9]+)?")) return input;
        try {
            double result = new ExpressionBuilder(input).build().evaluate();
            return String.valueOf((int) Math.ceil(result));
        } catch (Exception e) {
            Toast.makeText(this, "Ogiltigt uttryck", Toast.LENGTH_SHORT).show();
            return null;
        }
    }

    private void submitTransaction() {
        long id = pendingSendId;
        String amount = pendingAmount;
        String purpose = pendingPurpose;
        pendingSendId = -1;

        Data inputData = new Data.Builder()
                .putString(NotificationProcessWorker.KEY_AMOUNT, amount)
                .putString(NotificationProcessWorker.KEY_PURPOSE, purpose)
                .putLong(NotificationProcessWorker.KEY_DATE_TIME, pendingDateTime)
                .build();

        WorkManager.getInstance(this).enqueue(
                new OneTimeWorkRequest.Builder(NotificationProcessWorker.class)
                        .setInputData(inputData)
                        .build());

        Executors.newSingleThreadExecutor().execute(() -> {
            AppDatabase.getInstance(this).notificationDao().markAsSent(id);
            loadNotifications();
        });
    }

    private void confirmDelete(long id) {
        new AlertDialog.Builder(this)
                .setTitle("Ta bort")
                .setMessage("Vill du ta bort detta kvitto?")
                .setPositiveButton("Ta bort", (dialog, which) ->
                        Executors.newSingleThreadExecutor().execute(() -> {
                            AppDatabase.getInstance(this).notificationDao().deleteById(id);
                            loadNotifications();
                        }))
                .setNegativeButton("Avbryt", null)
                .show();
    }

    // --- Auth ---

    private SharedPreferences prefs() {
        return getSharedPreferences("settings", MODE_PRIVATE);
    }

    private boolean isGoogleAuth() {
        return "google".equals(prefs().getString("auth_method", "email"));
    }

    private boolean isSignedIn() {
        if (isGoogleAuth()) return prefs().getString("refresh_token", null) != null;
        return prefs().getString("password", null) != null;
    }

    private void signIn() {
        if (isGoogleAuth()) launchCredentialManager();
        else promptForPassword();
    }

    private void promptForPassword() {
        EditText passwordInput = new EditText(this);
        passwordInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passwordInput.setHint("Lösenord för " + prefs().getString("email", ""));

        new AlertDialog.Builder(this)
                .setTitle("Logga in")
                .setView(passwordInput)
                .setPositiveButton("Logga in", (dialog, which) -> {
                    String password = passwordInput.getText().toString();
                    if (!password.isEmpty()) {
                        prefs().edit().putString("password", password).apply();
                        submitTransaction();
                    }
                })
                .setNegativeButton("Avbryt", null)
                .show();
    }

    private void launchCredentialManager() {
        String serverClientId = prefs().getString("google_client_id",
                "84712828597-2qtp21av10di421c5d16ib8e5508au03.apps.googleusercontent.com");

        GetGoogleIdOption option = new GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(serverClientId)
                .build();

        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build();

        CredentialManager.create(this).getCredentialAsync(
                this, request, new CancellationSignal(),
                Executors.newSingleThreadExecutor(),
                new CredentialManagerCallback<>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        handleGoogleCredential(result.getCredential());
                    }

                    @Override
                    public void onError(GetCredentialException e) {
                        Log.e(TAG, "Credential Manager error: " + e.getLocalizedMessage());
                        launchCredentialManagerAllAccounts(serverClientId);
                    }
                });
    }

    private void launchCredentialManagerAllAccounts(String serverClientId) {
        GetGoogleIdOption option = new GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(serverClientId)
                .build();

        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build();

        CredentialManager.create(this).getCredentialAsync(
                this, request, new CancellationSignal(),
                Executors.newSingleThreadExecutor(),
                new CredentialManagerCallback<>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        handleGoogleCredential(result.getCredential());
                    }

                    @Override
                    public void onError(GetCredentialException e) {
                        Log.e(TAG, "Sign-in failed: " + e.getLocalizedMessage());
                        runOnUiThread(() -> Toast.makeText(NotificationListActivity.this, "Inloggning misslyckades", Toast.LENGTH_SHORT).show());
                    }
                });
    }

    private void handleGoogleCredential(Credential credential) {
        if (credential instanceof CustomCredential
                && credential.getType().equals(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)) {
            GoogleIdTokenCredential tokenCredential =
                    GoogleIdTokenCredential.createFrom(((CustomCredential) credential).getData());
            exchangeGoogleTokenForFirebase(tokenCredential.getIdToken());
        } else {
            Log.w(TAG, "Unexpected credential type");
        }
    }

    private void exchangeGoogleTokenForFirebase(String googleIdToken) {
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                String apiKey = prefs().getString("api_key", SettingsActivity.DEFAULT_API_KEY);
                JSONObject body = new JSONObject();
                body.put("requestUri", "http://localhost");
                body.put("postBody", "id_token=" + googleIdToken + "&providerId=google.com");
                body.put("returnSecureToken", true);

                String url = "https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=" + apiKey;
                String response = httpPost(url, body.toString());
                JSONObject json = new JSONObject(response);

                if (json.has("refreshToken")) {
                    prefs().edit().putString("refresh_token", json.getString("refreshToken")).apply();
                    runOnUiThread(() -> {
                        Toast.makeText(this, "Inloggad", Toast.LENGTH_SHORT).show();
                        if (pendingSendId != -1) submitTransaction();
                    });
                } else {
                    String error = json.has("error")
                            ? json.getJSONObject("error").optString("message") : response;
                    Log.e(TAG, "Google exchange failed: " + error);
                    runOnUiThread(() -> Toast.makeText(this, "Inloggning misslyckades: " + error, Toast.LENGTH_LONG).show());
                }
            } catch (Exception e) {
                Log.e(TAG, "Exchange error: " + e.getMessage());
            }
        });
    }

    private String httpPost(String urlStr, String json) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);
            OutputStream os = conn.getOutputStream();
            os.write(json.getBytes());
            os.close();
            int code = conn.getResponseCode();
            BufferedReader reader = new BufferedReader(new InputStreamReader(
                    code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            reader.close();
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }
}
