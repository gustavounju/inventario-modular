package ar.gov.justiciajujuy.sanpedro.inventario.reportes;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import ar.gov.justiciajujuy.sanpedro.inventario.security.ActiveDirectoryDomainService;
import ar.gov.justiciajujuy.sanpedro.inventario.security.UsuarioSistemaRepository;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.EstadoTareaTecnica;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.IdentidadTecnicoResolver;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.IdentidadTecnicoResolver.IdentidadResuelta;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.PrioridadTareaTecnica;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.TareaTecnica;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.TareaTecnicaRepository;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.TipoTareaTecnica;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * SPEC-014: Servicio de agregacion, filtros cruzados y exportacion CSV
 * para el Dashboard Interactivo Anual de Trabajo (por Tecnico, Fuero y Usuario).
 */
@Service
public class DashboardAnualService {

	private static final DateTimeFormatter FECHA_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
	private static final String[] MESES_CORTOS = {
			"Ene", "Feb", "Mar", "Abr", "May", "Jun",
			"Jul", "Ago", "Sep", "Oct", "Nov", "Dic"
	};
	private static final List<String> PALETA = List.of(
			"#006f99", "#0ea5e9", "#10b981", "#f59e0b", "#8b5cf6",
			"#ec4899", "#14b8a6", "#6366f1", "#f97316", "#84cc16"
	);

	private final TareaTecnicaRepository tareaTecnicaRepository;
	private final UsuarioSistemaRepository usuarioSistemaRepository;
	private final ActiveDirectoryDomainService activeDirectoryDomainService;

	@Autowired
	public DashboardAnualService(
			TareaTecnicaRepository tareaTecnicaRepository,
			@Autowired(required = false) UsuarioSistemaRepository usuarioSistemaRepository,
			@Autowired(required = false) ActiveDirectoryDomainService activeDirectoryDomainService) {
		this.tareaTecnicaRepository = tareaTecnicaRepository;
		this.usuarioSistemaRepository = usuarioSistemaRepository;
		this.activeDirectoryDomainService = activeDirectoryDomainService;
	}

	public record FiltrosDashboardAnual(
			String anio,
			Integer mes,
			String tecnico,
			String fuero,
			String solicitante,
			String estado,
			String tipo,
			String q
	) {
	}

	public record KpisAnuales(
			long total,
			long cerradas,
			long pendientes,
			long enProceso,
			long canceladas,
			double porcentajeResolucion,
			double promedioMensual,
			Double tiempoPromedioHoras
	) {
	}

	public record MesItem(
			int mes,
			String etiqueta,
			long total,
			long cerradas,
			long abiertas,
			long canceladas
	) {
	}

	public record RankingItem(
			String clave,
			String etiqueta,
			String subetiqueta,
			long total,
			long cerradas,
			long pendientes,
			double porcentaje,
			String color
	) {
	}

	public record OpcionFiltro(String clave, String etiqueta) {
	}

	public record TareaAnualItem(
			Long id,
			String fecha,
			int mes,
			int anio,
			String titulo,
			String tecnicoClave,
			String tecnicoNombre,
			String solicitanteClave,
			String solicitanteNombre,
			String fuero,
			String equipo,
			String tipo,
			String tipoEtiqueta,
			String prioridad,
			String estado,
			String observacionesCierre
	) {
	}

	public record DashboardAnualResponse(
			List<Integer> aniosDisponibles,
			String anioSeleccionado,
			KpisAnuales kpis,
			List<MesItem> porMes,
			List<RankingItem> porTecnico,
			List<RankingItem> porFuero,
			List<RankingItem> porSolicitante,
			List<RankingItem> porTipo,
			List<RankingItem> porPrioridad,
			List<OpcionFiltro> tecnicosDisponibles,
			List<String> fuerosDisponibles,
			List<OpcionFiltro> solicitantesDisponibles,
			List<TareaAnualItem> tareas
	) {
	}

