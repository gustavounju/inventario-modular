package ar.gov.justiciajujuy.sanpedro.inventario.tareas;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import ar.gov.justiciajujuy.sanpedro.inventario.security.ActiveDirectoryDomainService;
import ar.gov.justiciajujuy.sanpedro.inventario.security.UsuarioSistemaRepository;
import org.springframework.util.StringUtils;

/**
 * SPEC-006 / SPEC-014: Resolucion y unificacion canonica de identidades
 * (tecnicos responsables y usuarios solicitantes) sin llamadas LDAP de red (ADR-010).
 * Incluye alias explicitos institucionales (ej. fmurad -> Hector Farid Murad).
 */
public final class IdentidadTecnicoResolver {

	public static final String CLAVE_SIN_ASIGNAR = "Sin asignar";
	public static final String CLAVE_SIN_SOLICITANTE = "sin-solicitante";
	public static final String CLAVE_TALLER_INTERNO = "taller-interno";

	private static final Map<String, String> ALIAS_EXPLICITOS = Map.of(
			"hfmurad", "hfmurad",
			"fmurad", "hfmurad",
			"hector farid murad", "hfmurad",
			"farid murad", "hfmurad"
	);

	private static final Map<String, String> NOMBRES_EXPLICITOS = Map.of(
			"hfmurad", "Hector Farid Murad"
	);

	private IdentidadTecnicoResolver() {
	}

	public record IdentidadResuelta(String clave, String nombreVisible) {
	}

	public static final class Contexto {
		private final Map<String, String> aliasACanonico;
		private final Map<String, String> canonicoANombreVisible;

		private Contexto(Map<String, String> aliasACanonico, Map<String, String> canonicoANombreVisible) {
			this.aliasACanonico = aliasACanonico;
			this.canonicoANombreVisible = canonicoANombreVisible;
		}

		public IdentidadResuelta resolverTecnico(String rawResponsable) {
			if (!StringUtils.hasText(rawResponsable)) {
				return new IdentidadResuelta(CLAVE_SIN_ASIGNAR, CLAVE_SIN_ASIGNAR);
			}
			String rawClean = rawResponsable.trim();
			String rKey = normalizar(rawClean);
			if ("sin asignar".equals(rKey)) {
				return new IdentidadResuelta(CLAVE_SIN_ASIGNAR, CLAVE_SIN_ASIGNAR);
			}
			String canonKey = aliasACanonico.getOrDefault(rKey, rKey);
			String nombreVisible = canonicoANombreVisible.getOrDefault(canonKey, rawClean);
			if (!StringUtils.hasText(nombreVisible)) {
				nombreVisible = rawClean;
			}
			return new IdentidadResuelta(canonKey, nombreVisible);
		}

		public IdentidadResuelta resolverSolicitante(String solicitanteUsername, String solicitanteNombre, TipoTareaTecnica tipo) {
			String uClean = StringUtils.hasText(solicitanteUsername) ? solicitanteUsername.trim() : null;
			String nClean = StringUtils.hasText(solicitanteNombre) ? solicitanteNombre.trim() : null;

			if (uClean == null && nClean == null) {
				if (tipo == TipoTareaTecnica.ALISTAMIENTO) {
					return new IdentidadResuelta(CLAVE_TALLER_INTERNO, "Taller (Uso interno)");
				}
				return new IdentidadResuelta(CLAVE_SIN_SOLICITANTE, "Sin solicitante");
			}

			String uKey = uClean != null ? normalizar(uClean) : null;
			String nKey = nClean != null ? normalizar(nClean) : null;

			String canonKey = null;
			if (uKey != null && aliasACanonico.containsKey(uKey)) {
				canonKey = aliasACanonico.get(uKey);
			} else if (nKey != null && aliasACanonico.containsKey(nKey)) {
				canonKey = aliasACanonico.get(nKey);
			} else if (uKey != null) {
				canonKey = uKey;
			} else {
				canonKey = nKey;
			}

			String nombreVisible = canonicoANombreVisible.get(canonKey);
			if (!StringUtils.hasText(nombreVisible) || (!nombreVisible.contains(" ") && nClean != null && nClean.contains(" "))) {
				nombreVisible = nClean != null ? nClean : uClean;
			}
			if (!StringUtils.hasText(nombreVisible)) {
				nombreVisible = nClean != null ? nClean : uClean;
			}
			return new IdentidadResuelta(canonKey, nombreVisible);
		}
	}

