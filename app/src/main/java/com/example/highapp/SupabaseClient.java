// Small REST/Auth/Storage client shared by app screens for Supabase requests.
package com.example.highapp;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okhttp3.HttpUrl;

public class SupabaseClient {
    // Activities use this callback so network work stays off the Android UI thread.
    public interface ResultCallback {
        void onSuccess(String body);
        void onError(String message);
    }

    // Keep the current auth session locally so screens can make authenticated API calls.
    private static final String PREFS = "supabase_auth";
    private static final String KEY_TOKEN = "access_token";
    private static final String KEY_REFRESH = "refresh_token";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_EMAIL = "email";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private static SupabaseClient instance;

    // One client and one local session store are shared across activities.
    private final OkHttpClient http = new OkHttpClient();
    private final SharedPreferences prefs;

    private SupabaseClient(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized SupabaseClient getInstance(Context context) {
        if (instance == null) instance = new SupabaseClient(context);
        return instance;
    }

    public static boolean isConfigured() {
        return AppConstants.SUPABASE_URL != null
                && !AppConstants.SUPABASE_URL.trim().isEmpty()
                && !AppConstants.SUPABASE_URL.contains("YOUR_PROJECT_REF")
                && AppConstants.SUPABASE_ANON_KEY != null
                && !AppConstants.SUPABASE_ANON_KEY.trim().isEmpty()
                && !AppConstants.SUPABASE_ANON_KEY.contains("YOUR_");
    }

    public boolean isSignedIn() {
        return getAccessToken() != null && !getAccessToken().isEmpty() && getUserId() != null && !getUserId().isEmpty();
    }

    public String getAccessToken() { return prefs.getString(KEY_TOKEN, ""); }
    public String getUserId() { return prefs.getString(KEY_USER_ID, ""); }
    public String getEmail() { return prefs.getString(KEY_EMAIL, ""); }

    public void signOut() {
        prefs.edit().clear().apply();
    }

    public void signIn(String email, String password, ResultCallback cb) {
        auth("token?grant_type=password", email, password, cb);
    }

    public void signUp(String email, String password, ResultCallback cb) {
        auth("signup", email, password, cb);
    }

    private void auth(String path, String email, String password, ResultCallback cb) {
        // Call Supabase Auth and save a returned session; signup may require email confirmation first.
        try {
            JSONObject body = new JSONObject();
            body.put("email", email);
            body.put("password", password);
            Request request = new Request.Builder()
                    .url(AppConstants.SUPABASE_URL + "/auth/v1/" + path)
                    .addHeader("apikey", AppConstants.SUPABASE_ANON_KEY)
                    .addHeader("Content-Type", "application/json")
                    .post(RequestBody.create(body.toString(), JSON))
                    .build();
            http.newCall(request).enqueue(new Callback() {
                @Override public void onFailure(Call call, IOException e) { cb.onError(e.getMessage()); }
                @Override public void onResponse(Call call, Response response) throws IOException {
                    String resp = response.body() != null ? response.body().string() : "";
                    if (!response.isSuccessful()) { cb.onError(parseError(resp)); return; }
                    try {
                        JSONObject o = new JSONObject(resp);
                        // Supabase returns a session when the user can sign in immediately.
                        // With email confirmation enabled, signup instead returns just the user.
                        JSONObject session = o.has("access_token") ? o : o.optJSONObject("session");
                        JSONObject user = o.optJSONObject("user");
                        if (user == null && (o.has("id") || o.has("email"))) user = o;
                        if (session == null && user == null) { cb.onError("Unexpected auth response."); return; }
                        if (session != null) {
                            SharedPreferences.Editor ed = prefs.edit();
                            ed.putString(KEY_TOKEN, session.optString("access_token", ""));
                            ed.putString(KEY_REFRESH, session.optString("refresh_token", ""));
                            JSONObject su = session.optJSONObject("user");
                            if (su == null) su = user;
                            if (su != null) {
                                ed.putString(KEY_USER_ID, su.optString("id", ""));
                                ed.putString(KEY_EMAIL, su.optString("email", email));
                            } else {
                                ed.putString(KEY_EMAIL, email);
                            }
                            ed.apply();
                        }
                        cb.onSuccess(resp);
                    } catch (JSONException e) {
                        cb.onError("Bad auth response.");
                    }
                }
            });
        } catch (Exception e) {
            cb.onError(e.getMessage());
        }
    }

    // PostgREST helpers build the common table operations used by the activities.
    public void get(String table, String queryParams, ResultCallback cb) {
        request("GET", "/rest/v1/" + table + (queryParams == null || queryParams.isEmpty() ? "" : "?" + queryParams), null, false, cb);
    }

    public void insert(String table, JSONObject body, ResultCallback cb) {
        request("POST", "/rest/v1/" + table, body == null ? null : body.toString(), false, cb);
    }

    public void upsert(String table, JSONObject body, String onConflict, ResultCallback cb) {
        String q = (onConflict == null || onConflict.isEmpty()) ? "" : "?on_conflict=" + encode(onConflict);
        request("POST", "/rest/v1/" + table + q, body == null ? null : body.toString(), true, cb);
    }

    public void patch(String table, String queryParams, JSONObject body, ResultCallback cb) {
        request("PATCH", "/rest/v1/" + table + (queryParams == null || queryParams.isEmpty() ? "" : "?" + queryParams),
                body == null ? null : body.toString(), false, cb);
    }

    public void delete(String table, String queryParams, ResultCallback cb) {
        request("DELETE", "/rest/v1/" + table + (queryParams == null || queryParams.isEmpty() ? "" : "?" + queryParams),
                null, false, cb);
    }

    private void request(String method, String path, String body, boolean upsert, ResultCallback cb) {
        // All REST calls use the publishable project key plus the signed-in user's JWT.
        Request.Builder b = new Request.Builder()
                .url(AppConstants.SUPABASE_URL + path)
                .addHeader("apikey", AppConstants.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + getAccessToken())
                .addHeader("Accept", "application/json");
        if (upsert) b.addHeader("Prefer", "resolution=merge-duplicates,return=representation");
        else if ("POST".equals(method)) b.addHeader("Prefer", "return=representation");
        if ("PATCH".equals(method)) b.addHeader("Prefer", "return=representation");

        RequestBody rb = body == null ? (("GET".equals(method)) ? null : RequestBody.create("", JSON)) : RequestBody.create(body, JSON);
        if ("GET".equals(method)) b.get();
        else if ("POST".equals(method)) b.post(rb);
        else if ("PATCH".equals(method)) b.patch(rb);
        else if ("DELETE".equals(method)) b.delete(rb);
        else b.method(method, rb);

        http.newCall(b.build()).enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException e) { cb.onError(e.getMessage()); }
            @Override public void onResponse(Call call, Response response) throws IOException {
                String resp = response.body() != null ? response.body().string() : "";
                if (!response.isSuccessful()) { cb.onError(parseError(resp)); return; }
                cb.onSuccess(resp);
            }
        });
    }

    public static String encode(String v) {
        try { return URLEncoder.encode(v, StandardCharsets.UTF_8.name()); }
        catch (Exception e) { return v; }
    }

    public static String parseError(String resp) {
        // Convert common Auth errors into friendlier messages; preserve other server messages.
        if (resp == null || resp.trim().isEmpty()) return "Request failed.";
        try {
            JSONObject o = new JSONObject(resp);
            String code = o.optString("error_code", "");
            if ("over_email_send_rate_limit".equals(code)) {
                return "Too many signup emails. Wait about a minute or open the confirmation email already sent.";
            }
            if ("email_not_confirmed".equals(code)) {
                return "Confirm your email first (check your inbox), then sign in.";
            }
            if ("invalid_credentials".equals(code)) {
                return "Wrong email or password.";
            }
            String msg = o.optString("msg", "");
            if (msg.isEmpty()) msg = o.optString("error_description", "");
            if (msg.isEmpty()) msg = o.optString("message", "");
            if (msg.isEmpty()) msg = o.optString("error", "");
            if (!msg.isEmpty()) return msg;
        } catch (Exception ignored) {}
        return resp.length() > 160 ? resp.substring(0, 160) : resp;
    }

    public void uploadVerificationPhoto(String objectPath, byte[] bytes, String contentType, ResultCallback cb) {
        // ID images live in a private bucket; callers provide the user's scoped object path.
        RequestBody rb = RequestBody.create(bytes, MediaType.parse(contentType == null || contentType.isEmpty() ? "image/jpeg" : contentType));
        Request req = new Request.Builder()
                .url(AppConstants.SUPABASE_URL + "/storage/v1/object/" + SupabaseTables.VERIFICATION_BUCKET + "/" + objectPath)
                .addHeader("apikey", AppConstants.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + getAccessToken())
                .addHeader("x-upsert", "true")
                .post(rb)
                .build();
        http.newCall(req).enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException e) { cb.onError(e.getMessage()); }
            @Override public void onResponse(Call call, Response response) throws IOException {
                String resp = response.body() != null ? response.body().string() : "";
                if (!response.isSuccessful()) { cb.onError(parseError(resp)); return; }
                cb.onSuccess(objectPath);
            }
        });
    }

    public void downloadVerificationPhoto(String objectPath, BytesCallback cb) {
        // The authenticated endpoint lets Storage RLS decide whether this user may view the image.
        Request req = new Request.Builder()
                .url(AppConstants.SUPABASE_URL + "/storage/v1/object/authenticated/" + SupabaseTables.VERIFICATION_BUCKET + "/" + objectPath)
                .addHeader("apikey", AppConstants.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + getAccessToken())
                .get()
                .build();
        http.newCall(req).enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException e) { cb.onError(e.getMessage()); }
            @Override public void onResponse(Call call, Response response) throws IOException {
                ResponseBody body = response.body();
                byte[] bytes = body != null ? body.bytes() : new byte[0];
                if (!response.isSuccessful()) {
                    cb.onError(parseError(new String(bytes, StandardCharsets.UTF_8)));
                    return;
                }
                cb.onSuccess(bytes);
            }
        });
    }

    public void deleteVerificationPhoto(String objectPath, ResultCallback cb) {
        if (objectPath == null || objectPath.trim().isEmpty()) { cb.onSuccess(""); return; }
        // Storage's delete API accepts object paths in a JSON prefixes array.
        Request req = new Request.Builder()
                .url(AppConstants.SUPABASE_URL + "/storage/v1/object/" + SupabaseTables.VERIFICATION_BUCKET)
                .addHeader("apikey", AppConstants.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + getAccessToken())
                .delete(RequestBody.create("{\"prefixes\":[\"" + objectPath.replace("\"", "") + "\"]}", JSON))
                .build();
        http.newCall(req).enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException e) { cb.onError(e.getMessage()); }
            @Override public void onResponse(Call call, Response response) throws IOException {
                String resp = response.body() != null ? response.body().string() : "";
                if (!response.isSuccessful()) { cb.onError(parseError(resp)); return; }
                cb.onSuccess(resp);
            }
        });
    }

    public interface BytesCallback {
        void onSuccess(byte[] bytes);
        void onError(String message);
    }

    public static JSONArray arr(String body) {
        try { return new JSONArray(body); } catch (Exception e) { return new JSONArray(); }
    }
    public static JSONObject obj(String body) {
        try { return new JSONObject(body); } catch (Exception e) { return new JSONObject(); }
    }
}
