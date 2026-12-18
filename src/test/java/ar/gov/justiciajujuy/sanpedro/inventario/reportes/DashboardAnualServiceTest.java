package ar.gov.justiciajujuy.sanpedro.inventario.reportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.List;

import ar.gov.justiciajujuy.sanpedro.inventario.equipos.Equipo;
import ar.gov.justiciajujuy.sanpedro.inventario.reportes.DashboardAnualService.DashboardAnualResponse;
import ar.gov.justiciajujuy.sanpedro.inventario.reportes.DashboardAnualService.FiltrosDashboardAnual;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.EstadoTareaTecnica;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.PrioridadTareaTecnica;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.TareaTecnica;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.TareaTecnicaRepository;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.TipoTareaTecnica;
import org.junit.jupiter.api.Test;

class DashboardAnualServiceTest {

	@Test
	void debeUnificarFmuradYHectorFaridMuradYCalcularFiltrosCruzados() throws Exception {
		TareaTecnicaRepository repo = mock(TareaTecnicaRepository.class);

		TareaTecnica t1 = crearTarea(1L, "Configurar impresora", "jperez", "Juan Perez", "Civil",
				"fmurad", EstadoTareaTecnica.CERRADA, TipoTareaTecnica.INCIDENTE,
				LocalDateTime.of(2026, 3, 10, 9, 0), LocalDateTime.of(2026, 3, 10, 11, 0));

		TareaTecnica t2 = crearTarea(2L, "Actualizar SIGJ", "jperez", "Juan Perez", "Civil",
				"hfmurad", EstadoTareaTecnica.CERRADA, TipoTareaTecnica.INCIDENTE,
				LocalDateTime.of(2026, 3, 12, 8, 0), LocalDateTime.of(2026, 3, 12, 12, 0));

		TareaTecnica t3 = crearTarea(3L, "Alistamiento PC nueva", "fmurad", "Héctor Farid Murad", "Penal",
				"Héctor Farid Murad", EstadoTareaTecnica.PENDIENTE, TipoTareaTecnica.ALISTAMIENTO,
				LocalDateTime.of(2026, 5, 4, 10, 0), null);

		TareaTecnica t4 = crearTarea(4L, "Revisar red juzgado", "mgarcia", "Maria Garcia", "Penal",
				"gmurad", EstadoTareaTecnica.CERRADA, TipoTareaTecnica.INCIDENTE,
				LocalDateTime.of(2025, 11, 20, 9, 0), LocalDateTime.of(2025, 11, 20, 10, 0));

		when(repo.buscarTodasConEquipo()).thenReturn(List.of(t1, t2, t3, t4));

		DashboardAnualService service = new DashboardAnualService(repo, null, null);

		// 1. Consulta año 2026: t1, t2 y t3 deben unificarse todas en "Hector Farid Murad" (clave fmurad)
		DashboardAnualResponse resp2026 = service.consultar(new FiltrosDashboardAnual("2026", null, null, null, null, null, null, null));

		assertThat(resp2026.anioSeleccionado()).isEqualTo("2026");
		assertThat(resp2026.aniosDisponibles()).contains(2026, 2025);
		assertThat(resp2026.kpis().total()).isEqualTo(3);
		assertThat(resp2026.kpis().cerradas()).isEqualTo(2);
		assertThat(resp2026.kpis().pendientes()).isEqualTo(1);
		assertThat(resp2026.kpis().tiempoPromedioHoras()).isEqualTo(3.0); // (2h + 4h) / 2 = 3.0h

		// Unificacion de tecnico: solo 1 entrada para Hector Farid Murad con 3 tareas bajo clave canonica hfmurad
		assertThat(resp2026.porTecnico()).hasSize(1);
		assertThat(resp2026.porTecnico().get(0).clave()).isEqualTo("hfmurad");
		assertThat(resp2026.porTecnico().get(0).etiqueta()).isEqualTo("Hector Farid Murad");
		assertThat(resp2026.porTecnico().get(0).total()).isEqualTo(3);

		// Unificacion de solicitante: fmurad tambien se unifica bajo clave hfmurad -> Hector Farid Murad
		assertThat(resp2026.porSolicitante())
				.anySatisfy(item -> {
					assertThat(item.clave()).isEqualTo("hfmurad");
					assertThat(item.etiqueta()).isEqualTo("Hector Farid Murad");
				});

		// 2. Filtro cruzado por mes=3 y fuero="Civil"
		DashboardAnualResponse respMarzoCivil = service.consultar(
				new FiltrosDashboardAnual("2026", 3, "Hector Farid Murad", "Civil", null, null, null, null));
		assertThat(respMarzoCivil.kpis().total()).isEqualTo(2);
		assertThat(respMarzoCivil.porMes()).hasSize(12);
		assertThat(respMarzoCivil.porMes().get(2).total()).isEqualTo(2); // Marzo = index 2

		// 3. Exportacion CSV usa nombre canonico Hector Farid Murad (acepta filtro por hfmurad o alias fmurad)
		String csv = service.exportarCsv(new FiltrosDashboardAnual("2026", null, "hfmurad", null, null, null, null, null));
		assertThat(csv).contains("\"Hector Farid Murad\"");
		assertThat(csv).doesNotContain(",\"fmurad\",");
		assertThat(csv).doesNotContain(",\"hfmurad\",");
	}

