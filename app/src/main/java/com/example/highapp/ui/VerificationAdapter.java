// Displays identity-verification requests and forwards review/photo actions to the admin screen.
package com.example.highapp.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.highapp.R;
import com.example.highapp.model.VerificationRequest;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

public class VerificationAdapter extends RecyclerView.Adapter<VerificationAdapter.VH> {

    public interface ActionListener {
        void onApprove(VerificationRequest request);
        void onReject(VerificationRequest request);
        void onViewPhoto(VerificationRequest request);
    }

    private final List<VerificationRequest> items = new ArrayList<>();
    private final ActionListener listener;

    public VerificationAdapter(ActionListener listener) { this.listener = listener; }

    public void setItems(List<VerificationRequest> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_verification_request, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        // Bind request details and show the photo button only when a private upload exists.
        VerificationRequest r = items.get(position);
        h.name.setText(n(r.getName()));
        h.meta.setText(n(r.getEmail()) + " • " + n(r.getSchool()) + " • " + n(r.getDistrict()) + " • Grade " + n(r.getGrade()));
        boolean hasPhoto = r.getIdPhotoPath() != null && !r.getIdPhotoPath().trim().isEmpty();
        h.id.setText(hasPhoto ? "Photo ID: uploaded" : (r.getStudentId() == null || r.getStudentId().isEmpty() ? "Photo ID: not uploaded" : "Student ID: " + r.getStudentId()));
        h.status.setText("Status: " + n(r.getStatus()));
        h.viewPhoto.setVisibility(hasPhoto ? View.VISIBLE : View.GONE);
        h.viewPhoto.setOnClickListener(v -> listener.onViewPhoto(r));
        h.photo.setVisibility(View.GONE);
        h.photo.setImageDrawable(null);
        h.approve.setOnClickListener(v -> listener.onApprove(r));
        h.reject.setOnClickListener(v -> listener.onReject(r));
    }

    @Override public int getItemCount() { return items.size(); }

    static class VH extends RecyclerView.ViewHolder {
        TextView name, meta, id, status;
        ImageView photo;
        MaterialButton viewPhoto, approve, reject;
        VH(@NonNull View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.req_name);
            meta = itemView.findViewById(R.id.req_meta);
            id = itemView.findViewById(R.id.req_id);
            status = itemView.findViewById(R.id.req_status);
            photo = itemView.findViewById(R.id.req_photo);
            viewPhoto = itemView.findViewById(R.id.btn_view_photo);
            approve = itemView.findViewById(R.id.btn_approve);
            reject = itemView.findViewById(R.id.btn_reject);
        }
    }

    private String n(String v) { return v == null || v.trim().isEmpty() ? "-" : v; }
}
