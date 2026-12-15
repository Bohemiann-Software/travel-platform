package com.travelplatform.service;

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
import com.travelplatform.repository.UserRepository;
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

    public AdminPage<UserResponse> users(int page) {
        return AdminPage.from(users.findAll(AdminPage.request(page)).map(userMapper::toResponse));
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

    public AdminPage<AdminBookingResponse> bookings(int page) {
        return AdminPage.from(bookings.findAll(AdminPage.request(page)).map(AdminBookingResponse::new));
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
