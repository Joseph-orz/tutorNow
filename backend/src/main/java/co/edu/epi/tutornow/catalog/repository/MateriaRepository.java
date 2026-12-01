package co.edu.epi.tutornow.catalog.repository;

import co.edu.epi.tutornow.catalog.model.Materia;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MateriaRepository extends JpaRepository<Materia, Long> {

    List<Materia> findByActivaTrueOrderByNombre();

    @Query("""
            SELECT m FROM Materia m
            WHERE (:q IS NULL OR LOWER(m.nombre) LIKE :q)
            ORDER BY m.nombre ASC
            """)
    Page<Materia> findAdminFiltered(@Param("q") String q, Pageable pageable);

    boolean existsByNombreIgnoreCase(String nombre);

    boolean existsByNombreIgnoreCaseAndIdNot(String nombre, Long id);
}
