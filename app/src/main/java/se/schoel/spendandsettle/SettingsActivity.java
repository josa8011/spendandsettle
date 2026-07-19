package se.schoel.spendandsettle;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class SettingsActivity extends AppCompatActivity {

    static final String DEFAULT_BASE_URL = "https://settle-up-sandbox.firebaseio.com";
    static final String DEFAULT_API_KEY = "AIzaSyCfMEZut1bOgu9d1NHrJiZ7ruRdzfKEHbk";
    static final String DEFAULT_GOOGLE_CLIENT_ID = "84712828597-2qtp21av10di421c5d16ib8e5508au03.apps.googleusercontent.com";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        SharedPreferences prefs = getSharedPreferences("settings", MODE_PRIVATE);

        EditText emailInput = findViewById(R.id.emailInput);
        EditText groupNameInput = findViewById(R.id.groupNameInput);
        EditText baseUrlInput = findViewById(R.id.baseUrlInput);
        EditText apiKeyInput = findViewById(R.id.apiKeyInput);
        RadioGroup authMethodGroup = findViewById(R.id.authMethodGroup);
        EditText googleClientIdInput = findViewById(R.id.googleClientIdInput);
        TextView googleClientIdLabel = findViewById(R.id.googleClientIdLabel);
        Button saveButton = findViewById(R.id.saveButton);

        emailInput.setText(prefs.getString("email", ""));
        groupNameInput.setText(prefs.getString("group_name", "test"));
        baseUrlInput.setText(prefs.getString("base_url", DEFAULT_BASE_URL));
        apiKeyInput.setText(prefs.getString("api_key", DEFAULT_API_KEY));
        googleClientIdInput.setText(prefs.getString("google_client_id", DEFAULT_GOOGLE_CLIENT_ID));

        boolean isGoogle = "google".equals(prefs.getString("auth_method", "email"));
        authMethodGroup.check(isGoogle ? R.id.authGoogle : R.id.authEmail);
        googleClientIdLabel.setVisibility(isGoogle ? View.VISIBLE : View.GONE);
        googleClientIdInput.setVisibility(isGoogle ? View.VISIBLE : View.GONE);

        authMethodGroup.setOnCheckedChangeListener((group, checkedId) -> {
            boolean google = checkedId == R.id.authGoogle;
            googleClientIdLabel.setVisibility(google ? View.VISIBLE : View.GONE);
            googleClientIdInput.setVisibility(google ? View.VISIBLE : View.GONE);
        });

        saveButton.setOnClickListener(v -> {
            String email = emailInput.getText().toString().trim();
            if (email.isEmpty()) {
                Toast.makeText(this, "E-post kan inte vara tomt", Toast.LENGTH_SHORT).show();
                return;
            }

            String oldEmail = prefs.getString("email", "");
            String newAuthMethod = authMethodGroup.getCheckedRadioButtonId() == R.id.authGoogle ? "google" : "email";
            String oldAuthMethod = prefs.getString("auth_method", "email");

            SharedPreferences.Editor editor = prefs.edit()
                    .putString("email", email)
                    .putString("group_name", groupNameInput.getText().toString().trim())
                    .putString("base_url", baseUrlInput.getText().toString().trim())
                    .putString("api_key", apiKeyInput.getText().toString().trim())
                    .putString("google_client_id", googleClientIdInput.getText().toString().trim())
                    .putString("auth_method", newAuthMethod);

            if (!email.equals(oldEmail) || !newAuthMethod.equals(oldAuthMethod)) {
                editor.remove("password").remove("refresh_token");
            }

            editor.apply();
            Toast.makeText(this, "Sparat", Toast.LENGTH_SHORT).show();
            finish();
        });
    }
}