	private record TareaNormalizada(
			TareaTecnica tarea,
			LocalDateTime fechaRef,
			int anio,
			int mes,
			IdentidadResuelta tecnico,
			IdentidadResuelta solicitante,
			String fuero,
			String equipo,
			TipoTareaTecnica tipo,
			EstadoTareaTecnica estado,
			PrioridadTareaTecnica prioridad
	) {
	}

	@Transactional(readOnly = true)
	public DashboardAnualResponse consultar(FiltrosDashboardAnual filtros) {
		List<TareaTecnica> todas = tareaTecnicaRepository.buscarTodasConEquipo();
		IdentidadTecnicoResolver.Contexto identidadCtx = IdentidadTecnicoResolver.construirContexto(
				usuarioSistemaRepository, activeDirectoryDomainService, todas);

		int anioActual = LocalDate.now().getYear();
		Set<Integer> aniosSet = new TreeSet<>(Comparator.reverseOrder());
		aniosSet.add(anioActual);

		// SPEC-016: Mapa de fueros conocidos por solicitante canonico (usuarios + tareas con fuero real/equipo) sin LDAP de red
		Map<String, String> fueroConocidoPorSolicitante = construirMapaFuerosConocidos(todas, identidadCtx);

		List<TareaNormalizada> normalizadas = new ArrayList<>(todas.size());
		for (TareaTecnica t : todas) {
			LocalDateTime ref = fechaReferencia(t);
			int anio = ref != null ? ref.getYear() : anioActual;
			int mes = ref != null ? ref.getMonthValue() : 1;
			aniosSet.add(anio);

			IdentidadResuelta tec = identidadCtx.resolverTecnico(t.getResponsable());
			IdentidadResuelta sol = identidadCtx.resolverSolicitante(
					t.getSolicitanteUsername(), t.getSolicitanteNombre(), t.getTipo());
			String fuero = resolverFuero(t, sol, fueroConocidoPorSolicitante);
			String equipo = (t.getEquipo() != null && StringUtils.hasText(t.getEquipo().getNombre()))
					? t.getEquipo().getNombre().trim()
					: "PC genérica";
			TipoTareaTecnica tipo = t.getTipo() != null ? t.getTipo() : TipoTareaTecnica.INCIDENTE;
			EstadoTareaTecnica estado = t.getEstado() != null ? t.getEstado() : EstadoTareaTecnica.PENDIENTE;
			PrioridadTareaTecnica prioridad = t.getPrioridad() != null ? t.getPrioridad() : PrioridadTareaTecnica.MEDIA;

			normalizadas.add(new TareaNormalizada(t, ref, anio, mes, tec, sol, fuero, equipo, tipo, estado, prioridad));
		}

		String anioSeleccionado = resolverAnioSeleccionado(filtros != null ? filtros.anio() : null, anioActual);
		boolean todosLosAnios = "TODOS".equals(anioSeleccionado);
		int anioNum = todosLosAnios ? -1 : Integer.parseInt(anioSeleccionado);

		// Base del año seleccionado (para poblar combos de filtros disponibles)
		List<TareaNormalizada> delAnio = normalizadas.stream()
				.filter(tn -> todosLosAnios || tn.anio() == anioNum)
				.toList();

		List<OpcionFiltro> tecnicosDisponibles = delAnio.stream()
				.collect(Collectors.toMap(
						tn -> tn.tecnico().clave(),
						tn -> tn.tecnico().nombreVisible(),
						(a, b) -> a,
						LinkedHashMap::new))
				.entrySet().stream()
				.sorted(Comparator.comparing(Map.Entry::getValue, String.CASE_INSENSITIVE_ORDER))
				.map(e -> new OpcionFiltro(e.getKey(), e.getValue()))
				.toList();

		List<String> fuerosDisponibles = delAnio.stream()
				.map(TareaNormalizada::fuero)
				.distinct()
				.sorted(String.CASE_INSENSITIVE_ORDER)
				.toList();

		List<OpcionFiltro> solicitantesDisponibles = delAnio.stream()
				.collect(Collectors.toMap(
						tn -> tn.solicitante().clave(),
						tn -> tn.solicitante().nombreVisible(),
						(a, b) -> a,
						LinkedHashMap::new))
				.entrySet().stream()
				.sorted(Comparator.comparing(Map.Entry::getValue, String.CASE_INSENSITIVE_ORDER))
				.map(e -> new OpcionFiltro(e.getKey(), e.getValue()))
				.toList();

		// Aplicar filtros cruzados
		Integer filtroMes = (filtros != null && filtros.mes() != null && filtros.mes() >= 1 && filtros.mes() <= 12)
				? filtros.mes() : null;
		String filtroTecnico = normalizarFiltroClave(filtros != null ? filtros.tecnico() : null, identidadCtx, true);
		String filtroFuero = StringUtils.hasText(filtros != null ? filtros.fuero() : null)
				? IdentidadTecnicoResolver.normalizar(filtros.fuero()) : null;
		String filtroSolicitante = normalizarFiltroClave(filtros != null ? filtros.solicitante() : null, identidadCtx, false);
		String filtroEstado = StringUtils.hasText(filtros != null ? filtros.estado() : null)
				? filtros.estado().trim().toUpperCase(Locale.ROOT) : null;
		if ("TODAS".equals(filtroEstado)) {
			filtroEstado = null;
		}
		String filtroTipo = StringUtils.hasText(filtros != null ? filtros.tipo() : null)
				? filtros.tipo().trim().toUpperCase(Locale.ROOT) : null;
		if ("TODOS".equals(filtroTipo)) {
			filtroTipo = null;
		}
		String filtroQ = StringUtils.hasText(filtros != null ? filtros.q() : null)
				? IdentidadTecnicoResolver.normalizar(filtros.q()) : null;

		final String fEstado = filtroEstado;
		final String fTipo = filtroTipo;
		List<TareaNormalizada> filtradas = delAnio.stream()
				.filter(tn -> filtroMes == null || tn.mes() == filtroMes)
				.filter(tn -> filtroTecnico == null || tn.tecnico().clave().equalsIgnoreCase(filtroTecnico))
				.filter(tn -> filtroFuero == null || IdentidadTecnicoResolver.normalizar(tn.fuero()).equals(filtroFuero))
				.filter(tn -> filtroSolicitante == null || tn.solicitante().clave().equalsIgnoreCase(filtroSolicitante))
				.filter(tn -> fEstado == null || tn.estado().name().equals(fEstado))
				.filter(tn -> fTipo == null || tn.tipo().name().equals(fTipo))
				.filter(tn -> filtroQ == null || coincideTexto(tn, filtroQ))
				.toList();

		// Para la grafica mensual, si hay un mes seleccionado, calculamos los 12 meses con los demas filtros
		// para que el usuario siga viendo todo el año y pueda cambiar o deseleccionar el mes facilmente.
		List<TareaNormalizada> paraGraficoMensual = filtroMes == null
				? filtradas
				: delAnio.stream()
						.filter(tn -> filtroTecnico == null || tn.tecnico().clave().equalsIgnoreCase(filtroTecnico))
						.filter(tn -> filtroFuero == null || IdentidadTecnicoResolver.normalizar(tn.fuero()).equals(filtroFuero))
						.filter(tn -> filtroSolicitante == null || tn.solicitante().clave().equalsIgnoreCase(filtroSolicitante))
						.filter(tn -> fEstado == null || tn.estado().name().equals(fEstado))
						.filter(tn -> fTipo == null || tn.tipo().name().equals(fTipo))
						.filter(tn -> filtroQ == null || coincideTexto(tn, filtroQ))
						.toList();

		KpisAnuales kpis = calcularKpis(filtradas, todosLosAnios ? Math.max(1, aniosSet.size() * 12) : 12, filtroMes != null);
		List<MesItem> porMes = calcularPorMes(paraGraficoMensual);
		List<RankingItem> porTecnico = calcularRankingTecnicos(filtradas);
		List<RankingItem> porFuero = calcularRankingFueros(filtradas);
		List<RankingItem> porSolicitante = calcularRankingSolicitantes(filtradas);
		List<RankingItem> porTipo = calcularRankingTipos(filtradas);
		List<RankingItem> porPrioridad = calcularRankingPrioridades(filtradas);

		List<TareaAnualItem> tareasDetalle = filtradas.stream()
				.map(this::toTareaAnualItem)
				.toList();

		return new DashboardAnualResponse(
				new ArrayList<>(aniosSet),
				anioSeleccionado,
				kpis,
				porMes,
				porTecnico,
				porFuero,
				porSolicitante,
				porTipo,
				porPrioridad,
				tecnicosDisponibles,
				fuerosDisponibles,
				solicitantesDisponibles,
				tareasDetalle
		);
	}

