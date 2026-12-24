package com.travelplatform.service;

import java.util.stream.Collectors;
import java.util.Objects;
import com.travelplatform.entity.User;
import com.travelplatform.entity.Booking;
import com.travelplatform.dto.request.ActivityRequest;
import com.travelplatform.dto.response.ActivityResponse;
import com.travelplatform.dto.response.AdminPage;
import com.travelplatform.dto.response.AdminReports;
import com.travelplatform.dto.response.AdminBookingResponse;
import com.travelplatform.entity.Activity;
import com.travelplatform.repository.ActivityRepository;
import com.travelplatform.repository.AdminReportRepository;
import com.travelplatform.mapper.ActivityMapper;
import com.travelplatform.dto.response.UserResponse;
import com.travelplatform.exception.BadRequestException;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.mapper.UserMapper;
import com.travelplatform.repository.BookingRepository;
import com.travelplatform.entity.BookingStatus;
import com.travelplatform.entity.RoleType;
import com.travelplatform.repository.EmailNotificationRepository;
import com.travelplatform.repository.PasswordResetTokenRepository;
import com.travelplatform.repository.ReviewRepository;
import com.travelplatform.repository.TripRepository;
import com.travelplatform.repository.UserRepository;
import java.util.EnumSet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminService {
    private final ActivityRepository activities;
    private final ActivityMapper activityMapper;
    private final AdminReportRepository reports;
    private final UserRepository users;
    private final UserMapper userMapper;
    private final BookingRepository bookings;
    private final ReviewRepository reviews;
    private final TripRepository trips;
    private final EmailNotificationRepository notifications;
    private final PasswordResetTokenRepository resetTokens;

    public AdminPage<ActivityResponse> activities(int page) {
        return AdminPage.from(activities.findAll(AdminPage.request(page)).map(activityMapper::toResponse));
    }

    @Transactional
    public ActivityResponse create(ActivityRequest request) {
        var activity = new Activity();
        activityMapper.apply(request, activity);
        return activityMapper.toResponse(activities.saveAndFlush(activity));
    }

    @Transactional
    public ActivityResponse edit(long id, ActivityRequest request) {
        var activity = activity(id);
        activityMapper.apply(request, activity);
        return activityMapper.toResponse(activities.saveAndFlush(activity));
    }

    @Transactional
    public void deactivate(long id) {
        activity(id).setActive(false);
    }

    private Activity activity(long id) {
        return activities.findById(id).orElseThrow(() -> new ResourceNotFoundException("Activity not found"));
    }

    public AdminPage<UserResponse> users(int page, String search) {
        var term = search == null ? "" : search.trim();
        var found = term.isEmpty()
                ? users.findAll(AdminPage.request(page))
                : users.search(term, AdminPage.request(page));
        return AdminPage.from(found.map(userMapper::toResponse));
    }

    /**
     * Deletes an account for good. Its trips, reviews, emails and reset links go with it. Finished bookings stay for
     * the records without the link to the person. An account with a booking that is still open cannot be deleted.
     */
    @Transactional
    public void deleteUser(long id, String callerEmail) {
        var user = users.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getEmail().equals(callerEmail)) {
            throw new BadRequestException("You cannot delete your own administrator account");
        }
        if (user.getRoles().stream().anyMatch(role -> role.getName() == RoleType.ROLE_ADMIN)) {
            throw new BadRequestException("Administrator accounts cannot be deleted here");
        }
        if (bookings.existsByUserIdAndStatusIn(id, EnumSet.of(BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED))) {
            throw new BadRequestException(
                    "This user has a booking that is not finished. Cancel it first, or deactivate the account instead");
        }
        trips.deleteAll(trips.findAllByUser_Id(id));
        reviews.deleteByAuthor(id);
        reviews.clearModerator(id);
        notifications.deleteByUser(id);
        resetTokens.deleteByUser(id);
        bookings.detachFromUser(id);
        users.delete(users.findById(id).orElseThrow());
        users.flush();
    }

    @Transactional
    public UserResponse setActive(long id, boolean active, String callerEmail) {
        var user = users.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!active && user.getEmail().equals(callerEmail)) {
            throw new BadRequestException("You cannot deactivate your own administrator account");
        }
        user.setActive(active);
        return userMapper.toResponse(users.saveAndFlush(user));
    }

    public AdminPage<AdminBookingResponse> bookings(int page, String search, String email) {
        var term = search == null ? "" : search.trim();
        var address = email == null ? "" : email.trim();
        var request = AdminPage.request(page);
        var found = !address.isEmpty()
                ? bookings.findByOwnerEmail(address, term, request)
                : term.isEmpty()
                        ? bookings.findAll(request)
                        : bookings.findByBookingNumberContainingIgnoreCase(term, request);
        // the owners of this page in one query
        var emails = users.findAllById(found.stream().map(Booking::getUserId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, User::getEmail));
        return AdminPage.from(found.map(booking -> new AdminBookingResponse(booking,
                booking.getUserId() == null ? null : emails.get(booking.getUserId()))));
    }

    public AdminReports.Statistics statistics() {
        return reports.statistics();
    }

    public AdminReports.Reviews reviews(int page) {
        return reports.reviews(page);
    }

    public AdminReports.Refunds refunds(int page, boolean retryAvailable) {
        return reports.refunds(page, retryAvailable);
    }
}
