// Names of the Supabase tables and private Storage bucket used by the app.
package com.example.highapp;

public final class SupabaseTables {
    private SupabaseTables() {}

    // Centralized PostgREST resource names to avoid scattering table strings through activities.
    public static final String PROFILES = "profiles";
    public static final String VERIFICATION_REQUESTS = "verification_requests";
    public static final String CONNECTIONS = "connections";
    public static final String CONNECTION_REQUESTS = "connection_requests";
    public static final String BLOCKS = "blocks";
    public static final String REPORTS = "reports";
    public static final String VERIFICATION_AUDIT = "verification_audit";
    public static final String MESSAGES = "messages";
    public static final String TYPING = "typing";
    public static final String NOTIFICATIONS = "notifications";
    public static final String VERIFICATION_BUCKET = "verification-ids";
}
