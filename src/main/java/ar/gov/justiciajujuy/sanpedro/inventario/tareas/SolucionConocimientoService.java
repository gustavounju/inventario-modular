package ar.gov.justiciajujuy.sanpedro.inventario.tareas;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import ar.gov.justiciajujuy.sanpedro.inventario.auditoria.AuditoriaService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * SPEC-013: Servicio de Base de Conocimiento y Buscador de Soluciones del Taller.
 * Opera 100% sobre BD local sin consultas LDAP (ADR-010).
 */
@Service
public class SolucionConocimientoService {

	private static final Set<String> STOPWORDS = Set.of(
			"el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "al",
			"en", "con", "por", "para", "sin", "que", "se", "no", "si", "su", "sus",
			"esta", "este", "esto", "muy", "mas", "pero", "como", "cuando", "donde"
	);
	private static final int MAX_HISTORIAL_RESULTADOS = 30;
	private static final int MAX_HISTORIAL_EXPLORAR = 400;

	private final SolucionConocimientoRepository solucionRepository;
	private final TareaTecnicaRepository tareaRepository;
	private final TareaTecnicaComentarioRepository comentarioRepository;
	private final AuditoriaService auditoriaService;

	public SolucionConocimientoService(
			SolucionConocimientoRepository solucionRepository,
			TareaTecnicaRepository tareaRepository,
			TareaTecnicaComentarioRepository comentarioRepository,
			AuditoriaService auditoriaService) {
		this.solucionRepository = solucionRepository;
		this.tareaRepository = tareaRepository;
		this.comentarioRepository = comentarioRepository;
		this.auditoriaService = auditoriaService;
	}

	@Transactional(readOnly = true)
	public List<SolucionDetalle> buscarSoluciones(String query, CategoriaSolucion categoria) {
		List<SolucionConocimiento> base = (categoria != null)
				? solucionRepository.findByCategoriaOrderByVecesUtilDescActualizadoEnDesc(categoria)
				: solucionRepository.findAllByOrderByVecesUtilDescActualizadoEnDesc();

		List<String> tokens = extraerTokens(query);
		String fraseNorm = normalizarTexto(query);

		if (tokens.isEmpty()) {
			return base.stream().map(this::toDetalle).toList();
		}

		record ScoredSolucion(SolucionConocimiento entity, int score) {}

		return base.stream()
				.map(s -> new ScoredSolucion(s, puntuarSolucion(s, fraseNorm, tokens)))
				.filter(sc -> sc.score() > 0)
				.sorted(Comparator.comparingInt(ScoredSolucion::score).reversed()
						.thenComparingInt(sc -> -sc.entity().getVecesUtil())
						.thenComparing(sc -> sc.entity().getActualizadoEn(), Comparator.nullsLast(Comparator.reverseOrder())))
				.map(sc -> toDetalle(sc.entity()))
				.toList();
	}

	@Transactional(readOnly = true)
	public List<HistorialResueltoItem> buscarHistorialResuelto(String query) {
		List<String> tokens = extraerTokens(query);
		String fraseNorm = normalizarTexto(query);

		List<TareaTecnica> cerradas = tareaRepository.buscarCerradasRecientes(
				PageRequest.of(0, tokens.isEmpty() ? MAX_HISTORIAL_RESULTADOS : MAX_HISTORIAL_EXPLORAR));

		if (cerradas.isEmpty()) {
			return List.of();
		}

		List<Long> ids = cerradas.stream().map(TareaTecnica::getId).toList();
		Map<Long, List<String>> comentariosPorTarea = new LinkedHashMap<>();
		for (TareaTecnicaComentario c : comentarioRepository.buscarPorTareas(ids)) {
			Long tId = c.getTarea().getId();
			comentariosPorTarea.computeIfAbsent(tId, k -> new ArrayList<>())
					.add((StringUtils.hasText(c.getAutor()) ? c.getAutor() + ": " : "") + c.getComentario());
		}

		if (tokens.isEmpty()) {
			return cerradas.stream()
					.limit(MAX_HISTORIAL_RESULTADOS)
					.map(t -> toHistorialItem(t, comentariosPorTarea.getOrDefault(t.getId(), List.of())))
					.toList();
		}

		record ScoredTarea(TareaTecnica tarea, List<String> comentarios, int score) {}

		return cerradas.stream()
				.map(t -> {
					List<String> comms = comentariosPorTarea.getOrDefault(t.getId(), List.of());
					int score = puntuarTareaCerrada(t, comms, fraseNorm, tokens);
					return new ScoredTarea(t, comms, score);
				})
				.filter(st -> st.score() > 0)
				.sorted(Comparator.comparingInt(ScoredTarea::score).reversed()
						.thenComparing(st -> st.tarea().getCerradoEn(), Comparator.nullsLast(Comparator.reverseOrder())))
				.limit(MAX_HISTORIAL_RESULTADOS)
				.map(st -> toHistorialItem(st.tarea(), st.comentarios()))
				.toList();
	}

