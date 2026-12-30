// Student profile detail and one-to-one chat, including read, typing, block, and report actions.
package com.example.highapp;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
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

    // Intent keys and state for the other student and this conversation.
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
    private boolean blockedByMe = false;
    private boolean blockedByOther = false;
    private boolean typingActive = false;

    private final Runnable pollRunnable = new Runnable() {
        @Override public void run() {
            if (!polling) return;
            // Chat and typing indicators are refreshed while this conversation is visible.
            loadMessages(false);
            pollTyping();
            handler.postDelayed(this, 2500);
        }
    };

    private final Runnable stopTypingRunnable = () -> setTyping(false);
    private final Runnable typingHeartbeat = new Runnable() {
        @Override public void run() {
            if (!typingActive) return;
            writeTyping(true);
            handler.postDelayed(this, 2000);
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

        chatAdapter = new ChatAdapter(supabase.getUserId(), new ChatAdapter.MessageActionListener() {
            @Override public void onDelete(ChatMessage message) { confirmDeleteMessage(message); }
            @Override public void onReport(ChatMessage message) {
                new AlertDialog.Builder(ProfileDetailActivity.this)
                        .setTitle(R.string.report_message)
                        .setMessage(R.string.report_reason_prompt)
                        .setPositiveButton(R.string.report_user, (d, w) -> {
                            Long msgId = null;
                            try { msgId = Long.valueOf(message.getId()); } catch (NumberFormatException ignored) {}
                            submitReport("abusive_message", "Reported message #" + message.getId(), msgId);
                        })
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            }
        });
        binding.messagesList.setLayoutManager(new LinearLayoutManager(this));
        binding.messagesList.setAdapter(chatAdapter);

        loadProfileHeader(fallbackName);
        binding.detailSendButton.setOnClickListener(v -> sendMessage());
        binding.blockButton.setOnClickListener(v -> toggleBlock());
        binding.reportButton.setOnClickListener(v -> showReportDialog());
        binding.detailMessageInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.toString().trim().isEmpty()) setTyping(false);
                else setTyping(true);
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        checkBlockStatus();
    }

    @Override protected void onResume() { super.onResume(); polling = true; checkBlockStatus(); loadMessages(true); handler.postDelayed(pollRunnable, 2500); }
    @Override protected void onPause() {
        super.onPause();
        polling = false;
        handler.removeCallbacks(pollRunnable);
        handler.removeCallbacks(typingHeartbeat);
        handler.removeCallbacks(stopTypingRunnable);
        // Stop periodic work and clear the typing marker when leaving the conversation.
        setTyping(false);
    }

    private void loadProfileHeader(String fallbackName) {
        if (fallbackName != null) binding.detailName.setText(fallbackName);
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
        String clubs = profile.getClubTags().isEmpty() ? "" : " · Clubs: " + profile.getClubsLabel();
        binding.detailInterests.setText(profile.getInterestsLabel() + clubs);
        binding.detailBio.setText(profile.getBio() == null || profile.getBio().trim().isEmpty() ? "No bio added yet." : profile.getBio());
    }

    private void loadMessages(boolean scrollToEnd) {
        // A stable, sorted query keeps both participants' timelines in the same order.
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
                    msgs.add(new ChatMessage(id, o.optString("sender_id",""), o.optString("sender_name",""),
                            o.optString("text",""), o.optLong("created_at", 0L), o.optLong("read_at", 0L)));
                }
                runOnUiThread(() -> {
                    chatAdapter.setItems(msgs);
                    binding.messagesEmpty.setVisibility(msgs.isEmpty() ? android.view.View.VISIBLE : android.view.View.GONE);
                    if (scrollToEnd && !msgs.isEmpty()) binding.messagesList.scrollToPosition(msgs.size() - 1);
                });
                markRead();
            }
            @Override public void onError(String message) { }
        });
    }

    private void checkBlockStatus() {
        supabase.get(SupabaseTables.BLOCKS, "select=blocker_id,blocked_id", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                String me = supabase.getUserId();
                boolean mine = false, theirs = false;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String blocker = o.optString("blocker_id", "");
                    String blocked = o.optString("blocked_id", "");
                    if (me.equals(blocker) && otherUserId.equals(blocked)) mine = true;
                    if (otherUserId.equals(blocker) && me.equals(blocked)) theirs = true;
                }
                blockedByMe = mine;
                blockedByOther = theirs;
                final boolean iBlocked = mine, theyBlocked = theirs;
                runOnUiThread(() -> {
                    // Either user's block disables chat; only the blocker can undo their own block.
                    boolean blocked = iBlocked || theyBlocked;
                    binding.blockedNotice.setVisibility(blocked ? android.view.View.VISIBLE : android.view.View.GONE);
                    binding.blockButton.setText(iBlocked ? R.string.unblock_user : R.string.block_user);
                    binding.detailMessageInput.setEnabled(!blocked);
                    binding.detailSendButton.setEnabled(!blocked);
                });
            }
            @Override public void onError(String message) { }
        });
    }

    private void toggleBlock() {
        // Add or remove this user's block; the other user's block cannot be changed here.
        String q = "blocker_id=eq." + SupabaseClient.encode(supabase.getUserId())
                + "&blocked_id=eq." + SupabaseClient.encode(otherUserId);
        if (blockedByMe) {
            supabase.delete(SupabaseTables.BLOCKS, q, new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String body) {
                    runOnUiThread(() -> { Toast.makeText(ProfileDetailActivity.this, R.string.user_unblocked, Toast.LENGTH_SHORT).show(); checkBlockStatus(); });
                }
                @Override public void onError(String message) {
                    runOnUiThread(() -> Toast.makeText(ProfileDetailActivity.this, "Unblock failed: " + message, Toast.LENGTH_LONG).show());
                }
            });
        } else {
            try {
                JSONObject body = new JSONObject();
                body.put("blocker_id", supabase.getUserId());
                body.put("blocked_id", otherUserId);
                supabase.insert(SupabaseTables.BLOCKS, body, new SupabaseClient.ResultCallback() {
                    @Override public void onSuccess(String resp) {
                        runOnUiThread(() -> { Toast.makeText(ProfileDetailActivity.this, R.string.user_blocked, Toast.LENGTH_SHORT).show(); checkBlockStatus(); });
                    }
                    @Override public void onError(String message) {
                        runOnUiThread(() -> Toast.makeText(ProfileDetailActivity.this, "Block failed: " + message, Toast.LENGTH_LONG).show());
                    }
                });
            } catch (Exception e) {
                Toast.makeText(this, "Block failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void showReportDialog() {
        // Let the user choose a report reason and optionally add context.
        final String[] reasons = getResources().getStringArray(R.array.report_reasons);
        final int[] chosen = {0};
        EditText details = new EditText(this);
        details.setHint(R.string.report_details_prompt);
        details.setPadding(32, 16, 32, 16);
        new AlertDialog.Builder(this)
                .setTitle(R.string.report_reason_prompt)
                .setSingleChoiceItems(reasons, 0, (dialog, which) -> chosen[0] = which)
                .setView(details)
                .setPositiveButton(R.string.report_user, (dialog, which) -> submitReport(reasons[chosen[0]], details.getText().toString().trim(), null))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void submitReport(String reason, String details, Long messageId) {
        try {
            JSONObject body = new JSONObject();
            // Reports are stored for admin review; message reports can include the message row ID.
            body.put("reporter_id", supabase.getUserId());
            body.put("reported_id", otherUserId);
            body.put("reason", reason);
            if (!details.isEmpty()) body.put("details", details);
            if (messageId != null) body.put("reported_message_id", messageId);
            supabase.insert(SupabaseTables.REPORTS, body, new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String resp) {
                    runOnUiThread(() -> Toast.makeText(ProfileDetailActivity.this, R.string.report_sent, Toast.LENGTH_SHORT).show());
                }
                @Override public void onError(String message) {
                    runOnUiThread(() -> Toast.makeText(ProfileDetailActivity.this, "Report failed: " + message, Toast.LENGTH_LONG).show());
                }
            });
        } catch (Exception e) {
            Toast.makeText(this, "Report failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void markRead() {
        try {
            JSONObject body = new JSONObject();
            // Mark only unread messages from the other participant as read.
            body.put("read_at", System.currentTimeMillis());
            supabase.patch(SupabaseTables.MESSAGES,
                    "chat_id=eq." + SupabaseClient.encode(chatId)
                            + "&sender_id=neq." + SupabaseClient.encode(supabase.getUserId())
                            + "&read_at=is.null", body, new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String resp) { }
                @Override public void onError(String message) { }
            });
        } catch (Exception ignored) {}
    }

    private void confirmDeleteMessage(ChatMessage message) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_message)
                .setMessage(R.string.confirm_delete_message)
                .setPositiveButton(R.string.delete_message, (d, w) -> {
                    try {
                        JSONObject body = new JSONObject();
                        body.put("deleted_at", System.currentTimeMillis());
                        supabase.patch(SupabaseTables.MESSAGES, "id=eq." + message.getId(), body, new SupabaseClient.ResultCallback() {
                            @Override public void onSuccess(String resp) {
                                runOnUiThread(() -> { Toast.makeText(ProfileDetailActivity.this, R.string.message_deleted, Toast.LENGTH_SHORT).show(); loadMessages(false); });
                            }
                            @Override public void onError(String err) {
                                runOnUiThread(() -> Toast.makeText(ProfileDetailActivity.this, "Delete failed: " + err, Toast.LENGTH_LONG).show());
                            }
                        });
                    } catch (Exception ignored) {}
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void setTyping(boolean active) {
        handler.removeCallbacks(stopTypingRunnable);
        handler.removeCallbacks(typingHeartbeat);
        // Heartbeats expire quickly, preventing stale typing indicators after app exit/network loss.
        typingActive = active && !blockedByMe && !blockedByOther;
        if (typingActive) {
            writeTyping(true);
            handler.postDelayed(typingHeartbeat, 2000);
            handler.postDelayed(stopTypingRunnable, 4000);
        } else {
            writeTyping(false);
        }
    }

    private void writeTyping(boolean active) {
        String q = "chat_id=eq." + SupabaseClient.encode(chatId) + "&user_id=eq." + SupabaseClient.encode(supabase.getUserId());
        if (!active) {
            supabase.delete(SupabaseTables.TYPING, q, new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String body) { }
                @Override public void onError(String message) { }
            });
            return;
        }
        try {
            JSONObject body = new JSONObject();
            body.put("chat_id", chatId);
            body.put("user_id", supabase.getUserId());
            body.put("updated_at", System.currentTimeMillis());
            supabase.upsert(SupabaseTables.TYPING, body, "chat_id,user_id", new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String resp) { }
                @Override public void onError(String message) { }
            });
        } catch (Exception ignored) {}
    }

    private void pollTyping() {
        long cutoff = System.currentTimeMillis() - 6000;
        supabase.get(SupabaseTables.TYPING, "chat_id=eq." + SupabaseClient.encode(chatId)
                + "&user_id=eq." + SupabaseClient.encode(otherUserId)
                + "&updated_at=gt." + cutoff + "&select=user_id", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                boolean typing = SupabaseClient.arr(body).length() > 0;
                runOnUiThread(() -> binding.typingStatus.setVisibility(typing ? android.view.View.VISIBLE : android.view.View.GONE));
            }
            @Override public void onError(String message) { }
        });
    }

    private void sendMessage() {
        // Send a non-empty message only when neither person has blocked the other.
        if (blockedByMe || blockedByOther) { Toast.makeText(this, R.string.blocked_notice, Toast.LENGTH_SHORT).show(); return; }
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
        // Sort IDs so both participants calculate the same chat key.
        return a.compareTo(b) <= 0 ? a + "_" + b : b + "_" + a;
    }
}
