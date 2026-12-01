package co.edu.epi.tutornow.admin.controller;

import co.edu.epi.tutornow.admin.dto.AdminCatalogItemResponse;
import co.edu.epi.tutornow.admin.dto.CatalogItemRequest;
import co.edu.epi.tutornow.admin.service.AdminCatalogService;
import co.edu.epi.tutornow.common.dto.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/catalogs")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminCatalogController {

    private final AdminCatalogService adminCatalogService;

    @GetMapping("/materias")
    public ResponseEntity<PageResponse<AdminCatalogItemResponse>> listMaterias(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(adminCatalogService.listMaterias(q, page, size));
    }

    @PostMapping("/materias")
    public ResponseEntity<AdminCatalogItemResponse> createMateria(
            @Valid @RequestBody CatalogItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminCatalogService.createMateria(request));
    }

    @PutMapping("/materias/{id}")
    public ResponseEntity<AdminCatalogItemResponse> updateMateria(
            @PathVariable Long id,
            @Valid @RequestBody CatalogItemRequest request) {
        return ResponseEntity.ok(adminCatalogService.updateMateria(id, request));
    }

    @DeleteMapping("/materias/{id}")
    public ResponseEntity<Void> deleteMateria(@PathVariable Long id) {
        adminCatalogService.deleteMateria(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/carreras")
    public ResponseEntity<PageResponse<AdminCatalogItemResponse>> listCarreras(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(adminCatalogService.listCarreras(q, page, size));
    }

    @PostMapping("/carreras")
    public ResponseEntity<AdminCatalogItemResponse> createCarrera(
            @Valid @RequestBody CatalogItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminCatalogService.createCarrera(request));
    }

    @PutMapping("/carreras/{id}")
    public ResponseEntity<AdminCatalogItemResponse> updateCarrera(
            @PathVariable Long id,
            @Valid @RequestBody CatalogItemRequest request) {
        return ResponseEntity.ok(adminCatalogService.updateCarrera(id, request));
    }

    @DeleteMapping("/carreras/{id}")
    public ResponseEntity<Void> deleteCarrera(@PathVariable Long id) {
        adminCatalogService.deleteCarrera(id);
        return ResponseEntity.noContent().build();
    }
}