	public static Contexto construirContexto(
			UsuarioSistemaRepository usuarioSistemaRepository,
			ActiveDirectoryDomainService activeDirectoryDomainService,
			Collection<TareaTecnica> tareas) {

		Map<String, String> aliasACanonico = new HashMap<>();
		Map<String, String> canonicoANombreVisible = new HashMap<>();

		// 1. Alias explicitos institucionales (ej. fmurad <-> Hector Farid Murad)
		aliasACanonico.putAll(ALIAS_EXPLICITOS);
		canonicoANombreVisible.putAll(NOMBRES_EXPLICITOS);

		// 2. Usuarios registrados en la base local
		if (usuarioSistemaRepository != null) {
			for (var u : usuarioSistemaRepository.findAll()) {
				if (u == null || !StringUtils.hasText(u.getUsername())) {
					continue;
				}
				String uKey = normalizar(u.getUsername());
				String canon = aliasACanonico.getOrDefault(uKey, uKey);
				aliasACanonico.put(uKey, canon);
				canonicoANombreVisible.putIfAbsent(canon, u.getUsername().trim());
				if (StringUtils.hasText(u.getNombreVisible())) {
					String nv = u.getNombreVisible().trim();
					String nvKey = normalizar(nv);
					aliasACanonico.putIfAbsent(nvKey, canon);
					if (!NOMBRES_EXPLICITOS.containsKey(canon)
							&& (nv.contains(" ") || !canonicoANombreVisible.get(canon).contains(" "))) {
						canonicoANombreVisible.put(canon, nv);
					}
				}
			}
		}

		// Recopilar valores crudos presentes en las tareas (responsables y solicitantes)
		Set<String> rawValues = new LinkedHashSet<>();
		if (tareas != null) {
			for (TareaTecnica t : tareas) {
				if (t == null) {
					continue;
				}
				if (StringUtils.hasText(t.getResponsable())) {
					rawValues.add(t.getResponsable().trim());
				}
				if (StringUtils.hasText(t.getSolicitanteUsername())) {
					rawValues.add(t.getSolicitanteUsername().trim());
				}
				if (StringUtils.hasText(t.getSolicitanteNombre())) {
					rawValues.add(t.getSolicitanteNombre().trim());
				}
				// Si una misma tarea trae username y nombre completo del solicitante, vincularlos
				if (StringUtils.hasText(t.getSolicitanteUsername()) && StringUtils.hasText(t.getSolicitanteNombre())) {
					String uKey = normalizar(t.getSolicitanteUsername());
					String nClean = t.getSolicitanteNombre().trim();
					String nKey = normalizar(nClean);
					String canon = aliasACanonico.getOrDefault(uKey, aliasACanonico.getOrDefault(nKey, uKey));
					aliasACanonico.putIfAbsent(uKey, canon);
					aliasACanonico.putIfAbsent(nKey, canon);
					if (!NOMBRES_EXPLICITOS.containsKey(canon)) {
						String actual = canonicoANombreVisible.get(canon);
						if (actual == null || (!actual.contains(" ") && nClean.contains(" "))) {
							canonicoANombreVisible.put(canon, nClean);
						}
					}
				}
			}
		}

		// 3. Cache en memoria de Active Directory (cero llamadas LDAP de red - ADR-010)
		if (activeDirectoryDomainService != null && !rawValues.isEmpty()) {
			Map<String, String> adNombres = activeDirectoryDomainService.resolverNombresVisiblesCacheados(new ArrayList<>(rawValues));
			for (Map.Entry<String, String> adEntry : adNombres.entrySet()) {
				if (!StringUtils.hasText(adEntry.getKey()) || !StringUtils.hasText(adEntry.getValue())) {
					continue;
				}
				String rKey = normalizar(adEntry.getKey());
				String canon = aliasACanonico.getOrDefault(rKey, rKey);
				aliasACanonico.putIfAbsent(rKey, canon);
				String adName = adEntry.getValue().trim();
				aliasACanonico.putIfAbsent(normalizar(adName), canon);
				if (!NOMBRES_EXPLICITOS.containsKey(canon)) {
					String actual = canonicoANombreVisible.get(canon);
					if (actual == null || !actual.contains(" ")) {
						canonicoANombreVisible.put(canon, adName);
					}
				}
			}
		}

		// 4. Heuristica segura SPEC-006: inicial + apellido <-> username corto unico
		Set<String> usernamesCortos = new LinkedHashSet<>();
		for (String canon : aliasACanonico.values()) {
			if (!canon.contains(" ") && !"sin asignar".equals(canon)) {
				usernamesCortos.add(canon);
			}
		}
		for (String raw : rawValues) {
			String rKey = normalizar(raw);
			if (!rKey.contains(" ") && !"sin asignar".equals(rKey)) {
				usernamesCortos.add(aliasACanonico.getOrDefault(rKey, rKey));
			}
		}

		for (String raw : rawValues) {
			String rKey = normalizar(raw);
			if ("sin asignar".equals(rKey) || !rKey.contains(" ") || aliasACanonico.containsKey(rKey)) {
				continue;
			}
			String[] tokens = rKey.split(" ");
			if (tokens.length < 2) {
				continue;
			}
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
				if (!NOMBRES_EXPLICITOS.containsKey(uCanon)) {
					String actual = canonicoANombreVisible.get(uCanon);
					if (actual == null || !actual.contains(" ")) {
						canonicoANombreVisible.put(uCanon, raw);
					}
				}
			}
		}

		return new Contexto(aliasACanonico, canonicoANombreVisible);
	}

	public static String resolverNombreExplicito(String valor) {
		if (!StringUtils.hasText(valor)) {
			return null;
		}
		String key = normalizar(valor);
		String canon = ALIAS_EXPLICITOS.get(key);
		if (canon != null) {
			return NOMBRES_EXPLICITOS.get(canon);
		}
		return null;
	}

	public static String normalizar(String valor) {
		if (!StringUtils.hasText(valor)) {
			return "";
		}
		String sinAcentos = Normalizer.normalize(valor.trim(), Normalizer.Form.NFD)
				.replaceAll("\\p{M}", "");
		return sinAcentos.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
	}
}