	@Transactional(readOnly = true)
	public String exportarCsv(FiltrosDashboardAnual filtros) {
		DashboardAnualResponse data = consultar(filtros);
		StringBuilder csv = new StringBuilder("\uFEFFid,fecha,anio,mes,titulo,tecnico,solicitante,fuero,equipo,tipo,prioridad,estado,observaciones_cierre\n");
		for (TareaAnualItem t : data.tareas()) {
			csv.append(filaCsv(List.of(
					String.valueOf(t.id()),
					t.fecha(),
					String.valueOf(t.anio()),
					String.valueOf(t.mes()),
					t.titulo(),
					t.tecnicoNombre(),
					t.solicitanteNombre(),
					t.fuero(),
					t.equipo(),
					t.tipoEtiqueta(),
					t.prioridad(),
					t.estado(),
					t.observacionesCierre() == null ? "" : t.observacionesCierre()
			)));
		}
		return csv.toString();
	}

	private LocalDateTime fechaReferencia(TareaTecnica t) {
		if (t.getEstado() == EstadoTareaTecnica.CERRADA || t.getEstado() == EstadoTareaTecnica.CANCELADA) {
			return t.getCerradoEn() != null ? t.getCerradoEn() : t.getCreadoEn();
		}
		return t.getCreadoEn();
	}

