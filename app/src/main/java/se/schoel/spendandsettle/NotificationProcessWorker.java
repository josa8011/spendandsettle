package se.schoel.spendandsettle;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Iterator;

public class NotificationProcessWorker extends Worker {

    private static final String TAG = "NotificationWorker";
    public static final String KEY_AMOUNT = "amount";
    public static final String KEY_PURPOSE = "purpose";
    public static final String KEY_DATE_TIME = "dateTime";
    private static final String CHANNEL_ID = "transaction_errors";
    private static final int NOTIFICATION_ID = 1001;

    public NotificationProcessWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        String amount = getInputData().getString(KEY_AMOUNT);
        String purpose = getInputData().getString(KEY_PURPOSE);

        SharedPreferences prefs = getApplicationContext()
                .getSharedPreferences("settings", Context.MODE_PRIVATE);
        String baseUrl = prefs.getString("base_url", SettingsActivity.DEFAULT_BASE_URL);
        String apiKey = prefs.getString("api_key", SettingsActivity.DEFAULT_API_KEY);
        String groupName = prefs.getString("group_name", "test");
        boolean isGoogle = "google".equals(prefs.getString("auth_method", "email"));

        try {
            // Sign in
            String idToken;
            String uid;

            if (isGoogle) {
                String refreshToken = prefs.getString("refresh_token", null);
                if (refreshToken == null) {
                    sendFailureNotification(amount, purpose, "Not signed in — open the app to sign in with Google");
                    return Result.failure();
                }
                String tokenUrl = "https://securetoken.googleapis.com/v1/token?key=" + apiKey;
                String tokenBody = "grant_type=refresh_token&refresh_token=" + refreshToken;
                String tokenResponse = httpPostForm(tokenUrl, tokenBody);
                JSONObject tokenJson = new JSONObject(tokenResponse);
                if (!tokenJson.has("id_token")) {
                    prefs.edit().remove("refresh_token").apply();
                    sendFailureNotification(amount, purpose, "Google sign-in expired — open the app to sign in again");
                    return Result.failure();
                }
                idToken = tokenJson.getString("id_token");
                uid = tokenJson.getString("user_id");
            } else {
                String email = prefs.getString("email", "");
                String password = prefs.getString("password", null);
                if (email.isEmpty() || password == null) {
                    sendFailureNotification(amount, purpose, "Not signed in — open the app to sign in");
                    return Result.failure();
                }
                JSONObject authBody = new JSONObject();
                authBody.put("email", email);
                authBody.put("password", password);
                authBody.put("returnSecureToken", true);
                String authUrl = "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=" + apiKey;
                String authResponse = httpPost(authUrl, authBody.toString());
                JSONObject authJson = new JSONObject(authResponse);
                if (!authJson.has("idToken")) {
                    String error = authJson.has("error") ? authJson.getJSONObject("error").optString("message") : "Unknown";
                    prefs.edit().remove("password").apply();
                    sendFailureNotification(amount, purpose, "Sign-in failed: " + error);
                    return Result.failure();
                }
                idToken = authJson.getString("idToken");
                uid = authJson.getString("localId");
            }

            // Find group
            JSONObject userGroups = httpGet(baseUrl + "/userGroups/" + uid + ".json?auth=" + idToken);
            if (userGroups == null) {
                sendFailureNotification(amount, purpose, "No groups found");
                return Result.failure();
            }

            String groupId = null;
            String memberId = null;
            Iterator<String> groupIds = userGroups.keys();
            while (groupIds.hasNext()) {
                String gId = groupIds.next();
                JSONObject group = httpGet(baseUrl + "/groups/" + gId + ".json?auth=" + idToken);
                if (group != null && groupName.equalsIgnoreCase(group.optString("name"))) {
                    groupId = gId;
                    memberId = userGroups.getJSONObject(gId).optString("member");
                    break;
                }
            }

            if (groupId == null) {
                sendFailureNotification(amount, purpose, "Group '" + groupName + "' not found");
                return Result.failure();
            }

            // Fetch all group members
            JSONObject membersData = httpGet(baseUrl + "/members/" + groupId + ".json?auth=" + idToken);
            JSONArray forWhomArray = new JSONArray();
            if (membersData != null) {
                Iterator<String> memberIds = membersData.keys();
                while (memberIds.hasNext()) {
                    JSONObject entry = new JSONObject();
                    entry.put("memberId", memberIds.next());
                    entry.put("weight", "1");
                    forWhomArray.put(entry);
                }
            }
            if (forWhomArray.length() == 0) {
                JSONObject entry = new JSONObject();
                entry.put("memberId", memberId);
                entry.put("weight", "1");
                forWhomArray.put(entry);
            }

            // Build transaction
            JSONObject whoPaidEntry = new JSONObject();
            whoPaidEntry.put("memberId", memberId);
            whoPaidEntry.put("weight", "1");

            JSONObject item = new JSONObject();
            item.put("amount", amount);
            item.put("forWhom", forWhomArray);

            JSONObject exchangeRates = new JSONObject();
            exchangeRates.put("SEK", "1");

            JSONObject transaction = new JSONObject();
            transaction.put("type", "expense");
            transaction.put("currencyCode", "SEK");
            transaction.put("dateTime", getInputData().getLong(KEY_DATE_TIME, System.currentTimeMillis()));
            transaction.put("purpose", purpose);
            transaction.put("whoPaid", new JSONArray().put(whoPaidEntry));
            transaction.put("items", new JSONArray().put(item));
            transaction.put("exchangeRates", exchangeRates);
            transaction.put("fixedExchangeRate", false);
            transaction.put("timezone", "+01:00");

            String txResponse = httpPost(baseUrl + "/transactions/" + groupId + ".json?auth=" + idToken, transaction.toString());
            Log.d(TAG, "Transaction response: " + txResponse);

            if (txResponse == null || !txResponse.contains("name")) {
                sendFailureNotification(amount, purpose, "Transaction failed: " + txResponse);
                return Result.failure();
            }

            return Result.success();

        } catch (Exception e) {
            Log.e(TAG, "Error: " + e.getMessage());
            sendFailureNotification(amount, purpose, e.getMessage());
            return Result.failure();
        }
    }

    private void sendFailureNotification(String amount, String purpose, String reason) {
        Context ctx = getApplicationContext();
        ctx.getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL_ID, "Transaction Errors", NotificationManager.IMPORTANCE_DEFAULT));

        Intent retryIntent = new Intent(ctx, RetryReceiver.class);
        retryIntent.putExtra(KEY_AMOUNT, amount);
        retryIntent.putExtra(KEY_PURPOSE, purpose);
        PendingIntent retryPendingIntent = PendingIntent.getBroadcast(
                ctx, 0, retryIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Transaction failed")
                .setContentText(reason)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .addAction(0, "Retry", retryPendingIntent)
                .setAutoCancel(true);

        NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, builder.build());
    }

    private String httpPostForm(String urlStr, String formBody) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            conn.setDoOutput(true);
            OutputStream os = conn.getOutputStream();
            os.write(formBody.getBytes());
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
            Log.e(TAG, "POST form error: " + e.getMessage());
            return null;
        }
    }

    private JSONObject httpGet(String urlStr) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept", "application/json");
            if (conn.getResponseCode() != 200) return null;
            BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            reader.close();
            String body = sb.toString();
            return body.equals("null") ? null : new JSONObject(body);
        } catch (Exception e) {
            Log.e(TAG, "GET error: " + e.getMessage());
            return null;
        }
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
            Log.e(TAG, "POST error: " + e.getMessage());
            return null;
        }
    }
}