	@Transactional
	public SolucionDetalle crear(GuardarSolucionCommand command, String usuario) {
		String titulo = validarTextoRequerido(command.titulo(), "título", 180);
		String sintoma = validarTextoRequerido(command.sintoma(), "síntoma o problema", 1000);
		String solucion = validarTextoRequerido(command.solucion(), "solución", 3000);
		String etiquetas = limpiarOpcional(command.etiquetas(), 300);
		String autor = StringUtils.hasText(usuario) ? usuario.trim() : "sistema";

		SolucionConocimiento entity = new SolucionConocimiento(
				titulo,
				command.categoria() == null ? CategoriaSolucion.OTROS : command.categoria(),
				sintoma,
				solucion,
				etiquetas,
				command.tareaOrigenId(),
				autor);
		SolucionConocimiento guardada = solucionRepository.save(entity);
		auditoriaService.registrar("TAREAS", "CREAR_SOLUCION", "SolucionConocimiento", guardada.getId(),
				"Solución creada: " + guardada.getTitulo());
		return toDetalle(guardada);
	}

	@Transactional
	public SolucionDetalle actualizar(Long id, GuardarSolucionCommand command, String usuario) {
		SolucionConocimiento entity = solucionRepository.findById(id)
				.orElseThrow(() -> new SolucionNoEncontradaException(id));
		String titulo = validarTextoRequerido(command.titulo(), "título", 180);
		String sintoma = validarTextoRequerido(command.sintoma(), "síntoma o problema", 1000);
		String solucion = validarTextoRequerido(command.solucion(), "solución", 3000);
		String etiquetas = limpiarOpcional(command.etiquetas(), 300);
		String editor = StringUtils.hasText(usuario) ? usuario.trim() : "sistema";

		entity.actualizar(titulo, command.categoria(), sintoma, solucion, etiquetas, editor);
		auditoriaService.registrar("TAREAS", "EDITAR_SOLUCION", "SolucionConocimiento", entity.getId(),
				"Solución actualizada: " + entity.getTitulo());
		return toDetalle(entity);
	}

	@Transactional
	public SolucionDetalle marcarUtil(Long id) {
		SolucionConocimiento entity = solucionRepository.findById(id)
				.orElseThrow(() -> new SolucionNoEncontradaException(id));
		entity.registrarUtil();
		return toDetalle(entity);
	}

	@Transactional
	public void eliminar(Long id, String usuario) {
		SolucionConocimiento entity = solucionRepository.findById(id)
				.orElseThrow(() -> new SolucionNoEncontradaException(id));
		String titulo = entity.getTitulo();
		solucionRepository.delete(entity);
		auditoriaService.registrar("TAREAS", "ELIMINAR_SOLUCION", "SolucionConocimiento", id,
				"Solución eliminada por " + usuario + ": " + titulo);
	}

	private int puntuarSolucion(SolucionConocimiento s, String fraseNorm, List<String> tokens) {
		String titulo = normalizarTexto(s.getTitulo());
		String etiquetas = normalizarTexto(s.getEtiquetas());
		String sintoma = normalizarTexto(s.getSintoma());
		String solucion = normalizarTexto(s.getSolucion());
		String categoria = normalizarTexto(s.getCategoria() != null ? s.getCategoria().getEtiqueta() : "");

		int score = 0;
		if (fraseNorm.length() >= 3) {
			if (titulo.contains(fraseNorm)) score += 30;
			if (etiquetas.contains(fraseNorm)) score += 20;
			if (sintoma.contains(fraseNorm)) score += 15;
			if (solucion.contains(fraseNorm)) score += 12;
		}
		int matchedTokens = 0;
		for (String tok : tokens) {
			boolean hit = false;
			if (titulo.contains(tok)) { score += 12; hit = true; }
			if (etiquetas.contains(tok)) { score += 10; hit = true; }
			if (categoria.contains(tok)) { score += 6; hit = true; }
			if (sintoma.contains(tok)) { score += 6; hit = true; }
			if (solucion.contains(tok)) { score += 5; hit = true; }
			if (hit) matchedTokens++;
		}
		if (matchedTokens == tokens.size() && tokens.size() > 1) {
			score += 20;
		}
		return score;
	}