	private String resolverAnioSeleccionado(String rawAnio, int anioActual) {
		if (!StringUtils.hasText(rawAnio)) {
			return String.valueOf(anioActual);
		}
		String clean = rawAnio.trim().toUpperCase(Locale.ROOT);
		if ("TODOS".equals(clean)) {
			return "TODOS";
		}
		try {
			int parsed = Integer.parseInt(clean);
			if (parsed >= 2000 && parsed <= 2100) {
				return String.valueOf(parsed);
			}
		} catch (NumberFormatException ignored) {
		}
		return String.valueOf(anioActual);
	}

	private String normalizarFiltroClave(String raw, IdentidadTecnicoResolver.Contexto ctx, boolean esTecnico) {
		if (!StringUtils.hasText(raw)) {
			return null;
		}
		String clean = raw.trim();
		if (esTecnico) {
			return ctx.resolverTecnico(clean).clave();
		}
		if (IdentidadTecnicoResolver.CLAVE_SIN_SOLICITANTE.equalsIgnoreCase(clean)
				|| IdentidadTecnicoResolver.CLAVE_TALLER_INTERNO.equalsIgnoreCase(clean)) {
			return clean.toLowerCase(Locale.ROOT);
		}
		return ctx.resolverSolicitante(clean, clean, null).clave();
	}

