package co.edu.epi.tutornow.tutors;

import co.edu.epi.tutornow.auth.service.JwtService;
import co.edu.epi.tutornow.catalog.model.Materia;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Cubre S4-S7 del feature admin-catalogos-y-tutores-activos: un usuario que fue tutor y
 * fue destituido por un administrador (rol vuelto a ESTUDIANTE), o cuya cuenta fue
 * desactivada, deja de existir para todas las superficies publicas de tutoria.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("Tutores destituidos o inactivos")
class TutorDemotionIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper om;
    @Autowired JwtService jwtService;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired TutorRepository tutorRepository;
    @Autowired MateriaRepository materiaRepository;

    private String token(Usuario u) {
        return jwtService.generateAccessToken(u.getCorreoElectronico());
    }

    private JsonNode json(MvcResult r) throws Exception {
        return om.readTree(r.getResponse().getContentAsString());
    }

    private Usuario crearUsuario(String correo, Rol rol, boolean activo) {
        return usuarioRepository.save(Usuario.builder()
                .correoElectronico(correo).contrasena("hash").nombreCompleto("Nombre " + correo)
                .rol(rol).verificado(true).activo(activo).build());
    }

    private Materia crearMateria(String nombre) {
        return materiaRepository.save(Materia.builder()
                .nombre(nombre).activa(true).createdAt(OffsetDateTime.now()).build());
    }

    private Tutor crearTutor(Usuario usuario, Materia materia) {
        Set<Materia> materias = new LinkedHashSet<>();
        materias.add(materia);
        return tutorRepository.save(Tutor.builder()
                .usuario(usuario).biografia("Biografia de prueba suficientemente larga").materias(materias).build());
    }

    private String cuerpoPublicacion(Long materiaId, Long tutorId) throws Exception {
        return om.writeValueAsString(Map.of(
                "materiaId", materiaId,
                "tema", "Tema de prueba",
                "modalidad", "VIRTUAL",
                "disponibilidad", "Lunes de 8 a 10",
                "descripcion", "Descripcion de prueba",
                "tutorIds", java.util.List.of(tutorId)));
    }

    @Test
    @DisplayName("S4.1 la lista publica excluye destituidos y desactivados, e incluye al tutor activo")
    void listaPublicaExcluyeDestituidosYDesactivados() throws Exception {
        Usuario estudiante = crearUsuario("dem.lista.est@elpoli.edu.co", Rol.ESTUDIANTE, true);
        Materia materia = crearMateria("DEM Materia Lista");

        Tutor activo = crearTutor(crearUsuario("dem.lista.act@elpoli.edu.co", Rol.TUTOR, true), materia);
        Tutor destituido = crearTutor(crearUsuario("dem.lista.rev@elpoli.edu.co", Rol.ESTUDIANTE, true), materia);
        Tutor desactivado = crearTutor(crearUsuario("dem.lista.off@elpoli.edu.co", Rol.TUTOR, false), materia);

        MvcResult r = mockMvc.perform(get("/api/v1/tutors")
                        .header("Authorization", "Bearer " + token(estudiante)))
                .andReturn();

        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        JsonNode data = json(r);
        assertThat(data.isArray()).isTrue();

        boolean tieneActivo = false;
        for (JsonNode n : data) {
            long id = n.path("id").asLong();
            assertThat(id).as("un tutor destituido no debe aparecer en GET /tutors").isNotEqualTo(destituido.getId());
            assertThat(id).as("un tutor con cuenta desactivada no debe aparecer en GET /tutors").isNotEqualTo(desactivado.getId());
            if (id == activo.getId()) {
                tieneActivo = true;
            }
        }
        assertThat(tieneActivo).as("el tutor activo debe seguir apareciendo").isTrue();
    }

    @Test
    @DisplayName("S4.2 la lista publica mantiene el contrato exacto {id, nombre, materias}")
    void listaPublicaMantieneContrato() throws Exception {
        Usuario estudiante = crearUsuario("dem.contrato.est@elpoli.edu.co", Rol.ESTUDIANTE, true);
        Materia materia = crearMateria("DEM Materia Contrato");
        Tutor activo = crearTutor(crearUsuario("dem.contrato.act@elpoli.edu.co", Rol.TUTOR, true), materia);

        MvcResult r = mockMvc.perform(get("/api/v1/tutors")
                        .header("Authorization", "Bearer " + token(estudiante)))
                .andReturn();

        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        JsonNode encontrado = null;
        for (JsonNode n : json(r)) {
            if (n.path("id").asLong() == activo.getId()) {
                encontrado = n;
            }
        }
        assertThat(encontrado).isNotNull();
        Set<String> campos = new LinkedHashSet<>();
        encontrado.fieldNames().forEachRemaining(campos::add);
        assertThat(campos).containsExactlyInAnyOrder("id", "nombre", "materias");
    }

    @Test
    @DisplayName("S5.1 el perfil publico responde 404 para un tutor destituido y 200 para uno activo")
    void perfilPublicoDa404ParaDestituido() throws Exception {
        Usuario estudiante = crearUsuario("dem.perfil.est@elpoli.edu.co", Rol.ESTUDIANTE, true);
        Materia materia = crearMateria("DEM Materia Perfil");
        Tutor activo = crearTutor(crearUsuario("dem.perfil.act@elpoli.edu.co", Rol.TUTOR, true), materia);
        Tutor destituido = crearTutor(crearUsuario("dem.perfil.rev@elpoli.edu.co", Rol.ESTUDIANTE, true), materia);
        Tutor desactivado = crearTutor(crearUsuario("dem.perfil.off@elpoli.edu.co", Rol.TUTOR, false), materia);

        MvcResult revocado = mockMvc.perform(get("/api/v1/tutors/" + destituido.getId())
                        .header("Authorization", "Bearer " + token(estudiante)))
                .andReturn();
        assertThat(revocado.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(revocado).path("message").asText()).isEqualTo("Tutor no encontrado");

        MvcResult inactivo = mockMvc.perform(get("/api/v1/tutors/" + desactivado.getId())
                        .header("Authorization", "Bearer " + token(estudiante)))
                .andReturn();
        assertThat(inactivo.getResponse().getStatus()).isEqualTo(404);

        MvcResult vigente = mockMvc.perform(get("/api/v1/tutors/" + activo.getId())
                        .header("Authorization", "Bearer " + token(estudiante)))
                .andReturn();
        assertThat(vigente.getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("S6.1 publicar con un tutor destituido en la audiencia responde 409")
    void publicacionConTutorDestituidoDa409() throws Exception {
        Usuario estudiante = crearUsuario("dem.aud.est@elpoli.edu.co", Rol.ESTUDIANTE, true);
        Materia materia = crearMateria("DEM Materia Audiencia");
        Tutor activo = crearTutor(crearUsuario("dem.aud.act@elpoli.edu.co", Rol.TUTOR, true), materia);
        Tutor destituido = crearTutor(crearUsuario("dem.aud.rev@elpoli.edu.co", Rol.ESTUDIANTE, true), materia);

        MvcResult revocado = mockMvc.perform(post("/api/v1/tutoring-requests")
                        .header("Authorization", "Bearer " + token(estudiante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoPublicacion(materia.getId(), destituido.getId())))
                .andReturn();

        assertThat(revocado.getResponse().getStatus()).isEqualTo(409);
        assertThat(json(revocado).path("message").asText())
                .isEqualTo("Uno de los tutores seleccionados no esta disponible");

        MvcResult vigente = mockMvc.perform(post("/api/v1/tutoring-requests")
                        .header("Authorization", "Bearer " + token(estudiante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoPublicacion(materia.getId(), activo.getId())))
                .andReturn();

        assertThat(vigente.getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    @DisplayName("S7.1 un destituido no puede leer ni editar su perfil de tutor (403); un estudiante sin perfil sigue siendo 404")
    void destituidoNoPuedeOperarSuPerfil() throws Exception {
        Materia materia = crearMateria("DEM Materia PerfilPropio");
        Usuario destituido = crearUsuario("dem.propio.rev@elpoli.edu.co", Rol.ESTUDIANTE, true);
        crearTutor(destituido, materia);
        Usuario desactivado = crearUsuario("dem.propio.off@elpoli.edu.co", Rol.TUTOR, false);
        crearTutor(desactivado, materia);
        Usuario sinPerfil = crearUsuario("dem.propio.est@elpoli.edu.co", Rol.ESTUDIANTE, true);

        MvcResult getRevocado = mockMvc.perform(get("/api/v1/tutors/me")
                        .header("Authorization", "Bearer " + token(destituido)))
                .andReturn();
        assertThat(getRevocado.getResponse().getStatus()).isEqualTo(403);
        assertThat(json(getRevocado).path("message").asText()).isEqualTo("No tienes un perfil de tutor activo");

        MvcResult putRevocado = mockMvc.perform(put("/api/v1/tutors/me")
                        .header("Authorization", "Bearer " + token(destituido))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "biografia", "Biografia editada por un destituido",
                                "materiaIds", java.util.List.of(materia.getId())))))
                .andReturn();
        assertThat(putRevocado.getResponse().getStatus()).isEqualTo(403);

        MvcResult getDesactivado = mockMvc.perform(get("/api/v1/tutors/me")
                        .header("Authorization", "Bearer " + token(desactivado)))
                .andReturn();
        assertThat(getDesactivado.getResponse().getStatus())
                .as("una cuenta desactivada queda bloqueada por autenticacion (accountLocked)")
                .isEqualTo(401);

        MvcResult getSinPerfil = mockMvc.perform(get("/api/v1/tutors/me")
                        .header("Authorization", "Bearer " + token(sinPerfil)))
                .andReturn();
        assertThat(getSinPerfil.getResponse().getStatus())
                .as("un estudiante sin perfil de tutor debe seguir recibiendo 404 para ofrecerle crearlo")
                .isEqualTo(404);
    }

    @Test
    @DisplayName("S7.1 un destituido no puede leer ni guardar sus slots (403)")
    void destituidoNoPuedeOperarSusSlots() throws Exception {
        Materia materia = crearMateria("DEM Materia Slots");
        Usuario destituido = crearUsuario("dem.slots.rev@elpoli.edu.co", Rol.ESTUDIANTE, true);
        crearTutor(destituido, materia);
        Usuario activo = crearUsuario("dem.slots.act@elpoli.edu.co", Rol.TUTOR, true);
        crearTutor(activo, materia);

        MvcResult getRevocado = mockMvc.perform(get("/api/v1/tutors/me/slots")
                        .header("Authorization", "Bearer " + token(destituido)))
                .andReturn();
        assertThat(getRevocado.getResponse().getStatus()).isEqualTo(403);

        MvcResult putRevocado = mockMvc.perform(put("/api/v1/tutors/me/slots")
                        .header("Authorization", "Bearer " + token(destituido))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(Map.of(
                                "semanaInicio", "2026-11-09",
                                "slots", java.util.List.of(Map.of("diaSemana", "LUNES", "horaInicio", "09:00:00"))))))
                .andReturn();
        assertThat(putRevocado.getResponse().getStatus()).isEqualTo(403);

        MvcResult getActivo = mockMvc.perform(get("/api/v1/tutors/me/slots")
                        .header("Authorization", "Bearer " + token(activo)))
                .andReturn();
        assertThat(getActivo.getResponse().getStatus()).isEqualTo(200);
    }
}
