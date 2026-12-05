package com.omiranimsath.lootdrop.hello;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Temporary endpoint for the M0 bootstrap milestone. It proves the request path
 * browser -> frontend -> API works end to end. Remove it once real endpoints exist.
 */
@RestController
public class HelloController {

    @GetMapping("/hello")
    public HelloResponse hello() {
        return new HelloResponse("Hello from LootDrop");
    }

    public record HelloResponse(String message) {
    }
}
