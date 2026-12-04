package ar.gov.justiciajujuy.sanpedro.inventario.tareas;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;

import ar.gov.justiciajujuy.sanpedro.inventario.auditoria.AuditoriaService;
import ar.gov.justiciajujuy.sanpedro.inventario.componentes.ComponenteService;
import ar.gov.justiciajujuy.sanpedro.inventario.equipos.Equipo;
import ar.gov.justiciajujuy.sanpedro.inventario.equipos.EquipoRepository;
import ar.gov.justiciajujuy.sanpedro.inventario.equipos.EquipoService;
import ar.gov.justiciajujuy.sanpedro.inventario.equipos.EstadoCicloEquipo;
import ar.gov.justiciajujuy.sanpedro.inventario.security.ActiveDirectoryDomainService;
import ar.gov.justiciajujuy.sanpedro.inventario.stock.EstadoStockComponente;
import ar.gov.justiciajujuy.sanpedro.inventario.stock.StockComponente;
import ar.gov.justiciajujuy.sanpedro.inventario.stock.StockComponenteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class TareaTecnicaService {

	private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(TareaTecnicaService.class);

	public static final String EQUIPO_GENERICO_NOMBRE = "PC-GENERICA";

	private final TareaTecnicaRepository tareaTecnicaRepository;
	private final TareaTecnicaComentarioRepository comentarioRepository;
	private final TareaStockUsoRepository stockUsoRepository;
	private final EquipoRepository equipoRepository;
	private final StockComponenteRepository stockComponenteRepository;
	private final ComponenteService componenteService;
	private final AuditoriaService auditoriaService;
	private final TareaAvisoService avisoService;
	private final ActiveDirectoryDomainService activeDirectoryDomainService;
	private final EquipoService equipoService;

	@org.springframework.beans.factory.annotation.Autowired(required = false)
	private ar.gov.justiciajujuy.sanpedro.inventario.security.UsuarioSistemaRepository usuarioSistemaRepository;

	private static final List<String> PALETA_COLORES = List.of(
			"#2563eb",
			"#dc2626",
			"#059669",
			"#7c3aed",
			"#d97706",
			"#0891b2",
			"#db2777",
			"#4f46e5",
			"#16a34a",
			"#ea580c"
	);

	public TareaTecnicaService(
			TareaTecnicaRepository tareaTecnicaRepository,
			TareaTecnicaComentarioRepository comentarioRepository,
			TareaStockUsoRepository stockUsoRepository,
			EquipoRepository equipoRepository,
			StockComponenteRepository stockComponenteRepository,
			ComponenteService componenteService,
			AuditoriaService auditoriaService,
			TareaAvisoService avisoService,
			ActiveDirectoryDomainService activeDirectoryDomainService,
			EquipoService equipoService) {
		this.tareaTecnicaRepository = tareaTecnicaRepository;
		this.comentarioRepository = comentarioRepository;
		this.stockUsoRepository = stockUsoRepository;
		this.equipoRepository = equipoRepository;
		this.stockComponenteRepository = stockComponenteRepository;
		this.componenteService = componenteService;
		this.auditoriaService = auditoriaService;
		this.avisoService = avisoService;
		this.activeDirectoryDomainService = activeDirectoryDomainService;
		this.equipoService = equipoService;
	}

	@jakarta.annotation.PostConstruct
	public void autoCorregirFechasFuturas() {
		try {
			int cant = tareaTecnicaRepository.corregirFechasFuturas(java.time.LocalDateTime.now());
			if (cant > 0) {
				LOGGER.info("Se corrigieron {} tareas tecnicas con fecha de creacion futura en BD.", cant);
			}
		} catch (Exception e) {
			LOGGER.warn("No se pudo auto-corregir fechas futuras de tareas: {}", e.getMessage());
		}
	}


	@Transactional(readOnly = true)
	public List<TareaTecnicaDetalle> buscar(EstadoTareaTecnica estado, Long equipoId, String responsable) {
		return tareaTecnicaRepository.buscar(estado, equipoId, textoOpcional(responsable)).stream()
				.map(this::toDetalle)
				.toList();
	}

	@Transactional(readOnly = true)
	public List<TareaTecnicaDetalle> buscarParaVisor() {
		List<TareaTecnica> activas = tareaTecnicaRepository.buscarActivasParaVisor();
		List<TareaTecnica> cerradas = tareaTecnicaRepository.buscarCerradasRecientes(PageRequest.of(0, 30));
		List<TareaTecnica> canceladas = tareaTecnicaRepository.buscarCanceladasRecientes(PageRequest.of(0, 15));

		List<TareaTecnicaDetalle> resultado = new ArrayList<>(activas.size() + cerradas.size() + canceladas.size());
		activas.stream().map(this::toDetalle).forEach(resultado::add);
		cerradas.stream().map(this::toDetalle).forEach(resultado::add);
		canceladas.stream().map(this::toDetalle).forEach(resultado::add);
		return resultado;
	}

	@Transactional(readOnly = true)
	public List<TareaTecnicaDetalle> buscarPorFecha(LocalDate fecha, EstadoTareaTecnica estado, Long equipoId, String responsable) {
		LocalDate hoy = LocalDate.now();
		LocalDate targetFecha = (fecha != null) ? fecha : hoy;
		LocalDateTime desde = targetFecha.atStartOfDay();
		LocalDateTime hasta = targetFecha.plusDays(1).atStartOfDay();
		String filtroResponsable = StringUtils.hasText(responsable) ? responsable.trim() : null;
		List<TareaTecnica> delDia = tareaTecnicaRepository.buscarPorFecha(desde, hasta, estado, equipoId, filtroResponsable);

		// Si se consulta el día de HOY, incluir también las tareas activas (PENDIENTE / EN_PROCESO) de días anteriores
		// para que el tablero Kanban muestre siempre las tareas abiertas que aún no se terminaron.
		if (targetFecha.equals(hoy) && estado != EstadoTareaTecnica.CERRADA && estado != EstadoTareaTecnica.CANCELADA) {
			List<TareaTecnica> activas = tareaTecnicaRepository.buscarActivasParaVisor();
			java.util.Map<Long, TareaTecnica> unificadas = new java.util.LinkedHashMap<>();
			for (TareaTecnica t : delDia) {
				unificadas.put(t.getId(), t);
			}
			for (TareaTecnica t : activas) {
				if (estado != null && t.getEstado() != estado) continue;
				if (equipoId != null && (t.getEquipo() == null || !equipoId.equals(t.getEquipo().getId()))) continue;
				if (filtroResponsable != null) {
					String q = filtroResponsable.toLowerCase();
					boolean match = (t.getTitulo() != null && t.getTitulo().toLowerCase().contains(q))
							|| (t.getDescripcion() != null && t.getDescripcion().toLowerCase().contains(q))
							|| (t.getSolicitanteUsername() != null && t.getSolicitanteUsername().toLowerCase().contains(q))
							|| (t.getSolicitanteNombre() != null && t.getSolicitanteNombre().toLowerCase().contains(q))
							|| (t.getSolicitanteFuero() != null && t.getSolicitanteFuero().toLowerCase().contains(q))
							|| (t.getResponsable() != null && t.getResponsable().toLowerCase().contains(q))
							|| (t.getEquipo() != null && t.getEquipo().getNombre() != null && t.getEquipo().getNombre().toLowerCase().contains(q));
					if (!match) continue;
				}
				unificadas.putIfAbsent(t.getId(), t);
			}
			return unificadas.values().stream()
					.map(this::toDetalle)
					.toList();
		}

		return delDia.stream()
				.map(this::toDetalle)
				.toList();
	}

	@Transactional(readOnly = true)
	public TareaTecnicaDetalle obtener(Long id) {
		return tareaTecnicaRepository.findById(id)
				.map(this::toDetalle)
				.orElseThrow(() -> new TareaTecnicaNoEncontradaException(id));
	}

	public long contar() {
		return tareaTecnicaRepository.count();
	}

	@Transactional(readOnly = true)
	public ResumenTareas resumenDelDia() {
		LocalDate hoy = LocalDate.now();
		LocalDateTime inicio = hoy.atStartOfDay();
		LocalDateTime fin = hoy.plusDays(1).atStartOfDay();
		long pendientes = tareaTecnicaRepository.countByEstado(EstadoTareaTecnica.PENDIENTE);
		long enProceso = tareaTecnicaRepository.countByEstado(EstadoTareaTecnica.EN_PROCESO);
		long realizadasHoy = tareaTecnicaRepository.countByCerradoEnBetween(inicio, fin);
		long creadasHoy = tareaTecnicaRepository.countByCreadoEnBetween(inicio, fin);
		return new ResumenTareas(tareaTecnicaRepository.count(), pendientes, enProceso, realizadasHoy, creadasHoy);
	}

	@Transactional(readOnly = true)
	public EstadisticasRendimientoTecnico obtenerRendimientoTecnicos(String rango) {
		return obtenerRendimientoTecnicos(rango, null);
	}

	@Transactional(readOnly = true)
	public EstadisticasRendimientoTecnico obtenerRendimientoTecnicos(String rango, LocalDate fechaReferencia) {
		String rangoNorm = (rango != null && !rango.isBlank()) ? rango.trim().toUpperCase() : "HOY";
		LocalDate ref = (fechaReferencia != null) ? fechaReferencia : LocalDate.now();
		LocalDate hoy = LocalDate.now();
		LocalDateTime desde = null;
		LocalDateTime hasta = null;

		switch (rangoNorm) {
			case "HOY" -> {
				desde = ref.atStartOfDay();
				hasta = ref.plusDays(1).atStartOfDay();
			}
			case "SEMANA" -> {
				LocalDate lunes = ref.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY));
				desde = lunes.atStartOfDay();
				hasta = ref.plusDays(1).atStartOfDay();
			}
			case "MES" -> {
				LocalDate primero = ref.withDayOfMonth(1);
				desde = primero.atStartOfDay();
				hasta = ref.plusDays(1).atStartOfDay();
			}
			case "HISTORICO" -> {
				desde = null;
				hasta = null;
			}
			default -> {
				rangoNorm = "HOY";
				desde = ref.atStartOfDay();
				hasta = ref.plusDays(1).atStartOfDay();
			}
		}

		List<TareaTecnica> cerradas = tareaTecnicaRepository.buscarCerradasPorRango(desde, hasta);
		long countPendientes = tareaTecnicaRepository.countByEstado(EstadoTareaTecnica.PENDIENTE);
		long countEnProceso = tareaTecnicaRepository.countByEstado(EstadoTareaTecnica.EN_PROCESO);
		long totalPendientes = countPendientes + countEnProceso;

		long totalRealizadas = cerradas.size();
		long totalTareas = totalRealizadas + totalPendientes;

		double porcentajeRealizadas = totalTareas > 0 ? (totalRealizadas * 100.0) / totalTareas : 0.0;
		double porcentajePendientes = totalTareas > 0 ? (totalPendientes * 100.0) / totalTareas : 0.0;

		// SPEC-006: Unificación canónica de técnicos (username <-> nombre completo en BD/AD/heurística)
		Map<String, String> aliasACanonico = new java.util.HashMap<>();
		Map<String, String> canonicoANombreVisible = new java.util.HashMap<>();

		if (usuarioSistemaRepository != null) {
			for (var u : usuarioSistemaRepository.findAll()) {
				if (u == null || !StringUtils.hasText(u.getUsername())) continue;
				String uKey = normalizarIdentidadTecnico(u.getUsername());
				aliasACanonico.put(uKey, uKey);
				canonicoANombreVisible.putIfAbsent(uKey, u.getUsername().trim());
				if (StringUtils.hasText(u.getNombreVisible())) {
					String nv = u.getNombreVisible().trim();
					String nvKey = normalizarIdentidadTecnico(nv);
					aliasACanonico.putIfAbsent(nvKey, uKey);
					if (nv.contains(" ") || !canonicoANombreVisible.get(uKey).contains(" ")) {
						canonicoANombreVisible.put(uKey, nv);
					}
				}
			}
		}

		List<String> rawResponsables = cerradas.stream()
				.map(TareaTecnica::getResponsable)
				.filter(StringUtils::hasText)
				.map(String::trim)
				.distinct()
				.toList();

		if (activeDirectoryDomainService != null && !rawResponsables.isEmpty()) {
			Map<String, String> adNombres = activeDirectoryDomainService.resolverNombresVisiblesCacheados(rawResponsables);
			for (Map.Entry<String, String> adEntry : adNombres.entrySet()) {
				if (!StringUtils.hasText(adEntry.getKey()) || !StringUtils.hasText(adEntry.getValue())) continue;
				String rKey = normalizarIdentidadTecnico(adEntry.getKey());
				String canon = aliasACanonico.getOrDefault(rKey, rKey);
				aliasACanonico.putIfAbsent(rKey, canon);
				String adName = adEntry.getValue().trim();
				aliasACanonico.putIfAbsent(normalizarIdentidadTecnico(adName), canon);
				String actual = canonicoANombreVisible.get(canon);
				if (actual == null || !actual.contains(" ")) {
					canonicoANombreVisible.put(canon, adName);
				}
			}
		}

		// Recopilar posibles usernames cortos (sin espacios) para cruzar con nombres completos históricos (ej. fmurad <-> Hector Farid Murad)
		java.util.Set<String> usernamesCortos = new java.util.LinkedHashSet<>();
		for (String canon : aliasACanonico.values()) {
			if (!canon.contains(" ") && !canon.equals("sin asignar")) {
				usernamesCortos.add(canon);
			}
		}
		for (String raw : rawResponsables) {
			String rKey = normalizarIdentidadTecnico(raw);
			if (!rKey.contains(" ") && !rKey.equals("sin asignar")) {
				usernamesCortos.add(aliasACanonico.getOrDefault(rKey, rKey));
			}
		}

		for (String raw : rawResponsables) {
			String rKey = normalizarIdentidadTecnico(raw);
			if (rKey.equals("sin asignar") || !rKey.contains(" ")) continue;
			if (aliasACanonico.containsKey(rKey)) continue;

			String[] tokens = rKey.split(" ");
			if (tokens.length < 2) continue;
			String apellido = tokens[tokens.length - 1];
			List<String> coincidencias = new ArrayList<>();
			for (String uCorto : usernamesCortos) {
				boolean match = false;
				for (int i = 0; i < tokens.length - 1; i++) {
					if (!tokens[i].isEmpty() && uCorto.equals(tokens[i].charAt(0) + apellido)) {
						match = true;
						break;
					}
				}
				if (match) {
					coincidencias.add(uCorto);
				}
			}
			if (coincidencias.size() == 1) {
				String uCanon = coincidencias.get(0);
				aliasACanonico.put(rKey, uCanon);
				String actual = canonicoANombreVisible.get(uCanon);
				if (actual == null || !actual.contains(" ")) {
					canonicoANombreVisible.put(uCanon, raw);
				}
			}
		}

		Map<String, List<TareaTecnica>> tareasPorTecnico = new java.util.LinkedHashMap<>();
		for (TareaTecnica t : cerradas) {
			String r = t.getResponsable();
			String rawClean = (r != null && !r.isBlank()) ? r.trim() : "Sin asignar";
			String rKey = normalizarIdentidadTecnico(rawClean);
			String canonKey = "sin asignar".equals(rKey)
					? "Sin asignar"
					: aliasACanonico.getOrDefault(rKey, rKey);
			canonicoANombreVisible.putIfAbsent(canonKey, rawClean);
			tareasPorTecnico.computeIfAbsent(canonKey, k -> new ArrayList<>()).add(t);
		}

		List<Map.Entry<String, List<TareaTecnica>>> ordenados = tareasPorTecnico.entrySet().stream()
				.sorted((e1, e2) -> Integer.compare(e2.getValue().size(), e1.getValue().size()))
				.toList();

		List<EstadisticasRendimientoTecnico.RendimientoTecnicoItem> items = new ArrayList<>();
		int colorIdx = 0;

		for (Map.Entry<String, List<TareaTecnica>> entry : ordenados) {
			String username = entry.getKey();
			List<TareaTecnica> tareasTecnico = entry.getValue();
			long count = tareasTecnico.size();
			String nombreVisible = "Sin asignar".equals(username)
					? "Sin asignar"
					: canonicoANombreVisible.getOrDefault(username, resolverNombreVisibleTecnico(username));
			double pctTotal = totalTareas > 0 ? Math.round(((count * 100.0) / totalTareas) * 10.0) / 10.0 : 0.0;
			double pctRealizadas = totalRealizadas > 0 ? Math.round(((count * 100.0) / totalRealizadas) * 10.0) / 10.0 : 0.0;
			String color = PALETA_COLORES.get(colorIdx % PALETA_COLORES.size());
			colorIdx++;

			List<EstadisticasRendimientoTecnico.DistribucionItem> fueros = calcularDistribucionFueros(tareasTecnico, count);
			List<EstadisticasRendimientoTecnico.DistribucionItem> usuarios = calcularDistribucionUsuarios(tareasTecnico, count);
			List<EstadisticasRendimientoTecnico.DistribucionItem> tipos = calcularDistribucionTipos(tareasTecnico, count);

			items.add(new EstadisticasRendimientoTecnico.RendimientoTecnicoItem(
					username,
					nombreVisible,
					count,
					pctTotal,
					pctRealizadas,
					color,
					fueros,
					usuarios,
					tipos
			));
		}

		EstadisticasRendimientoTecnico.RendimientoTecnicoItem lider = !items.isEmpty() ? items.get(0) : null;
		EstadisticasRendimientoTecnico.RendimientoTecnicoItem segundo = items.size() > 1 ? items.get(1) : null;

		List<TareaTecnica> tareasPendientes = tareaTecnicaRepository.buscarActivasParaVisor();
		List<EstadisticasRendimientoTecnico.DistribucionItem> pendFueros = calcularDistribucionFueros(tareasPendientes, totalPendientes);
		List<EstadisticasRendimientoTecnico.DistribucionItem> pendUsuarios = calcularDistribucionUsuarios(tareasPendientes, totalPendientes);
		List<EstadisticasRendimientoTecnico.DistribucionItem> pendTipos = calcularDistribucionTipos(tareasPendientes, totalPendientes);
		EstadisticasRendimientoTecnico.PendientesMetricas pendientesDetalle = new EstadisticasRendimientoTecnico.PendientesMetricas(
				totalPendientes,
				Math.round(porcentajePendientes * 10.0) / 10.0,
				pendFueros,
				pendUsuarios,
				pendTipos,
				countPendientes,
				countEnProceso
		);

		java.util.Set<String> telefonistas = new java.util.HashSet<>();
		telefonistas.add("telefonista");
		String nombreOperador = "Mesa de Entrada / Telefonía";
		if (usuarioSistemaRepository != null) {
			java.util.List<ar.gov.justiciajujuy.sanpedro.inventario.security.UsuarioSistema> usuariosTel = usuarioSistemaRepository.findActivosByRolTelefonista();
			for (var u : usuariosTel) {
				if (u.getUsername() != null && !u.getUsername().isBlank()) {
					telefonistas.add(u.getUsername().trim().toLowerCase());
				}
			}
			if (!usuariosTel.isEmpty()) {
				nombreOperador = usuariosTel.get(0).getNombreVisible();
			}
		}

		long telPeriodo = tareaTecnicaRepository.contarCreadasPorUsuariosYRango(telefonistas, desde, hasta);
		long telHoy = tareaTecnicaRepository.contarCreadasPorUsuariosYRango(telefonistas, hoy.atStartOfDay(), hoy.plusDays(1).atStartOfDay());
		long telTotal = tareaTecnicaRepository.contarCreadasPorUsuariosYRango(telefonistas, null, null);

		EstadisticasRendimientoTecnico.TelefonistaMetricas telefonistaMetricas =
				new EstadisticasRendimientoTecnico.TelefonistaMetricas(telPeriodo, telHoy, telTotal, nombreOperador);

		return new EstadisticasRendimientoTecnico(
				rangoNorm,
				totalTareas,
				totalRealizadas,
				totalPendientes,
				Math.round(porcentajeRealizadas * 10.0) / 10.0,
				Math.round(porcentajePendientes * 10.0) / 10.0,
				items,
				lider,
				segundo,
				telefonistaMetricas,
				pendientesDetalle
		);
	}

	private String resolverEtiquetaFuero(TareaTecnica t) {
		String f = t.getSolicitanteFuero();
		if (f != null && !f.isBlank()) return f.trim();
		if (t.getTipo() == TipoTareaTecnica.ALISTAMIENTO) return "Taller / Sistemas";
		return "Sin fuero";
	}

	private String resolverEtiquetaUsuario(TareaTecnica t) {
		String n = t.getSolicitanteNombre();
		if (n != null && !n.isBlank()) return n.trim();
		String u = t.getSolicitanteUsername();
		if (u != null && !u.isBlank()) return u.trim();
		if (t.getTipo() == TipoTareaTecnica.ALISTAMIENTO) return "Taller (Uso interno)";
		return "Sin solicitante";
	}

	private EstadisticasRendimientoTecnico.TareaResumenItem toTareaResumenItem(TareaTecnica t) {
		java.time.LocalDateTime refFecha = t.getCerradoEn() != null ? t.getCerradoEn() : t.getCreadoEn();
		String fechaStr = refFecha != null
				? refFecha.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
				: "";
		String equipoNombre = (t.getEquipo() != null && t.getEquipo().getNombre() != null)
				? t.getEquipo().getNombre()
				: "PC genérica";
		String respRaw = t.getResponsable();
		String respVisible = (respRaw != null && !respRaw.isBlank())
				? resolverNombreVisibleTecnico(respRaw.trim())
				: "Sin asignar";
		return new EstadisticasRendimientoTecnico.TareaResumenItem(
				t.getId(),
				t.getTitulo(),
				resolverEtiquetaUsuario(t),
				resolverEtiquetaFuero(t),
				equipoNombre,
				fechaStr,
				t.getEstado() != null ? t.getEstado().name() : "CERRADA",
				t.getObservacionesCierre(),
				respVisible
		);
	}

	private List<EstadisticasRendimientoTecnico.DistribucionItem> calcularDistribucionFueros(List<TareaTecnica> tareas, long total) {
		if (tareas == null || tareas.isEmpty() || total <= 0) {
			return List.of();
		}
		List<String> coloresFuero = List.of(
				"#0284c7", "#10b981", "#8b5cf6", "#f59e0b", "#ec4899", "#14b8a6", "#6366f1", "#84cc16", "#06b6d4", "#f43f5e"
		);
		Map<String, List<TareaTecnica>> fuerosGroup = tareas.stream()
				.collect(Collectors.groupingBy(this::resolverEtiquetaFuero));

		List<EstadisticasRendimientoTecnico.DistribucionItem> res = new ArrayList<>();
		int idx = 0;
		for (var entry : fuerosGroup.entrySet().stream()
				.sorted((a, b) -> Integer.compare(b.getValue().size(), a.getValue().size()))
				.toList()) {
			long count = entry.getValue().size();
			double pct = Math.round(((count * 100.0) / total) * 10.0) / 10.0;
			String color = coloresFuero.get(idx % coloresFuero.size());
			idx++;
			List<EstadisticasRendimientoTecnico.TareaResumenItem> resumenes = entry.getValue().stream()
					.limit(100)
					.map(this::toTareaResumenItem)
					.toList();
			res.add(new EstadisticasRendimientoTecnico.DistribucionItem(entry.getKey(), count, pct, color, resumenes));
		}
		return res;
	}

	private List<EstadisticasRendimientoTecnico.DistribucionItem> calcularDistribucionUsuarios(List<TareaTecnica> tareas, long total) {
		if (tareas == null || tareas.isEmpty() || total <= 0) {
			return List.of();
		}
		List<String> coloresUsuario = List.of(
				"#3b82f6", "#10b981", "#f59e0b", "#ec4899", "#8b5cf6", "#06b6d4", "#14b8a6", "#f97316", "#6366f1", "#84cc16"
		);
		Map<String, List<TareaTecnica>> usuariosGroup = tareas.stream()
				.collect(Collectors.groupingBy(this::resolverEtiquetaUsuario));

		List<EstadisticasRendimientoTecnico.DistribucionItem> res = new ArrayList<>();
		int idx = 0;
		for (var entry : usuariosGroup.entrySet().stream()
				.sorted((a, b) -> Integer.compare(b.getValue().size(), a.getValue().size()))
				.toList()) {
			long count = entry.getValue().size();
			double pct = Math.round(((count * 100.0) / total) * 10.0) / 10.0;
			String color = coloresUsuario.get(idx % coloresUsuario.size());
			idx++;
			List<EstadisticasRendimientoTecnico.TareaResumenItem> resumenes = entry.getValue().stream()
					.limit(100)
					.map(this::toTareaResumenItem)
					.toList();
			res.add(new EstadisticasRendimientoTecnico.DistribucionItem(entry.getKey(), count, pct, color, resumenes));
		}
		return res;
	}

	private List<EstadisticasRendimientoTecnico.DistribucionItem> calcularDistribucionTipos(List<TareaTecnica> tareas, long total) {
		if (tareas == null || tareas.isEmpty() || total <= 0) {
			return List.of();
		}
		List<String> coloresTipo = List.of(
				"#3b82f6", "#f97316", "#10b981", "#a855f7", "#eab308", "#06b6d4"
		);
		Map<String, Long> tiposMap = tareas.stream()
				.collect(Collectors.groupingBy(
						t -> t.getTipo() != null ? t.getTipo().getEtiqueta() : "Incidente",
						Collectors.counting()
				));

		List<EstadisticasRendimientoTecnico.DistribucionItem> res = new ArrayList<>();
		int idx = 0;
		for (var entry : tiposMap.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).toList()) {
			double pct = Math.round(((entry.getValue() * 100.0) / total) * 10.0) / 10.0;
			String color = coloresTipo.get(idx % coloresTipo.size());
			idx++;
			res.add(new EstadisticasRendimientoTecnico.DistribucionItem(entry.getKey(), entry.getValue(), pct, color));
		}
		return res;
	}

	private String normalizarIdentidadTecnico(String valor) {
		if (!StringUtils.hasText(valor)) {
			return "";
		}
		String sinAcentos = java.text.Normalizer.normalize(valor.trim(), java.text.Normalizer.Form.NFD)
				.replaceAll("\\p{M}", "");
		return sinAcentos.toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", " ");
	}

	private String resolverNombreVisibleTecnico(String username) {
		if (username == null || username.isBlank() || "Sin asignar".equalsIgnoreCase(username)) {
			return "Sin asignar";
		}
		if (usuarioSistemaRepository != null) {
			var opt = usuarioSistemaRepository.findByUsernameIgnoreCase(username);
			if (opt.isPresent() && StringUtils.hasText(opt.get().getNombreVisible())) {
				return opt.get().getNombreVisible().trim();
			}
		}
		return username;
	}

	@Transactional(readOnly = true)
	public List<TareaComentarioDetalle> comentarios(Long tareaId) {
		validarExistencia(tareaId);
		return comentarioRepository.findByTareaIdOrderByCreadoEnDescIdDesc(tareaId).stream()
				.map(this::toComentarioDetalle)
				.toList();
	}

	@Transactional(readOnly = true)
	public Map<Long, List<TareaComentarioDetalle>> comentariosPorTareas(Collection<Long> tareaIds) {
		if (tareaIds == null || tareaIds.isEmpty()) {
			return Map.of();
		}
		return comentarioRepository.buscarPorTareas(tareaIds).stream()
				.map(this::toComentarioDetalle)
				.collect(Collectors.groupingBy(TareaComentarioDetalle::tareaId));
	}

	@Transactional(readOnly = true)
	public List<StockDisponibleDetalle> stockDisponibleParaTareas() {
		return stockComponenteRepository.findByActivoTrueOrderByTipoAscDescripcionAsc().stream()
				.filter(componente -> componente.getEstado() == EstadoStockComponente.DISPONIBLE)
				.map(this::toStockDisponibleDetalle)
				.toList();
	}

	@Transactional(readOnly = true)
	public List<TareaStockUsoDetalle> stockUsado(Long tareaId) {
		validarExistencia(tareaId);
		return stockUsoRepository.findByTareaIdOrderByCreadoEnDescIdDesc(tareaId).stream()
				.map(this::toStockUsoDetalle)
				.sorted(Comparator.comparingInt(TareaStockUsoDetalle::ordenVisual)
						.thenComparing(TareaStockUsoDetalle::creadoEn, Comparator.nullsLast(Comparator.reverseOrder())))
				.toList();
	}

	@Transactional(readOnly = true)
	public Map<Long, List<TareaStockUsoDetalle>> stockUsadoPorTareas(Collection<Long> tareaIds) {
		if (tareaIds == null || tareaIds.isEmpty()) {
			return Map.of();
		}
		return stockUsoRepository.buscarPorTareas(tareaIds).stream()
				.collect(Collectors.groupingBy(
						uso -> uso.getTarea().getId(),
						Collectors.mapping(
								this::toStockUsoDetalle,
								Collectors.collectingAndThen(
										Collectors.toList(),
										list -> list.stream()
												.sorted(Comparator.comparingInt(TareaStockUsoDetalle::ordenVisual)
														.thenComparing(TareaStockUsoDetalle::creadoEn, Comparator.nullsLast(Comparator.reverseOrder())))
												.toList()))));
	}


	@Transactional
	public TareaTecnicaDetalle crear(GuardarTareaTecnicaCommand command) {
		TipoTareaTecnica tipo = command.tipo() == null ? TipoTareaTecnica.INCIDENTE : command.tipo();
		String creadoPor = textoOpcional(command.creadoPor());
		Equipo equipo = tipo == TipoTareaTecnica.ALISTAMIENTO && command.equipoId() == null
				? crearEquipoParaAlistamiento(command.codigoEquipo())
				: buscarEquipoParaTarea(command.equipoId());
		Solicitante solicitante = resolverSolicitante(tipo, command, equipo, null);
		// Trabajo interno: si nadie fue elegido, el responsable es quien lo carga (el tecnico que arma).
		String responsable = textoOpcional(command.responsable());
		if (responsable == null && tipo.esTrabajoInterno()) {
			responsable = creadoPor;
		}
		TareaTecnica tarea = new TareaTecnica(textoRequerido(command.titulo(), "titulo"));
		tarea.definirTipo(tipo);
		tarea.actualizarDatos(
				equipo,
				textoRequerido(command.titulo(), "titulo"),
				textoOpcional(command.descripcion()),
				solicitante.username(),
				solicitante.nombre(),
				solicitante.fuero(),
				command.prioridad() == null ? PrioridadTareaTecnica.MEDIA : command.prioridad(),
				responsable);
		if (tipo.esTrabajoInterno() && responsable != null) {
			// El tecnico ya esta trabajando en su propio armado: entra directo a su panel "En proceso".
			tarea.tomar(responsable);
		}
		tarea.marcarCreadoPor(creadoPor);
		TareaTecnica guardada = tareaTecnicaRepository.save(tarea);
		auditoriaService.registrar("TAREAS", "CREAR", "TareaTecnica", guardada.getId(),
				"Tarea tecnica (" + tipo + ") creada: " + guardada.getTitulo() + ".");
		avisoService.registrarCreacion(guardada);
		return toDetalle(guardada);
	}

	@Transactional
	public TareaTecnicaDetalle actualizar(Long id, GuardarTareaTecnicaCommand command) {
		TareaTecnica tarea = tareaTecnicaRepository.findById(id)
				.orElseThrow(() -> new TareaTecnicaNoEncontradaException(id));
		TipoTareaTecnica tipo = command.tipo() == null ? tarea.getTipo() : command.tipo();
		String responsableAnterior = textoOpcional(tarea.getResponsable());
		// Un alistamiento ya tiene su equipo en armado: no se reemplaza por la PC generica al editar.
		Equipo equipo = command.equipoId() == null && tipo == TipoTareaTecnica.ALISTAMIENTO && tarea.getEquipo() != null
				? tarea.getEquipo()
				: buscarEquipoParaTarea(command.equipoId());
		Solicitante solicitante = resolverSolicitante(tipo, command, equipo, tarea.getSolicitanteFuero());
		tarea.definirTipo(tipo);
		tarea.actualizarDatos(
				equipo,
				textoRequerido(command.titulo(), "titulo"),
				textoOpcional(command.descripcion()),
				solicitante.username(),
				solicitante.nombre(),
				solicitante.fuero(),
				command.prioridad() == null ? PrioridadTareaTecnica.MEDIA : command.prioridad(),
				textoOpcional(command.responsable()));
		auditoriaService.registrar("TAREAS", "ACTUALIZAR", "TareaTecnica", tarea.getId(),
				"Tarea tecnica " + tarea.getId() + " actualizada.");
		String responsableNuevo = textoOpcional(tarea.getResponsable());
		if (responsableNuevo != null
				&& (responsableAnterior == null || !responsableAnterior.equalsIgnoreCase(responsableNuevo))) {
			// Una tarea libre puede nacer desde mesa telefonica y asignarse despues: avisamos solo al tecnico elegido.
			avisoService.registrarAsignacion(tarea, textoOpcional(command.creadoPor()));
		}
		return toDetalle(tarea);
	}

	/**
	 * Resuelve quien pidio el trabajo. Incidentes y solicitudes exigen un solicitante real;
	 * el trabajo interno del taller lo registra a nombre del taller si no se informa otro.
	 */
	private Solicitante resolverSolicitante(TipoTareaTecnica tipo, GuardarTareaTecnicaCommand command,
			Equipo equipo, String fueroPrevio) {
		if (tipo.esTrabajoInterno() && !StringUtils.hasText(command.solicitanteUsername())) {
			return new Solicitante(null, TipoTareaTecnica.SOLICITANTE_TALLER, TipoTareaTecnica.SOLICITANTE_TALLER);
		}
		if (TipoTareaTecnica.esSolicitanteInternoSistemas(command.solicitanteUsername())
				|| TipoTareaTecnica.esSolicitanteInternoSistemas(command.solicitanteNombre())) {
			String fueroInterno = StringUtils.hasText(command.solicitanteFuero())
					&& !"Sin fuero informado".equalsIgnoreCase(command.solicitanteFuero().trim())
					? command.solicitanteFuero().trim()
					: TipoTareaTecnica.SOLICITANTE_SISTEMAS_FUERO;
			return new Solicitante(
					TipoTareaTecnica.SOLICITANTE_SISTEMAS_USERNAME,
					TipoTareaTecnica.SOLICITANTE_SISTEMAS_NOMBRE,
					fueroInterno);
		}
		String solicitanteUsername = textoRequerido(command.solicitanteUsername(), "solicitante");
		validarSolicitanteEnAd(solicitanteUsername);
		String solicitanteFuero = StringUtils.hasText(command.solicitanteFuero()) ? command.solicitanteFuero().trim() : null;
		if (!StringUtils.hasText(solicitanteFuero) || "Sin fuero informado".equalsIgnoreCase(solicitanteFuero)) {
			String fueroAd = activeDirectoryDomainService.obtenerFueroDeUsuario(solicitanteUsername);
			if (StringUtils.hasText(fueroAd)) {
				solicitanteFuero = fueroAd;
			} else if (StringUtils.hasText(fueroPrevio)) {
				solicitanteFuero = fueroPrevio;
			}
		}
		if ((!StringUtils.hasText(solicitanteFuero) || "Sin fuero informado".equalsIgnoreCase(solicitanteFuero))
				&& equipo != null && StringUtils.hasText(equipo.getFuero())) {
			solicitanteFuero = equipo.getFuero();
		}
		if (!StringUtils.hasText(solicitanteFuero)) {
			solicitanteFuero = "Sin fuero informado";
		}
		String solicitanteNombre = StringUtils.hasText(command.solicitanteNombre())
				? command.solicitanteNombre().trim()
				: solicitanteUsername;
		return new Solicitante(solicitanteUsername, solicitanteNombre, solicitanteFuero);
	}

	private Equipo crearEquipoParaAlistamiento(String codigoEquipo) {
		// Reutiliza el alta de taller existente (ARMADO-001, ARMADO-002...) que ya registra el movimiento.
		Long equipoId = equipoService.crearEquipoEnTaller(textoOpcional(codigoEquipo)).id();
		return buscarEquipoOpcional(equipoId);
	}

	private record Solicitante(String username, String nombre, String fuero) {
	}

	@Transactional
	public TareaTecnicaDetalle tomar(Long id, String responsable) {
		TareaTecnica tarea = tareaTecnicaRepository.buscarParaTomar(id)
				.orElseThrow(() -> new TareaTecnicaNoEncontradaException(id));
		if (tarea.getEstado() == EstadoTareaTecnica.CERRADA || tarea.getEstado() == EstadoTareaTecnica.CANCELADA) {
			throw new TareaTecnicaFinalizadaException(id);
		}
		String responsableNormalizado = textoRequerido(responsable, "responsable");
		if (StringUtils.hasText(tarea.getResponsable()) && !tarea.getResponsable().equalsIgnoreCase(responsableNormalizado)) {
			throw new TareaTecnicaYaAsignadaException(id, tarea.getResponsable());
		}
		tarea.tomar(responsableNormalizado);
		auditoriaService.registrar("TAREAS", "TOMAR", "TareaTecnica", tarea.getId(),
				"Tarea tecnica " + tarea.getId() + " tomada por " + responsableNormalizado + ".");
		avisoService.registrarAsignacion(tarea, responsableNormalizado);
		return toDetalle(tarea);
	}

	@Transactional
	public TareaTecnicaDetalle soltar(Long id, String autor) {
		TareaTecnica tarea = tareaTecnicaRepository.findById(id)
				.orElseThrow(() -> new TareaTecnicaNoEncontradaException(id));
		if (tarea.getEstado() != EstadoTareaTecnica.EN_PROCESO) {
			throw new IllegalStateException("Solo se pueden soltar tareas en proceso");
		}
		String responsableAnterior = tarea.getResponsable();
		tarea.soltar();
		auditoriaService.registrar("TAREAS", "SOLTAR", "TareaTecnica", tarea.getId(),
				"Tarea tecnica " + tarea.getId() + " soltada por " + autor + ". Responsable anterior: " + responsableAnterior + ".");
		return toDetalle(tarea);
	}

	@Transactional
	public TareaTecnicaDetalle reasignarEquipo(Long id, Long equipoDestinoId, String usuario) {
		TareaTecnica tarea = tareaTecnicaRepository.findById(id)
				.orElseThrow(() -> new TareaTecnicaNoEncontradaException(id));
		Equipo equipoDestino = buscarEquipoOpcional(equipoDestinoId);
		if (EQUIPO_GENERICO_NOMBRE.equalsIgnoreCase(equipoDestino.getNombre())) {
			throw new IllegalArgumentException("La tarea ya se encuentra en la PC generica auxiliar.");
		}
		tarea.reasignarEquipo(equipoDestino);
		auditoriaService.registrar("TAREAS", "REASIGNAR_EQUIPO", "TareaTecnica", tarea.getId(),
				"Tarea tecnica " + tarea.getId() + " reasignada al equipo " + equipoDestino.getNombre()
						+ " por " + textoOpcional(usuario) + ".");
		return toDetalle(tarea);
	}

	@Transactional
	public TareaTecnicaDetalle cambiarEstado(Long id, CambiarEstadoTareaCommand command) {
		return cambiarEstado(id, command, null);
	}

	@Transactional
	public TareaTecnicaDetalle cambiarEstado(Long id, CambiarEstadoTareaCommand command, String autor) {
		TareaTecnica tarea = tareaTecnicaRepository.findById(id)
				.orElseThrow(() -> new TareaTecnicaNoEncontradaException(id));
		EstadoTareaTecnica estado = command.estado() == null ? EstadoTareaTecnica.PENDIENTE : command.estado();
		
		String observaciones = command.observacionesCierre();
		if ((estado == EstadoTareaTecnica.CERRADA || estado == EstadoTareaTecnica.CANCELADA) 
				&& !org.springframework.util.StringUtils.hasText(observaciones)) {
			observaciones = estado == EstadoTareaTecnica.CANCELADA 
					? "Cancelada por el administrador." 
					: "Tarea finalizada.";
		}
		
		tarea.cambiarEstado(estado, textoOpcional(observaciones));
		auditoriaService.registrar("TAREAS", "CAMBIAR_ESTADO", "TareaTecnica", tarea.getId(),
				"Tarea tecnica " + tarea.getId() + " cambio a " + estado + ".");
		if (estado == EstadoTareaTecnica.CERRADA) {
			liberarEquipoAlistado(tarea, autor);
		}
		avisoService.registrarCambioEstado(tarea, textoOpcional(autor));
		return toDetalle(tarea);
	}

	/**
	 * Cerrar un alistamiento acredita el trabajo al tecnico y deja el equipo DISPONIBLE en taller.
	 * La espera hasta la entrega la guarda el equipo, no la tarea.
	 */
	private void liberarEquipoAlistado(TareaTecnica tarea, String autor) {
		Equipo equipo = tarea.getEquipo();
		if (tarea.getTipo() != TipoTareaTecnica.ALISTAMIENTO || equipo == null
				|| EQUIPO_GENERICO_NOMBRE.equalsIgnoreCase(equipo.getNombre())) {
			return;
		}
		if (equipo.marcarDisponibleEnTaller()) {
			auditoriaService.registrar("EQUIPOS", "DISPONIBLE_EN_TALLER", "Equipo", equipo.getId(),
					"Equipo " + equipo.getNombre() + " listo y disponible en taller (tarea #" + tarea.getId()
							+ " cerrada por " + textoOpcional(autor) + ").");
		}
	}

	@Transactional
	public TareaComentarioDetalle comentar(Long id, AgregarComentarioTareaCommand command) {
		TareaTecnica tarea = tareaTecnicaRepository.findById(id)
				.orElseThrow(() -> new TareaTecnicaNoEncontradaException(id));
		TareaTecnicaComentario comentario = comentarioRepository.save(new TareaTecnicaComentario(
				tarea,
				textoRequerido(command.autor(), "autor"),
				textoRequerido(command.comentario(), "comentario")));
		auditoriaService.registrar("TAREAS", "COMENTAR", "TareaTecnica", tarea.getId(),
				"Comentario agregado a tarea tecnica " + tarea.getId() + ".");
		avisoService.registrarComentario(tarea, comentario.getAutor());
		return toComentarioDetalle(comentario);
	}

	@Transactional
	public TareaStockUsoDetalle registrarUsoStock(Long id, RegistrarUsoStockCommand command) {
		TareaTecnica tarea = tareaTecnicaRepository.findById(id)
				.orElseThrow(() -> new TareaTecnicaNoEncontradaException(id));
		StockComponente componente = stockComponenteRepository.findById(command.stockComponenteId())
				.orElseThrow(() -> new StockComponenteNoEncontradoException(command.stockComponenteId()));
		if (!componente.isActivo() || componente.getEstado() != EstadoStockComponente.DISPONIBLE) {
			throw new StockComponenteNoDisponibleParaTareaException(command.stockComponenteId());
		}
		componente.reservar();
		TareaStockUso uso = stockUsoRepository.save(new TareaStockUso(
				tarea,
				componente,
				textoRequerido(command.registradoPor(), "registradoPor"),
				textoOpcional(command.observacion())));
		auditoriaService.registrar("TAREAS", "USAR_STOCK", "TareaTecnica", tarea.getId(),
				"Tarea tecnica " + tarea.getId() + " reservo stock #" + componente.getId() + " (" + componente.getDescripcion() + ").");
		avisoService.registrarStockUsado(tarea, command.registradoPor());
		return toStockUsoDetalle(uso);
	}

	@Transactional
	public TareaTecnicaDetalle instalarStockReservadoEnEquipo(Long tareaId, Long usoStockId,
			InstalarStockReservadoCommand command) {
		TareaTecnica tarea = tareaTecnicaRepository.findById(tareaId)
				.orElseThrow(() -> new TareaTecnicaNoEncontradaException(tareaId));
		TareaStockUso uso = stockUsoRepository.findByIdAndTareaId(usoStockId, tareaId)
				.orElseThrow(() -> new TareaStockUsoNoEncontradoException(usoStockId));
		StockComponente componente = uso.getStockComponente();
		if (!componente.isActivo() || componente.getEstado() != EstadoStockComponente.RESERVADO) {
			throw new StockComponenteNoDisponibleParaTareaException(componente.getId());
		}
		Equipo equipoDestino = buscarEquipoOpcional(command.equipoId());
		if (EQUIPO_GENERICO_NOMBRE.equalsIgnoreCase(equipoDestino.getNombre())) {
			throw new TareaEquipoGenericoException(tareaId);
		}
		componenteService.instalarReservadoDesdeTarea(equipoDestino.getId(), componente.getId(),
				command.ubicacion(), tareaId);
		tarea.reasignarEquipo(equipoDestino);
		auditoriaService.registrar("TAREAS", "INSTALAR_STOCK_EN_EQUIPO", "TareaTecnica", tarea.getId(),
				"Tarea tecnica " + tarea.getId() + " instalo stock #" + componente.getId()
						+ " en equipo " + equipoDestino.getNombre() + " por " + textoOpcional(command.registradoPor()) + ".");
		return toDetalle(tarea);
	}

	@Transactional
	public void eliminar(Long id) {
		TareaTecnica tarea = tareaTecnicaRepository.findById(id)
				.orElseThrow(() -> new TareaTecnicaNoEncontradaException(id));
		String titulo = tarea.getTitulo();
		comentarioRepository.deleteByTareaId(id);
		tareaTecnicaRepository.delete(tarea);
		auditoriaService.registrar("TAREAS", "ELIMINAR", "TareaTecnica", id,
				"Tarea técnica " + id + " (" + titulo + ") eliminada.");
	}

	private Equipo buscarEquipoOpcional(Long equipoId) {
		if (equipoId == null) {
			return null;
		}
		return equipoRepository.findById(equipoId)
				.orElseThrow(() -> new EquipoNoEncontradoException(equipoId));
	}

	private Equipo buscarEquipoParaTarea(Long equipoId) {
		if (equipoId != null) {
			return buscarEquipoOpcional(equipoId);
		}
		return equipoRepository.findByNombreIgnoreCase(EQUIPO_GENERICO_NOMBRE)
				.orElseGet(() -> equipoRepository.save(new Equipo(EQUIPO_GENERICO_NOMBRE, "Sin fuero informado")));
	}

	private void validarExistencia(Long tareaId) {
		if (!tareaTecnicaRepository.existsById(tareaId)) {
			throw new TareaTecnicaNoEncontradaException(tareaId);
		}
	}

	private void validarSolicitanteEnAd(String solicitanteUsername) {
		if (TipoTareaTecnica.esSolicitanteInternoSistemas(solicitanteUsername)) {
			return;
		}
		if (!activeDirectoryDomainService.ldapHabilitado()) {
			return;
		}
		if (!activeDirectoryDomainService.existeUsuario(solicitanteUsername)) {
			throw new SolicitanteDominioNoEncontradoException(solicitanteUsername);
		}
	}

	private TareaTecnicaDetalle toDetalle(TareaTecnica tarea) {
		Equipo equipo = tarea.getEquipo();
		String solicitanteFuero = tarea.getSolicitanteFuero();
		if ((!StringUtils.hasText(solicitanteFuero) || "Sin fuero informado".equalsIgnoreCase(solicitanteFuero))
				&& StringUtils.hasText(tarea.getSolicitanteUsername())) {
			if (TipoTareaTecnica.esSolicitanteInternoSistemas(tarea.getSolicitanteUsername())) {
				solicitanteFuero = TipoTareaTecnica.SOLICITANTE_SISTEMAS_FUERO;
			} else {
				// Solo lectura de caché en memoria: evita N+1 llamadas LDAP al listar cientos de tareas en producción.
				String fueroAd = activeDirectoryDomainService.obtenerFueroDeUsuarioEnCache(tarea.getSolicitanteUsername());
				if (StringUtils.hasText(fueroAd)) {
					solicitanteFuero = fueroAd;
				}
			}
		}
		return new TareaTecnicaDetalle(
				tarea.getId(),
				equipo == null ? null : equipo.getId(),
				equipo == null ? null : equipo.getNombre(),
				tarea.getTitulo(),
				tarea.getDescripcion(),
				tarea.getSolicitanteUsername(),
				tarea.getSolicitanteNombre(),
				solicitanteFuero,
				tarea.getEstado(),
				tarea.getPrioridad(),
				tarea.getResponsable(),
				tarea.getCreadoPor(),
				tarea.getObservacionesCierre(),
				(tarea.getCreadoEn() != null && tarea.getCreadoEn().isAfter(java.time.LocalDateTime.now())) ? java.time.LocalDateTime.now() : tarea.getCreadoEn(),
				tarea.getCerradoEn(),
				tarea.getTipo(),
				equipo == null ? null : equipo.getEstadoCiclo());
	}

	private TareaComentarioDetalle toComentarioDetalle(TareaTecnicaComentario comentario) {
		return new TareaComentarioDetalle(
				comentario.getId(),
				comentario.getTarea().getId(),
				comentario.getAutor(),
				comentario.getComentario(),
				comentario.getCreadoEn());
	}

	private StockDisponibleDetalle toStockDisponibleDetalle(StockComponente componente) {
		return new StockDisponibleDetalle(
				componente.getId(),
				componente.getTipo().name(),
				componente.getEstado().name(),
				componente.getDescripcion(),
				componente.getMarca(),
				componente.getModelo(),
				componente.getSerial(),
				componente.getCapacidad(),
				componente.getUbicacion());
	}

	private TareaStockUsoDetalle toStockUsoDetalle(TareaStockUso uso) {
		StockComponente componente = uso.getStockComponente();
		return new TareaStockUsoDetalle(
				uso.getId(),
				componente.getId(),
				componente.getTipo().name(),
				componente.getDescripcion(),
				componente.getMarca(),
				componente.getModelo(),
				componente.getSerial(),
				componente.getCapacidad(),
				componente.getEstado().name(),
				uso.getRegistradoPor(),
				uso.getObservacion(),
				uso.getDesvinculadoEn(),
				uso.getDesvinculadoPor(),
				uso.getDesvinculacionMotivo(),
				uso.getDesvinculadoEquipoNombre(),
				uso.getCreadoEn());
	}

	private String textoOpcional(String valor) {
		return StringUtils.hasText(valor) ? valor.trim() : null;
	}

	private String textoRequerido(String valor, String campo) {
		if (!StringUtils.hasText(valor)) {
			throw new IllegalArgumentException("El campo " + campo + " es obligatorio.");
		}
		return valor.trim();
	}

	public record GuardarTareaTecnicaCommand(
			Long equipoId,
			String titulo,
			String descripcion,
			String solicitanteUsername,
			String solicitanteNombre,
			String solicitanteFuero,
			PrioridadTareaTecnica prioridad,
			String responsable,
			String creadoPor,
			TipoTareaTecnica tipo,
			String codigoEquipo) {

		/** Compatibilidad: altas sin tipo explicito siguen siendo incidentes. */
		public GuardarTareaTecnicaCommand(Long equipoId, String titulo, String descripcion,
				String solicitanteUsername, String solicitanteNombre, String solicitanteFuero,
				PrioridadTareaTecnica prioridad, String responsable, String creadoPor) {
			this(equipoId, titulo, descripcion, solicitanteUsername, solicitanteNombre, solicitanteFuero,
					prioridad, responsable, creadoPor, TipoTareaTecnica.INCIDENTE, null);
		}
	}

	public record CambiarEstadoTareaCommand(
			EstadoTareaTecnica estado,
			String observacionesCierre) {
	}

	public record AgregarComentarioTareaCommand(
			String autor,
			String comentario) {
	}

	public record RegistrarUsoStockCommand(
			Long stockComponenteId,
			String registradoPor,
			String observacion) {
	}

	public record InstalarStockReservadoCommand(
			Long equipoId,
			String ubicacion,
			String registradoPor) {
	}

	public record TareaTecnicaDetalle(
			Long id,
			Long equipoId,
			String equipoNombre,
			String titulo,
			String descripcion,
			String solicitanteUsername,
			String solicitanteNombre,
			String solicitanteFuero,
			EstadoTareaTecnica estado,
			PrioridadTareaTecnica prioridad,
			String responsable,
			String creadoPor,
			String observacionesCierre,
			LocalDateTime creadoEn,
			LocalDateTime cerradoEn,
			TipoTareaTecnica tipo,
			EstadoCicloEquipo equipoEstadoCiclo) {

		public boolean esTrabajoInterno() {
			return tipo != null && tipo.esTrabajoInterno();
		}

		public boolean tieneDescripcionDiferente() {
			if (descripcion == null || descripcion.isBlank()) {
				return false;
			}
			return titulo == null || !descripcion.trim().equalsIgnoreCase(titulo.trim());
		}

		public boolean tieneCierreDiferente() {
			if (observacionesCierre == null || observacionesCierre.isBlank()) {
				return false;
			}
			return titulo == null || !observacionesCierre.trim().equalsIgnoreCase(titulo.trim());
		}
	}

	public record TareaComentarioDetalle(
			Long id,
			Long tareaId,
			String autor,
			String comentario,
			LocalDateTime creadoEn) {
	}

	public record StockDisponibleDetalle(
			Long id,
			String tipo,
			String estado,
			String descripcion,
			String marca,
			String modelo,
			String serial,
			String capacidad,
			String ubicacion) {
	}

	public record TareaStockUsoDetalle(
			Long id,
			Long stockComponenteId,
			String tipo,
			String descripcion,
			String marca,
			String modelo,
			String serial,
			String capacidad,
			String estadoStock,
			String registradoPor,
			String observacion,
			LocalDateTime desvinculadoEn,
			String desvinculadoPor,
			String desvinculacionMotivo,
			String desvinculadoEquipoNombre,
			LocalDateTime creadoEn) {

		public boolean devueltoAStock() {
			return "DISPONIBLE".equals(estadoStock);
		}

		public boolean instaladoVigente() {
			return "ASIGNADO".equals(estadoStock);
		}

		public boolean mostrarAvisoDesvinculacion() {
			return desvinculadoEn != null || devueltoAStock();
		}

		public String etiquetaEstadoTarea() {
			if (devueltoAStock()) {
				return "Devuelto a stock";
			}
			if (instaladoVigente()) {
				return "Instalado/asignado vigente";
			}
			if ("RESERVADO".equals(estadoStock)) {
				return "Reservado para tarea";
			}
			return "Stock usado";
		}

		public String estadoCssClass() {
			if (devueltoAStock()) {
				return "is-returned";
			}
			if (instaladoVigente()) {
				return "is-active";
			}
			if ("RESERVADO".equals(estadoStock)) {
				return "is-reserved";
			}
			return "is-neutral";
		}

		public int ordenVisual() {
			if (instaladoVigente()) {
				return 0;
			}
			if ("RESERVADO".equals(estadoStock)) {
				return 1;
			}
			if (devueltoAStock()) {
				return 2;
			}
			return 3;
		}

		public String equipoDesvinculadoTexto() {
			return StringUtils.hasText(desvinculadoEquipoNombre) ? desvinculadoEquipoNombre : "un equipo";
		}

		public String usuarioDesvinculadoTexto() {
			return StringUtils.hasText(desvinculadoPor) ? desvinculadoPor : "usuario no informado";
		}

		public String motivoDesvinculacionTexto() {
			return StringUtils.hasText(desvinculacionMotivo) ? desvinculacionMotivo : "sin motivo informado";
		}
	}

	public record ResumenTareas(
			long total,
			long pendientes,
			long enProceso,
			long realizadasHoy,
			long creadasHoy) {
	}

	public static class TareaTecnicaNoEncontradaException extends RuntimeException {
		public TareaTecnicaNoEncontradaException(Long id) {
			super("Tarea tecnica no encontrada: " + id);
		}
	}

	public static class TareaTecnicaYaAsignadaException extends RuntimeException {
		public TareaTecnicaYaAsignadaException(Long id, String responsable) {
			super("Tarea tecnica " + id + " ya asignada a " + responsable + ".");
		}
	}

	@org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CONFLICT)
	public static class TareaTecnicaFinalizadaException extends RuntimeException {
		public TareaTecnicaFinalizadaException(Long id) {
			super("La tarea " + id + " esta finalizada y no se puede tomar.");
		}
	}

	public static class EquipoNoEncontradoException extends RuntimeException {
		public EquipoNoEncontradoException(Long id) {
			super("Equipo no encontrado: " + id);
		}
	}

	public static class StockComponenteNoEncontradoException extends RuntimeException {
		public StockComponenteNoEncontradoException(Long id) {
			super("Componente de stock no encontrado: " + id);
		}
	}

	public static class TareaStockUsoNoEncontradoException extends RuntimeException {
		public TareaStockUsoNoEncontradoException(Long id) {
			super("Uso de stock en tarea no encontrado: " + id);
		}
	}

	public static class StockComponenteNoDisponibleParaTareaException extends RuntimeException {
		public StockComponenteNoDisponibleParaTareaException(Long id) {
			super("Componente de stock no disponible para tarea: " + id);
		}
	}

	public static class StockComponenteNoReservadoException extends RuntimeException {
		public StockComponenteNoReservadoException(Long id) {
			super("El componente de stock " + id + " no está en estado RESERVADO y no puede instalarse.");
		}
	}

	public static class StockUsoNoEncontradoException extends RuntimeException {
		public StockUsoNoEncontradoException(Long id) {
			super("Uso de stock no encontrado: " + id);
		}
	}

	@org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY)
	public static class TareaEquipoGenericoException extends RuntimeException {
		public TareaEquipoGenericoException(Long tareaId) {
			super("La tarea " + tareaId + " está asociada a la PC genérica. Reasignela a un equipo real antes de instalar.");
		}
	}

	@org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY)
	public static class SolicitanteDominioNoEncontradoException extends RuntimeException {
		public SolicitanteDominioNoEncontradoException(String username) {
			super("El usuario solicitante no existe en Active Directory: " + username);
		}
	}
}
