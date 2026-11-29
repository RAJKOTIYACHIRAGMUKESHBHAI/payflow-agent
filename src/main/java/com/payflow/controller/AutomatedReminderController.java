package com.payflow.controller;

import com.payflow.service.AutomatedReminderScheduler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/agent/auto-reminders")
public class AutomatedReminderController {

    private final AutomatedReminderScheduler scheduler;

    public AutomatedReminderController(AutomatedReminderScheduler scheduler) {
        this.scheduler = scheduler;
    }

    @PostMapping("/run")
    public Map<String, Object> runNow() {
        return scheduler.runForCurrentUser();
    }
}