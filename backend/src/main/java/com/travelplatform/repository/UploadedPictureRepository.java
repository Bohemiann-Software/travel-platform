package com.travelplatform.repository;

import com.travelplatform.entity.UploadedPicture;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UploadedPictureRepository extends JpaRepository<UploadedPicture, String> {

    long countByOwnerId(Long ownerId);

    @Query("select coalesce(sum(p.sizeBytes), 0) from UploadedPicture p")
    long totalBytes();
}
