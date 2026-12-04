package edu.course.service;



public class RequestProblem extends RuntimeException {
    public final int status;

    public RequestProblem(int status, String message) {
        super(message);
        this.status = status;
    }
}
