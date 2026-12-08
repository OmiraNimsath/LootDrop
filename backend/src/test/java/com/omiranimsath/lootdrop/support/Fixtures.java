package com.omiranimsath.lootdrop.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Loads recorded API responses from src/test/resources/fixtures. */
public final class Fixtures {

    private Fixtures() {
    }

    /** @param path relative to the fixtures folder, for example "steam/appdetails-730-free.json" */
    public static String read(String path) {
        String resource = "/fixtures/" + path;
        try (InputStream in = Fixtures.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalArgumentException("No fixture at " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
