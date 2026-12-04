package edu.course.model;

public record Course(
    String courseId,
    String courseName,
    String teacherName,
    int credits,
    int capacity,
    int remaining
) {}
