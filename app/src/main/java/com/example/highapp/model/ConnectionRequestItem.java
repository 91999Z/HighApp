// One incoming or outgoing connection request plus the other student's profile.
package com.example.highapp.model;

public class ConnectionRequestItem {
    private final long id;
    private final String fromUser;
    private final String toUser;
    private final String status;
    private final boolean incoming;
    private final StudentProfile other;

    public ConnectionRequestItem(long id, String fromUser, String toUser, String status, boolean incoming, StudentProfile other) {
        this.id = id;
        this.fromUser = fromUser;
        this.toUser = toUser;
        this.status = status;
        this.incoming = incoming;
        this.other = other;
    }

    public long getId() { return id; }
    public String getFromUser() { return fromUser; }
    public String getToUser() { return toUser; }
    public String getStatus() { return status; }
    public boolean isIncoming() { return incoming; }
    public StudentProfile getOther() { return other; }
}
