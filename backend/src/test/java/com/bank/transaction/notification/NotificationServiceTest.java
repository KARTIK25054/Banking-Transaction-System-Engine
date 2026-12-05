package com.bank.transaction.notification;

import com.bank.transaction.common.TestDataFactory;
import com.bank.transaction.dto.NotificationResponse;
import com.bank.transaction.exception.CustomerNotFoundException;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.Notification;
import com.bank.transaction.model.NotificationStatus;
import com.bank.transaction.model.RoleName;
import com.bank.transaction.model.User;
import com.bank.transaction.repository.NotificationRepository;
import com.bank.transaction.repository.UserRepository;
import com.bank.transaction.service.NotificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationService Unit Tests")
class NotificationServiceTest {

    @Mock private NotificationRepository notificationRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks
    private NotificationServiceImpl notificationService;

    private User user;

    @BeforeEach
    void setUp() {
        user = TestDataFactory.user(5L, "notify_user", RoleName.CUSTOMER);
    }

    @Test
    @DisplayName("Should create SENT notification for existing user")
    void createNotification_ValidUser_SavesAsSent() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(77L);
            return n;
        });

        NotificationResponse response = notificationService.createNotification(5L, "TRANSACTION_DEPOSIT", "Credited", "₹500 added");

        assertEquals(77L, response.getId());
        assertEquals(NotificationStatus.SENT, response.getStatus());
        assertEquals("Credited", response.getTitle());
    }

    @Test
    @DisplayName("Should throw CustomerNotFoundException when creating notification for nonexistent user")
    void createNotification_MissingUser_ThrowsException() {
        when(userRepository.findById(404L)).thenReturn(Optional.empty());

        assertThrows(CustomerNotFoundException.class,
                () -> notificationService.createNotification(404L, "ALERT", "Title", "Body"));
        verifyNoInteractions(notificationRepository);
    }

    @Test
    @DisplayName("Should prevent marking another user's notification as read")
    void markAsRead_DifferentUser_ThrowsInvalidTransactionException() {
        Notification notification = TestDataFactory.notification(10L, user, "INFO", "Alert", "Body");
        when(notificationRepository.findById(10L)).thenReturn(Optional.of(notification));

        assertThrows(InvalidTransactionException.class, () -> notificationService.markAsRead(10L, 999L));
        verify(notificationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should mark both SENT and PENDING notifications as READ in bulk")
    void markAllAsRead_UpdatesSentAndPendingNotifications() {
        Notification sent = TestDataFactory.notification(1L, user, "INFO", "T1", "M1");
        sent.setStatus(NotificationStatus.SENT);
        Notification pending = TestDataFactory.notification(2L, user, "INFO", "T2", "M2");
        pending.setStatus(NotificationStatus.PENDING);

        when(notificationRepository.findByUserIdAndStatusOrderByCreatedAtDesc(5L, NotificationStatus.SENT))
                .thenReturn(new ArrayList<>(List.of(sent)));
        when(notificationRepository.findByUserIdAndStatusOrderByCreatedAtDesc(5L, NotificationStatus.PENDING))
                .thenReturn(new ArrayList<>(List.of(pending)));

        notificationService.markAllAsRead(5L);

        assertEquals(NotificationStatus.READ, sent.getStatus());
        assertEquals(NotificationStatus.READ, pending.getStatus());
        assertNotNull(sent.getReadAt());
        verify(notificationRepository).saveAll(argThat(list -> {
            int count = 0;
            for (Notification ignored : list) count++;
            return count == 2;
        }));
    }
}
