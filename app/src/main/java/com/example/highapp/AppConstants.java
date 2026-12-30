// Shared app settings and the choices shown in profile and discovery forms.
package com.example.highapp;

import java.util.Arrays;
import java.util.List;

public final class AppConstants {

    private AppConstants() {}

    // Supabase project endpoint and client-safe publishable key.
    // ====== SUPABASE ======
    public static final String SUPABASE_URL = "https://vadwrlrbsrtgorvdafrw.supabase.co";
    // Publishable/anon key from Supabase Dashboard > Project Settings > API
    public static final String SUPABASE_ANON_KEY = "sb_publishable_lmruCWzkBBXd-rcKrlwuTw_iDF3Ucet";

    // Admin account used by the app to show the admin screen.
    public static final String ADMIN_EMAIL = "evan.dockter@outlook.com";
    public static final String ADMIN_VERIFICATION_EMAIL = ADMIN_EMAIL;
    public static final String VERIFICATION_EMAIL_SUBJECT = "Student ID Verification Request";

    // School, district, grade, club, and profile-prompt choices used by the UI.
    public static final List<String> DISTRICTS = Arrays.asList(
            "Select district",
            "Local School District",
            "North District",
            "South District",
            "East District",
            "West District",
            "Central District",
            "Other"
    );

    public static final List<String> SCHOOLS = Arrays.asList(
            "Select school",
            "West High School",
            "Central High School",
            "Other"
    );

    public static final List<String> GRADES = Arrays.asList(
            "Select grade",
            "9",
            "10",
            "11",
            "12"
    );

    // Common school clubs for the discover filter (profiles can add any club as free text).
    public static final List<String> CLUBS = Arrays.asList(
            "All clubs",
            "Robotics",
            "Debate",
            "Soccer",
            "Basketball",
            "Band",
            "Orchestra",
            "Therspians",
            "Chess club",
            "NHS",
            "Student council",
            "Track",
            "Math club"
    );

    // Optional profile prompts shown on the discover card.
    public static final List<String> PROFILE_PROMPTS = Arrays.asList(
            "My favorite club activity",
            "A good study buddy is...",
            "Something I want to learn this year",
            "Favorite way to spend a weekend"
    );
}
