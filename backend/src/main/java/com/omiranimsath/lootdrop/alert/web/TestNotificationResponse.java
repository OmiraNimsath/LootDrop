package com.omiranimsath.lootdrop.alert.web;

import com.omiranimsath.lootdrop.alert.TestNotificationService.ChannelResult;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** What happened to the test alert on each channel. */
public record TestNotificationResponse(List<Result> results) {

    /** @param problem why it failed, in words for the user; null if it was sent */
    public record Result(String channel, boolean sent, @Nullable String problem) {
    }

    static TestNotificationResponse from(List<ChannelResult> results) {
        return new TestNotificationResponse(results.stream()
                .map(result -> new Result(result.channel().name(), result.sent(), result.error()))
                .toList());
    }
}
