package co.edu.epi.tutornow.admin.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.OffsetDateTime;

@Getter
@Builder
@AllArgsConstructor
public class AdminCatalogItemResponse {

    private Long id;
    private String nombre;
    private boolean activa;
    private OffsetDateTime createdAt;
}
