// Draws chat messages and routes long-press actions to delete/report handlers.
package com.example.highapp.ui;

import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.highapp.R;
import com.example.highapp.model.ChatMessage;

import java.util.ArrayList;
import java.util.List;

public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.VH> {
    public interface MessageActionListener {
        void onDelete(ChatMessage message);
        void onReport(ChatMessage message);
    }

    private final List<ChatMessage> items = new ArrayList<>();
    private final String myUid;
    private final MessageActionListener listener;

    public ChatAdapter(String myUid, MessageActionListener listener) {
        this.myUid = myUid;
        this.listener = listener;
    }

    public void setItems(List<ChatMessage> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_chat_message, parent, false);
        return new VH(v);
    }

    @Override public void onBindViewHolder(@NonNull VH h, int position) {
        ChatMessage m = items.get(position);
        // Align and color each bubble based on whether it belongs to the signed-in user.
        boolean mine = myUid != null && myUid.equals(m.getSenderId());
        String meta = mine ? "You" : (m.getSenderName() == null || m.getSenderName().isEmpty() ? "Student" : m.getSenderName());
        if (mine && m.getReadAt() > 0) meta += " · Read";
        h.meta.setText(meta);
        h.text.setText(m.getText());
        h.itemView.setOnLongClickListener(v -> {
            // Long-press offers delete for your own message and report for someone else's.
            if (listener == null) return false;
            if (mine) listener.onDelete(m);
            else listener.onReport(m);
            return true;
        });
        LinearLayout.LayoutParams metaLp = (LinearLayout.LayoutParams) h.meta.getLayoutParams();
        LinearLayout.LayoutParams textLp = (LinearLayout.LayoutParams) h.text.getLayoutParams();
        metaLp.gravity = mine ? Gravity.END : Gravity.START;
        textLp.gravity = mine ? Gravity.END : Gravity.START;
        h.meta.setLayoutParams(metaLp);
        h.text.setLayoutParams(textLp);
        h.text.setBackgroundColor(h.itemView.getResources().getColor(mine ? R.color.brand_chip : R.color.brand_card));
    }

    @Override public int getItemCount() { return items.size(); }

    // Holds the two text views reused for each message row.
    static class VH extends RecyclerView.ViewHolder {
        TextView meta; TextView text;
        VH(@NonNull View itemView) { super(itemView); meta = itemView.findViewById(R.id.msg_meta); text = itemView.findViewById(R.id.msg_text); }
    }
}
