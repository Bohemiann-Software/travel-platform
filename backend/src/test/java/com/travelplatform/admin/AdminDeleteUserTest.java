package com.travelplatform.admin;

import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.Role;
import com.travelplatform.entity.RoleType;
import com.travelplatform.entity.Trip;
import com.travelplatform.entity.User;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.repository.ActivityRepository;
import com.travelplatform.repository.AdminReportRepository;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.repository.EmailNotificationRepository;
import com.travelplatform.repository.PasswordResetTokenRepository;
import com.travelplatform.repository.ReviewRepository;
import com.travelplatform.repository.TripRepository;
import com.travelplatform.repository.UserRepository;
import com.travelplatform.mapper.ActivityMapper;
import com.travelplatform.mapper.UserMapper;
import com.travelplatform.service.AdminService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminDeleteUserTest {

    @Mock ActivityRepository activities;
    @Mock ActivityMapper activityMapper;
    @Mock AdminReportRepository reports;
    @Mock UserRepository users;
    @Mock UserMapper userMapper;
    @Mock BookingRepository bookings;
    @Mock ReviewRepository reviews;
    @Mock TripRepository trips;
    @Mock EmailNotificationRepository notifications;
    @Mock PasswordResetTokenRepository resetTokens;

    @InjectMocks AdminService service;

    private static User traveller(String email) {
        User user = User.builder().email(email).firstName("A").lastName("B").build();
        user.setId(5L);
        return user;
    }

    @Test
    void removesTheAccountWithItsOwnDataAndKeepsFinishedBookingsWithoutTheLink() {
        User user = traveller("t@x.test");
        Trip trip = new Trip();
        when(users.findById(5L)).thenReturn(Optional.of(user));
        when(bookings.existsByUserIdAndStatusIn(any(), any())).thenReturn(false);
        when(trips.findAllByUser_Id(5L)).thenReturn(List.of(trip));

        service.deleteUser(5L, "admin@x.test");

        verify(trips).deleteAll(List.of(trip));
        verify(reviews).deleteByAuthor(5L);
        verify(reviews).clearModerator(5L);
        verify(notifications).deleteByUser(5L);
        verify(resetTokens).deleteByUser(5L);
        verify(bookings).detachFromUser(5L);
        verify(users).delete(user);
    }

    @Test
    void refusesWhileABookingIsStillOpen() {
        when(users.findById(5L)).thenReturn(Optional.of(traveller("t@x.test")));
        when(bookings.existsByUserIdAndStatusIn(any(), any())).thenReturn(true);

        assertThatThrownBy(() -> service.deleteUser(5L, "admin@x.test"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("not finished");
        verify(users, never()).delete(any());
        verify(bookings, never()).detachFromUser(any());
    }

    @Test
    void asksAboutPendingAndConfirmedBookingsOnly() {
        when(users.findById(5L)).thenReturn(Optional.of(traveller("t@x.test")));
        when(bookings.existsByUserIdAndStatusIn(any(), any())).thenReturn(true);

        assertThatThrownBy(() -> service.deleteUser(5L, "admin@x.test")).isInstanceOf(BadRequestException.class);

        verify(bookings).existsByUserIdAndStatusIn(5L,
                java.util.EnumSet.of(BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED));
    }

    @Test
    void refusesToDeleteTheCallersOwnAccount() {
        when(users.findById(5L)).thenReturn(Optional.of(traveller("me@x.test")));

        assertThatThrownBy(() -> service.deleteUser(5L, "me@x.test")).isInstanceOf(BadRequestException.class);
        verify(users, never()).delete(any());
    }

    @Test
    void refusesToDeleteAnotherAdministrator() {
        User admin = traveller("boss@x.test");
        admin.setRoles(Set.of(Role.builder().name(RoleType.ROLE_ADMIN).build()));
        when(users.findById(5L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.deleteUser(5L, "me@x.test"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Administrator");
        assertThat(admin.getRoles()).hasSize(1);
        verify(users, never()).delete(any());
    }

    @Test
    void unknownUserIsNotFound() {
        when(users.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteUser(9L, "me@x.test")).isInstanceOf(ResourceNotFoundException.class);
    }
}
