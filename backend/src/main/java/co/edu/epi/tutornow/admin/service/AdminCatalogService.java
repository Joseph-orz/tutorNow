package co.edu.epi.tutornow.admin.service;

import co.edu.epi.tutornow.admin.dto.AdminCatalogItemResponse;
import co.edu.epi.tutornow.admin.dto.CatalogItemRequest;
import co.edu.epi.tutornow.catalog.model.Carrera;
import co.edu.epi.tutornow.catalog.model.Materia;
import co.edu.epi.tutornow.catalog.repository.CarreraRepository;
import co.edu.epi.tutornow.catalog.repository.MateriaRepository;
import co.edu.epi.tutornow.common.dto.PageResponse;
import co.edu.epi.tutornow.common.exception.ConflictException;
import co.edu.epi.tutornow.common.exception.ResourceNotFoundException;
import co.edu.epi.tutornow.tutorial.repository.SolicitudAsesoriaRepository;
import co.edu.epi.tutornow.tutors.repository.TutorRepository;
import co.edu.epi.tutornow.users.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * CRUD de los catalogos {@code materias} y {@code carreras} desde el panel de administracion.
 *
 * <p>Los catalogos no tienen relacion entre si. El borrado es fisico solo cuando el registro
 * no esta referenciado por ningun dato de negocio; en caso contrario se rechaza con 409 y se
 * sugiere desactivarlo, porque las filas referenciadas deben seguir existiendo para no romper
 * el historial de tutores, usuarios y solicitudes.
 */
@Service
@RequiredArgsConstructor
public class AdminCatalogService {

    private static final int MAX_PAGE_SIZE = 50;

    private static final String MATERIA_EN_USO =
            "No se puede eliminar: la materia tiene tutores o solicitudes asociadas. Desactivala en su lugar.";
    private static final String CARRERA_EN_USO =
            "No se puede eliminar: la carrera tiene usuarios asociados. Desactivala en su lugar.";

    private final MateriaRepository materiaRepository;
    private final CarreraRepository carreraRepository;
    private final TutorRepository tutorRepository;
    private final SolicitudAsesoriaRepository solicitudRepository;
    private final UsuarioRepository usuarioRepository;

    // ======================= Materias =======================

    @Transactional(readOnly = true)
    public PageResponse<AdminCatalogItemResponse> listMaterias(String q, int page, int size) {
        Page<Materia> resultado = materiaRepository.findAdminFiltered(texto(q), pageable(page, size));
        return page(resultado.getContent().stream().map(AdminCatalogService::toResponse).toList(), resultado);
    }

    @Transactional
    public AdminCatalogItemResponse createMateria(CatalogItemRequest request) {
        String nombre = nombreNormalizado(request);
        if (materiaRepository.existsByNombreIgnoreCase(nombre)) {
            throw new ConflictException("Ya existe una materia con ese nombre");
        }
        Materia materia = Materia.builder()
                .nombre(nombre)
                .activa(request.getActiva() == null || request.getActiva())
                .createdAt(OffsetDateTime.now())
                .build();
        return toResponse(materiaRepository.save(materia));
    }

    @Transactional
    public AdminCatalogItemResponse updateMateria(Long id, CatalogItemRequest request) {
        Materia materia = materiaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Materia no encontrada"));
        String nombre = nombreNormalizado(request);
        if (materiaRepository.existsByNombreIgnoreCaseAndIdNot(nombre, id)) {
            throw new ConflictException("Ya existe una materia con ese nombre");
        }
        materia.setNombre(nombre);
        if (request.getActiva() != null) {
            materia.setActiva(request.getActiva());
        }
        return toResponse(materiaRepository.save(materia));
    }

    @Transactional
    public void deleteMateria(Long id) {
        Materia materia = materiaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Materia no encontrada"));
        if (tutorRepository.countByMaterias_Id(id) > 0 || solicitudRepository.countByMateria_Id(id) > 0) {
            throw new ConflictException(MATERIA_EN_USO);
        }
        materiaRepository.delete(materia);
    }

    // ======================= Carreras =======================

    @Transactional(readOnly = true)
    public PageResponse<AdminCatalogItemResponse> listCarreras(String q, int page, int size) {
        Page<Carrera> resultado = carreraRepository.findAdminFiltered(texto(q), pageable(page, size));
        return page(resultado.getContent().stream().map(AdminCatalogService::toResponse).toList(), resultado);
    }

    @Transactional
    public AdminCatalogItemResponse createCarrera(CatalogItemRequest request) {
        String nombre = nombreNormalizado(request);
        if (carreraRepository.existsByNombreIgnoreCase(nombre)) {
            throw new ConflictException("Ya existe una carrera con ese nombre");
        }
        Carrera carrera = Carrera.builder()
                .nombre(nombre)
                .activa(request.getActiva() == null || request.getActiva())
                .createdAt(OffsetDateTime.now())
                .build();
        return toResponse(carreraRepository.save(carrera));
    }

    @Transactional
    public AdminCatalogItemResponse updateCarrera(Long id, CatalogItemRequest request) {
        Carrera carrera = carreraRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Carrera no encontrada"));
        String nombre = nombreNormalizado(request);
        if (carreraRepository.existsByNombreIgnoreCaseAndIdNot(nombre, id)) {
            throw new ConflictException("Ya existe una carrera con ese nombre");
        }
        carrera.setNombre(nombre);
        if (request.getActiva() != null) {
            carrera.setActiva(request.getActiva());
        }
        return toResponse(carreraRepository.save(carrera));
    }

    @Transactional
    public void deleteCarrera(Long id) {
        Carrera carrera = carreraRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Carrera no encontrada"));
        if (usuarioRepository.countByCarrera_Id(id) > 0) {
            throw new ConflictException(CARRERA_EN_USO);
        }
        carreraRepository.delete(carrera);
    }

    // ======================= Helpers =======================

    private static AdminCatalogItemResponse toResponse(Materia materia) {
        return AdminCatalogItemResponse.builder()
                .id(materia.getId())
                .nombre(materia.getNombre())
                .activa(materia.isActiva())
                .createdAt(materia.getCreatedAt())
                .build();
    }

    private static AdminCatalogItemResponse toResponse(Carrera carrera) {
        return AdminCatalogItemResponse.builder()
                .id(carrera.getId())
                .nombre(carrera.getNombre())
                .activa(carrera.isActiva())
                .createdAt(carrera.getCreatedAt())
                .build();
    }

    private static PageResponse<AdminCatalogItemResponse> page(
            List<AdminCatalogItemResponse> data, Page<?> resultado) {
        return PageResponse.<AdminCatalogItemResponse>builder()
                .data(data)
                .pagination(PageResponse.PaginationInfo.builder()
                        .page(resultado.getNumber())
                        .size(resultado.getSize())
                        .totalElements(resultado.getTotalElements())
                        .totalPages(resultado.getTotalPages())
                        .build())
                .build();
    }

    private static PageRequest pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
    }

    private static String texto(String q) {
        return q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase() + "%";
    }

    private static String nombreNormalizado(CatalogItemRequest request) {
        return request.getNombre().trim().replaceAll("\\s+", " ");
    }
}
