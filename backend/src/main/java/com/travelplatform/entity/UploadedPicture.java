package com.travelplatform.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** A picture an admin or a traveller uploaded, served under /uploads/{name}. */
@Entity
@Table(name = "uploaded_pictures")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class UploadedPicture {

    /** A random name with the extension of its kind, such as 6f2c….jpg. */
    @Id
    @Column(name = "name", length = 60)
    private String name;

    @Column(name = "content_type", nullable = false, length = 30)
    private String contentType;

    @Column(name = "data", nullable = false, columnDefinition = "BYTEA")
    private byte[] data;

    @Column(name = "size_bytes", nullable = false)
    private int sizeBytes;

    /** Who uploaded it; empty once that account is deleted. */
    @Column(name = "owner_id")
    private Long ownerId;

    @Column(name = "created_at", nullable = false, columnDefinition = "TIMESTAMP WITH TIME ZONE")
    private Instant createdAt;
}
