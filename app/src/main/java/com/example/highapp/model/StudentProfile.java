// Student profile fields and helpers for labels, search, and interest/club tags.
package com.example.highapp.model;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class StudentProfile {
    // Plain app model shared by profile forms, discovery cards, and connection lists.
    private String id;
    private String name;
    private String grade;
    private String district;
    private String school;
    private String interests;
    private String clubs;
    private String bio;

    public StudentProfile(String id, String name, String grade, String district, String school, String interests, String bio) {
        this(id, name, grade, district, school, interests, "", bio);
    }

    public StudentProfile(String id, String name, String grade, String district, String school, String interests, String clubs, String bio) {
        this.id = id;
        this.name = name;
        this.grade = grade;
        this.district = district;
        this.school = school;
        this.interests = interests;
        this.clubs = clubs;
        this.bio = bio;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getGrade() { return grade; }
    public String getDistrict() { return district; }
    public String getSchool() { return school; }
    public String getInterests() { return interests; }
    public String getClubs() { return clubs; }
    public String getBio() { return bio; }

    public String getInitials() {
        if (name == null || name.trim().isEmpty()) return "?";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase();
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }

    public String getGradeLabel() {
        if (grade == null || grade.trim().isEmpty()) return "Grade not set";
        return "Grade " + grade.trim();
    }

    public String getSchoolLabel() {
        String s = school == null ? "" : school.trim();
        String d = district == null ? "" : district.trim();
        if (s.isEmpty() && d.isEmpty()) return "School not set";
        if (d.isEmpty()) return s;
        if (s.isEmpty()) return d;
        return s + " • " + d;
    }

    public String getInterestsLabel() {
        if (interests == null || interests.trim().isEmpty()) return "No interests listed yet";
        return interests.trim();
    }

    public List<String> getInterestTags() { return splitTags(interests); }
    public List<String> getClubTags() { return splitTags(clubs); }

    private List<String> splitTags(String raw) {
        // Interests/clubs accept comma- or semicolon-separated text from the profile form.
        List<String> tags = new ArrayList<>();
        if (raw == null) return tags;
        for (String part : raw.split("[,;]+")) {
            String t = part.trim();
            if (!t.isEmpty()) tags.add(t);
        }
        return tags;
    }

    public String getClubsLabel() {
        List<String> tags = getClubTags();
        return tags.isEmpty() ? "No clubs listed yet" : String.join(" · ", tags);
    }

    public boolean matchesFilter(String filter) {
        // Search across all user-facing profile fields, case-insensitively.
        if (filter == null) return true;
        String q = filter.trim().toLowerCase();
        if (q.isEmpty()) return true;
        return safe(name).contains(q)
                || safe(grade).contains(q)
                || safe(district).contains(q)
                || safe(school).contains(q)
                || safe(interests).contains(q)
                || safe(clubs).contains(q)
                || safe(bio).contains(q);
    }

    private String safe(String v) {
        return v == null ? "" : v.toLowerCase();
    }

    public JSONObject toJson() throws JSONException {
        // Keep local JSON keys aligned with the profile columns used by Supabase.
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name);
        o.put("grade", grade);
        o.put("district", district);
        o.put("school", school);
        o.put("interests", interests);
        o.put("clubs", clubs);
        o.put("bio", bio);
        return o;
    }

    public static StudentProfile fromJson(JSONObject o) {
        return new StudentProfile(
                o.optString("id", ""),
                o.optString("name", ""),
                o.optString("grade", ""),
                o.optString("district", ""),
                o.optString("school", ""),
                o.optString("interests", ""),
                o.optString("clubs", ""),
                o.optString("bio", "")
        );
    }
}
