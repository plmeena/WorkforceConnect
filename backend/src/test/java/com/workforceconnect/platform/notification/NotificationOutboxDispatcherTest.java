package com.workforceconnect.platform.notification;

import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import software.amazon.awssdk.services.sns.SnsClient;

class NotificationOutboxDispatcherTest {
    @Test
    void disabledDispatcherDoesNotClaimOrSendNotifications() {
        JdbcTemplate jdbc=mock(JdbcTemplate.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> provider=mock(ObjectProvider.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<SnsClient> sns=mock(ObjectProvider.class);
        AwsNotificationChannelService channels=new AwsNotificationChannelService(jdbc,sns,false);
        NotificationOutboxDispatcher dispatcher=
            new NotificationOutboxDispatcher(jdbc,channels,provider,"noreply@example.test",false,25,8);

        dispatcher.dispatch();

        verifyNoInteractions(jdbc,provider);
    }

    @Test
    void enabledDispatcherUsesDatabaseClaimPath() {
        JdbcTemplate jdbc=mock(JdbcTemplate.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> provider=mock(ObjectProvider.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<SnsClient> sns=mock(ObjectProvider.class);
        AwsNotificationChannelService channels=new AwsNotificationChannelService(jdbc,sns,false);
        NotificationOutboxDispatcher dispatcher=
            new NotificationOutboxDispatcher(jdbc,channels,provider,"noreply@example.test",true,500,30);

        dispatcher.claim();

        verify(jdbc).query(contains("FOR UPDATE SKIP LOCKED"), any(org.springframework.jdbc.core.RowMapper.class),
            eq(20),eq(200));
    }
}
