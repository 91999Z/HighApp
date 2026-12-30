// Student identity details and review status shown in the admin verification queue.
package com.example.highapp.model;

public class VerificationRequest {
    private String uid;
    private String name;
    private String email;
    private String grade;
    private String district;
    private String school;
    private String studentId;
    private String idPhotoPath;
    private String status; // pending, approved, rejected

    public VerificationRequest() {}

    public String getUid() { return uid; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getGrade() { return grade; }
    public String getDistrict() { return district; }
    public String getSchool() { return school; }
    public String getStudentId() { return studentId; }
    public String getIdPhotoPath() { return idPhotoPath; }
    public String getStatus() { return status; }

    public void setUid(String uid) { this.uid = uid; }
    public void setName(String name) { this.name = name; }
    public void setEmail(String email) { this.email = email; }
    public void setGrade(String grade) { this.grade = grade; }
    public void setDistrict(String district) { this.district = district; }
    public void setSchool(String school) { this.school = school; }
    public void setStudentId(String studentId) { this.studentId = studentId; }
    public void setIdPhotoPath(String idPhotoPath) { this.idPhotoPath = idPhotoPath; }
    public void setStatus(String status) { this.status = status; }
}
