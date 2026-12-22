package com.example.highapp;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.highapp.data.ProfileStore;
import com.example.highapp.databinding.ActivityProfileDetailBinding;
import com.example.highapp.model.ChatMessage;
import com.example.highapp.model.StudentProfile;
import com.example.highapp.ui.ChatAdapter;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ProfileDetailActivity extends AppCompatActivity {

    public static final String EXTRA_PROFILE_ID = "profile_id";
    public static final String EXTRA_PROFILE_NAME = "profile_name";

    private ActivityProfileDetailBinding binding;
    private ProfileStore store;
    private SupabaseClient supabase;
    private String otherUserId;
    private String chatId;
    private ChatAdapter chatAdapter;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> seenMessageIds = new HashSet<>();
    private boolean polling = false;

    private final Runnable pollRunnable = new Runnable() {
        @Override public void run() {
            if (!polling) return;
            loadMessages(false);
            handler.postDelayed(this, 2500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityProfileDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        supabase = SupabaseClient.getInstance(this);
        store = new ProfileStore(this);
        if (!SupabaseClient.isConfigured() || !supabase.isSignedIn()) { finish(); return; }

        otherUserId = getIntent().getStringExtra(EXTRA_PROFILE_ID);
        String fallbackName = getIntent().getStringExtra(EXTRA_PROFILE_NAME);
        if (otherUserId == null || otherUserId.trim().isEmpty()) { finish(); return; }
        chatId = makeChatId(supabase.getUserId(), otherUserId);

        chatAdapter = new ChatAdapter(supabase.getUserId());
        binding.messagesList.setLayoutManager(new LinearLayoutManager(this));
        binding.messagesList.setAdapter(chatAdapter);

        loadProfileHeader(fallbackName);
        binding.detailSendButton.setOnClickListener(v -> sendMessage());
    }

    @Override protected void onResume() { super.onResume(); polling = true; loadMessages(true); handler.postDelayed(pollRunnable, 2500); }
    @Override protected void onPause() { super.onPause(); polling = false; handler.removeCallbacks(pollRunnable); }

    private void loadProfileHeader(String fallbackName) {
        StudentProfile local = store.getProfileById(otherUserId);
        if (local != null) bindHeader(local);
        else if (fallbackName != null) { binding.detailName.setText(fallbackName); }
        supabase.get(SupabaseTables.PROFILES, "id=eq." + SupabaseClient.encode(otherUserId) + "&select=*", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                if (arr.length() == 0) return;
                JSONObject o = arr.optJSONObject(0);
                if (o == null) return;
                StudentProfile p = new StudentProfile(o.optString("id",""), o.optString("name",""), o.optString("grade",""), o.optString("district",""), o.optString("school",""), o.optString("interests",""), o.optString("bio",""));
                runOnUiThread(() -> bindHeader(p));
            }
            @Override public void onError(String message) { }
        });
    }

    private void bindHeader(StudentProfile profile) {
        binding.detailName.setText(profile.getName());
        binding.detailGrade.setText(profile.getGradeLabel() + " • " + profile.getSchoolLabel());
        binding.detailInterests.setText(profile.getInterestsLabel());
        binding.detailBio.setText(profile.getBio() == null || profile.getBio().trim().isEmpty() ? "No bio added yet." : profile.getBio());
    }

    private void loadMessages(boolean scrollToEnd) {
        String q = "chat_id=eq." + SupabaseClient.encode(chatId) + "&select=*&order=created_at.asc&limit=200";
        supabase.get(SupabaseTables.MESSAGES, q, new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                List<ChatMessage> msgs = new ArrayList<>();
                seenMessageIds.clear();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String id = o.optString("id", String.valueOf(i));
                    seenMessageIds.add(id);
                    msgs.add(new ChatMessage(id, o.optString("sender_id",""), o.optString("sender_name",""), o.optString("text",""), o.optLong("created_at", 0L)));
                }
                runOnUiThread(() -> {
                    chatAdapter.setItems(msgs);
                    binding.messagesEmpty.setVisibility(msgs.isEmpty() ? android.view.View.VISIBLE : android.view.View.GONE);
                    if (scrollToEnd && !msgs.isEmpty()) binding.messagesList.scrollToPosition(msgs.size() - 1);
                });
            }
            @Override public void onError(String message) { }
        });
    }

    private void sendMessage() {
        String text = binding.detailMessageInput.getText() == null ? "" : binding.detailMessageInput.getText().toString().trim();
        if (text.isEmpty()) { Toast.makeText(this, R.string.message_empty, Toast.LENGTH_SHORT).show(); return; }
        String myName = store.getMyProfile().getName();
        if (myName == null || myName.trim().isEmpty()) myName = supabase.getEmail();
        try {
            JSONObject body = new JSONObject();
            body.put("chat_id", chatId);
            body.put("sender_id", supabase.getUserId());
            body.put("sender_name", myName);
            body.put("text", text);
            body.put("created_at", System.currentTimeMillis());
            binding.detailSendButton.setEnabled(false);
            supabase.insert(SupabaseTables.MESSAGES, body, new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String body) {
                    runOnUiThread(() -> { binding.detailSendButton.setEnabled(true); binding.detailMessageInput.setText(""); loadMessages(true); });
                }
                @Override public void onError(String message) {
                    runOnUiThread(() -> { binding.detailSendButton.setEnabled(true); Toast.makeText(ProfileDetailActivity.this, "Send failed: " + message, Toast.LENGTH_SHORT).show(); });
                }
            });
        } catch (Exception e) {
            binding.detailSendButton.setEnabled(true);
            Toast.makeText(this, "Send failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private String makeChatId(String a, String b) {
        if (a == null) a = ""; if (b == null) b = "";
        return a.compareTo(b) <= 0 ? a + "_" + b : b + "_" + a;
    }
}
