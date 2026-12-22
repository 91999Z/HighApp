package com.example.highapp;

import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.highapp.databinding.ActivityAdminBinding;
import com.example.highapp.model.VerificationRequest;
import com.example.highapp.ui.VerificationAdapter;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class AdminActivity extends AppCompatActivity {

    private ActivityAdminBinding binding;
    private SupabaseClient supabase;
    private VerificationAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAdminBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        supabase = SupabaseClient.getInstance(this);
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
        });
        binding.adminRequestsList.setLayoutManager(new LinearLayoutManager(this));
        binding.adminRequestsList.setAdapter(adapter);
        loadRequests();
    }

    private void loadRequests() {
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
                    r.setStatus(o.optString("status", "pending"));
                    list.add(r);
                }
                runOnUiThread(() -> { adapter.setItems(list); binding.adminEmpty.setVisibility(list.isEmpty() ? android.view.View.VISIBLE : android.view.View.GONE); });
            }
            @Override public void onError(String message) { runOnUiThread(() -> Toast.makeText(AdminActivity.this, "Failed to load: " + message, Toast.LENGTH_LONG).show()); }
        });
    }

    private void updateStatus(VerificationRequest request, String status) {
        try {
            JSONObject body = new JSONObject();
            body.put("status", status);
            body.put("reviewed_at", System.currentTimeMillis());
            supabase.patch(SupabaseTables.VERIFICATION_REQUESTS, "user_id=eq." + SupabaseClient.encode(request.getUid()), body, new SupabaseClient.ResultCallback() {
                @Override public void onSuccess(String body) { runOnUiThread(() -> { Toast.makeText(AdminActivity.this, "Updated to " + status, Toast.LENGTH_SHORT).show(); loadRequests(); }); }
                @Override public void onError(String message) { runOnUiThread(() -> Toast.makeText(AdminActivity.this, "Update failed: " + message, Toast.LENGTH_LONG).show()); }
            });
        } catch (Exception e) {
            Toast.makeText(this, "Update failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
