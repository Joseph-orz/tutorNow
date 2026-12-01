package co.edu.epi.tutornow.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Alta y edicion de una entrada de catalogo (materia o carrera) desde el panel admin.
 * {@code activa} es opcional: al crear toma {@code true} por defecto y al editar, si se
 * omite, conserva el valor actual.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CatalogItemRequest {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 120, message = "El nombre no puede superar 120 caracteres")
    private String nombre;

    private Boolean activa;
}
