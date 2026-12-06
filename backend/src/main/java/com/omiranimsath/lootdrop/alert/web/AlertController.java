package com.omiranimsath.lootdrop.alert.web;

import com.omiranimsath.lootdrop.account.SignedInUser;
import com.omiranimsath.lootdrop.alert.AlertFeedService;
import com.omiranimsath.lootdrop.alert.TestNotificationService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's alerts, and the "send a test alert" button in settings. */
@RestController
class AlertController {

    private final AlertFeedService feed;
    private final TestNotificationService tests;

    AlertController(AlertFeedService feed, TestNotificationService tests) {
        this.feed = feed;
        this.tests = tests;
    }

    /**
     * The alerts sent to this user, newest first. One entry per alert, whatever the channels.
     *
     * @param watchId only this watch's alerts, for a game's page
     */
    @GetMapping("/alerts")
    AlertPageResponse alerts(@AuthenticationPrincipal SignedInUser user,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1_000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Nullable @Positive Long watchId) {
        return AlertPageResponse.from(feed.feed(user.getUserId(), watchId, page, size));
    }

    /**
     * Sends a sample alert now, on every channel the user turned on, and says what happened on
     * each. 200 even if a channel failed: the request itself worked, and the body says which.
     */
    @PostMapping("/me/test-notification")
    TestNotificationResponse sendTest(@AuthenticationPrincipal SignedInUser user) {
        return TestNotificationResponse.from(tests.send(user.getUserId()));
    }
}
