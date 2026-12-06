package com.omiranimsath.lootdrop.alert;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.MessageRejectedException;

/**
 * Email through Amazon SES. While the account is in the SES sandbox, only verified addresses
 * receive email; others are rejected, which is recorded as a permanent failure.
 */
class SesMailTransport implements MailTransport {

    private final SesV2Client ses;
    private final String from;

    SesMailTransport(SesV2Client ses, String from) {
        this.ses = ses;
        this.from = from;
    }

    @Override
    public void send(String to, String subject, String text, String html) {
        try {
            ses.sendEmail(request -> request
                    .fromEmailAddress(from)
                    .destination(destination -> destination.toAddresses(to))
                    .content(content -> content.simple(message -> message
                            .subject(part -> part.data(subject).charset("UTF-8"))
                            .body(body -> body
                                    .text(part -> part.data(text).charset("UTF-8"))
                                    .html(part -> part.data(html).charset("UTF-8"))))));
        } catch (MessageRejectedException e) {
            throw new DeliveryException("SES rejected the email: " + e.getMessage(), true, e);
        } catch (SdkException e) {
            throw new DeliveryException("SES send failed: " + e.getMessage(), false, e);
        }
    }
}
