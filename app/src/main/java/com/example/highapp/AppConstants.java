package com.example.highapp;

import java.util.Arrays;
import java.util.List;

public final class AppConstants {

    private AppConstants() {}

    // ====== SUPABASE ======
    public static final String SUPABASE_URL = "YOUR_SUPABASE_URL";
    // Publishable/anon key from Supabase Dashboard > Project Settings > API
    public static final String SUPABASE_ANON_KEY = "YOUR_SUPABASE_PUBLISHABLE_KEY";

    // Admin account (in-app admin screen access) + verification recipient
    public static final String ADMIN_EMAIL = "evan.dockter@outlook.com";
    public static final String ADMIN_VERIFICATION_EMAIL = ADMIN_EMAIL;
    public static final String VERIFICATION_EMAIL_SUBJECT = "Student ID Verification Request";

    // Schools / districts shown in dropdowns.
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
            "Local High School",
            "North High School",
            "South High School",
            "East High School",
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
            "Drama",
            "Art club",
            "Science club",
            "Chess club",
            "Coding",
            "Volunteering",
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
