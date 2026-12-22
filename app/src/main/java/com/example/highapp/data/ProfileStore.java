package com.example.highapp.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.highapp.model.StudentProfile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ProfileStore {
    private static final String PREFS = "highapp_prefs";
    private static final String KEY_MY_PROFILE = "my_profile";
    private static final String KEY_CONNECTIONS = "connections";
    private static final String KEY_SKIPPED = "skipped";
    private static final String KEY_MESSAGES_PREFIX = "messages_";
    private static final String KEY_STUDENT_ID = "student_id";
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
        StudentProfile me = getMyProfile();
        return me.getName() != null && !me.getName().trim().isEmpty()
                && me.getGrade() != null && !me.getGrade().trim().isEmpty() && !me.getGrade().startsWith("Select")
                && me.getDistrict() != null && !me.getDistrict().trim().isEmpty() && !me.getDistrict().startsWith("Select")
                && me.getSchool() != null && !me.getSchool().trim().isEmpty() && !me.getSchool().startsWith("Select");
    }

    public void saveStudentId(String studentId) {
        prefs.edit().putString(KEY_STUDENT_ID, studentId == null ? "" : studentId.trim()).apply();
    }

    public String getStudentId() {
        return prefs.getString(KEY_STUDENT_ID, "");
    }

    public void setVerificationSent(boolean sent) {
        prefs.edit().putBoolean(KEY_VERIFICATION_SENT, sent).apply();
    }

    public boolean isVerificationSent() {
        return prefs.getBoolean(KEY_VERIFICATION_SENT, false);
    }

    public Set<String> getConnectionIds() {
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

    public boolean isConnected(String id) {
        return getConnectionIds().contains(id);
    }

    public List<StudentProfile> getDiscoverProfiles(String filter) {
        StudentProfile me = getMyProfile();
        Set<String> seen = new HashSet<>();
        seen.addAll(getConnectionIds());
        seen.addAll(getSkippedIds());

        List<StudentProfile> out = new ArrayList<>();
        for (StudentProfile p : SampleProfiles.get(me.getDistrict(), me.getSchool())) {
            if (seen.contains(p.getId())) continue;
            if (!p.matchesFilter(filter)) continue;
            out.add(p);
        }
        return out;
    }

    public List<StudentProfile> getConnectedProfiles() {
        StudentProfile me = getMyProfile();
        Set<String> ids = getConnectionIds();
        List<StudentProfile> out = new ArrayList<>();
        for (StudentProfile p : SampleProfiles.get(me.getDistrict(), me.getSchool())) {
            if (ids.contains(p.getId())) out.add(p);
        }
        return out;
    }

    public StudentProfile getProfileById(String id) {
        if ("me".equals(id)) return getMyProfile();
        StudentProfile me = getMyProfile();
        for (StudentProfile p : SampleProfiles.get(me.getDistrict(), me.getSchool())) {
            if (p.getId().equals(id)) return p;
        }
        return null;
    }

    public List<String> getMessages(String profileId) {
        String raw = prefs.getString(KEY_MESSAGES_PREFIX + profileId, "[]");
        List<String> messages = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                messages.add(arr.optString(i, ""));
            }
        } catch (JSONException ignored) {
        }
        return messages;
    }

    public void addMessage(String profileId, String message) {
        List<String> messages = getMessages(profileId);
        messages.add(message);
        JSONArray arr = new JSONArray();
        for (String m : messages) arr.put(m);
        prefs.edit().putString(KEY_MESSAGES_PREFIX + profileId, arr.toString()).apply();
    }
}