	private boolean esFueroValido(String fuero) {
		if (!StringUtils.hasText(fuero)) {
			return false;
		}
		String limpio = fuero.trim();
		return !"Sin fuero informado".equalsIgnoreCase(limpio) && !"Sin fuero".equalsIgnoreCase(limpio);
	}

	private Map<String, String> construirMapaFuerosConocidos(
			List<TareaTecnica> todas,
			IdentidadTecnicoResolver.Contexto identidadCtx) {
		Map<String, String> mapa = new LinkedHashMap<>();

		if (usuarioSistemaRepository != null) {
			for (var u : usuarioSistemaRepository.findAll()) {
				if (u != null && StringUtils.hasText(u.getUsername()) && esFueroValido(u.getFuero())) {
					IdentidadResuelta sol = identidadCtx.resolverSolicitante(u.getUsername(), u.getNombreVisible(), null);
					mapa.putIfAbsent(sol.clave(), u.getFuero().trim());
				}
			}
		}

		// Las tareas ya vienen ordenadas de mas reciente a mas antigua
		for (TareaTecnica t : todas) {
			IdentidadResuelta sol = identidadCtx.resolverSolicitante(
					t.getSolicitanteUsername(), t.getSolicitanteNombre(), t.getTipo());
			if (IdentidadTecnicoResolver.CLAVE_SIN_SOLICITANTE.equals(sol.clave())
					|| IdentidadTecnicoResolver.CLAVE_TALLER_INTERNO.equals(sol.clave())) {
				continue;
			}
			if (esFueroValido(t.getSolicitanteFuero())) {
				mapa.putIfAbsent(sol.clave(), t.getSolicitanteFuero().trim());
			} else if (t.getEquipo() != null && esFueroValido(t.getEquipo().getFuero())) {
				mapa.putIfAbsent(sol.clave(), t.getEquipo().getFuero().trim());
			}
		}
		return mapa;
	}

	private String resolverFuero(
			TareaTecnica t,
			IdentidadResuelta solicitante,
			Map<String, String> fueroConocidoPorSolicitante) {
		if (esFueroValido(t.getSolicitanteFuero())) {
			return t.getSolicitanteFuero().trim();
		}
		if (t.getEquipo() != null && esFueroValido(t.getEquipo().getFuero())) {
			return t.getEquipo().getFuero().trim();
		}
		if (activeDirectoryDomainService != null && StringUtils.hasText(t.getSolicitanteUsername())) {
			String adFuero = activeDirectoryDomainService.obtenerFueroDeUsuarioEnCache(t.getSolicitanteUsername());
			if (esFueroValido(adFuero)) {
				return adFuero.trim();
			}
		}
		if (solicitante != null && fueroConocidoPorSolicitante != null) {
			String conocido = fueroConocidoPorSolicitante.get(solicitante.clave());
			if (esFueroValido(conocido)) {
				return conocido;
			}
		}
		if (t.getTipo() == TipoTareaTecnica.ALISTAMIENTO) {
			return "Taller / Sistemas";
		}
		return "Sin fuero informado";
	}

	private boolean coincideTexto(TareaNormalizada tn, String qNorm) {
		if (tn.tarea().getId() != null && String.valueOf(tn.tarea().getId()).contains(qNorm)) {
			return true;
		}
		return contiene(tn.tarea().getTitulo(), qNorm)
				|| contiene(tn.tarea().getDescripcion(), qNorm)
				|| contiene(tn.tarea().getObservacionesCierre(), qNorm)
				|| contiene(tn.tecnico().nombreVisible(), qNorm)
				|| contiene(tn.tecnico().clave(), qNorm)
				|| contiene(tn.solicitante().nombreVisible(), qNorm)
				|| contiene(tn.fuero(), qNorm)
				|| contiene(tn.equipo(), qNorm);
	}

	private boolean contiene(String texto, String qNorm) {
		return StringUtils.hasText(texto) && IdentidadTecnicoResolver.normalizar(texto).contains(qNorm);
	}