	private int puntuarTareaCerrada(TareaTecnica t, List<String> comentarios, String fraseNorm, List<String> tokens) {
		String titulo = normalizarTexto(t.getTitulo());
		String desc = normalizarTexto(t.getDescripcion());
		String cierre = normalizarTexto(t.getObservacionesCierre());
		String equipo = normalizarTexto(t.getEquipo() != null ? t.getEquipo().getNombre() : "");
		String comms = normalizarTexto(String.join(" ", comentarios));

		int score = 0;
		if (fraseNorm.length() >= 3) {
			if (titulo.contains(fraseNorm)) score += 28;
			if (cierre.contains(fraseNorm)) score += 18;
			if (desc.contains(fraseNorm)) score += 14;
			if (comms.contains(fraseNorm)) score += 12;
		}
		int matchedTokens = 0;
		for (String tok : tokens) {
			boolean hit = false;
			if (titulo.contains(tok)) { score += 10; hit = true; }
			if (cierre.contains(tok)) { score += 8; hit = true; }
			if (desc.contains(tok)) { score += 6; hit = true; }
			if (comms.contains(tok)) { score += 5; hit = true; }
			if (equipo.contains(tok)) { score += 4; hit = true; }
			if (hit) matchedTokens++;
		}
		if (matchedTokens == tokens.size() && tokens.size() > 1) {
			score += 18;
		}
		// Bonus si tiene nota de cierre real (no genérica)
		if (score > 0 && StringUtils.hasText(t.getObservacionesCierre())
				&& !"Tarea finalizada.".equalsIgnoreCase(t.getObservacionesCierre().trim())) {
			score += 4;
		}
		return score;
	}

	static List<String> extraerTokens(String query) {
		String norm = normalizarTexto(query);
		if (norm.isEmpty()) {
			return List.of();
		}
		return Arrays.stream(norm.split("[^a-z0-9]+"))
				.filter(t -> t.length() >= 2 && !STOPWORDS.contains(t))
				.distinct()
				.collect(Collectors.toList());
	}

	static String normalizarTexto(String raw) {
		if (!StringUtils.hasText(raw)) {
			return "";
		}
		String nfd = Normalizer.normalize(raw.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
		return nfd.replaceAll("\\p{M}", "");
	}

	private String validarTextoRequerido(String value, String campo, int maxLen) {
		if (!StringUtils.hasText(value)) {
			throw new IllegalArgumentException("El campo " + campo + " es obligatorio.");
		}
		String clean = value.trim();
		return clean.length() > maxLen ? clean.substring(0, maxLen) : clean;
	}

	private String limpiarOpcional(String value, int maxLen) {
		if (!StringUtils.hasText(value)) {
			return null;
		}
		String clean = value.trim();
		return clean.length() > maxLen ? clean.substring(0, maxLen) : clean;
	}

	private SolucionDetalle toDetalle(SolucionConocimiento s) {
		return new SolucionDetalle(
				s.getId(),
				s.getTitulo(),
				s.getCategoria().name(),
				s.getCategoria().getEtiqueta(),
				s.getSintoma(),
				s.getSolucion(),
				s.getEtiquetas(),
				s.getTareaOrigenId(),
				s.getCreadoPor(),
				s.getActualizadoPor(),
				s.getVecesUtil(),
				s.getCreadoEn(),
				s.getActualizadoEn());
	}

	private HistorialResueltoItem toHistorialItem(TareaTecnica t, List<String> comentarios) {
		return new HistorialResueltoItem(
				t.getId(),
				t.getTitulo(),
				t.getDescripcion(),
				t.getObservacionesCierre(),
				t.getEquipo() != null ? t.getEquipo().getNombre() : "PC genérica",
				t.getSolicitanteFuero(),
				t.getResponsable(),
				t.getTipo() != null ? t.getTipo().getEtiqueta() : "Incidente",
				t.getCerradoEn(),
				comentarios);
	}

	public record GuardarSolucionCommand(
			String titulo,
			CategoriaSolucion categoria,
			String sintoma,
			String solucion,
			String etiquetas,
			Long tareaOrigenId) {
	}

	public record SolucionDetalle(
			Long id,
			String titulo,
			String categoria,
			String categoriaEtiqueta,
			String sintoma,
			String solucion,
			String etiquetas,
			Long tareaOrigenId,
			String creadoPor,
			String actualizadoPor,
			int vecesUtil,
			LocalDateTime creadoEn,
			LocalDateTime actualizadoEn) {
	}

	public record HistorialResueltoItem(
			Long tareaId,
			String titulo,
			String descripcion,
			String observacionesCierre,
			String equipoNombre,
			String solicitanteFuero,
			String responsable,
			String tipoEtiqueta,
			LocalDateTime cerradoEn,
			List<String> comentarios) {
	}

	public static class SolucionNoEncontradaException extends RuntimeException {
		public SolucionNoEncontradaException(Long id) {
			super("No se encontró la solución #" + id);
		}
	}
}
