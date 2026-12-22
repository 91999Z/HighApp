package com.example.highapp;

import java.util.Arrays;
import java.util.List;

public final class AppConstants {

    private AppConstants() {}

    // ====== SUPABASE (replace with your project values) ======
    public static final String SUPABASE_URL = "https://vadwrlrbsrtgorvdafrw.supabase.co";
    // Publishable/anon key from Supabase Dashboard > Project Settings > API
    public static final String SUPABASE_ANON_KEY = "sb_publishable_lmruCWzkBBXd-rcKrlwuTw_iDF3Ucet";

    // ====== EASY EDITS FOR TESTING / ROLLOUT ======
    // Set to 0 to disable bots and show only real directory users (when connected).
    public static final int BOT_PROFILE_COUNT = 6;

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

    // Simple local/demo bots for testing (NOT real students). They appear only if BOT_PROFILE_COUNT > 0.
    public static final List<String> BOT_NAMES = Arrays.asList(
            "Alex (Demo)",
            "Sam (Demo)",
            "Riley (Demo)",
            "Casey (Demo)",
            "Jamie (Demo)",
            "Taylor (Demo)",
            "Morgan (Demo)",
            "Jordan (Demo)"
    );

    public static final List<String> BOT_INTERESTS = Arrays.asList(
            "Robotics, Coding, Math",
            "Art club, Photography, Design",
            "Basketball, Fitness, Music",
            "Drama, Reading, Writing",
            "Soccer, Volunteering, Science",
            "Band, Guitar, Songwriting",
            "Chess club, Gaming, Anime",
            "Student council, Debate, History"
    );

    public static final List<String> BOT_BIOS = Arrays.asList(
            "Demo profile for testing the app. Looking for study buddies and club friends.",
            "Demo profile (not a real person). Here to help test connections and chat UI.",
            "Testing profile only. Interested in meeting people with similar school activities.",
            "Demo account for app rounds. Say hi to test the message screen."
    );
}
