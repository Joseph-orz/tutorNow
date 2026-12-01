package co.edu.epi.tutornow.tutorial.service;

import co.edu.epi.tutornow.common.dto.PageResponse;
import co.edu.epi.tutornow.common.exception.ConflictException;
import co.edu.epi.tutornow.common.exception.ForbiddenException;
import co.edu.epi.tutornow.common.exception.ResourceNotFoundException;
import co.edu.epi.tutornow.catalog.model.Materia;
import co.edu.epi.tutornow.catalog.repository.MateriaRepository;
import co.edu.epi.tutornow.tutorial.dto.CreateTutoringRequest;
import co.edu.epi.tutornow.tutorial.dto.ProposalResponse;
import co.edu.epi.tutornow.tutorial.dto.TutoringRequestResponse;
import co.edu.epi.tutornow.tutorial.model.EstadoAsesoria;
import co.edu.epi.tutornow.tutorial.model.EstadoModeracion;
import co.edu.epi.tutornow.tutorial.model.EstadoPropuesta;
import co.edu.epi.tutornow.tutorial.model.EstadoSolicitud;
import co.edu.epi.tutornow.tutorial.model.Modalidad;
import co.edu.epi.tutornow.tutorial.model.Propuesta;
import co.edu.epi.tutornow.tutorial.model.Asesoria;
import co.edu.epi.tutornow.tutorial.model.SolicitudAsesoria;
import co.edu.epi.tutornow.tutorial.model.SolicitudAudienciaTutor;
import co.edu.epi.tutornow.tutorial.model.VistaSolicitudes;
import co.edu.epi.tutornow.tutorial.repository.AsesoriaRepository;
import co.edu.epi.tutornow.tutorial.repository.PropuestaRepository;
import co.edu.epi.tutornow.tutorial.repository.SolicitudAudienciaTutorRepository;
import co.edu.epi.tutornow.tutorial.repository.SolicitudAsesoriaRepository;
import co.edu.epi.tutornow.tutors.model.Tutor;
import co.edu.epi.tutornow.tutors.repository.TutorRepository;
import co.edu.epi.tutornow.users.model.Rol;
import co.edu.epi.tutornow.users.model.Usuario;
import co.edu.epi.tutornow.users.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SolicitudService {

    private static final int MAX_PAGE_SIZE = 50;

    private final SolicitudAsesoriaRepository solicitudRepository;
    private final SolicitudAudienciaTutorRepository audienciaRepository;
    private final PropuestaRepository propuestaRepository;
    private final AsesoriaRepository asesoriaRepository;
    private final UsuarioRepository usuarioRepository;
    private final TutorRepository tutorRepository;
    private final MateriaRepository materiaRepository;
    private final TutorialMapper mapper;

    @Transactional
    public TutoringRequestResponse create(String correo, CreateTutoringRequest request) {
        Usuario usuario = findUsuario(correo);
        if (usuario.getRol() == Rol.ADMIN) {
            throw new ForbiddenException("Los administradores no pueden publicar asesorias");
        }
        if (asesoriaRepository.existsPendienteDeResena(usuario.getId(), EstadoAsesoria.FINALIZADA)) {
            throw new ConflictException(
                    "Debes calificar tus asesorias finalizadas antes de publicar una nueva solicitud");
        }
        Materia materia = materiaRepository.findById(request.getMateriaId())
                .filter(Materia::isActiva)
                .orElseThrow(() -> new ConflictException("La materia no existe o no esta activa"));
        List<Tutor> tutoresAudiencia = resolverTutoresAudiencia(request.getTutorIds());
        String descripcion = request.getDescripcion() == null || request.getDescripcion().isBlank()
                ? null
                : request.getDescripcion().trim();
        SolicitudAsesoria solicitud = SolicitudAsesoria.builder()
                .estudiante(usuario)
                .materia(materia)
                .tema(request.getTema().trim())
                .modalidad(Modalidad.valueOf(request.getModalidad()))
                .disponibilidad(request.getDisponibilidad().trim())
                .descripcion(descripcion)
                .estado(EstadoSolicitud.PUBLICADA)
                .build();
        solicitud = solicitudRepository.save(solicitud);
        for (Tutor tutor : tutoresAudiencia) {
            audienciaRepository.save(SolicitudAudienciaTutor.builder()
                    .solicitud(solicitud)
                    .tutor(tutor)
                    .build());
        }
        return mapper.toSolicitudResponse(usuario, solicitud, 0L, List.of(), null, null);
    }

    private List<Tutor> resolverTutoresAudiencia(List<Long> tutorIds) {
        if (tutorIds == null || tutorIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = tutorIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        List<Tutor> tutores = tutorRepository.findAllById(ids);
        if (tutores.size() != ids.size()) {
            throw new ConflictException("Uno de los tutores seleccionados no existe");
        }
        if (tutores.stream().anyMatch(t -> !t.isActiveTutor())) {
            throw new ConflictException("Uno de los tutores seleccionados no esta disponible");
        }
        return tutores;
    }

    @Transactional(readOnly = true)
    public PageResponse<TutoringRequestResponse> list(
            String correo,
            Long materiaId,
            String modalidad,
            String estado,
            String vista,
            int page,
            int size,
            String q) {
        Usuario usuario = findUsuario(correo);
        Modalidad modalidadFiltro = parseModalidad(modalidad);
        EstadoSolicitud estadoFiltro = parseEstado(estado);
        VistaSolicitudes vistaFiltro = parseVista(vista);
        String textoFiltro = parseTexto(q);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));

        Set<Long> materiasTutor = Set.of();
        boolean esTutor = usuario.getRol() == Rol.TUTOR;
        if (vistaFiltro != null && usuario.getRol() == Rol.ADMIN) {
            throw new ForbiddenException("Los administradores no tienen asesorias propias");
        }
        boolean vistaPersonal = vistaFiltro == VistaSolicitudes.COORDINACION
                || vistaFiltro == VistaSolicitudes.HISTORIAL;
        Page<SolicitudAsesoria> resultado;
        if (esTutor && !vistaPersonal) {
            Tutor tutor = tutorRepository.findByUsuario_CorreoElectronico(correo).orElse(null);
            Long viewerTutorId = tutor == null ? null : tutor.getId();
            if (tutor != null) {
                materiasTutor = tutor.getMaterias().stream().map(Materia::getId).collect(Collectors.toSet());
            }
            resultado = materiasTutor.isEmpty()
                    ? solicitudRepository.findFiltered(null, usuario.getId(), true,
                            EstadoSolicitud.CANCELADA, materiaId, modalidadFiltro, estadoFiltro,
                            textoFiltro, true, viewerTutorId, pageable)
                    : solicitudRepository.findFilteredPrioritized(usuario.getId(), true,
                            EstadoSolicitud.CANCELADA, materiaId, modalidadFiltro, estadoFiltro,
                            textoFiltro, List.copyOf(materiasTutor), true, viewerTutorId, pageable);
        } else if (vistaFiltro == null) {
            resultado = solicitudRepository.findFiltered(usuario.getId(), usuario.getId(), false,
                    EstadoSolicitud.CANCELADA, materiaId, modalidadFiltro, estadoFiltro, textoFiltro, pageable);
        } else {
            resultado = switch (vistaFiltro) {
                case ABIERTAS -> solicitudRepository.findOpenForStudent(usuario.getId(),
                        EstadoSolicitud.CANCELADA, materiaId, modalidadFiltro, estadoFiltro, pageable);
                case COORDINACION -> solicitudRepository.findInCoordinationForStudent(usuario.getId(),
                        EstadoAsesoria.PENDIENTE, materiaId, modalidadFiltro, pageable);
                case HISTORIAL -> solicitudRepository.findHistoryForStudent(usuario.getId(),
                        EstadoSolicitud.CANCELADA,
                        List.of(EstadoAsesoria.FINALIZADA, EstadoAsesoria.EVALUADA, EstadoAsesoria.CANCELADA),
                        materiaId, modalidadFiltro, pageable);
            };
        }
        final Set<Long> materiasTutorFinal = materiasTutor;

        List<Long> ids = resultado.getContent().stream().map(SolicitudAsesoria::getId).toList();
        Map<Long, Long> conteos = ids.isEmpty()
                ? Map.of()
                : propuestaRepository.countGroupedBySolicitudId(ids).stream()
                        .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
        Map<Long, Asesoria> asesorias = ids.isEmpty()
                ? Map.of()
                : asesoriaRepository.findBySolicitudIdIn(ids).stream()
                        .collect(Collectors.toMap(a -> a.getSolicitud().getId(), Function.identity()));

        List<TutoringRequestResponse> data = resultado.getContent().stream()
                .map(s -> {
                    Asesoria asesoria = asesorias.get(s.getId());
                    boolean asesoriaDelViewer = asesoria != null
                            && asesoria.getEstudiante().getId().equals(usuario.getId());
                    return mapper.toSolicitudResponse(
                            usuario,
                            s,
                            conteos.getOrDefault(s.getId(), 0L),
                            List.of(),
                            esTutor ? materiasTutorFinal.contains(s.getMateria().getId()) : null,
                            asesoriaDelViewer ? mapper.toAsesoriaResponse(asesoria, usuario) : null);
                })
                .toList();

        return PageResponse.<TutoringRequestResponse>builder()
                .data(data)
                .pagination(PageResponse.PaginationInfo.builder()
                        .page(resultado.getNumber())
                        .size(resultado.getSize())
                        .totalElements(resultado.getTotalElements())
                        .totalPages(resultado.getTotalPages())
                        .build())
                .build();
    }

    @Transactional(readOnly = true)
    public PageResponse<TutoringRequestResponse> listAcceptedForTutor(
            String correo,
            String estado,
            Long materiaId,
            int page,
            int size) {
        Usuario usuario = findUsuario(correo);
        if (usuario.getRol() != Rol.TUTOR) {
            throw new ForbiddenException("Solo los tutores tienen asesorias aceptadas");
        }
        EstadoAsesoria estadoFiltro = parseEstadoAsesoria(estado);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        Page<Asesoria> resultado = asesoriaRepository.findByTutorCorreo(
                correo, EstadoAsesoria.CANCELADA, estadoFiltro, materiaId, pageable);

        List<Long> ids = resultado.getContent().stream().map(a -> a.getSolicitud().getId()).toList();
        Map<Long, Long> conteos = ids.isEmpty()
                ? Map.of()
                : propuestaRepository.countGroupedBySolicitudId(ids).stream()
                        .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));

        List<TutoringRequestResponse> data = resultado.getContent().stream()
                .map(a -> mapper.toSolicitudResponse(
                        usuario,
                        a.getSolicitud(),
                        conteos.getOrDefault(a.getSolicitud().getId(), 0L),
                        List.of(),
                        null,
                        mapper.toAsesoriaResponse(a, usuario)))
                .toList();

        return PageResponse.<TutoringRequestResponse>builder()
                .data(data)
                .pagination(PageResponse.PaginationInfo.builder()
                        .page(resultado.getNumber())
                        .size(resultado.getSize())
                        .totalElements(resultado.getTotalElements())
                        .totalPages(resultado.getTotalPages())
                        .build())
                .build();
    }

    @Transactional(readOnly = true)
    public TutoringRequestResponse getById(String correo, Long id) {
        Usuario usuario = findUsuario(correo);
        SolicitudAsesoria solicitud = findSolicitud(id);
        checkAccess(usuario, solicitud);
        List<ProposalResponse> propuestas = loadPropuestas(usuario, solicitud);
        Asesoria asesoria = puedeVerAsesoria(usuario, solicitud, propuestas)
                ? asesoriaRepository.findBySolicitudId(solicitud.getId()).orElse(null)
                : null;
        return mapper.toSolicitudResponse(usuario, solicitud, propuestas.size(), propuestas,
                profileMatch(usuario, solicitud),
                asesoria == null ? null : mapper.toAsesoriaResponse(asesoria, usuario));
    }

    @Transactional(readOnly = true)
    public List<ProposalResponse> listProposals(String correo, Long solicitudId) {
        Usuario usuario = findUsuario(correo);
        SolicitudAsesoria solicitud = findSolicitud(solicitudId);
        checkAccess(usuario, solicitud);
        return loadPropuestas(usuario, solicitud);
    }

    @Transactional
    public TutoringRequestResponse cancel(String correo, Long id) {
        Usuario usuario = findUsuario(correo);
        SolicitudAsesoria solicitud = findSolicitud(id);
        Asesoria asesoria = asesoriaRepository.findBySolicitudId(solicitud.getId()).orElse(null);
        boolean owner = solicitud.getEstudiante().getId().equals(usuario.getId());
        boolean tutorAsignado = asesoria != null
                && asesoria.getTutor().getUsuario().getId().equals(usuario.getId());
        if (!owner && !tutorAsignado) {
            throw new ForbiddenException("Solo el estudiante o el tutor de la asesoria pueden cancelarla");
        }
        if (solicitud.getEstado() == EstadoSolicitud.CANCELADA) {
            throw new ConflictException("La asesoria ya fue cancelada");
        }
        if (asesoria != null && asesoria.getEstado() != EstadoAsesoria.PENDIENTE) {
            throw new ConflictException("La asesoria ya fue finalizada y no se puede cancelar");
        }
        if (solicitud.getEstado() == EstadoSolicitud.CONFIRMADA && asesoria == null) {
            throw new ConflictException("La asesoria ya fue confirmada y no se puede cancelar");
        }
        if (asesoria != null) {
            asesoria.setEstado(EstadoAsesoria.CANCELADA);
            asesoriaRepository.save(asesoria);
        }
        solicitud.setEstado(EstadoSolicitud.CANCELADA);
        solicitudRepository.save(solicitud);
        List<Propuesta> pendientes = propuestaRepository.findBySolicitudIdAndEstadoOrderByCreatedAtAsc(
                solicitud.getId(), EstadoPropuesta.PENDIENTE);
        pendientes.forEach(p -> p.setEstado(EstadoPropuesta.RECHAZADA));
        propuestaRepository.saveAll(pendientes);

        List<ProposalResponse> propuestas = loadPropuestas(usuario, solicitud);
        return mapper.toSolicitudResponse(usuario, solicitud, propuestas.size(), propuestas, null,
                asesoria == null ? null : mapper.toAsesoriaResponse(asesoria, usuario));
    }

    private List<ProposalResponse> loadPropuestas(Usuario viewer, SolicitudAsesoria solicitud) {
        List<Propuesta> propuestas = propuestaRepository
                .findBySolicitudIdOrderByCreatedAtAsc(solicitud.getId());
        boolean owner = solicitud.getEstudiante().getId().equals(viewer.getId());
        if (owner || viewer.getRol() != Rol.TUTOR) {
            return propuestas.stream()
                    .map(p -> mapper.toProposalResponse(p, false))
                    .toList();
        }
        Long tutorIdViewer = tutorRepository.findByUsuario_CorreoElectronico(viewer.getCorreoElectronico())
                .map(Tutor::getId)
                .orElse(null);
        if (tutorIdViewer == null) {
            return List.of();
        }
        Long tutorAceptadoId = propuestas.stream()
                .filter(p -> p.getEstado() == EstadoPropuesta.ACEPTADA)
                .map(p -> p.getTutor().getId())
                .findFirst()
                .orElse(null);
        boolean veTodas = tutorIdViewer.equals(tutorAceptadoId);
        return propuestas.stream()
                .filter(p -> veTodas || p.getTutor().getId().equals(tutorIdViewer))
                .map(p -> mapper.toProposalResponse(p, p.getTutor().getId().equals(tutorIdViewer)))
                .toList();
    }

    private boolean puedeVerAsesoria(Usuario viewer, SolicitudAsesoria solicitud, List<ProposalResponse> propuestas) {
        boolean owner = solicitud.getEstudiante().getId().equals(viewer.getId());
        boolean tutorAceptado = viewer.getRol() == Rol.TUTOR
                && propuestas.stream().anyMatch(p -> p.isMine() && "ACEPTADA".equals(p.getEstado()));
        return owner || tutorAceptado;
    }

    private Boolean profileMatch(Usuario viewer, SolicitudAsesoria solicitud) {
        if (viewer.getRol() != Rol.TUTOR) {
            return null;
        }
        return tutorRepository.findByUsuario_CorreoElectronico(viewer.getCorreoElectronico())
                .map(t -> t.getMaterias().stream().anyMatch(m -> m.getId().equals(solicitud.getMateria().getId())))
                .orElse(false);
    }

    private void checkAccess(Usuario usuario, SolicitudAsesoria solicitud) {
        boolean owner = solicitud.getEstudiante().getId().equals(usuario.getId());
        if (owner) {
            return;
        }
        if (usuario.getRol() != Rol.TUTOR) {
            throw new ForbiddenException("No tienes acceso a esta asesoria");
        }
        Asesoria asesoria = asesoriaRepository.findBySolicitudId(solicitud.getId()).orElse(null);
        if (asesoria == null) {
            Long tutorIdViewer = tutorRepository
                    .findByUsuario_CorreoElectronico(usuario.getCorreoElectronico())
                    .map(Tutor::getId)
                    .orElse(null);
            boolean conAudiencia = audienciaRepository.existsBySolicitudId(solicitud.getId());
            boolean dentroDeAudiencia = tutorIdViewer != null
                    && audienciaRepository.existsBySolicitudIdAndTutorId(solicitud.getId(), tutorIdViewer);
            if (conAudiencia && !dentroDeAudiencia) {
                throw new ForbiddenException("No tienes acceso a esta asesoria");
            }
            return;
        }
        boolean tutorAsignado = asesoria.getTutor().getUsuario().getId().equals(usuario.getId());
        if (!tutorAsignado) {
            throw new ForbiddenException("No tienes acceso a esta asesoria");
        }
    }

    private Usuario findUsuario(String correo) {
        return usuarioRepository.findByCorreoElectronico(correo)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
    }

    private SolicitudAsesoria findSolicitud(Long id) {
        return solicitudRepository.findById(id)
                .filter(s -> s.getEstadoModeracion() != EstadoModeracion.RETIRADA)
                .orElseThrow(() -> new ResourceNotFoundException("Asesoria no encontrada"));
    }

    private Modalidad parseModalidad(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return Modalidad.valueOf(valor.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Modalidad no valida: " + valor);
        }
    }

    private EstadoSolicitud parseEstado(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return EstadoSolicitud.valueOf(valor.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Estado no valido: " + valor);
        }
    }

    private EstadoAsesoria parseEstadoAsesoria(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return EstadoAsesoria.valueOf(valor.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Estado de asesoria no valido: " + valor);
        }
    }

    private String parseTexto(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return "%" + valor.trim().toLowerCase() + "%";
    }

    private VistaSolicitudes parseVista(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return VistaSolicitudes.valueOf(valor.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Vista no valida: " + valor);
        }
    }
}
