package com.travelplatform.service;

import com.travelplatform.dto.request.LandingSlideRequest;
import com.travelplatform.dto.response.LandingSlideResponse;
import com.travelplatform.entity.LandingSlide;
import com.travelplatform.exception.ResourceNotFoundException;
import com.travelplatform.repository.LandingSlideRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class LandingSlideService {

    private final LandingSlideRepository repository;

    /** The slides the opening page shows: the active ones, in the admin's order. */
    @Transactional(readOnly = true)
    public List<LandingSlideResponse> listActive() {
        return repository.findByActiveTrueOrderByDisplayOrderAscIdAsc().stream().map(LandingSlideService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<LandingSlideResponse> listAll() {
        return repository.findAllByOrderByDisplayOrderAscIdAsc().stream().map(LandingSlideService::toResponse).toList();
    }

    @Transactional
    public LandingSlideResponse create(LandingSlideRequest request) {
        LandingSlide slide = new LandingSlide();
        apply(slide, request);
        if (request.displayOrder() == null) {
            slide.setDisplayOrder(repository.findAll().stream().mapToInt(LandingSlide::getDisplayOrder).max().orElse(-1) + 1);
        }
        return toResponse(repository.save(slide));
    }

    @Transactional
    public LandingSlideResponse update(Long id, LandingSlideRequest request) {
        LandingSlide slide = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Slide not found with id: " + id));
        apply(slide, request);
        return toResponse(repository.save(slide));
    }

    @Transactional
    public void delete(Long id) {
        if (!repository.existsById(id)) {
            throw new ResourceNotFoundException("Slide not found with id: " + id);
        }
        repository.deleteById(id);
    }

    private static void apply(LandingSlide slide, LandingSlideRequest request) {
        slide.setBadge(blankToNull(request.badge()));
        slide.setTitle(request.title().trim());
        slide.setBody(blankToNull(request.body()));
        slide.setImageUrl(request.imageUrl().trim());
        slide.setImageAlt(blankToNull(request.imageAlt()));
        slide.setCtaLabel(blankToNull(request.ctaLabel()));
        slide.setCtaLink(blankToNull(request.ctaLink()));
        if (request.displayOrder() != null) {
            slide.setDisplayOrder(request.displayOrder());
        }
        slide.setActive(request.active() == null || request.active());
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }

    static LandingSlideResponse toResponse(LandingSlide slide) {
        return new LandingSlideResponse(slide.getId(), slide.getBadge(), slide.getTitle(), slide.getBody(),
                slide.getImageUrl(), slide.getImageAlt(), slide.getCtaLabel(), slide.getCtaLink(),
                slide.getDisplayOrder(), slide.isActive());
    }
}