	private KpisAnuales calcularKpis(List<TareaNormalizada> items, int divisorMeses, boolean unSoloMes) {
		long total = items.size();
		long cerradas = 0;
		long pendientes = 0;
		long enProceso = 0;
		long canceladas = 0;
		long sumaMinutos = 0;
		long countDuracion = 0;
		Set<String> mesesActivos = new java.util.HashSet<>();

		for (TareaNormalizada tn : items) {
			mesesActivos.add(tn.anio() + "-" + tn.mes());
			switch (tn.estado()) {
				case CERRADA -> {
					cerradas++;
					if (tn.tarea().getCreadoEn() != null && tn.tarea().getCerradoEn() != null
							&& !tn.tarea().getCerradoEn().isBefore(tn.tarea().getCreadoEn())) {
						long mins = Duration.between(tn.tarea().getCreadoEn(), tn.tarea().getCerradoEn()).toMinutes();
						sumaMinutos += mins;
						countDuracion++;
					}
				}
				case PENDIENTE -> pendientes++;
				case EN_PROCESO -> enProceso++;
				case CANCELADA -> canceladas++;
			}
		}

		double pctResolucion = total > 0 ? redondear1((cerradas * 100.0) / total) : 0.0;
		int mesesParaPromedio = unSoloMes ? 1 : Math.max(1, mesesActivos.isEmpty() ? divisorMeses : mesesActivos.size());
		double promedioMensual = total > 0 ? redondear1((double) total / mesesParaPromedio) : 0.0;
		Double tiempoPromedioHoras = countDuracion > 0
				? redondear1((sumaMinutos / 60.0) / countDuracion)
				: null;

		return new KpisAnuales(total, cerradas, pendientes, enProceso, canceladas, pctResolucion, promedioMensual, tiempoPromedioHoras);
	}

	private List<MesItem> calcularPorMes(List<TareaNormalizada> items) {
		long[] total = new long[12];
		long[] cerradas = new long[12];
		long[] abiertas = new long[12];
		long[] canceladas = new long[12];

		for (TareaNormalizada tn : items) {
			int idx = Math.max(0, Math.min(11, tn.mes() - 1));
			total[idx]++;
			switch (tn.estado()) {
				case CERRADA -> cerradas[idx]++;
				case CANCELADA -> canceladas[idx]++;
				case PENDIENTE, EN_PROCESO -> abiertas[idx]++;
			}
		}

		List<MesItem> res = new ArrayList<>(12);
		for (int i = 0; i < 12; i++) {
			res.add(new MesItem(i + 1, MESES_CORTOS[i], total[i], cerradas[i], abiertas[i], canceladas[i]));
		}
		return res;
	}

	private List<RankingItem> calcularRankingTecnicos(List<TareaNormalizada> items) {
		long total = items.size();
		if (total == 0) {
			return List.of();
		}
		Map<String, List<TareaNormalizada>> grouped = items.stream()
				.collect(Collectors.groupingBy(tn -> tn.tecnico().clave()));

		return construirRanking(grouped, total,
				list -> list.get(0).tecnico().nombreVisible(),
				list -> {
					String clave = list.get(0).tecnico().clave();
					return IdentidadTecnicoResolver.CLAVE_SIN_ASIGNAR.equals(clave) ? "" : "@" + clave;
				});
	}

	private List<RankingItem> calcularRankingFueros(List<TareaNormalizada> items) {
		long total = items.size();
		if (total == 0) {
			return List.of();
		}
		Map<String, List<TareaNormalizada>> grouped = items.stream()
				.collect(Collectors.groupingBy(TareaNormalizada::fuero));

		return construirRanking(grouped, total,
				list -> list.get(0).fuero(),
				list -> "");
	}

