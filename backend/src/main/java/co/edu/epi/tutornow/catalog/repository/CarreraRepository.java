package co.edu.epi.tutornow.catalog.repository;

import co.edu.epi.tutornow.catalog.model.Carrera;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CarreraRepository extends JpaRepository<Carrera, Long> {

    List<Carrera> findByActivaTrueOrderByNombre();

    @Query("""
            SELECT c FROM Carrera c
            WHERE (:q IS NULL OR LOWER(c.nombre) LIKE :q)
            ORDER BY c.nombre ASC
            """)
    Page<Carrera> findAdminFiltered(@Param("q") String q, Pageable pageable);

    boolean existsByNombreIgnoreCase(String nombre);

    boolean existsByNombreIgnoreCaseAndIdNot(String nombre, Long id);
}
