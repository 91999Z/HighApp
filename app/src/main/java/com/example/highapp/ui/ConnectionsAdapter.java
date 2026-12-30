// Fills the connections list and opens a profile/chat when a row is tapped.
package com.example.highapp.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.highapp.R;
import com.example.highapp.model.StudentProfile;

import java.util.ArrayList;
import java.util.List;

public class ConnectionsAdapter extends RecyclerView.Adapter<ConnectionsAdapter.VH> {

    public interface OnConnectionClickListener {
        void onClick(StudentProfile profile);
    }

    private final List<StudentProfile> items = new ArrayList<>();
    private final OnConnectionClickListener listener;

    public ConnectionsAdapter(OnConnectionClickListener listener) {
        this.listener = listener;
    }

    public void setItems(List<StudentProfile> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_connection, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        StudentProfile p = items.get(position);
        holder.name.setText(p.getName());
        holder.meta.setText(p.getGradeLabel() + " • " + p.getInterestsLabel());
        holder.avatar.setText(p.getInitials());
        holder.itemView.setOnClickListener(v -> listener.onClick(p));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView avatar;
        TextView name;
        TextView meta;

        VH(@NonNull View itemView) {
            super(itemView);
            avatar = itemView.findViewById(R.id.connection_avatar);
            name = itemView.findViewById(R.id.connection_name);
            meta = itemView.findViewById(R.id.connection_meta);
        }
    }
}
