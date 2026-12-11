package ar.gov.justiciajujuy.sanpedro.inventario.tareas;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SolucionConocimientoRepository extends JpaRepository<SolucionConocimiento, Long> {

	List<SolucionConocimiento> findAllByOrderByVecesUtilDescActualizadoEnDesc();

	List<SolucionConocimiento> findByCategoriaOrderByVecesUtilDescActualizadoEnDesc(CategoriaSolucion categoria);
}
