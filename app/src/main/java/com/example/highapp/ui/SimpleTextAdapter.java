// Reusable RecyclerView adapter for admin rows that are already formatted as text.
package com.example.highapp.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.highapp.R;

import java.util.ArrayList;
import java.util.List;

public class SimpleTextAdapter extends RecyclerView.Adapter<SimpleTextAdapter.VH> {
    public interface OnItemClickListener { void onClick(int position); }

    private final List<String> items = new ArrayList<>();
    private OnItemClickListener listener;

    public void setOnItemClickListener(OnItemClickListener listener) { this.listener = listener; }

    public void setItems(List<String> next) {
        items.clear();
        items.addAll(next);
        notifyDataSetChanged();
    }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_simple_text, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull VH h, int position) {
        h.text.setText(items.get(position));
        h.itemView.setOnClickListener(v -> { if (listener != null) listener.onClick(position); });
    }
    @Override public int getItemCount() { return items.size(); }

    static class VH extends RecyclerView.ViewHolder {
        final TextView text;
        VH(View v) { super(v); text = v.findViewById(R.id.simple_text); }
    }
}
