package com.omiranimsath.lootdrop.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.Message;
import software.amazon.awssdk.services.sesv2.model.MessageRejectedException;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;
import software.amazon.awssdk.services.sesv2.model.SendEmailResponse;

class SesMailTransportTest {

    // The SDK's convenience method (a builder lambda) is real; the call that would reach AWS is not.
    private final SesV2Client ses = mock(SesV2Client.class, CALLS_REAL_METHODS);
    private final SesMailTransport transport = new SesMailTransport(ses, "alerts@lootdrop.example");

    @Test
    void sendsTheTextAndHtmlVersionsFromTheConfiguredAddress() {
        doReturn(SendEmailResponse.builder().messageId("m-1").build()).when(ses).sendEmail(any(SendEmailRequest.class));

        transport.send("ann@example.com", "Hades is 50% off", "Now USD 12.49.", "<p>Now USD 12.49.</p>");

        ArgumentCaptor<SendEmailRequest> sent = ArgumentCaptor.forClass(SendEmailRequest.class);
        verify(ses).sendEmail(sent.capture());
        SendEmailRequest request = sent.getValue();
        assertThat(request.fromEmailAddress()).isEqualTo("alerts@lootdrop.example");
        assertThat(request.destination().toAddresses()).containsExactly("ann@example.com");
        Message message = request.content().simple();
        assertThat(message.subject().data()).isEqualTo("Hades is 50% off");
        assertThat(message.body().text().data()).isEqualTo("Now USD 12.49.");
        assertThat(message.body().html().data()).isEqualTo("<p>Now USD 12.49.</p>");
        // Game titles aren't always ASCII.
        assertThat(message.subject().charset()).isEqualTo("UTF-8");
        assertThat(message.body().html().charset()).isEqualTo("UTF-8");
    }

    @Test
    void anAddressSesRefusesIsAPermanentFailure() {
        // In the SES sandbox, sending to an address that wasn't verified is rejected like this.
        doThrow(MessageRejectedException.builder().message("Email address is not verified.").build())
                .when(ses).sendEmail(any(SendEmailRequest.class));

        DeliveryException failure = catchThrowableOfType(DeliveryException.class,
                () -> transport.send("bob@example.com", "Subject", "text", "<p>html</p>"));

        assertThat(failure.isPermanent()).isTrue();
        assertThat(failure).hasMessageContaining("Email address is not verified.");
    }

    @Test
    void anyOtherSesErrorIsWorthTryingAgain() {
        doThrow(SdkClientException.create("Unable to execute HTTP request: Connect timed out"))
                .when(ses).sendEmail(any(SendEmailRequest.class));

        DeliveryException failure = catchThrowableOfType(DeliveryException.class,
                () -> transport.send("ann@example.com", "Subject", "text", "<p>html</p>"));

        assertThat(failure.isPermanent()).isFalse();
    }
}
