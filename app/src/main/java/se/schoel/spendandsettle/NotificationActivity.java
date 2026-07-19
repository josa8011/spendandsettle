package se.schoel.spendandsettle;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.text.InputType;
import android.util.Log;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;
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
import java.util.concurrent.Executors;
import java.util.regex.*;

import static com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL;

public class NotificationActivity extends AppCompatActivity {

    public static String EXTRA_NOTIFICATION_TEXT = "EXTRA_NOTIFICATION_TEXT";

    private EditText purchaseText;
    private EditText numberInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activitiy_notification);

        String text = "";
        if (getIntent() != null && getIntent().hasExtra(EXTRA_NOTIFICATION_TEXT)) {
            text = getIntent().getStringExtra(EXTRA_NOTIFICATION_TEXT);
        }

        purchaseText = findViewById(R.id.purchaseText);
        numberInput = findViewById(R.id.numberInput);
        Button submitButton = findViewById(R.id.submitButton);

        purchaseText.setText(text);

        Float amount = parseAmount(text);
        if (amount != null) {
            numberInput.setText(String.valueOf((int) Math.ceil(amount)));
        }

        submitButton.setOnClickListener(v -> submitInput());

        numberInput.requestFocus();
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);

        if (!isSignedIn()) {
            signIn();
        }
    }

    private SharedPreferences prefs() {
        return getSharedPreferences("settings", MODE_PRIVATE);
    }

    private boolean isGoogleAuth() {
        return "google".equals(prefs().getString("auth_method", "email"));
    }

    private boolean isSignedIn() {
        if (isGoogleAuth()) {
            return prefs().getString("refresh_token", null) != null;
        } else {
            return prefs().getString("password", null) != null;
        }
    }

    private void signIn() {
        if (isGoogleAuth()) {
            launchCredentialManager();
        } else {
            promptForPassword();
        }
    }

    private Float parseAmount(String purchaseText) {
        String regex = "(\\d[\\d\\s]*,\\d{2})\\s*kr";
        Pattern pattern = Pattern.compile(regex);
        Matcher matcher = pattern.matcher(purchaseText);
        Float amount = null;
        if (matcher.find()) {
            try {
                amount = Float.valueOf(matcher.group(1).replace(" ", "").replace(",", "."));
            } catch (Exception ignored) {}
        }
        return amount;
    }

    private void promptForPassword() {
        EditText passwordInput = new EditText(this);
        passwordInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passwordInput.setHint("Password for " + prefs().getString("email", ""));

        new AlertDialog.Builder(this)
                .setTitle("Logga in")
                .setView(passwordInput)
                .setPositiveButton("Logga in", (dialog, which) -> {
                    String password = passwordInput.getText().toString();
                    if (!password.isEmpty()) {
                        prefs().edit().putString("password", password).apply();
                    }
                })
                .setNegativeButton("Avbryt", null)
                .show();
    }

    private void launchCredentialManager() {
        String serverClientId = prefs().getString("google_client_id",
                "84712828597-2qtp21av10di421c5d16ib8e5508au03.apps.googleusercontent.com");

        GetGoogleIdOption googleIdOption = new GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(serverClientId)
                .build();

        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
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
                        Log.e("NotificationActivity", "Credential Manager error: " + e.getLocalizedMessage());
                        launchCredentialManagerAllAccounts(serverClientId);
                    }
                });
    }

    private void launchCredentialManagerAllAccounts(String serverClientId) {
        GetGoogleIdOption googleIdOption = new GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(serverClientId)
                .build();

        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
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
                        Log.e("NotificationActivity", "Sign-in failed: " + e.getLocalizedMessage());
                        runOnUiThread(() -> Toast.makeText(NotificationActivity.this, "Inloggning misslyckades", Toast.LENGTH_SHORT).show());
                    }
                });
    }

    private void handleGoogleCredential(Credential credential) {
        if (credential instanceof CustomCredential && credential.getType().equals(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)) {
            GoogleIdTokenCredential googleIdTokenCredential = GoogleIdTokenCredential.createFrom(((CustomCredential) credential).getData());
            exchangeGoogleTokenForFirebase(googleIdTokenCredential.getIdToken());
        } else {
            Log.w("NotificationActivity", "Unexpected credential type");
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
                    Log.d("NotificationActivity", "Google sign-in successful");
                    runOnUiThread(() -> Toast.makeText(this, "Inloggad", Toast.LENGTH_SHORT).show());
                } else {
                    String error = json.has("error") ? json.getJSONObject("error").optString("message") : response;
                    Log.e("NotificationActivity", "Google exchange failed: " + error);
                    runOnUiThread(() -> Toast.makeText(this, "Inloggning misslyckades: " + error, Toast.LENGTH_LONG).show());
                }
            } catch (Exception e) {
                Log.e("NotificationActivity", "Exchange error: " + e.getMessage());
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

    private void submitInput() {
        String input = numberInput.getText().toString();
        if (input.isEmpty()) {
            Toast.makeText(this, "Ange ett belopp", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            if (!input.matches("[0-9]+(\\.[0-9]+)?")) {
                double amount = new ExpressionBuilder(input).build().evaluate();
                numberInput.setText(String.valueOf((int) Math.ceil(amount)));
                return;
            }
        } catch (Exception e) {
            Toast.makeText(this, "Ogiltigt uttryck", Toast.LENGTH_SHORT).show();
            return;
        }

        String purpose = purchaseText.getText().toString();
        if (purpose.isEmpty()) purpose = "Purchase";

        Data inputData = new Data.Builder()
                .putString(NotificationProcessWorker.KEY_AMOUNT, input)
                .putString(NotificationProcessWorker.KEY_PURPOSE, purpose)
                .build();

        WorkManager.getInstance(this).enqueue(
                new OneTimeWorkRequest.Builder(NotificationProcessWorker.class)
                        .setInputData(inputData)
                        .build());

        setResult(RESULT_OK);
        finish();
    }
}
