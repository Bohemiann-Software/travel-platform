package com.travelplatform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class HotelCatalogSelectionRequest {

    @NotBlank
    @Size(max = 30)
    private String source;

    @NotBlank
    @Size(max = 100)
    private String externalId;

    @NotNull
    @Valid
    private HotelSearchRequest search;
}
