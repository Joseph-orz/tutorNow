package co.edu.epi.tutornow.admin;

import co.edu.epi.tutornow.auth.service.JwtService;
import co.edu.epi.tutornow.catalog.model.Carrera;
import co.edu.epi.tutornow.catalog.model.Materia;
import co.edu.epi.tutornow.catalog.repository.CarreraRepository;
import co.edu.epi.tutornow.catalog.repository.MateriaRepository;
import co.edu.epi.tutornow.tutors.model.Tutor;
import co.edu.epi.tutornow.tutors.repository.TutorRepository;
import co.edu.epi.tutornow.users.model.Rol;
import co.edu.epi.tutornow.users.model.Usuario;
import co.edu.epi.tutornow.users.repository.UsuarioRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Cubre S1-S3 del feature admin-catalogos-y-tutores-activos: CRUD de materias y carreras
 * desde el panel de administracion, con borrado fisico solo cuando el registro no esta
 * referenciado.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("CRUD admin de materias y carreras")
class AdminCatalogIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper om;
    @Autowired JwtService jwtService;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired TutorRepository tutorRepository;
    @Autowired MateriaRepository materiaRepository;
    @Autowired CarreraRepository carreraRepository;

    private String token(Usuario u) {
        return jwtService.generateAccessToken(u.getCorreoElectronico());
    }

    private JsonNode json(MvcResult r) throws Exception {
        return om.readTree(r.getResponse().getContentAsString());
    }

    private Usuario crearUsuario(String correo, Rol rol) {
        return usuarioRepository.save(Usuario.builder()
                .correoElectronico(correo).contrasena("hash").nombreCompleto("Nombre " + correo)
                .rol(rol).verificado(true).activo(true).build());
    }

    private Usuario admin() {
        return crearUsuario("admin.cat@elpoli.edu.co", Rol.ADMIN);
    }

    private String cuerpo(String nombre, Boolean activa) throws Exception {
        Map<String, Object> body = activa == null
                ? Map.of("nombre", nombre)
                : Map.of("nombre", nombre, "activa", activa);
        return om.writeValueAsString(body);
    }

    // ======================= Autorizacion =======================

    @Test
    @DisplayName("S3.1 los endpoints de catalogo admin responden 401 sin token y 403 para ESTUDIANTE/TUTOR")
    void endpointsRequierenAdmin() throws Exception {
        Usuario estudiante = crearUsuario("est.cat@elpoli.edu.co", Rol.ESTUDIANTE);
        Usuario tutor = crearUsuario("tut.cat@elpoli.edu.co", Rol.TUTOR);
        String recursoMaterias = "/api/v1/admin/catalogs/materias";
        String recursoCarreras = "/api/v1/admin/catalogs/carreras";

        MvcResult anonimo = mockMvc.perform(get(recursoMaterias)).andReturn();
        assertThat(anonimo.getResponse().getStatus()).isEqualTo(401);

        for (Usuario u : new Usuario[]{estudiante, tutor}) {
            String bearer = "Bearer " + token(u);
            assertThat(mockMvc.perform(get(recursoMaterias).header("Authorization", bearer)).andReturn()
                    .getResponse().getStatus()).isEqualTo(403);
            assertThat(mockMvc.perform(post(recursoMaterias).header("Authorization", bearer)
                            .contentType(MediaType.APPLICATION_JSON).content(cuerpo("X", null))).andReturn()
                    .getResponse().getStatus()).isEqualTo(403);
            assertThat(mockMvc.perform(get(recursoCarreras).header("Authorization", bearer)).andReturn()
                    .getResponse().getStatus()).isEqualTo(403);
            assertThat(mockMvc.perform(delete(recursoCarreras + "/1").header("Authorization", bearer)).andReturn()
                    .getResponse().getStatus()).isEqualTo(403);
        }
    }

    // ======================= Materias =======================

    @Test
    @DisplayName("S1.2/S1.3 lista todas las materias (incluidas inactivas) y crea con activa=true por defecto")
    void crudBasicoDeMaterias() throws Exception {
        String bearer = "Bearer " + token(admin());
        Materia activa = materiaRepository.save(Materia.builder()
                .nombre("CAT Materia Activa").activa(true).createdAt(OffsetDateTime.now()).build());
        Materia inactiva = materiaRepository.save(Materia.builder()
                .nombre("CAT Materia Inactiva").activa(false).createdAt(OffsetDateTime.now()).build());

        MvcResult creada = mockMvc.perform(post("/api/v1/admin/catalogs/materias")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("  CAT Materia Nueva  ", null)))
                .andReturn();
        assertThat(creada.getResponse().getStatus()).isEqualTo(201);
        JsonNode creadaJson = json(creada);
        assertThat(creadaJson.path("nombre").asText()).isEqualTo("CAT Materia Nueva");
        assertThat(creadaJson.path("activa").asBoolean()).isTrue();
        long nuevaId = creadaJson.path("id").asLong();

        MvcResult lista = mockMvc.perform(get("/api/v1/admin/catalogs/materias").param("q", "CAT Materia")
                        .param("size", "50")
                        .header("Authorization", bearer))
                .andReturn();
        assertThat(lista.getResponse().getStatus()).isEqualTo(200);
        JsonNode data = json(lista).path("data");
        Set<Long> ids = new LinkedHashSet<>();
        Set<Boolean> activas = new LinkedHashSet<>();
        data.forEach(n -> {
            ids.add(n.path("id").asLong());
            activas.add(n.path("activa").asBoolean());
        });
        assertThat(ids).contains(activa.getId(), inactiva.getId(), nuevaId);
        assertThat(activas).as("el listado admin debe incluir inactivas").contains(true, false);
    }

    @Test
    @DisplayName("S1.4 edita nombre y estado de una materia")
    void actualizaMateria() throws Exception {
        String bearer = "Bearer " + token(admin());
        Materia materia = materiaRepository.save(Materia.builder()
                .nombre("CAT Materia Editable").activa(true).createdAt(OffsetDateTime.now()).build());

        MvcResult actualizada = mockMvc.perform(put("/api/v1/admin/catalogs/materias/" + materia.getId())
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("CAT Materia Renombrada", false)))
                .andReturn();

        assertThat(actualizada.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(actualizada);
        assertThat(body.path("nombre").asText()).isEqualTo("CAT Materia Renombrada");
        assertThat(body.path("activa").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("S1.5 elimina fisicamente una materia sin referencias")
    void eliminaMateriaSinReferencias() throws Exception {
        String bearer = "Bearer " + token(admin());
        Materia materia = materiaRepository.save(Materia.builder()
                .nombre("CAT Materia Borrable").activa(true).createdAt(OffsetDateTime.now()).build());

        MvcResult borrada = mockMvc.perform(delete("/api/v1/admin/catalogs/materias/" + materia.getId())
                        .header("Authorization", bearer))
                .andReturn();

        assertThat(borrada.getResponse().getStatus()).isEqualTo(204);
        assertThat(materiaRepository.findById(materia.getId())).isEmpty();
    }

    @Test
    @DisplayName("S1.5 no elimina una materia referenciada por un tutor y responde 409")
    void noEliminaMateriaReferenciadaPorTutor() throws Exception {
        String bearer = "Bearer " + token(admin());
        Materia materia = materiaRepository.save(Materia.builder()
                .nombre("CAT Materia ConTutor").activa(true).createdAt(OffsetDateTime.now()).build());
        Usuario tutor = crearUsuario("tut.kat@elpoli.edu.co", Rol.TUTOR);
        Set<Materia> materias = new LinkedHashSet<>();
        materias.add(materia);
        tutorRepository.save(Tutor.builder().usuario(tutor).biografia("Biografia de prueba").materias(materias).build());

        MvcResult rechazada = mockMvc.perform(delete("/api/v1/admin/catalogs/materias/" + materia.getId())
                        .header("Authorization", bearer))
                .andReturn();

        assertThat(rechazada.getResponse().getStatus()).isEqualTo(409);
        assertThat(json(rechazada).path("message").asText()).isEqualTo(
                "No se puede eliminar: la materia tiene tutores o solicitudes asociadas. Desactivala en su lugar.");
        assertThat(materiaRepository.findById(materia.getId())).isPresent();
    }

    @Test
    @DisplayName("S1.3/S1.4 rechaza nombres duplicados y vacios")
    void rechazaNombresInvalidosDeMateria() throws Exception {
        String bearer = "Bearer " + token(admin());
        materiaRepository.save(Materia.builder()
                .nombre("CAT Materia Unica").activa(true).createdAt(OffsetDateTime.now()).build());

        MvcResult duplicada = mockMvc.perform(post("/api/v1/admin/catalogs/materias")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("cat materia unica", null)))
                .andReturn();
        assertThat(duplicada.getResponse().getStatus()).isEqualTo(409);

        MvcResult vacia = mockMvc.perform(post("/api/v1/admin/catalogs/materias")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("   ", null)))
                .andReturn();
        assertThat(vacia.getResponse().getStatus()).isEqualTo(400);
    }

    // ======================= Carreras =======================

    @Test
    @DisplayName("S2.2/S2.3/S2.4 CRUD basico de carreras")
    void crudBasicoDeCarreras() throws Exception {
        String bearer = "Bearer " + token(admin());

        MvcResult creada = mockMvc.perform(post("/api/v1/admin/catalogs/carreras")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("CAT Carrera Nueva", null)))
                .andReturn();
        assertThat(creada.getResponse().getStatus()).isEqualTo(201);
        long id = json(creada).path("id").asLong();
        assertThat(json(creada).path("activa").asBoolean()).isTrue();

        MvcResult lista = mockMvc.perform(get("/api/v1/admin/catalogs/carreras").param("q", "CAT Carrera")
                        .header("Authorization", bearer))
                .andReturn();
        assertThat(lista.getResponse().getStatus()).isEqualTo(200);
        assertThat(lista.getResponse().getContentAsString()).contains("CAT Carrera Nueva");

        MvcResult actualizada = mockMvc.perform(put("/api/v1/admin/catalogs/carreras/" + id)
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("CAT Carrera Renombrada", false)))
                .andReturn();
        assertThat(actualizada.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(actualizada).path("nombre").asText()).isEqualTo("CAT Carrera Renombrada");
        assertThat(json(actualizada).path("activa").asBoolean()).isFalse();

        MvcResult borrada = mockMvc.perform(delete("/api/v1/admin/catalogs/carreras/" + id)
                        .header("Authorization", bearer))
                .andReturn();
        assertThat(borrada.getResponse().getStatus()).isEqualTo(204);
        assertThat(carreraRepository.findById(id)).isEmpty();
    }

    @Test
    @DisplayName("S2.5 no elimina una carrera referenciada por usuarios y responde 409")
    void noEliminaCarreraReferenciada() throws Exception {
        String bearer = "Bearer " + token(admin());
        Carrera carrera = carreraRepository.save(Carrera.builder()
                .nombre("CAT Carrera ConUsuario").activa(true).createdAt(OffsetDateTime.now()).build());
        usuarioRepository.save(Usuario.builder()
                .correoElectronico("est.kar@elpoli.edu.co").contrasena("hash")
                .nombreCompleto("Estudiante Con Carrera").rol(Rol.ESTUDIANTE)
                .verificado(true).activo(true).carrera(carrera).build());

        MvcResult rechazada = mockMvc.perform(delete("/api/v1/admin/catalogs/carreras/" + carrera.getId())
                        .header("Authorization", bearer))
                .andReturn();

        assertThat(rechazada.getResponse().getStatus()).isEqualTo(409);
        assertThat(json(rechazada).path("message").asText()).isEqualTo(
                "No se puede eliminar: la carrera tiene usuarios asociados. Desactivala en su lugar.");
        assertThat(carreraRepository.findById(carrera.getId())).isPresent();
    }

    @Test
    @DisplayName("S2.4 rechaza nombre duplicado de carrera y responde 404 si el id no existe")
    void rechazaDuplicadoYNoEncontradoDeCarrera() throws Exception {
        String bearer = "Bearer " + token(admin());
        carreraRepository.save(Carrera.builder()
                .nombre("CAT Carrera Unica").activa(true).createdAt(OffsetDateTime.now()).build());

        MvcResult duplicada = mockMvc.perform(post("/api/v1/admin/catalogs/carreras")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("cat carrera unica", null)))
                .andReturn();
        assertThat(duplicada.getResponse().getStatus()).isEqualTo(409);

        MvcResult inexistente = mockMvc.perform(put("/api/v1/admin/catalogs/carreras/999999")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("CAT Carrera Fantasma", null)))
                .andReturn();
        assertThat(inexistente.getResponse().getStatus()).isEqualTo(404);
    }
}
