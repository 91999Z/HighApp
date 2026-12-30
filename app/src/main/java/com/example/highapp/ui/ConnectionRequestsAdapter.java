// Shows incoming/outgoing requests and the actions available for each direction.
package com.example.highapp.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.highapp.R;
import com.example.highapp.model.ConnectionRequestItem;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

public class ConnectionRequestsAdapter extends RecyclerView.Adapter<ConnectionRequestsAdapter.VH> {

    public interface ActionListener {
        void onAccept(ConnectionRequestItem item);
        void onDecline(ConnectionRequestItem item);
        void onCancel(ConnectionRequestItem item);
    }

    private final List<ConnectionRequestItem> items = new ArrayList<>();
    private final ActionListener listener;

    public ConnectionRequestsAdapter(ActionListener listener) { this.listener = listener; }

    public void setItems(List<ConnectionRequestItem> next) {
        items.clear();
        items.addAll(next);
        notifyDataSetChanged();
    }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_connection_request, parent, false);
        return new VH(v);
    }

    @Override public void onBindViewHolder(@NonNull VH h, int position) {
        // Incoming requests can be accepted/declined; outgoing ones can be cancelled.
        ConnectionRequestItem item = items.get(position);
        h.direction.setText(h.itemView.getContext().getString(item.isIncoming() ? R.string.incoming_request : R.string.outgoing_request));
        String name = item.getOther() != null && item.getOther().getName() != null && !item.getOther().getName().isEmpty()
                ? item.getOther().getName() : "Student";
        h.name.setText(name);
        h.avatar.setText(item.getOther() != null ? item.getOther().getInitials() : "?");
        String grade = item.getOther() != null ? item.getOther().getGradeLabel() : "";
        String school = item.getOther() != null ? item.getOther().getSchoolLabel() : "";
        String info = ((grade == null || grade.isEmpty()) ? "" : grade)
                + ((school == null || school.isEmpty()) ? "" : (grade.isEmpty() ? "" : " · ") + school);
        h.info.setText(info);

        h.accept.setVisibility(item.isIncoming() ? View.VISIBLE : View.GONE);
        h.decline.setVisibility(item.isIncoming() ? View.VISIBLE : View.GONE);
        h.cancel.setVisibility(item.isIncoming() ? View.GONE : View.VISIBLE);
        h.accept.setOnClickListener(v -> listener.onAccept(item));
        h.decline.setOnClickListener(v -> listener.onDecline(item));
        h.cancel.setOnClickListener(v -> listener.onCancel(item));
    }

    @Override public int getItemCount() { return items.size(); }

    static class VH extends RecyclerView.ViewHolder {
        final TextView direction, avatar, name, info;
        final MaterialButton accept, decline, cancel;
        VH(View v) {
            super(v);
            direction = v.findViewById(R.id.req_direction);
            avatar = v.findViewById(R.id.req_avatar);
            name = v.findViewById(R.id.req_name);
            info = v.findViewById(R.id.req_info);
            accept = v.findViewById(R.id.btn_accept);
            decline = v.findViewById(R.id.btn_decline);
            cancel = v.findViewById(R.id.btn_cancel);
        }
    }
}
