package com.omiranimsath.lootdrop.hello;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import com.omiranimsath.lootdrop.security.SecurityConfig;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * A "slice" test: it starts only the web layer for HelloController, not the whole app,
 * so it runs fast and needs no server port.
 */
@WebMvcTest(HelloController.class)
@Import(SecurityConfig.class)
class HelloControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void helloReturnsGreetingAsJson() {
        assertThat(mvc.get().uri("/hello"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.message")
                .isEqualTo("Hello from LootDrop");
    }
}