	private List<RankingItem> calcularRankingSolicitantes(List<TareaNormalizada> items) {
		long total = items.size();
		if (total == 0) {
			return List.of();
		}
		Map<String, List<TareaNormalizada>> grouped = items.stream()
				.collect(Collectors.groupingBy(tn -> tn.solicitante().clave()));

		return construirRanking(grouped, total,
				list -> list.get(0).solicitante().nombreVisible(),
				list -> list.stream()
						.map(TareaNormalizada::fuero)
						.filter(f -> !"Sin fuero".equals(f))
						.findFirst()
						.orElse("Sin fuero"));
	}

	private List<RankingItem> calcularRankingTipos(List<TareaNormalizada> items) {
		long total = items.size();
		if (total == 0) {
			return List.of();
		}
		Map<String, List<TareaNormalizada>> grouped = items.stream()
				.collect(Collectors.groupingBy(tn -> tn.tipo().name()));

		return construirRanking(grouped, total,
				list -> list.get(0).tipo().getEtiqueta(),
				list -> "");
	}

	private List<RankingItem> calcularRankingPrioridades(List<TareaNormalizada> items) {
		long total = items.size();
		if (total == 0) {
			return List.of();
		}
		Map<String, List<TareaNormalizada>> grouped = items.stream()
				.collect(Collectors.groupingBy(tn -> tn.prioridad().name()));

		return construirRanking(grouped, total,
				list -> list.get(0).prioridad().name(),
				list -> "");
	}

	private List<RankingItem> construirRanking(
			Map<String, List<TareaNormalizada>> grouped,
			long totalGlobal,
			java.util.function.Function<List<TareaNormalizada>, String> etiquetaFn,
			java.util.function.Function<List<TareaNormalizada>, String> subetiquetaFn) {
		List<RankingItem> res = new ArrayList<>();
		int idx = 0;
		for (var entry : grouped.entrySet().stream()
				.sorted((a, b) -> Integer.compare(b.getValue().size(), a.getValue().size()))
				.toList()) {
			List<TareaNormalizada> list = entry.getValue();
			long count = list.size();
			long cerradas = list.stream().filter(tn -> tn.estado() == EstadoTareaTecnica.CERRADA).count();
			long pendientes = list.stream()
					.filter(tn -> tn.estado() == EstadoTareaTecnica.PENDIENTE || tn.estado() == EstadoTareaTecnica.EN_PROCESO)
					.count();
			double pct = redondear1((count * 100.0) / totalGlobal);
			String color = PALETA.get(idx % PALETA.size());
			idx++;
			res.add(new RankingItem(
					entry.getKey(),
					etiquetaFn.apply(list),
					subetiquetaFn.apply(list),
					count,
					cerradas,
					pendientes,
					pct,
					color
			));
		}
		return res;
	}

	private TareaAnualItem toTareaAnualItem(TareaNormalizada tn) {
		String fechaStr = tn.fechaRef() != null ? tn.fechaRef().format(FECHA_FMT) : "";
		return new TareaAnualItem(
				tn.tarea().getId(),
				fechaStr,
				tn.mes(),
				tn.anio(),
				tn.tarea().getTitulo(),
				tn.tecnico().clave(),
				tn.tecnico().nombreVisible(),
				tn.solicitante().clave(),
				tn.solicitante().nombreVisible(),
				tn.fuero(),
				tn.equipo(),
				tn.tipo().name(),
				tn.tipo().getEtiqueta(),
				tn.prioridad().name(),
				tn.estado().name(),
				tn.tarea().getObservacionesCierre()
		);
	}

	private double redondear1(double val) {
		return Math.round(val * 10.0) / 10.0;
	}

	private String filaCsv(List<String> valores) {
		return valores.stream()
				.map(this::escaparCsv)
				.reduce((a, b) -> a + "," + b)
				.orElse("") + "\n";
	}

	private String escaparCsv(String valor) {
		if (valor == null) {
			return "\"\"";
		}
		return "\"" + valor.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ") + "\"";
	}
}
