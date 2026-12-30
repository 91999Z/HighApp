// Data for one chat message, including sender and read timestamps.
package com.example.highapp.model;

public class ChatMessage {
    private String id;
    private String senderId;
    private String senderName;
    private String text;
    private long createdAt;
    private long readAt;

    public ChatMessage() {}

    public ChatMessage(String id, String senderId, String senderName, String text, long createdAt, long readAt) {
        this.id = id;
        this.senderId = senderId;
        this.senderName = senderName;
        this.text = text;
        this.createdAt = createdAt;
        this.readAt = readAt;
    }

    public String getId() { return id; }
    public String getSenderId() { return senderId; }
    public String getSenderName() { return senderName; }
    public String getText() { return text; }
    public long getCreatedAt() { return createdAt; }
    public long getReadAt() { return readAt; }
}
