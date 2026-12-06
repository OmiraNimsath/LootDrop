package com.omiranimsath.lootdrop.alert;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import com.omiranimsath.lootdrop.queue.AwsProperties;

/** Chooses how email is sent: lootdrop.notifications.mail.transport is "smtp" or "ses". */
@Configuration(proxyBeanMethods = false)
class MailConfig {

    @Bean
    MailTransport mailTransport(NotificationProperties properties, ObjectProvider<JavaMailSender> smtp,
            AwsProperties aws) {
        String from = properties.mail().from();
        return switch (properties.mail().transport()) {
            case "smtp" -> new SmtpMailTransport(smtp.getObject(), from);
            case "ses" -> new SesMailTransport(SesV2Client.builder()
                    .region(Region.of(aws.region()))
                    .httpClientBuilder(UrlConnectionHttpClient.builder())
                    .build(), from);
            default -> throw new IllegalArgumentException(
                    "lootdrop.notifications.mail.transport must be smtp or ses, not " + properties.mail().transport());
        };
    }
}
