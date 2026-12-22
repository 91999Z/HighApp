package com.example.highapp.data;

import com.example.highapp.AppConstants;
import com.example.highapp.model.StudentProfile;

import java.util.ArrayList;
import java.util.List;

public class SampleProfiles {

    public static List<StudentProfile> get() {
        return get("Local School District", "Local High School");
    }

    public static List<StudentProfile> get(String district, String school) {
        List<StudentProfile> list = new ArrayList<>();
        int count = Math.max(0, AppConstants.BOT_PROFILE_COUNT);
        if (count == 0) return list;

        String safeDistrict = (district == null || district.trim().isEmpty() || district.startsWith("Select")) ? "Local School District" : district.trim();
        String safeSchool = (school == null || school.trim().isEmpty() || school.startsWith("Select")) ? "Local High School" : school.trim();

        for (int i = 0; i < count; i++) {
            String name = AppConstants.BOT_NAMES.get(i % AppConstants.BOT_NAMES.size());
            String interests = AppConstants.BOT_INTERESTS.get(i % AppConstants.BOT_INTERESTS.size());
            String bio = AppConstants.BOT_BIOS.get(i % AppConstants.BOT_BIOS.size());
            String grade = String.valueOf(9 + (i % 4));
            String id = "bot_" + (i + 1);
            // Make names unique per slot so they don't look duplicated when count > names.
            String displayName = name;
            if (count > AppConstants.BOT_NAMES.size()) {
                displayName = name.replace(" (Demo)", "") + " " + (i + 1) + " (Demo)";
            }
            list.add(new StudentProfile(id, displayName, grade, safeDistrict, safeSchool, interests, bio));
        }
        return list;
    }
}
