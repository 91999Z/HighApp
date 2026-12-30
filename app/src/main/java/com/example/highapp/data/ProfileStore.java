// Stores lightweight profile and discovery state locally between app launches.
package com.example.highapp.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.highapp.model.StudentProfile;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

public class ProfileStore {
    // Small local cache for form values and discovery state; Supabase is the shared source of truth.
    private static final String PREFS = "highapp_prefs";
    private static final String KEY_MY_PROFILE = "my_profile";
    private static final String KEY_CONNECTIONS = "connections";
    private static final String KEY_SKIPPED = "skipped";
    private static final String KEY_VERIFICATION_SENT = "verification_sent";

    private final SharedPreferences prefs;

    public ProfileStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public void saveMyProfile(StudentProfile profile) {
        try {
            prefs.edit().putString(KEY_MY_PROFILE, profile.toJson().toString()).apply();
        } catch (JSONException ignored) {
            // Demo app: ignore malformed data
        }
    }

    public StudentProfile getMyProfile() {
        String raw = prefs.getString(KEY_MY_PROFILE, null);
        if (raw == null || raw.isEmpty()) {
            return new StudentProfile("me", "", "", "", "", "", "");
        }
        try {
            return StudentProfile.fromJson(new JSONObject(raw));
        } catch (JSONException e) {
            return new StudentProfile("me", "", "", "", "", "", "");
        }
    }

    public boolean hasMyProfile() {
        // Discovery needs a name plus real grade, district, and school selections.
        StudentProfile me = getMyProfile();
        return me.getName() != null && !me.getName().trim().isEmpty()
                && me.getGrade() != null && !me.getGrade().trim().isEmpty() && !me.getGrade().startsWith("Select")
                && me.getDistrict() != null && !me.getDistrict().trim().isEmpty() && !me.getDistrict().startsWith("Select")
                && me.getSchool() != null && !me.getSchool().trim().isEmpty() && !me.getSchool().startsWith("Select");
    }

    public void setVerificationSent(boolean sent) {
        prefs.edit().putBoolean(KEY_VERIFICATION_SENT, sent).apply();
    }

    public boolean isVerificationSent() {
        return prefs.getBoolean(KEY_VERIFICATION_SENT, false);
    }

    public Set<String> getConnectionIds() {
        // Return copies so callers cannot mutate SharedPreferences' live set instance.
        return new HashSet<>(prefs.getStringSet(KEY_CONNECTIONS, new HashSet<>()));
    }

    public Set<String> getSkippedIds() {
        return new HashSet<>(prefs.getStringSet(KEY_SKIPPED, new HashSet<>()));
    }

    public void addConnection(String id) {
        Set<String> ids = getConnectionIds();
        ids.add(id);
        prefs.edit().putStringSet(KEY_CONNECTIONS, ids).apply();
    }

    public void addSkipped(String id) {
        Set<String> ids = getSkippedIds();
        ids.add(id);
        prefs.edit().putStringSet(KEY_SKIPPED, ids).apply();
    }

    public void removeSkipped(String id) {
        Set<String> ids = getSkippedIds();
        ids.remove(id);
        prefs.edit().putStringSet(KEY_SKIPPED, ids).apply();
    }

    public boolean isConnected(String id) {
        return getConnectionIds().contains(id);
    }

}
