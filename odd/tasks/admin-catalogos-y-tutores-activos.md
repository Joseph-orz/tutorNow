# Feature: admin-catalogos-y-tutores-activos

Objetivo: CRUD completo de `materias` y `carreras` en el panel de administración, y cierre del hueco de seguridad por el cual un tutor destituido (rol bajado a `ESTUDIANTE`) o con cuenta desactivada sigue apareciendo en la lista pública de tutores, en su perfil y en el selector de audiencia.
Rama: `feature/admin-catalogos-y-tutores-activos` (desde `main`). Estrategia de entrega: commits por unidad de trabajo en la rama; push/PR son decisión del usuario.
Test runner: backend `mvn test` (cwd `backend/`); frontend `npm test` (vitest run, cwd `frontend/`).

## Specs

### S1 — CRUD de materias en el panel admin
Cita del usuario (L1): "que en el panel de administracion se pueda hacer un crud cpmpleto de las tablas de materias y carreras, (recuerda que estas no tiene relacion entre si)"

- S1.1: Existen endpoints `GET/POST /api/v1/admin/catalogs/materias` y `PUT/DELETE /api/v1/admin/catalogs/materias/{id}`.
- S1.2: `GET` lista **todas** las materias (activas e inactivas) con filtro `q` por nombre y paginación `page`/`size`, ordenadas por nombre.
- S1.3: `POST` crea con `nombre` obligatorio (no vacío, no duplicado) y `activa` por defecto `true`.
- S1.4: `PUT /{id}` edita `nombre` y `activa`, rechazando nombre duplicado.
- S1.5: `DELETE /{id}` elimina físicamente solo si la materia no está referenciada; si está referenciada responde `409` con el mensaje `No se puede eliminar: la materia tiene tutores o solicitudes asociadas. Desactivala en su lugar.`

### S2 — CRUD de carreras en el panel admin
Cita del usuario (L1): misma cita que S1.

- S2.1: Existen endpoints `GET/POST /api/v1/admin/catalogs/carreras` y `PUT/DELETE /api/v1/admin/catalogs/carreras/{id}`.
- S2.2: `GET` lista todas las carreras con filtro `q` por nombre y paginación `page`/`size`, ordenadas por nombre.
- S2.3: `POST` crea con `nombre` obligatorio (no vacío, no duplicado) y `activa` por defecto `true`.
- S2.4: `PUT /{id}` edita `nombre` y `activa`, rechazando nombre duplicado.
- S2.5: `DELETE /{id}` elimina físicamente solo si la carrera no está referenciada por usuarios; si está referenciada responde `409` con el mensaje `No se puede eliminar: la carrera tiene usuarios asociados. Desactivala en su lugar.`

### S3 — Autorización de los endpoints de catálogo admin
- S3.1: Todo `/api/v1/admin/catalogs/**` responde `403` para `ESTUDIANTE` y `TUTOR`, y `401` sin token.

### S4 — Lista pública de tutores solo con tutores activos
Cita del usuario (L2): "cuando un tutor es destituido por parte del aministrador este sigue apareciendo en la lista tutores"

- S4.1: `GET /api/v1/tutors` devuelve únicamente filas de `tutores` cuyo usuario tiene `rol = TUTOR` **y** `activo = true`.
- S4.2: El contrato de cada elemento sigue siendo exactamente `id`, `nombre`, `materias` (pinned por `T2VerifierProbeTest`, spec S2.4 previa).

### S5 — Perfil público de tutor inactivo
- S5.1: `GET /api/v1/tutors/{id}` responde `404` con mensaje `Tutor no encontrado` si el usuario no es `TUTOR` activo.

### S6 — Selección de audiencia solo con tutores activos
- S6.1: `POST /api/v1/tutoring-requests` responde `409` con el mensaje `Uno de los tutores seleccionados no esta disponible` si algún `tutorId` no corresponde a un usuario `TUTOR` activo.

### S7 — Un usuario sin rol TUTOR no puede operar su perfil de tutor
- S7.1: `GET /api/v1/tutors/me`, `PUT /api/v1/tutors/me`, `GET /api/v1/tutors/me/slots` y `PUT /api/v1/tutors/me/slots` responden `403` con mensaje `No tienes un perfil de tutor activo` cuando el usuario autenticado no tiene rol `TUTOR`.

### S8 — Estado de tutor visible en el panel admin
Cita del usuario (L2): "creo que debemos agregarle un campo a la lista de tuutores para vre si esta activo o no, por temas de seguridad de datos"

- S8.1: En `/admin/users`, una fila con `hasTutorProfile = true` y `role != TUTOR` muestra el badge `Tutor revocado`.
- S8.2: Una fila con `role = TUTOR` y `active = false` sigue mostrando el badge `Desactivado` existente.

## Tasks

- T1 — Backend S7: bloqueo de autogestión de perfil/slots por rol. (inline) — commit `c1`
- T2 — Backend S4/S5/S6: filtrado de tutores activos en lista, perfil y audiencia. (inline) — commit `c2`
- T3 — Frontend S8: badge `Tutor revocado` en `/admin/users`. (inline) — commit `c3`
- T4 — Backend S1/S2/S3: `AdminCatalogController` + `AdminCatalogService` + DTOs + repos + tests. (inline) — commit `c4`
- T5 — Frontend S1/S2: páginas `/admin/materias` y `/admin/carreras`, API, tipos, subnav y tests. (inline) — commit `c5`

## Log

- L1 (usuario): "necesito agregar 2 funcionalidades a la app:
  1. que en el panel de administracion se pueda hacer un crud cpmpleto de las tablas de materias y carreras, (recuerda que estas no tiene relacion entre si)"
- L2 (usuario, funcionalidad 2): "tambien necesito agregar a una cosa, cuando un tutor es destituido por parte del aministrador este sigue apareciendo en la lista tutores, creo que debemos agregarle un campo a la lista de tuutores para vre si esta activo o no, por temas de seguridad de datos"
- L3 (usuario, aclaración): "asi que ya con este cambio en la tabla tutores y el cambio del rol del usuario, la aplicacion completa no tendra ningun problema? revisa esto por favor, y si si por favor hazle push a la rama"
- L4 (usuario, aprobación): "hazlo"
- Evidencia de auditoría: `TutorService.listTutors()` usaba `tutorRepository.findAll()` sin filtro; `getTutorProfile` sin validar rol; `SolicitudService.resolverTutoresAudiencia` solo validaba existencia; `TutorSlotService.findTutorOrThrow` y `TutorService.findTutorOrThrow` no validaban rol. `T2VerifierProbeTest:270` fija el contrato `{id,nombre,materias}` del endpoint público, por eso el estado del tutor va solo al panel admin.
- Decisión L4: se aplica el bloqueo completo (lista, perfil, audiencia y edición de perfil/slots) y el estado del tutor se muestra como badge en `/admin/users`.
