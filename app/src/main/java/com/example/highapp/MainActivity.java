// Main student experience: profile setup, discovery, requests, connections, and verification.
package com.example.highapp;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.highapp.data.ProfileStore;
import com.example.highapp.databinding.ActivityMainBinding;
import com.example.highapp.model.ConnectionRequestItem;
import com.example.highapp.model.StudentProfile;
import com.example.highapp.ui.ConnectionRequestsAdapter;
import com.example.highapp.ui.ConnectionsAdapter;
import com.example.highapp.ui.SimpleTextAdapter;
import com.google.android.material.badge.BadgeDrawable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    // Views, adapters, and temporary state used by the main app tabs.
    private ActivityMainBinding binding;
    private ProfileStore store;
    private SupabaseClient supabase;
    private ConnectionsAdapter connectionsAdapter;
    private ConnectionRequestsAdapter requestsAdapter;
    private Set<String> pendingSentIds = new HashSet<>();
    private Set<String> blockedIds = new HashSet<>();
    private List<StudentProfile> discoverList = new ArrayList<>();
    private int discoverIndex = 0;
    private String currentFilter = "";
    private String currentFilterGrade = "";
    private String currentFilterClub = "";
    private final Deque<StudentProfile> undoStack = new ArrayDeque<>();
    private boolean cardAnimating = false;
    private float touchStartX = 0f, touchStartY = 0f;
    private boolean cardDragging = false;
    private Uri selectedVerificationPhoto;
    private ActivityResultLauncher<String> pickPhotoLauncher;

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

        requestsAdapter = new ConnectionRequestsAdapter(new ConnectionRequestsAdapter.ActionListener() {
            @Override public void onAccept(ConnectionRequestItem item) { respondToRequest(item, "accepted", R.string.connect_request_accepted); }
            @Override public void onDecline(ConnectionRequestItem item) { respondToRequest(item, "declined", R.string.connect_request_declined); }
            @Override public void onCancel(ConnectionRequestItem item) { respondToRequest(item, "cancelled", R.string.connect_request_cancelled); }
        });
        binding.requestsList.setLayoutManager(new LinearLayoutManager(this));
        binding.requestsList.setAdapter(requestsAdapter);

        binding.bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_discover) { showTab(Tab.DISCOVER); return true; }
            if (id == R.id.nav_connections) { showTab(Tab.CONNECTIONS); return true; }
            if (id == R.id.nav_requests) { showTab(Tab.REQUESTS); return true; }
            if (id == R.id.nav_profile) { showTab(Tab.PROFILE); return true; }
            return false;
        });

        binding.connectButton.setOnClickListener(v -> handleConnect());
        binding.skipButton.setOnClickListener(v -> handleSkip());
        binding.undoButton.setOnClickListener(v -> undoLastSkip());
        binding.profileCard.setOnTouchListener(this::onCardTouch);
        binding.filterApplyButton.setOnClickListener(v -> applyFilters());
        binding.filterClearButton.setOnClickListener(v -> {
            binding.filterInput.setText("");
            binding.filterGradeSpinner.setSelection(0);
            binding.filterClubSpinner.setSelection(0);
            binding.filterSortShared.setChecked(true);
            applyFilters();
        });
        binding.filterSortShared.setOnCheckedChangeListener((button, checked) -> loadDiscover());
        binding.saveProfileButton.setOnClickListener(v -> saveMyProfile());
        binding.verifyButton.setOnClickListener(v -> sendVerificationRequest());
        binding.signOutButton.setOnClickListener(v -> signOut());
        binding.adminButton.setOnClickListener(v -> startActivity(new Intent(this, AdminActivity.class)));
        binding.notificationsButton.setOnClickListener(v -> showNotifications());

        createNotificationChannel();
        requestNotificationPermission();

        boolean isAdmin = supabase.getEmail() != null && supabase.getEmail().equalsIgnoreCase(AppConstants.ADMIN_EMAIL);
        binding.adminButton.setVisibility(isAdmin ? View.VISIBLE : View.GONE);

        // Fetch server state after wiring the UI; local storage is used as a quick fallback.
        loadMyProfileFromSupabase();
        refreshBlocks();
        refreshConnections();
        refreshConnectionRequests();
        refreshVerificationStatus();
        refreshNotifications();
        binding.bottomNav.setSelectedItemId(R.id.nav_profile);
        showTab(Tab.PROFILE);
    }

    @Override protected void onResume() {
        super.onResume();
        if (SupabaseClient.isConfigured() && supabase != null && supabase.isSignedIn()) {
            refreshBlocks();
            refreshConnections();
            refreshConnectionRequests();
            refreshVerificationStatus();
            refreshNotifications();
        }
    }

    private void setupSpinners() {
        // Fill profile/filter dropdowns and register the private ID-photo picker.
        bindSpinner(binding.inputGradeSpinner, AppConstants.GRADES);
        bindSpinner(binding.inputDistrictSpinner, AppConstants.DISTRICTS);
        bindSpinner(binding.inputSchoolSpinner, AppConstants.SCHOOLS);
        List<String> gradeFilters = new ArrayList<>();
        gradeFilters.add(getString(R.string.all_grades));
        gradeFilters.addAll(AppConstants.GRADES.subList(1, AppConstants.GRADES.size()));
        bindSpinner(binding.filterGradeSpinner, gradeFilters);
        bindSpinner(binding.filterClubSpinner, AppConstants.CLUBS);
        pickPhotoLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri == null) return;
            selectedVerificationPhoto = uri;
            binding.verificationPhotoPreview.setVisibility(View.VISIBLE);
            binding.verificationPhotoPreview.setImageURI(uri);
            binding.verificationStatus.setText(R.string.verification_photo_selected);
        });
        binding.pickIdPhotoButton.setOnClickListener(v -> pickPhotoLauncher.launch("image/*"));
    }
    private void bindSpinner(Spinner spinner, List<String> items) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
    }

    private final Handler notificationHandler = new Handler(Looper.getMainLooper());
    private final Runnable notificationPoll = new Runnable() {
        @Override public void run() {
            refreshNotifications();
            notificationHandler.postDelayed(this, 15000);
        }
    };

    @Override protected void onStart() {
        super.onStart();
        notificationHandler.postDelayed(notificationPoll, 15000);
    }

    @Override protected void onStop() {
        super.onStop();
        notificationHandler.removeCallbacks(notificationPoll);
    }

    private void createNotificationChannel() {
        // Android 8+ requires a channel before this app can post notifications.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    "highapp_events", "HighApp activity", NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("Connect requests, messages, and verification updates");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {}).launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private void refreshNotifications() {
        if (supabase == null || !supabase.isSignedIn()) return;
        String uid = supabase.getUserId();
        // The badge only needs an unread count; the full list is loaded when the user taps it.
        supabase.get(SupabaseTables.NOTIFICATIONS,
                "user_id=eq." + SupabaseClient.encode(uid)
                        + "&order=created_at.desc&limit=50&select=*",
                new SupabaseClient.ResultCallback() {
                    @Override public void onSuccess(String body) {
                        JSONArray arr = SupabaseClient.arr(body);
                        List<String> lines = new ArrayList<>();
                        int unread = 0;
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject o = arr.optJSONObject(i);
                            if (o == null) continue;
                            boolean isRead = o.optBoolean("is_read", false);
                            if (!isRead) unread++;
                            String title = o.optString("title", "Notification");
                            String detail = o.optString("body", "");
                            long ts = o.optLong("created_at", 0L);
                            String line = title + (!detail.isEmpty() ? "\n" + detail : "")
                                    + (ts > 0 ? "\n" + new Date(ts) : "")
                                    + (isRead ? "" : " · NEW");
                            lines.add(line);
                        }
                        final int unreadCount = unread;
                        runOnUiThread(() -> {
                            if (unreadCount > 0) {
                                binding.notificationBadge.setVisibility(View.VISIBLE);
                                binding.notificationBadge.setText(unreadCount > 99 ? "99+" : String.valueOf(unreadCount));
                            } else {
                                binding.notificationBadge.setVisibility(View.GONE);
                            }
                        });
                    }
                    @Override public void onError(String message) { }
                });
    }

    private void showNotifications() {
        // Open the latest notification list and offer to mark all entries read.
        String uid = supabase.getUserId();
        supabase.get(SupabaseTables.NOTIFICATIONS,
                "user_id=eq." + SupabaseClient.encode(uid)
                        + "&order=created_at.desc&limit=50&select=*",
                new SupabaseClient.ResultCallback() {
                    @Override public void onSuccess(String body) {
                        JSONArray arr = SupabaseClient.arr(body);
                        List<String> lines = new ArrayList<>();
                        List<String> ids = new ArrayList<>();
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject o = arr.optJSONObject(i);
                            if (o == null) continue;
                            ids.add(String.valueOf(o.optLong("id", 0L)));
                            String title = o.optString("title", "Notification");
                            String detail = o.optString("body", "");
                            boolean unread = !o.optBoolean("is_read", false);
                            lines.add(title + (!detail.isEmpty() ? "\n" + detail : "") + (unread ? " · NEW" : ""));
                        }
                        runOnUiThread(() -> {
                            if (lines.isEmpty()) {
                                new AlertDialog.Builder(MainActivity.this)
                                        .setTitle(R.string.notifications_title)
                                        .setMessage(R.string.no_notifications)
                                        .setPositiveButton(android.R.string.ok, null)
                                        .show();
                                return;
                            }
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle(R.string.notifications_title)
                                    .setItems(lines.toArray(new String[0]), null)
                                    .setNeutralButton(R.string.mark_all_read, (d, w) -> markNotificationsRead(ids))
                                    .setPositiveButton(android.R.string.ok, null)
                                    .show();
                        });
                    }
                    @Override public void onError(String message) {
                        runOnUiThread(() -> Toast.makeText(MainActivity.this, "Could not load notifications: " + message, Toast.LENGTH_LONG).show());
                    }
                });
    }

    private void markNotificationsRead(List<String> ids) {
        if (ids.isEmpty()) return;
        StringBuilder in = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) in.append(",");
            in.append(ids.get(i));
        }
        try {
            JSONObject body = new JSONObject();
            body.put("is_read", true);
            supabase.patch(SupabaseTables.NOTIFICATIONS, "id=in.(" + in + ")", body, new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String resp) { runOnUiThread(() -> refreshNotifications()); }
                @Override public void onError(String message) { }
            });
        } catch (Exception ignored) {}
    }

    private void saveMyProfile() {
        // Validate profile fields, cache them locally, then upsert the shared profile.
        String name = textOf(binding.inputName);
        String grade = selectedValue(binding.inputGradeSpinner);
        String district = selectedValue(binding.inputDistrictSpinner);
        String school = selectedValue(binding.inputSchoolSpinner);
        String interests = textOf(binding.inputInterests);
        String clubs = textOf(binding.inputClubs);
        String bio = textOf(binding.inputBio);

        if (name.isEmpty()) { binding.inputName.setError("Name is required"); binding.inputName.requestFocus(); return; }
        if (isPlaceholder(grade)) { Toast.makeText(this, "Please select a grade", Toast.LENGTH_SHORT).show(); return; }
        if (isPlaceholder(district)) { Toast.makeText(this, "Please select a district", Toast.LENGTH_SHORT).show(); return; }
        if (isPlaceholder(school)) { Toast.makeText(this, "Please select a school", Toast.LENGTH_SHORT).show(); return; }

        // Save locally first so profile-driven UI remains usable if the request is slow.
        StudentProfile me = new StudentProfile(supabase.getUserId(), name, grade, district, school, interests, clubs, bio);
        store.saveMyProfile(me);

        try {
            JSONObject body = new JSONObject();
            body.put("id", supabase.getUserId());
            body.put("email", supabase.getEmail());
            body.put("name", name);
            body.put("grade", grade);
            body.put("district", district);
            body.put("school", school);
            body.put("interests", interests);
            body.put("clubs", clubs);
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
        // Restore the signed-in user's server profile before filling the form.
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
        binding.inputClubs.setText(me.getClubs());
        binding.inputBio.setText(me.getBio());
    }

    private void applyFilters() {
        // Copy the selected search, grade, and club filters before reloading discovery.
        currentFilter = textOf(binding.filterInput);
        String grade = selectedValue(binding.filterGradeSpinner);
        currentFilterGrade = grade.isEmpty() || grade.equalsIgnoreCase(getString(R.string.all_grades)) ? "" : grade;
        String club = selectedValue(binding.filterClubSpinner);
        currentFilterClub = club.isEmpty() || club.equalsIgnoreCase(getString(R.string.all_clubs)) ? "" : club;
        loadDiscover();
    }

    private void loadDiscover() {
        updateDiscoverContext();
        if (!store.hasMyProfile()) { discoverList = new ArrayList<>(); discoverIndex = 0; renderCurrentDiscoverCard(); return; }
        StudentProfile me = store.getMyProfile();
        // Restrict candidates at the API, then apply skipped/blocked/search filters in memory.
        String q = "select=*&school=eq." + SupabaseClient.encode(me.getSchool())
                + "&district=eq." + SupabaseClient.encode(me.getDistrict())
                + "&id=neq." + SupabaseClient.encode(supabase.getUserId());
        if (!currentFilterGrade.isEmpty()) q += "&grade=eq." + SupabaseClient.encode(currentFilterGrade);
        final boolean sortShared = binding.filterSortShared.isChecked();
        supabase.get(SupabaseTables.PROFILES, q, new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                // Do not show the current user, existing connections, skipped students,
                // pending outgoing requests, or anyone blocked by either side.
                Set<String> seen = new HashSet<>();
                seen.addAll(store.getConnectionIds());
                seen.addAll(store.getSkippedIds());
                seen.addAll(pendingSentIds);
                seen.addAll(blockedIds);
                List<StudentProfile> out = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    StudentProfile p = fromJson(o);
                    if (seen.contains(p.getId())) continue;
                    if (!p.matchesFilter(currentFilter)) continue;
                    if (!currentFilterClub.isEmpty() && !hasTag(p.getClubTags(), currentFilterClub)) continue;
                    out.add(p);
                }
                if (sortShared) {
                    final StudentProfile mine = me;
                    out.sort((a, b) -> Integer.compare(sharedTagCount(b, mine), sharedTagCount(a, mine)));
                }
                runOnUiThread(() -> { discoverList = out; discoverIndex = 0; undoStack.clear(); renderCurrentDiscoverCard(); });
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> { discoverList = new ArrayList<>(); discoverIndex = 0; renderCurrentDiscoverCard(); Toast.makeText(MainActivity.this, "Could not load profiles: " + message, Toast.LENGTH_SHORT).show(); });
            }
        });
    }

    private boolean hasTag(List<String> tags, String value) {
        String target = value.trim().toLowerCase(Locale.ROOT);
        for (String t : tags) if (t.toLowerCase(Locale.ROOT).contains(target) || target.contains(t.toLowerCase(Locale.ROOT))) return true;
        return false;
    }

    private int sharedTagCount(StudentProfile candidate, StudentProfile me) {
        // Shared interests, clubs, and grade determine the optional recommendation ordering.
        Set<String> mine = new HashSet<>();
        for (String t : me.getInterestTags()) mine.add(t.toLowerCase(Locale.ROOT));
        for (String t : me.getClubTags()) mine.add(t.toLowerCase(Locale.ROOT));
        int count = 0;
        for (String t : candidate.getInterestTags()) if (mine.contains(t.toLowerCase(Locale.ROOT))) count++;
        for (String t : candidate.getClubTags()) if (mine.contains(t.toLowerCase(Locale.ROOT))) count++;
        if (!isPlaceholder(me.getGrade()) && me.getGrade().equalsIgnoreCase(candidate.getGrade())) count++;
        return count;
    }

    private void updateDiscoverContext() {
        StudentProfile me = store.getMyProfile();
        if (store.hasMyProfile()) binding.discoverContext.setText("Showing students for " + me.getSchoolLabel() + ".");
        else binding.discoverContext.setText(getString(R.string.school_info_missing));
    }

    private void renderCurrentDiscoverCard() {
        // Display the current profile and a small preview of the next one.
        if (discoverList == null || discoverIndex >= discoverList.size()) {
            binding.profileCard.setVisibility(View.GONE);
            binding.nextCard.setVisibility(View.GONE);
            binding.swipeHint.setVisibility(View.GONE);
            binding.discoverActions.setVisibility(View.GONE);
            binding.emptyDiscover.setVisibility(View.VISIBLE);
            return;
        }
        StudentProfile p = discoverList.get(discoverIndex);
        binding.profileCard.setVisibility(View.VISIBLE);
        binding.discoverActions.setVisibility(View.VISIBLE);
        binding.emptyDiscover.setVisibility(View.GONE);
        binding.swipeHint.setVisibility(View.VISIBLE);
        binding.cardAvatar.setText(p.getInitials());
        binding.cardName.setText(p.getName());
        binding.cardGrade.setText(p.getGradeLabel());
        binding.cardSchool.setText(p.getSchoolLabel());
        binding.cardInterests.setText(p.getInterestsLabel());
        binding.cardClubs.setText("Clubs: " + p.getClubsLabel());
        binding.cardBio.setText(p.getBio() == null || p.getBio().trim().isEmpty() ? "No bio added yet." : p.getBio());
        String why = buildWhyLine(p);
        binding.cardWhy.setText(why);
        binding.cardWhy.setVisibility(why.isEmpty() ? View.GONE : View.VISIBLE);
        binding.undoButton.setEnabled(!undoStack.isEmpty());
        if (discoverIndex + 1 < discoverList.size()) {
            StudentProfile next = discoverList.get(discoverIndex + 1);
            binding.nextCard.setVisibility(View.VISIBLE);
            binding.nextCardAvatar.setText(next.getInitials());
            binding.nextCardName.setText(next.getName());
            binding.nextCardGrade.setText(next.getGradeLabel());
        } else {
            binding.nextCard.setVisibility(View.GONE);
        }
        binding.profileCard.setTranslationX(0f);
        binding.profileCard.setRotation(0f);
        binding.profileCard.setAlpha(1f);
    }

    private String buildWhyLine(StudentProfile candidate) {
        // Explain matching grade/interests so the recommendation is less mysterious.
        List<String> parts = new ArrayList<>();
        StudentProfile me = store.getMyProfile();
        if (!isPlaceholder(me.getGrade()) && me.getGrade().equalsIgnoreCase(candidate.getGrade())) {
            parts.add(getString(R.string.why_same_grade));
        }
        Set<String> mine = new HashSet<>();
        for (String t : me.getInterestTags()) mine.add(t.toLowerCase(Locale.ROOT));
        for (String t : me.getClubTags()) mine.add(t.toLowerCase(Locale.ROOT));
        List<String> shared = new ArrayList<>();
        for (String t : candidate.getInterestTags()) {
            String lower = t.toLowerCase(Locale.ROOT);
            if (mine.contains(lower) && !shared.contains(lower)) shared.add(t);
        }
        for (String t : candidate.getClubTags()) {
            String lower = t.toLowerCase(Locale.ROOT);
            if (mine.contains(lower) && !shared.contains(lower)) shared.add(t);
        }
        if (!shared.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(shared.size(), 3); i++) {
                if (i > 0) sb.append(", ");
                sb.append(shared.get(i));
            }
            parts.add(getString(R.string.why_shared_interests, sb.toString()));
        }
        return parts.isEmpty() ? "" : String.join(" · ", parts);
    }

    private boolean onCardTouch(View v, MotionEvent event) {
        if (cardAnimating) return false;
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                touchStartX = event.getX();
                touchStartY = event.getY();
                cardDragging = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - touchStartX;
                float dy = event.getY() - touchStartY;
                if (!cardDragging && (Math.abs(dx) > 8 || Math.abs(dy) > 8)) {
                    cardDragging = Math.abs(dx) > Math.abs(dy);
                    if (cardDragging) v.getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (cardDragging) {
                    // Only horizontal movement is treated as a swipe; vertical gestures remain available to the page.
                    v.setTranslationX(dx);
                    v.setRotation(dx / 30f);
                    v.setAlpha(Math.max(0.65f, 1f - Math.abs(dx) / (v.getWidth() * 1.4f)));
                }
                return cardDragging;
            case MotionEvent.ACTION_UP:
                float upDx = event.getX() - touchStartX;
                if (cardDragging && v.getWidth() > 0 && Math.abs(upDx) > v.getWidth() * 0.25f) {
                    cardDragging = false;
                    animateSwipe(upDx > 0 ? 1 : -1, () -> {
                        if (upDx > 0) performConnect();
                        else performSkip();
                    });
                } else {
                    cardDragging = false;
                    v.animate().translationX(0f).rotation(0f).alpha(1f).setDuration(180).start();
                }
                return cardDragging;
            case MotionEvent.ACTION_CANCEL:
                cardDragging = false;
                v.animate().translationX(0f).rotation(0f).alpha(1f).setDuration(180).start();
                return false;
            default: return false;
        }
    }

    private void animateSwipe(int direction, Runnable after) {
        // Move the card off-screen, then run its connect/skip action.
        cardAnimating = true;
        binding.profileCard.animate()
                .translationX(direction * binding.profileCard.getWidth() * 1.2f)
                .rotation(direction * 18f)
                .alpha(0f)
                .setDuration(200)
                .setListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) {
                        binding.profileCard.setTranslationX(0f);
                        binding.profileCard.setRotation(0f);
                        binding.profileCard.setAlpha(1f);
                        cardAnimating = false;
                        after.run();
                    }
                })
                .start();
    }

    private void handleConnect() { animateSwipe(1, this::performConnect); }
    private void handleSkip() { animateSwipe(-1, this::performSkip); }

    private void undoLastSkip() {
        StudentProfile last = undoStack.pollLast();
        if (last == null) return;
        store.removeSkipped(last.getId());
        discoverList.add(Math.min(discoverIndex, discoverList.size()), last);
        renderCurrentDiscoverCard();
        Toast.makeText(this, "Undid skip: " + last.getName(), Toast.LENGTH_SHORT).show();
    }

    private void performSkip() {
        StudentProfile c = getCurrentDiscover();
        if (c == null) return;
        // Keep a small undo history so a mistaken skip can be reversed without a new query.
        undoStack.addLast(c);
        while (undoStack.size() > 10) undoStack.pollFirst();
        store.addSkipped(c.getId());
        advanceDiscover();
    }

    private void performConnect() {
        StudentProfile current = getCurrentDiscover();
        if (current == null) return;
        try {
            JSONObject body = new JSONObject();
            // A request is only pending here; a mutual connection is created after acceptance.
            body.put("from_user", supabase.getUserId());
            body.put("to_user", current.getId());
            body.put("status", "pending");
            binding.connectButton.setEnabled(false);
            supabase.insert(SupabaseTables.CONNECTION_REQUESTS, body, new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String resp) {
                    runOnUiThread(() -> {
                        binding.connectButton.setEnabled(true);
                        pendingSentIds.add(current.getId());
                        Toast.makeText(MainActivity.this, R.string.connect_request_sent, Toast.LENGTH_SHORT).show();
                        advanceDiscover();
                        refreshConnectionRequests();
                    });
                }
                @Override public void onError(String message) {
                    runOnUiThread(() -> {
                        binding.connectButton.setEnabled(true);
                        Toast.makeText(MainActivity.this, "Could not send connect request: " + message, Toast.LENGTH_LONG).show();
                    });
                }
            });
        } catch (Exception e) {
            binding.connectButton.setEnabled(true);
            Toast.makeText(this, "Could not send connect request: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void respondToRequest(ConnectionRequestItem item, String status, int successMessage) {
        // Accept, decline, or cancel a request by updating its status in Supabase.
        try {
            JSONObject body = new JSONObject();
            body.put("status", status);
            body.put("responded_at", System.currentTimeMillis());
            supabase.patch(SupabaseTables.CONNECTION_REQUESTS, "id=eq." + item.getId(), body, new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String resp) {
                    runOnUiThread(() -> {
                        Toast.makeText(MainActivity.this, successMessage, Toast.LENGTH_SHORT).show();
                        refreshConnectionRequests();
                        refreshConnections();
                    });
                }
                @Override public void onError(String message) {
                    runOnUiThread(() -> Toast.makeText(MainActivity.this, "Could not update request: " + message, Toast.LENGTH_LONG).show());
                }
            });
        } catch (Exception e) {
            Toast.makeText(this, "Could not update request: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void refreshConnectionRequests() {
        String uid = supabase.getUserId();
        if (uid == null || uid.isEmpty()) { showRequestItems(new ArrayList<>(), 0); return; }
        supabase.get(SupabaseTables.CONNECTION_REQUESTS, "status=eq.pending&select=*", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                List<JSONObject> rows = new ArrayList<>();
                Set<String> otherIds = new HashSet<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String from = o.optString("from_user", "");
                    String to = o.optString("to_user", "");
                    // Keep only this user's requests as an extra client-side filter; RLS is the security boundary.
                    if (!uid.equals(from) && !uid.equals(to)) continue;
                    rows.add(o);
                    otherIds.add(uid.equals(from) ? to : from);
                }
                loadRequestProfiles(rows, otherIds, uid);
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> { showRequestItems(new ArrayList<>(), 0); loadDiscover(); });
            }
        });
    }

    private void loadRequestProfiles(List<JSONObject> rows, Set<String> otherIds, String uid) {
        // Fetch the other students' profiles so request rows can show names and schools.
        Map<String, StudentProfile> profiles = new HashMap<>();
        if (otherIds.isEmpty()) { buildRequestItems(rows, profiles, uid); return; }
        StringBuilder in = new StringBuilder();
        int i = 0;
        for (String id : otherIds) {
            if (i++ > 0) in.append(",");
            in.append(SupabaseClient.encode(id));
        }
        supabase.get(SupabaseTables.PROFILES, "id=in.(" + in + ")&select=*", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                for (int j = 0; j < arr.length(); j++) {
                    JSONObject o = arr.optJSONObject(j);
                    if (o != null) profiles.put(o.optString("id", ""), fromJson(o));
                }
                buildRequestItems(rows, profiles, uid);
            }
            @Override public void onError(String message) { buildRequestItems(rows, profiles, uid); }
        });
    }

    private void buildRequestItems(List<JSONObject> rows, Map<String, StudentProfile> profiles, String uid) {
        List<ConnectionRequestItem> items = new ArrayList<>();
        Set<String> sent = new HashSet<>();
        int incomingCount = 0;
        for (JSONObject o : rows) {
            boolean incoming = uid.equals(o.optString("to_user", ""));
            String otherId = incoming ? o.optString("from_user", "") : o.optString("to_user", "");
            if (blockedIds.contains(otherId)) continue;
            if (!incoming) sent.add(otherId);
            else incomingCount++;
            StudentProfile other = profiles.get(otherId);
            if (other == null) other = new StudentProfile(otherId, "Student", "", "", "", "", "");
            items.add(new ConnectionRequestItem(o.optLong("id"), o.optString("from_user", ""),
                    o.optString("to_user", ""), o.optString("status", "pending"), incoming, other));
        }
        // incoming first
        items.sort((a, b) -> Boolean.compare(b.isIncoming(), a.isIncoming()));
        pendingSentIds = sent;
        final int incomingTotal = incomingCount;
        runOnUiThread(() -> {
            showRequestItems(items, incomingTotal);
            loadDiscover();
        });
    }

    private void showRequestItems(List<ConnectionRequestItem> items, int incomingCount) {
        requestsAdapter.setItems(items);
        binding.emptyRequests.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        binding.requestsList.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        BadgeDrawable badge = binding.bottomNav.getOrCreateBadge(R.id.nav_requests);
        if (incomingCount > 0) { badge.setVisible(true); badge.setNumber(incomingCount); }
        else badge.setVisible(false);
    }

    private void advanceDiscover() { discoverIndex++; renderCurrentDiscoverCard(); }
    private StudentProfile getCurrentDiscover() { return (discoverList == null || discoverIndex >= discoverList.size()) ? null : discoverList.get(discoverIndex); }

    private void refreshBlocks() {
        // Load both blocks made by this user and blocks made against this user.
        String uid = supabase.getUserId();
        if (uid == null || uid.isEmpty()) return;
        supabase.get(SupabaseTables.BLOCKS, "select=blocker_id,blocked_id", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                Set<String> ids = new HashSet<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String blocker = o.optString("blocker_id", "");
                    String blocked = o.optString("blocked_id", "");
                    // Treat a block in either direction as a reason to hide the other account.
                    if (uid.equals(blocker)) ids.add(blocked);
                    if (uid.equals(blocked)) ids.add(blocker);
                }
                blockedIds = ids;
                runOnUiThread(() -> { loadDiscover(); refreshConnections(); });
            }
            @Override public void onError(String message) { }
        });
    }

    private void refreshConnections() {
        // Load connection IDs first, then fetch the matching profiles for the list.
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
                ids.removeAll(blockedIds);
                // Preserve IDs from earlier sessions in case a profile row cannot be fetched yet.
                for (String id : store.getConnectionIds()) if (!ids.contains(id) && !blockedIds.contains(id)) ids.add(id);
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
        // Upload the selected ID photo, then submit its path and profile details for review.
        StudentProfile me = store.getMyProfile();
        if (!store.hasMyProfile()) { Toast.makeText(this, R.string.verification_missing_profile, Toast.LENGTH_SHORT).show(); showTab(Tab.PROFILE); return; }
        if (selectedVerificationPhoto == null) {
            Toast.makeText(this, R.string.verification_missing_id, Toast.LENGTH_LONG).show();
            return;
        }
        binding.verifyButton.setEnabled(false);
        byte[] photoBytes;
        try {
            photoBytes = readImageBytes(selectedVerificationPhoto);
        } catch (Exception e) {
            binding.verifyButton.setEnabled(true);
            Toast.makeText(this, R.string.verification_photo_load_failed, Toast.LENGTH_LONG).show();
            return;
        }
        // Upload first, then store only the private Storage path with the review request.
        String objectPath = supabase.getUserId() + "/id_photo.jpg";
        supabase.uploadVerificationPhoto(objectPath, photoBytes, "image/jpeg", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String path) {
                try {
                    JSONObject body = new JSONObject();
                    body.put("user_id", supabase.getUserId());
                    body.put("name", me.getName());
                    body.put("email", supabase.getEmail());
                    body.put("grade", me.getGrade());
                    body.put("district", me.getDistrict());
                    body.put("school", me.getSchool());
                    body.put("id_photo_path", path);
                    body.put("status", "pending");
                    body.put("submitted_at", System.currentTimeMillis());
                    supabase.upsert(SupabaseTables.VERIFICATION_REQUESTS, body, "user_id", new SupabaseClient.ResultCallback() {
                        @Override public void onSuccess(String resp) {
                            runOnUiThread(() -> {
                                binding.verifyButton.setEnabled(true);
                                store.setVerificationSent(true);
                                refreshVerificationStatus();
                                Toast.makeText(MainActivity.this, R.string.verification_sent, Toast.LENGTH_SHORT).show();
                            });
                        }
                        @Override public void onError(String message) {
                            runOnUiThread(() -> {
                                binding.verifyButton.setEnabled(true);
                                Toast.makeText(MainActivity.this, "Verification submit failed: " + message, Toast.LENGTH_LONG).show();
                            });
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        binding.verifyButton.setEnabled(true);
                        Toast.makeText(MainActivity.this, "Verification submit failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
                }
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> {
                    binding.verifyButton.setEnabled(true);
                    Toast.makeText(MainActivity.this, "Photo upload failed: " + message, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private byte[] readImageBytes(Uri uri) throws Exception {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IllegalStateException("Empty image uri");
            // Read dimensions first and sample large images down to limit upload size/memory use.
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, bounds);
            int maxSide = 1600;
            int scale = 1;
            while (bounds.outWidth / scale > maxSide || bounds.outHeight / scale > maxSide) scale *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = scale;
            Bitmap bitmap = BitmapFactory.decodeStream(getContentResolver().openInputStream(uri), null, opts);
            if (bitmap == null) throw new IllegalStateException("Could not decode image");
            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out);
                return out.toByteArray();
            } finally {
                bitmap.recycle();
            }
        }
    }

    private void refreshVerificationStatus() {
        // Show the latest review state and restore the user's photo preview when available.
        supabase.get(SupabaseTables.VERIFICATION_REQUESTS, "user_id=eq." + SupabaseClient.encode(supabase.getUserId()) + "&select=status,id_photo_path", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                JSONObject row = arr.length() > 0 ? arr.optJSONObject(0) : null;
                String status = row != null ? row.optString("status", "") : "";
                String photoPath = row != null ? row.optString("id_photo_path", "") : "";
                runOnUiThread(() -> {
                    if ("approved".equalsIgnoreCase(status)) binding.verificationStatus.setText(R.string.verification_status_approved);
                    else if ("rejected".equalsIgnoreCase(status)) binding.verificationStatus.setText(R.string.verification_status_rejected);
                    else if ("pending".equalsIgnoreCase(status)) binding.verificationStatus.setText(R.string.verification_status_sent);
                    else binding.verificationStatus.setText(R.string.verification_status_not_sent);
                });
                if (photoPath != null && !photoPath.isEmpty() && selectedVerificationPhoto == null) {
                    supabase.downloadVerificationPhoto(photoPath, new SupabaseClient.BytesCallback() {
                        @Override public void onSuccess(byte[] bytes) {
                            runOnUiThread(() -> {
                                binding.verificationPhotoPreview.setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.length));
                                binding.verificationPhotoPreview.setVisibility(View.VISIBLE);
                            });
                        }
                        @Override public void onError(String message) { /* preview optional */ }
                    });
                }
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
                o.optString("district", ""), o.optString("school", ""), o.optString("interests", ""),
                o.optString("clubs", ""), o.optString("bio", ""));
    }

    private void showTab(Tab tab) {
        // Show only the selected section and refresh requests when opening that tab.
        binding.discoverView.setVisibility(tab == Tab.DISCOVER ? View.VISIBLE : View.GONE);
        binding.connectionsView.setVisibility(tab == Tab.CONNECTIONS ? View.VISIBLE : View.GONE);
        binding.requestsView.setVisibility(tab == Tab.REQUESTS ? View.VISIBLE : View.GONE);
        binding.profileView.setVisibility(tab == Tab.PROFILE ? View.VISIBLE : View.GONE);
        if (tab == Tab.DISCOVER) updateDiscoverContext();
        if (tab == Tab.REQUESTS) refreshConnectionRequests();
    }
    // Small form helpers keep text and dropdown handling consistent across this screen.
    private String textOf(android.widget.EditText editText) { return editText.getText() == null ? "" : editText.getText().toString().trim(); }
    private String selectedValue(Spinner spinner) { Object item = spinner.getSelectedItem(); return item == null ? "" : item.toString().trim(); }
    private void setSpinnerToValue(Spinner spinner, String value) {
        if (value == null) return;
        for (int i = 0; i < spinner.getCount(); i++) { Object item = spinner.getItemAtPosition(i); if (item != null && value.equalsIgnoreCase(item.toString())) { spinner.setSelection(i); return; } }
    }
    private boolean isPlaceholder(String value) { return value == null || value.trim().isEmpty() || value.toLowerCase().startsWith("select"); }
    private enum Tab { DISCOVER, CONNECTIONS, REQUESTS, PROFILE }
}
