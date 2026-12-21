package com.minibank.notification.adapter.in.web;

import com.minibank.notification.application.port.in.FindNotificationsQuery;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Driving adapter: read side for the customer's notification list. */
@RestController
@RequestMapping("/v1/notifications")
public class NotificationController {

    private final FindNotificationsQuery query;

    public NotificationController(FindNotificationsQuery query) {
        this.query = query;
    }

    // Spring 6.1+ validates these constraints itself: a bad value is a 400 Problem Detail
    @GetMapping
    public List<NotificationResponse> latest(
            @RequestParam @Pattern(regexp = "\\d{10}", message = "must be 10 digits") String accountNo,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return query.latestFor(accountNo, limit).stream().map(NotificationResponse::from).toList();
    }
}
