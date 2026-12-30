// Admin screen for reviewing verification requests, reports, and moderation audit entries.
package com.example.highapp;

import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.highapp.databinding.ActivityAdminBinding;
import com.example.highapp.model.VerificationRequest;
import com.example.highapp.ui.SimpleTextAdapter;
import com.example.highapp.ui.VerificationAdapter;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class AdminActivity extends AppCompatActivity {

    // Screen state and adapters for the different admin lists.
    private ActivityAdminBinding binding;
    private SupabaseClient supabase;
    private VerificationAdapter adapter;
    private SimpleTextAdapter textAdapter;
    private AdminTab currentTab = AdminTab.VERIFICATIONS;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAdminBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        supabase = SupabaseClient.getInstance(this);
        // The UI check avoids accidental access; database RLS is still the authoritative security boundary.
        if (!SupabaseClient.isConfigured() || !supabase.isSignedIn()) { finish(); return; }
        if (supabase.getEmail() == null || !supabase.getEmail().equalsIgnoreCase(AppConstants.ADMIN_EMAIL)) {
            Toast.makeText(this, R.string.admin_only, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        binding.adminSubtitle.setText("Signed in as " + supabase.getEmail());
        adapter = new VerificationAdapter(new VerificationAdapter.ActionListener() {
            @Override public void onApprove(VerificationRequest request) { updateStatus(request, "approved"); }
            @Override public void onReject(VerificationRequest request) { updateStatus(request, "rejected"); }
            @Override public void onViewPhoto(VerificationRequest request) { showIdPhoto(request); }
        });
        textAdapter = new SimpleTextAdapter();
        binding.adminRequestsList.setLayoutManager(new LinearLayoutManager(this));
        binding.adminRequestsList.setAdapter(adapter);

        binding.adminTabVerifications.setOnClickListener(v -> selectTab(AdminTab.VERIFICATIONS));
        binding.adminTabReports.setOnClickListener(v -> selectTab(AdminTab.REPORTS));
        binding.adminTabAudit.setOnClickListener(v -> selectTab(AdminTab.AUDIT));
        loadRequests();
    }

    private void selectTab(AdminTab tab) {
        // Switch the list data source and fetch the selected section.
        currentTab = tab;
        binding.adminRequestsList.setAdapter(tab == AdminTab.VERIFICATIONS ? adapter : textAdapter);
        if (tab == AdminTab.VERIFICATIONS) loadRequests();
        else if (tab == AdminTab.REPORTS) loadReports();
        else loadAudit();
    }

    private void showList(List<String> lines, int emptyRes) {
        runOnUiThread(() -> {
            textAdapter.setItems(lines);
            binding.adminEmpty.setText(emptyRes);
            binding.adminEmpty.setVisibility(lines.isEmpty() ? android.view.View.VISIBLE : android.view.View.GONE);
        });
    }

    private void loadReports() {
        // Load user-submitted reports and format each row for the simple text list.
        supabase.get(SupabaseTables.REPORTS, "select=*&order=created_at.desc", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                List<String> lines = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String line = shortId(o.optString("reporter_id", "")) + " reported "
                            + shortId(o.optString("reported_id", "")) + " · " + o.optString("reason", "")
                            + " (" + o.optString("status", "open") + ")";
                    String details = o.optString("details", "");
                    if (!details.isEmpty()) line += "\n" + details;
                    line += "\n" + formatTime(o.optLong("created_at", 0L));
                    lines.add(line);
                }
                showList(lines, R.string.admin_no_reports);
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> Toast.makeText(AdminActivity.this, "Failed to load reports: " + message, Toast.LENGTH_LONG).show());
            }
        });
    }

    private void loadAudit() {
        // Show a history of verification decisions and ID-photo cleanup actions.
        supabase.get(SupabaseTables.VERIFICATION_AUDIT, "select=*&order=created_at.desc", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                List<String> lines = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    lines.add(shortId(o.optString("request_user_id", "")) + " — " + o.optString("action", "")
                            + " by " + shortId(o.optString("admin_id", "")) + "\n" + formatTime(o.optLong("created_at", 0L)));
                }
                showList(lines, R.string.admin_no_audit);
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> Toast.makeText(AdminActivity.this, "Failed to load audit: " + message, Toast.LENGTH_LONG).show());
            }
        });
    }

    private String shortId(String id) { return id.length() > 8 ? id.substring(0, 8) : id; }
    private String formatTime(long ts) { return ts > 0 ? new Date(ts).toString() : ""; }

    private void loadRequests() {
        // Convert database rows into request models for the verification adapter.
        // ID photos are fetched separately on demand rather than loading sensitive images with the list.
        supabase.get(SupabaseTables.VERIFICATION_REQUESTS, "select=*&order=submitted_at.desc", new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                JSONArray arr = SupabaseClient.arr(body);
                List<VerificationRequest> list = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    VerificationRequest r = new VerificationRequest();
                    r.setUid(o.optString("user_id", ""));
                    r.setName(o.optString("name", ""));
                    r.setEmail(o.optString("email", ""));
                    r.setGrade(o.optString("grade", ""));
                    r.setDistrict(o.optString("district", ""));
                    r.setSchool(o.optString("school", ""));
                    r.setStudentId(o.optString("student_id", ""));
                    r.setIdPhotoPath(o.optString("id_photo_path", ""));
                    r.setStatus(o.optString("status", "pending"));
                    list.add(r);
                }
                runOnUiThread(() -> {
                    adapter.setItems(list);
                    binding.adminEmpty.setText(R.string.admin_empty);
                    binding.adminEmpty.setVisibility(list.isEmpty() ? android.view.View.VISIBLE : android.view.View.GONE);
                });
            }
            @Override public void onError(String message) { runOnUiThread(() -> Toast.makeText(AdminActivity.this, "Failed to load: " + message, Toast.LENGTH_LONG).show()); }
        });
    }

    private void showIdPhoto(VerificationRequest request) {
        // Download the private image only when an admin chooses to inspect it.
        if (request.getIdPhotoPath() == null || request.getIdPhotoPath().isEmpty()) return;
        supabase.downloadVerificationPhoto(request.getIdPhotoPath(), new SupabaseClient.BytesCallback() {
            @Override public void onSuccess(byte[] bytes) {
                runOnUiThread(() -> {
                    ImageView img = new ImageView(AdminActivity.this);
                    img.setAdjustViewBounds(true);
                    img.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    img.setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.length));
                    new AlertDialog.Builder(AdminActivity.this)
                            .setTitle(request.getName() + " — ID photo")
                            .setView(img)
                            .setPositiveButton(android.R.string.ok, null)
                            .show();
                });
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> Toast.makeText(AdminActivity.this, "Could not load ID photo: " + message, Toast.LENGTH_LONG).show());
            }
        });
    }

    private void updateStatus(VerificationRequest request, String status) {
        // Save the decision, then remove the sensitive photo and refresh the queue.
        try {
            JSONObject body = new JSONObject();
            body.put("status", status);
            body.put("reviewed_at", System.currentTimeMillis());
            body.put("reviewed_by", supabase.getUserId());
            supabase.patch(SupabaseTables.VERIFICATION_REQUESTS, "user_id=eq." + SupabaseClient.encode(request.getUid()), body, new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String resp) {
                    runOnUiThread(() -> {
                        Toast.makeText(AdminActivity.this, "Updated to " + status, Toast.LENGTH_SHORT).show();
                        cleanupIdPhoto(request);
                        loadRequests();
                    });
                }
                @Override public void onError(String message) { runOnUiThread(() -> Toast.makeText(AdminActivity.this, "Update failed: " + message, Toast.LENGTH_LONG).show()); }
            });
        } catch (Exception e) {
            Toast.makeText(this, "Update failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // Minors' ID photos are deleted immediately after a decision; only the decision audit remains.
    private void cleanupIdPhoto(VerificationRequest request) {
        String path = request.getIdPhotoPath();
        if (path == null || path.trim().isEmpty()) return;
        supabase.deleteVerificationPhoto(path, new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String resp) {
                try {
                    JSONObject body = new JSONObject();
                    body.put("id_photo_path", JSONObject.NULL);
                    body.put("id_photo_deleted_at", System.currentTimeMillis());
                    supabase.patch(SupabaseTables.VERIFICATION_REQUESTS, "user_id=eq." + SupabaseClient.encode(request.getUid()), body, new SupabaseClient.ResultCallback() {
                        @Override public void onSuccess(String r) { logPhotoDeleted(request); }
                        @Override public void onError(String message) {
                            runOnUiThread(() -> Toast.makeText(AdminActivity.this, "Photo deleted but record cleanup failed: " + message, Toast.LENGTH_LONG).show());
                        }
                    });
                } catch (Exception ignored) {}
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> Toast.makeText(AdminActivity.this, "ID photo could not be deleted: " + message, Toast.LENGTH_LONG).show());
            }
        });
    }

    private void logPhotoDeleted(VerificationRequest request) {
        // Keep an audit record after the image itself has been removed.
        try {
            JSONObject body = new JSONObject();
            body.put("request_user_id", request.getUid());
            body.put("admin_id", supabase.getUserId());
            body.put("action", "photo_deleted");
            supabase.insert(SupabaseTables.VERIFICATION_AUDIT, body, new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String r) { }
                @Override public void onError(String message) { }
            });
        } catch (Exception ignored) {}
    }

    private enum AdminTab { VERIFICATIONS, REPORTS, AUDIT }
}
