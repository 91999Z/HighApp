package com.example.highapp;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.highapp.data.ProfileStore;
import com.example.highapp.databinding.ActivityMainBinding;
import com.example.highapp.model.StudentProfile;
import com.example.highapp.ui.ConnectionsAdapter;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private ProfileStore store;
    private SupabaseClient supabase;
    private ConnectionsAdapter connectionsAdapter;
    private List<StudentProfile> discoverList = new ArrayList<>();
    private int discoverIndex = 0;
    private String currentFilter = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        store = new ProfileStore(this);
        supabase = SupabaseClient.getInstance(this);
        setupSpinners();

        if (!SupabaseClient.isConfigured()) {
            Toast.makeText(this, "Supabase not configured. Add URL/key in AppConstants.java", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        if (!supabase.isSignedIn()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        connectionsAdapter = new ConnectionsAdapter(profile -> {
            Intent intent = new Intent(MainActivity.this, ProfileDetailActivity.class);
            intent.putExtra(ProfileDetailActivity.EXTRA_PROFILE_ID, profile.getId());
            intent.putExtra(ProfileDetailActivity.EXTRA_PROFILE_NAME, profile.getName());
            startActivity(intent);
        });
        binding.connectionsList.setLayoutManager(new LinearLayoutManager(this));
        binding.connectionsList.setAdapter(connectionsAdapter);

        binding.bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_discover) { showTab(Tab.DISCOVER); return true; }
            if (id == R.id.nav_connections) { showTab(Tab.CONNECTIONS); return true; }
            if (id == R.id.nav_profile) { showTab(Tab.PROFILE); return true; }
            return false;
        });

        binding.connectButton.setOnClickListener(v -> handleConnect());
        binding.skipButton.setOnClickListener(v -> handleSkip());
        binding.filterApplyButton.setOnClickListener(v -> { currentFilter = textOf(binding.filterInput); loadDiscover(); });
        binding.filterClearButton.setOnClickListener(v -> { binding.filterInput.setText(""); currentFilter = ""; loadDiscover(); });
        binding.saveProfileButton.setOnClickListener(v -> saveMyProfile());
        binding.verifyButton.setOnClickListener(v -> sendVerificationRequest());
        binding.signOutButton.setOnClickListener(v -> signOut());
        binding.adminButton.setOnClickListener(v -> startActivity(new Intent(this, AdminActivity.class)));

        boolean isAdmin = supabase.getEmail() != null && supabase.getEmail().equalsIgnoreCase(AppConstants.ADMIN_EMAIL);
        binding.adminButton.setVisibility(isAdmin ? View.VISIBLE : View.GONE);

        loadMyProfileFromSupabase();
        refreshConnections();
        refreshVerificationStatus();
        binding.bottomNav.setSelectedItemId(R.id.nav_profile);
        showTab(Tab.PROFILE);
    }

    @Override protected void onResume() {
        super.onResume();
        if (SupabaseClient.isConfigured() && supabase != null && supabase.isSignedIn()) {
            refreshConnections();
            loadDiscover();
            refreshVerificationStatus();
        }
    }

    private void setupSpinners() {
        bindSpinner(binding.inputGradeSpinner, AppConstants.GRADES);
        bindSpinner(binding.inputDistrictSpinner, AppConstants.DISTRICTS);
        bindSpinner(binding.inputSchoolSpinner, AppConstants.SCHOOLS);
    }
    private void bindSpinner(Spinner spinner, List<String> items) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
    }

    private void saveMyProfile() {
        String name = textOf(binding.inputName);
        String grade = selectedValue(binding.inputGradeSpinner);
        String district = selectedValue(binding.inputDistrictSpinner);
        String school = selectedValue(binding.inputSchoolSpinner);
        String interests = textOf(binding.inputInterests);
        String bio = textOf(binding.inputBio);

        if (name.isEmpty()) { binding.inputName.setError("Name is required"); binding.inputName.requestFocus(); return; }
        if (isPlaceholder(grade)) { Toast.makeText(this, "Please select a grade", Toast.LENGTH_SHORT).show(); return; }
        if (isPlaceholder(district)) { Toast.makeText(this, "Please select a district", Toast.LENGTH_SHORT).show(); return; }
        if (isPlaceholder(school)) { Toast.makeText(this, "Please select a school", Toast.LENGTH_SHORT).show(); return; }

        StudentProfile me = new StudentProfile(supabase.getUserId(), name, grade, district, school, interests, bio);
        store.saveMyProfile(me);
        store.saveStudentId(textOf(binding.inputStudentId));

        try {
            JSONObject body = new JSONObject();
            body.put("id", supabase.getUserId());
            body.put("email", supabase.getEmail());
            body.put("name", name);
            body.put("grade", grade);
            body.put("district", district);
            body.put("school", school);
            body.put("interests", interests);
            body.put("bio", bio);
            body.put("updated_at", System.currentTimeMillis());
            binding.saveProfileButton.setEnabled(false);
            supabase.upsert(SupabaseTables.PROFILES, body, "id", new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String resp) {
                    runOnUiThread(() -> {
                        binding.saveProfileButton.setEnabled(true);
                        Toast.makeText(MainActivity.this, R.string.profile_saved, Toast.LENGTH_SHORT).show();
                        binding.bottomNav.setSelectedItemId(R.id.nav_discover);
                        showTab(Tab.DISCOVER);
                        loadDiscover();
                    });
                }
                @Override public void onError(String message) {
                    runOnUiThread(() -> {
                        binding.saveProfileButton.setEnabled(true);
                        Toast.makeText(MainActivity.this, "Save failed: " + message, Toast.LENGTH_LONG).show();
                    });
                }
            });
        } catch (Exception e) {
            binding.saveProfileButton.setEnabled(true);
            Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void loadMyProfileFromSupabase() {
        String uid = supabase.getUserId();
        supabase.get(SupabaseTables.PROFILES, "id=eq." + SupabaseClient.encode(uid) + "&select=*", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                if (arr.length() > 0) {
                    JSONObject o = arr.optJSONObject(0);
                    if (o != null) {
                        StudentProfile p = fromJson(o);
                        store.saveMyProfile(p);
                    }
                }
                runOnUiThread(() -> {
                    loadMyProfileIntoForm();
                    updateDiscoverContext();
                    if (store.hasMyProfile()) { binding.bottomNav.setSelectedItemId(R.id.nav_discover); showTab(Tab.DISCOVER); loadDiscover(); }
                });
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> { loadMyProfileIntoForm(); updateDiscoverContext(); });
            }
        });
    }

    private void loadMyProfileIntoForm() {
        StudentProfile me = store.getMyProfile();
        binding.inputName.setText(me.getName());
        setSpinnerToValue(binding.inputGradeSpinner, me.getGrade());
        setSpinnerToValue(binding.inputDistrictSpinner, me.getDistrict());
        setSpinnerToValue(binding.inputSchoolSpinner, me.getSchool());
        binding.inputInterests.setText(me.getInterests());
        binding.inputBio.setText(me.getBio());
        binding.inputStudentId.setText(store.getStudentId());
    }

    private void loadDiscover() {
        updateDiscoverContext();
        if (!store.hasMyProfile()) { discoverList = new ArrayList<>(); discoverIndex = 0; renderCurrentDiscoverCard(); return; }
        StudentProfile me = store.getMyProfile();
        String q = "select=*&school=eq." + SupabaseClient.encode(me.getSchool())
                + "&district=eq." + SupabaseClient.encode(me.getDistrict())
                + "&id=neq." + SupabaseClient.encode(supabase.getUserId());
        supabase.get(SupabaseTables.PROFILES, q, new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                Set<String> seen = new HashSet<>();
                seen.addAll(store.getConnectionIds());
                seen.addAll(store.getSkippedIds());
                List<StudentProfile> out = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    StudentProfile p = fromJson(o);
                    if (seen.contains(p.getId())) continue;
                    if (!p.matchesFilter(currentFilter)) continue;
                    out.add(p);
                }
                runOnUiThread(() -> { discoverList = out; discoverIndex = 0; renderCurrentDiscoverCard(); });
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> { discoverList = new ArrayList<>(); discoverIndex = 0; renderCurrentDiscoverCard(); Toast.makeText(MainActivity.this, "Could not load profiles: " + message, Toast.LENGTH_SHORT).show(); });
            }
        });
    }

    private void updateDiscoverContext() {
        StudentProfile me = store.getMyProfile();
        if (store.hasMyProfile()) binding.discoverContext.setText("Showing students for " + me.getSchoolLabel() + ".");
        else binding.discoverContext.setText(getString(R.string.school_info_missing));
    }

    private void renderCurrentDiscoverCard() {
        if (discoverList == null || discoverIndex >= discoverList.size()) {
            binding.profileCard.setVisibility(View.GONE);
            binding.discoverActions.setVisibility(View.GONE);
            binding.emptyDiscover.setVisibility(View.VISIBLE);
            return;
        }
        StudentProfile p = discoverList.get(discoverIndex);
        binding.profileCard.setVisibility(View.VISIBLE);
        binding.discoverActions.setVisibility(View.VISIBLE);
        binding.emptyDiscover.setVisibility(View.GONE);
        binding.cardAvatar.setText(p.getInitials());
        binding.cardName.setText(p.getName());
        binding.cardGrade.setText(p.getGradeLabel());
        binding.cardSchool.setText(p.getSchoolLabel());
        binding.cardInterests.setText(p.getInterestsLabel());
        binding.cardBio.setText(p.getBio());
    }

    private void handleConnect() {
        StudentProfile current = getCurrentDiscover();
        if (current == null) return;
        store.addConnection(current.getId());
        try {
            JSONObject body = new JSONObject();
            body.put("user_id", supabase.getUserId());
            body.put("connected_user_id", current.getId());
            body.put("created_at", System.currentTimeMillis());
            supabase.upsert(SupabaseTables.CONNECTIONS, body, "user_id,connected_user_id", new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String body) { }
                @Override public void onError(String message) { }
            });
        } catch (Exception ignored) {}
        Toast.makeText(this, "Connected with " + current.getName() + "!", Toast.LENGTH_SHORT).show();
        advanceDiscover();
        refreshConnections();
    }
    private void handleSkip() { StudentProfile c = getCurrentDiscover(); if (c == null) return; store.addSkipped(c.getId()); advanceDiscover(); }
    private void advanceDiscover() { discoverIndex++; renderCurrentDiscoverCard(); }
    private StudentProfile getCurrentDiscover() { return (discoverList == null || discoverIndex >= discoverList.size()) ? null : discoverList.get(discoverIndex); }

    private void refreshConnections() {
        String uid = supabase.getUserId();
        if (uid == null || uid.isEmpty()) { showConnections(new ArrayList<>()); return; }
        supabase.get(SupabaseTables.CONNECTIONS, "user_id=eq." + SupabaseClient.encode(uid) + "&select=connected_user_id", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                List<String> ids = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null) { String id = o.optString("connected_user_id", ""); if (!id.isEmpty()) { ids.add(id); store.addConnection(id); } }
                }
                // also include local ids
                for (String id : store.getConnectionIds()) if (!ids.contains(id)) ids.add(id);
                if (ids.isEmpty()) { runOnUiThread(() -> showConnections(new ArrayList<>())); return; }
                fetchProfilesByIds(ids);
            }
            @Override public void onError(String message) { fetchProfilesByIds(new ArrayList<>(store.getConnectionIds())); }
        });
    }

    private void fetchProfilesByIds(List<String> ids) {
        if (ids.isEmpty()) { runOnUiThread(() -> showConnections(new ArrayList<>())); return; }
        StringBuilder in = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) in.append(",");
            in.append(SupabaseClient.encode(ids.get(i)));
        }
        supabase.get(SupabaseTables.PROFILES, "id=in.(" + in + ")&select=*", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                List<StudentProfile> list = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) { JSONObject o = arr.optJSONObject(i); if (o != null) list.add(fromJson(o)); }
                // fallback for missing
                for (String id : ids) {
                    boolean found = false; for (StudentProfile p : list) if (id.equals(p.getId())) { found = true; break; }
                    if (!found) list.add(new StudentProfile(id, "Student", "", "", "", "", ""));
                }
                runOnUiThread(() -> showConnections(list));
            }
            @Override public void onError(String message) { runOnUiThread(() -> showConnections(new ArrayList<>())); }
        });
    }

    private void showConnections(List<StudentProfile> connections) {
        connectionsAdapter.setItems(connections);
        binding.emptyConnections.setVisibility(connections.isEmpty() ? View.VISIBLE : View.GONE);
        binding.connectionsList.setVisibility(connections.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void sendVerificationRequest() {
        StudentProfile me = store.getMyProfile();
        String studentId = textOf(binding.inputStudentId);
        store.saveStudentId(studentId);
        if (!store.hasMyProfile()) { Toast.makeText(this, R.string.verification_missing_profile, Toast.LENGTH_SHORT).show(); showTab(Tab.PROFILE); return; }
        if (studentId.isEmpty()) { binding.inputStudentId.setError(getString(R.string.verification_missing_id)); binding.inputStudentId.requestFocus(); return; }
        try {
            JSONObject body = new JSONObject();
            body.put("user_id", supabase.getUserId());
            body.put("name", me.getName());
            body.put("email", supabase.getEmail());
            body.put("grade", me.getGrade());
            body.put("district", me.getDistrict());
            body.put("school", me.getSchool());
            body.put("student_id", studentId);
            body.put("status", "pending");
            body.put("submitted_at", System.currentTimeMillis());
            binding.verifyButton.setEnabled(false);
            supabase.upsert(SupabaseTables.VERIFICATION_REQUESTS, body, "user_id", new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String body) {
                    runOnUiThread(() -> { binding.verifyButton.setEnabled(true); store.setVerificationSent(true); refreshVerificationStatus(); Toast.makeText(MainActivity.this, R.string.verification_sent, Toast.LENGTH_SHORT).show(); });
                }
                @Override public void onError(String message) {
                    runOnUiThread(() -> { binding.verifyButton.setEnabled(true); Toast.makeText(MainActivity.this, "Verification submit failed: " + message, Toast.LENGTH_LONG).show(); });
                }
            });
        } catch (Exception e) {
            binding.verifyButton.setEnabled(true);
            Toast.makeText(this, "Verification submit failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void refreshVerificationStatus() {
        supabase.get(SupabaseTables.VERIFICATION_REQUESTS, "user_id=eq." + SupabaseClient.encode(supabase.getUserId()) + "&select=status", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                String status = arr.length() > 0 ? arr.optJSONObject(0).optString("status", "") : "";
                runOnUiThread(() -> {
                    if ("approved".equalsIgnoreCase(status)) binding.verificationStatus.setText(R.string.verification_status_approved);
                    else if ("rejected".equalsIgnoreCase(status)) binding.verificationStatus.setText(R.string.verification_status_rejected);
                    else if ("pending".equalsIgnoreCase(status)) binding.verificationStatus.setText(R.string.verification_status_sent);
                    else binding.verificationStatus.setText(R.string.verification_status_not_sent);
                });
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> binding.verificationStatus.setText(store.isVerificationSent() ? R.string.verification_status_sent : R.string.verification_status_not_sent));
            }
        });
    }

    private void signOut() {
        supabase.signOut();
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    private StudentProfile fromJson(JSONObject o) {
        return new StudentProfile(o.optString("id", ""), o.optString("name", ""), o.optString("grade", ""),
                o.optString("district", ""), o.optString("school", ""), o.optString("interests", ""), o.optString("bio", ""));
    }

    private void showTab(Tab tab) {
        binding.discoverView.setVisibility(tab == Tab.DISCOVER ? View.VISIBLE : View.GONE);
        binding.connectionsView.setVisibility(tab == Tab.CONNECTIONS ? View.VISIBLE : View.GONE);
        binding.profileView.setVisibility(tab == Tab.PROFILE ? View.VISIBLE : View.GONE);
        if (tab == Tab.DISCOVER) updateDiscoverContext();
    }
    private String textOf(android.widget.EditText editText) { return editText.getText() == null ? "" : editText.getText().toString().trim(); }
    private String selectedValue(Spinner spinner) { Object item = spinner.getSelectedItem(); return item == null ? "" : item.toString().trim(); }
    private void setSpinnerToValue(Spinner spinner, String value) {
        if (value == null) return;
        for (int i = 0; i < spinner.getCount(); i++) { Object item = spinner.getItemAtPosition(i); if (item != null && value.equalsIgnoreCase(item.toString())) { spinner.setSelection(i); return; } }
    }
    private boolean isPlaceholder(String value) { return value == null || value.trim().isEmpty() || value.toLowerCase().startsWith("select"); }
    private enum Tab { DISCOVER, CONNECTIONS, PROFILE }
}