	@Test
	void debeResolverFueroDesdeEquipoVinculadoYDesdeOtrasTareasDelMismoSolicitante() throws Exception {
		TareaTecnicaRepository repo = mock(TareaTecnicaRepository.class);

		Equipo equipoCivil = new Equipo("PC-CIVIL-01", "Oficina de Gestion Civil");

		// Tarea 1: tiene "Sin fuero informado" pero esta vinculada a un equipo con fuero real
		TareaTecnica tVinculada = crearTarea(10L, "Sin audio en PC", "mlopez", "Maria Lopez", "Sin fuero informado",
				"hfmurad", EstadoTareaTecnica.CERRADA, TipoTareaTecnica.INCIDENTE,
				LocalDateTime.of(2026, 4, 1, 9, 0), LocalDateTime.of(2026, 4, 1, 10, 0));
		tVinculada.reasignarEquipo(equipoCivil);

		// Tarea 2: historica sin equipo y con "Sin fuero informado", del mismo solicitante mlopez
		TareaTecnica tHistorica = crearTarea(11L, "Problema impresora", "mlopez", "Maria Lopez", "Sin fuero informado",
				"hfmurad", EstadoTareaTecnica.CERRADA, TipoTareaTecnica.INCIDENTE,
				LocalDateTime.of(2026, 2, 15, 9, 0), LocalDateTime.of(2026, 2, 15, 10, 0));

		when(repo.buscarTodasConEquipo()).thenReturn(List.of(tVinculada, tHistorica));

		DashboardAnualService service = new DashboardAnualService(repo, null, null);
		DashboardAnualResponse resp = service.consultar(new FiltrosDashboardAnual("2026", null, null, null, null, null, null, null));

		// Ambas tareas deben resolverse a "Oficina de Gestion Civil" y cero en "Sin fuero informado"
		assertThat(resp.porFuero()).hasSize(1);
		assertThat(resp.porFuero().get(0).etiqueta()).isEqualTo("Oficina de Gestion Civil");
		assertThat(resp.porFuero().get(0).total()).isEqualTo(2);

		// Validar tambien el metodo de dominio completarFueroSiFalta
		tVinculada.completarFueroSiFalta(equipoCivil.getFuero());
		assertThat(tVinculada.getSolicitanteFuero()).isEqualTo("Oficina de Gestion Civil");
	}

	private TareaTecnica crearTarea(
			Long id,
			String titulo,
			String solUser,
			String solNombre,
			String fuero,
			String responsable,
			EstadoTareaTecnica estado,
			TipoTareaTecnica tipo,
			LocalDateTime creadoEn,
			LocalDateTime cerradoEn) throws Exception {
		TareaTecnica t = new TareaTecnica(titulo);
		t.definirTipo(tipo);
		t.actualizarDatos(null, titulo, "desc", solUser, solNombre, fuero, PrioridadTareaTecnica.MEDIA, responsable);
		setField(t, "id", id);
		setField(t, "estado", estado);
		setField(t, "creadoEn", creadoEn);
		setField(t, "cerradoEn", cerradoEn);
		setField(t, "actualizadoEn", cerradoEn != null ? cerradoEn : creadoEn);
		return t;
	}

	private void setField(Object target, String name, Object value) throws Exception {
		Field f = target.getClass().getDeclaredField(name);
		f.setAccessible(true);
		f.set(target, value);
	}
}
