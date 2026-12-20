package com.minibank.transfer.api;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

/**
 * Error body in the same shape as account-service's ProblemDetail (status, title, detail, code).
 * Spring 5 has no ProblemDetail class (added in Spring 6), so this is hand-written for now.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class ApiError {

    private final int status;
    private final String title;
    private final String detail;
    private final String code;
    private final Map<String, String> errors;

    public ApiError(int status, String title, String detail, String code, Map<String, String> errors) {
        this.status = status;
        this.title = title;
        this.detail = detail;
        this.code = code;
        this.errors = errors;
    }

    public int getStatus() { return status; }
    public String getTitle() { return title; }
    public String getDetail() { return detail; }
    public String getCode() { return code; }
    public Map<String, String> getErrors() { return errors; }
}
