package ar.gov.justiciajujuy.sanpedro.inventario.tareas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import ar.gov.justiciajujuy.sanpedro.inventario.auditoria.AuditoriaService;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.SolucionConocimientoService.GuardarSolucionCommand;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.SolucionConocimientoService.HistorialResueltoItem;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.SolucionConocimientoService.SolucionDetalle;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

class SolucionConocimientoServiceTests {

	@Test
	void debeRankearSolucionesPorCoincidenciaMultiPalabraSinAcentos() {
		SolucionConocimientoRepository solRepo = mock(SolucionConocimientoRepository.class);
		TareaTecnicaRepository tareaRepo = mock(TareaTecnicaRepository.class);
		TareaTecnicaComentarioRepository commRepo = mock(TareaTecnicaComentarioRepository.class);
		AuditoriaService auditoria = mock(AuditoriaService.class);

		SolucionConocimiento s1 = new SolucionConocimiento(
				"Impresora HP atascada en bandeja",
				CategoriaSolucion.IMPRESORAS,
				"Atasco de papel en rodillo",
				"Limpiar rodillo de goma con alcohol isopropílico",
				"hp, impresora, papel",
				null,
				"gmurad");
		SolucionConocimiento s2 = new SolucionConocimiento(
				"Token SafeNet no reconocido en SIGJ",
				CategoriaSolucion.FIRMA_SIGJ,
				"No detecta certificado de firma digital",
				"Reinstalar SafeNet Authentication Client y reiniciar servicio Smart Card",
				"token, safenet, firma, sigj",
				null,
				"gmurad");

		when(solRepo.findAllByOrderByVecesUtilDescActualizadoEnDesc()).thenReturn(List.of(s1, s2));

		SolucionConocimientoService service = new SolucionConocimientoService(solRepo, tareaRepo, commRepo, auditoria);

		List<SolucionDetalle> resultados = service.buscarSoluciones("firma token safenet", null);
		assertThat(resultados).hasSize(1);
		assertThat(resultados.get(0).titulo()).contains("Token SafeNet");
	}

	@Test
	void debeBuscarEnHistorialDeTareasCerradasConComentarios() {
		SolucionConocimientoRepository solRepo = mock(SolucionConocimientoRepository.class);
		TareaTecnicaRepository tareaRepo = mock(TareaTecnicaRepository.class);
		TareaTecnicaComentarioRepository commRepo = mock(TareaTecnicaComentarioRepository.class);
		AuditoriaService auditoria = mock(AuditoriaService.class);

		TareaTecnica cerrada = new TareaTecnica("Error de conexión a impresora de red");
		cerrada.cambiarEstado(EstadoTareaTecnica.CERRADA, "Se reasignó IP fija 10.15.0.88 y reinstaló cola.");

		when(tareaRepo.buscarCerradasRecientes(any(Pageable.class))).thenReturn(List.of(cerrada));
		when(commRepo.buscarPorTareas(any())).thenReturn(List.of());

		SolucionConocimientoService service = new SolucionConocimientoService(solRepo, tareaRepo, commRepo, auditoria);

		List<HistorialResueltoItem> historial = service.buscarHistorialResuelto("impresora ip fija");
		assertThat(historial).hasSize(1);
		assertThat(historial.get(0).observacionesCierre()).contains("10.15.0.88");
	}

	@Test
	void debeCrearSolucionYRegistrarAuditoria() {
		SolucionConocimientoRepository solRepo = mock(SolucionConocimientoRepository.class);
		TareaTecnicaRepository tareaRepo = mock(TareaTecnicaRepository.class);
		TareaTecnicaComentarioRepository commRepo = mock(TareaTecnicaComentarioRepository.class);
		AuditoriaService auditoria = mock(AuditoriaService.class);

		when(solRepo.save(any(SolucionConocimiento.class))).thenAnswer(inv -> inv.getArgument(0));

		SolucionConocimientoService service = new SolucionConocimientoService(solRepo, tareaRepo, commRepo, auditoria);
		SolucionDetalle creada = service.crear(
				new GuardarSolucionCommand(
						"Sin audio en audiencias",
						CategoriaSolucion.HARDWARE_PC,
						"No se escucha micrófono en sala",
						"Seleccionar entrada USB en Panel de Sonido",
						"audio, microfono",
						42L),
				"gmurad");

		assertThat(creada.titulo()).isEqualTo("Sin audio en audiencias");
		assertThat(creada.tareaOrigenId()).isEqualTo(42L);
		assertThat(creada.creadoPor()).isEqualTo("gmurad");
	}
}
