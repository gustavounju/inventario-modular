package ar.gov.justiciajujuy.sanpedro.inventario.security;

import java.util.Collection;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.SearchControls;

import ar.gov.justiciajujuy.sanpedro.inventario.config.ActiveDirectoryProperties;
import ar.gov.justiciajujuy.sanpedro.inventario.configuracion.LdapConfigurationService;
import ar.gov.justiciajujuy.sanpedro.inventario.configuracion.LdapRuntimeConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.ldap.core.AttributesMapper;
import org.springframework.ldap.core.LdapOperations;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Servicio de integración con Active Directory / LDAP para consulta de usuarios y unidades
 * organizacionales (OU) del dominio del Poder Judicial.
 */
@Service
public class ActiveDirectoryDomainService {

	private static final Logger LOGGER = LoggerFactory.getLogger(ActiveDirectoryDomainService.class);
	private static final int MIN_QUERY_LENGTH = 2;
	private static final String ATTRIBUTE_NAME_PATTERN = "[a-zA-Z][a-zA-Z0-9-]*";
	private static final long CIRCUIT_BREAKER_COOLDOWN_MS = 5_000L;
	private static final long LISTAR_TAREAS_CACHE_TTL_MS = 3_600_000L; // 1 hora de cache para proteger Active Directory
	private static final long LISTAR_FUEROS_AD_CACHE_TTL_MS = 4 * 3_600_000L; // 4 horas de cache para OUs/Fueros
	private static final String SIN_FUERO_SENTINEL = "";

	private final ActiveDirectoryProperties properties;
	private final LdapOperations ldapOperations;
	private final LdapConfigurationService ldapConfigurationService;
	private final RuntimeLdapClientFactory runtimeLdapClientFactory;

	private final ConcurrentMap<String, String> fueroUsuarioCache = new ConcurrentHashMap<>();
	private final ConcurrentMap<String, String> nombreVisibleCache = new ConcurrentHashMap<>();
	private volatile DominioUsuarios cachedUsuariosTareas;
	private volatile long cachedUsuariosTareasUntilMs = 0L;
	private volatile List<String> cachedOusAd;
	private volatile Map<String, List<String>> cachedJerarquiaOus = Map.of();
	private volatile long cachedOusAdUntilMs = 0L;
	private volatile long circuitOpenUntilMs = 0L;

	@Autowired
	public ActiveDirectoryDomainService(
			ActiveDirectoryProperties properties,
			ObjectProvider<LdapOperations> ldapOperations,
			ObjectProvider<LdapConfigurationService> ldapConfigurationService,
			ObjectProvider<RuntimeLdapClientFactory> runtimeLdapClientFactory) {
		this(properties, ldapOperations.getIfAvailable(),
				ldapConfigurationService.getIfAvailable(),
				runtimeLdapClientFactory.getIfAvailable());
	}

	ActiveDirectoryDomainService(
			ActiveDirectoryProperties properties,
			LdapOperations ldapOperations) {
		this.properties = properties;
		this.ldapOperations = ldapOperations;
		this.ldapConfigurationService = null;
		this.runtimeLdapClientFactory = null;
	}

	ActiveDirectoryDomainService(
			ActiveDirectoryProperties properties,
			LdapOperations ldapOperations,
			LdapConfigurationService ldapConfigurationService,
			RuntimeLdapClientFactory runtimeLdapClientFactory) {
		this.properties = properties;
		this.ldapOperations = ldapOperations;
		this.ldapConfigurationService = ldapConfigurationService;
		this.runtimeLdapClientFactory = runtimeLdapClientFactory;
	}

	public static String resolveRelativeSearchBase(String searchBase, String baseDn) {
		if (!StringUtils.hasText(searchBase)) {
			return "";
		}
		String cleanBase = searchBase.trim();
		if (!StringUtils.hasText(baseDn)) {
			return cleanBase;
		}
		String cleanBaseDn = baseDn.trim();
		if (cleanBase.equalsIgnoreCase(cleanBaseDn)) {
			return "";
		}
		String suffix = "," + cleanBaseDn;
		if (cleanBase.toLowerCase().endsWith(suffix.toLowerCase())) {
			return cleanBase.substring(0, cleanBase.length() - suffix.length()).trim();
		}
		return cleanBase;
	}

	private String[] buildReturningAttributes(LdapRuntimeConfig config, String displayNameAttribute) {
		List<String> attrs = new ArrayList<>();
		attrs.add("sAMAccountName");
		attrs.add("userPrincipalName");
		if (StringUtils.hasText(displayNameAttribute)) {
			attrs.add(displayNameAttribute);
		}
		String fueroAttr = safeAttributeName(config.fueroAttribute(), "department");
		if (StringUtils.hasText(fueroAttr) && !attrs.contains(fueroAttr)) {
			attrs.add(fueroAttr);
		}
		attrs.add("distinguishedName");
		attrs.add("description");
		attrs.add("physicalDeliveryOfficeName");
		return attrs.toArray(new String[0]);
	}

	private List<UsuarioDominio> ejecutarBusquedaUsuarios(
			LdapOperations operations,
			LdapRuntimeConfig config,
			String searchFilter,
			SearchControls controls) {
		String relativeBase = resolveRelativeSearchBase(config.userSearchBase(), config.baseDn());
		try {
			return operations.search(
					relativeBase,
					searchFilter,
					controls,
					(AttributesMapper<UsuarioDominio>) attrs -> toUsuarioDominio(attrs, config));
		} catch (org.springframework.ldap.NameNotFoundException nnfe) {
			if (StringUtils.hasText(relativeBase)) {
				LOGGER.info("Base de busqueda '{}' no encontrada en AD, reintentando en la raiz: {}", relativeBase, nnfe.getMessage());
				return operations.search(
						"",
						searchFilter,
						controls,
						(AttributesMapper<UsuarioDominio>) attrs -> toUsuarioDominio(attrs, config));
			}
			throw nnfe;
		}
	}

	public DominioUsuarios listarUsuarios() {
		return DominioUsuarios.esperandoBusqueda(
				"Ingrese al menos " + MIN_QUERY_LENGTH + " caracteres para buscar usuarios de dominio.");
	}

	public DominioUsuarios listarUsuariosParaTareas() {
		LdapRuntimeConfig config = currentConfig();
		LdapOperations operations = currentOperations(config);
		if (!config.enabled()) {
			return DominioUsuarios.noDisponible("LDAP esta desactivado en este entorno.", "");
		}

		if (operations == null) {
			return DominioUsuarios.noDisponible("No hay cliente LDAP de lectura configurado.", "");
		}

		if (StringUtils.hasText(config.readOnlyUserDn())
				&& !StringUtils.hasText(config.readOnlyPassword())) {
			return DominioUsuarios.noDisponible("La cuenta LDAP lectora no tiene clave configurada.", "");
		}

		long now = System.currentTimeMillis();
		if (runtimeLdapClientFactory != null) {
			DominioUsuarios cached = this.cachedUsuariosTareas;
			if (cached != null && now < this.cachedUsuariosTareasUntilMs) {
				return cached;
			}
			if (now < this.circuitOpenUntilMs) {
				return DominioUsuarios.noDisponible("Active Directory temporalmente inalcanzable (Modo Casa / Contingencia).", "");
			}
		}

		try {
			String displayNameAttribute = safeAttributeName(config.displayNameAttribute(), "displayName");
			SearchControls controls = new SearchControls();
			controls.setSearchScope(SearchControls.SUBTREE_SCOPE);
			controls.setCountLimit(Math.max(1, config.userSearchLimit()));
			controls.setReturningAttributes(buildReturningAttributes(config, displayNameAttribute));

			List<UsuarioDominio> usuarios = ejecutarBusquedaUsuarios(
					operations,
					config,
					config.userSearchFilter(),
					controls)
				.stream()
				.filter(usuario -> !esCuentaAdministrativa(usuario.username()))
				.toList();
			cacheUsuarios(usuarios);
			DominioUsuarios result = DominioUsuarios.disponible(usuarios, "");
			if (runtimeLdapClientFactory != null) {
				this.cachedUsuariosTareas = result;
				this.cachedUsuariosTareasUntilMs = now + LISTAR_TAREAS_CACHE_TTL_MS;
				this.circuitOpenUntilMs = 0L;
			}
			return result;
		} catch (RuntimeException exception) {
			if (runtimeLdapClientFactory != null) {
				this.circuitOpenUntilMs = now + CIRCUIT_BREAKER_COOLDOWN_MS;
			}
			LOGGER.warn("No se pudo consultar Active Directory para listar solicitantes [{}]: {}",
					exception.getClass().getSimpleName(), exception.getMessage());
			return DominioUsuarios.noDisponible("No se pudo consultar Active Directory.", "");
		}
	}

	/**
	 * Resuelve en bloque los nombres visibles conocidos sin disparar N+1 conexiones TCP por cada equipo.
	 */
	public Map<String, String> resolverNombresVisiblesCacheados(Collection<String> rawUsernames) {
		Map<String, String> result = new HashMap<>();
		if (rawUsernames == null || rawUsernames.isEmpty()) {
			return result;
		}
		if (nombreVisibleCache.isEmpty()) {
			listarUsuariosParaTareas();
		}
		for (String raw : rawUsernames) {
			if (!StringUtils.hasText(raw)) {
				continue;
			}
			String clean = normalizeUsernameKey(raw);
			String nombre = nombreVisibleCache.get(clean);
			if (StringUtils.hasText(nombre)) {
				result.put(raw, nombre);
			}
		}
		return result;
	}

	private void cacheUsuarios(List<UsuarioDominio> usuarios) {
		if (usuarios == null) {
			return;
		}
		for (UsuarioDominio u : usuarios) {
			if (u != null && StringUtils.hasText(u.username())) {
				String key = normalizeUsernameKey(u.username());
				if (StringUtils.hasText(u.nombreVisible())) {
					nombreVisibleCache.put(key, u.nombreVisible());
				}
				if (StringUtils.hasText(u.fuero()) && !"Sin fuero informado".equalsIgnoreCase(u.fuero())) {
					fueroUsuarioCache.put(key, u.fuero());
				}
			}
		}
	}

	private String normalizeUsernameKey(String username) {
		String clean = username.trim().toLowerCase();
		int slash = clean.indexOf('\\');
		if (slash >= 0 && slash + 1 < clean.length()) {
			clean = clean.substring(slash + 1);
		}
		int at = clean.indexOf('@');
		if (at > 0) {
			clean = clean.substring(0, at);
		}
		return clean;
	}

	public DominioUsuarios buscarUsuarios(String query) {
		LdapRuntimeConfig config = currentConfig();
		LdapOperations operations = currentOperations(config);
		String queryNormalizada = query == null ? "" : query.trim();
		if (queryNormalizada.length() < MIN_QUERY_LENGTH) {
			return DominioUsuarios.esperandoBusqueda(
					"Ingrese al menos " + MIN_QUERY_LENGTH + " caracteres para buscar usuarios de dominio.");
		}

		if (!config.enabled()) {
			return DominioUsuarios.noDisponible("LDAP esta desactivado en este entorno.", queryNormalizada);
		}

		if (operations == null) {
			return DominioUsuarios.noDisponible("No hay cliente LDAP de lectura configurado.", queryNormalizada);
		}

		if (StringUtils.hasText(config.readOnlyUserDn())
				&& !StringUtils.hasText(config.readOnlyPassword())) {
			return DominioUsuarios.noDisponible("La cuenta LDAP lectora no tiene clave configurada.", queryNormalizada);
		}

		long now = System.currentTimeMillis();
		if (runtimeLdapClientFactory != null && now < this.circuitOpenUntilMs) {
			return DominioUsuarios.noDisponible("No se pudo consultar Active Directory.", queryNormalizada);
		}

		try {
			String displayNameAttribute = safeAttributeName(config.displayNameAttribute(), "displayName");
			SearchControls controls = new SearchControls();
			controls.setSearchScope(SearchControls.SUBTREE_SCOPE);
			controls.setCountLimit(Math.max(1, config.userSearchLimit()));
			controls.setReturningAttributes(buildReturningAttributes(config, displayNameAttribute));

			List<UsuarioDominio> usuarios = ejecutarBusquedaUsuarios(
					operations,
					config,
					buildSearchFilter(queryNormalizada, displayNameAttribute, config),
					controls);
			cacheUsuarios(usuarios);
			if (runtimeLdapClientFactory != null) {
				this.circuitOpenUntilMs = 0L;
			}
			return DominioUsuarios.disponible(usuarios, queryNormalizada);
		} catch (RuntimeException exception) {
			if (runtimeLdapClientFactory != null) {
				this.circuitOpenUntilMs = now + CIRCUIT_BREAKER_COOLDOWN_MS;
			}
			LOGGER.warn("No se pudo consultar Active Directory para autorizar/buscar usuarios [{}]: {}",
					exception.getClass().getSimpleName(), exception.getMessage());
			return DominioUsuarios.noDisponible("No se pudo consultar Active Directory.", queryNormalizada);
		}
	}

	/**
	 * Busca solicitantes en Active Directory e inyecta la identidad institucional interna
	 * 'sistemas' (Departamento de Sistemas - Uso Interno) cuando la búsqueda coincide.
	 */
	public DominioUsuarios buscarSolicitantesParaTareas(String query) {
		String queryNormalizada = query == null ? "" : query.trim();
		DominioUsuarios base = buscarUsuarios(query);
		if (queryNormalizada.length() < MIN_QUERY_LENGTH || !coincideSolicitanteSistemas(queryNormalizada)) {
			return base;
		}
		UsuarioDominio sistemas = new UsuarioDominio(
				ar.gov.justiciajujuy.sanpedro.inventario.tareas.TipoTareaTecnica.SOLICITANTE_SISTEMAS_USERNAME,
				ar.gov.justiciajujuy.sanpedro.inventario.tareas.TipoTareaTecnica.SOLICITANTE_SISTEMAS_NOMBRE,
				ar.gov.justiciajujuy.sanpedro.inventario.tareas.TipoTareaTecnica.SOLICITANTE_SISTEMAS_FUERO);
		java.util.List<UsuarioDominio> combinados = new java.util.ArrayList<>();
		combinados.add(sistemas);
		if (base.usuarios() != null) {
			base.usuarios().stream()
					.filter(u -> !sistemas.username().equalsIgnoreCase(u.username()))
					.forEach(combinados::add);
		}
		return new DominioUsuarios(true, true, queryNormalizada, base.mensaje(), java.util.List.copyOf(combinados));
	}

	private boolean coincideSolicitanteSistemas(String query) {
		String q = query.toLowerCase(java.util.Locale.ROOT);
		return "sistemas".contains(q)
				|| "departamento de sistemas (uso interno)".contains(q)
				|| "taller de informatica".contains(q)
				|| "taller de informática".contains(q)
				|| "infraestructura".contains(q)
				|| q.contains("sistemas")
				|| q.contains("taller");
	}

	public boolean ldapHabilitado() {
		return currentConfig().enabled();
	}

	public boolean existeUsuario(String username) {
		LdapRuntimeConfig config = currentConfig();
		LdapOperations operations = currentOperations(config);
		if (!StringUtils.hasText(username)) {
			return false;
		}
		if (!config.enabled()) {
			return false;
		}
		String cleanKey = normalizeUsernameKey(username);
		if (nombreVisibleCache.containsKey(cleanKey)) {
			return true;
		}
		if (operations == null) {
			throw new IllegalStateException("No hay cliente LDAP de lectura configurado.");
		}
		if (StringUtils.hasText(config.readOnlyUserDn())
				&& !StringUtils.hasText(config.readOnlyPassword())) {
			throw new IllegalStateException("La cuenta LDAP lectora no tiene clave configurada.");
		}

		try {
			SearchControls controls = new SearchControls();
			controls.setSearchScope(SearchControls.SUBTREE_SCOPE);
			controls.setCountLimit(1);
			controls.setReturningAttributes(new String[] { "sAMAccountName" });
			String base = resolveRelativeSearchBase(config.userSearchBase(), config.baseDn());
			return !operations.search(
					base,
					buildExactUserFilter(username, config),
					controls,
					(AttributesMapper<String>) attrs -> firstText(attrs, "sAMAccountName", "")).isEmpty();
		} catch (RuntimeException exception) {
			LOGGER.warn("No se pudo validar el usuario {} contra Active Directory: {}", username, exception.getMessage());
			throw new IllegalStateException("No se pudo validar el usuario contra Active Directory.", exception);
		}
	}

	private static final java.util.Set<String> OUS_IGNORADAS = java.util.Set.of(
			"EQUIPOS", "USUARIOS", "PODJUDSP", "COMPUTERS", "DOMAIN CONTROLLERS", "SYSTEM", "BUILTIN"
	);

	/**
	 * Consulta únicamente el caché en memoria sin disparar consultas LDAP por red.
	 * Evita tormentas N+1 de LDAP al serializar listados completos de tareas en producción.
	 */
	public String obtenerFueroDeUsuarioEnCache(String username) {
		if (!StringUtils.hasText(username)) {
			return null;
		}
		String cached = fueroUsuarioCache.get(normalizeUsernameKey(username));
		return StringUtils.hasText(cached) ? cached : null;
	}

	public String obtenerFueroDeUsuario(String username) {
		if (!StringUtils.hasText(username)) {
			return null;
		}
		String clean = normalizeUsernameKey(username);
		if (fueroUsuarioCache.containsKey(clean)) {
			String cached = fueroUsuarioCache.get(clean);
			return StringUtils.hasText(cached) ? cached : null;
		}

		LdapRuntimeConfig config = currentConfig();
		LdapOperations operations = currentOperations(config);
		if (!config.enabled() || operations == null) {
			return null;
		}
		if (StringUtils.hasText(config.readOnlyUserDn())
				&& !StringUtils.hasText(config.readOnlyPassword())) {
			return null;
		}
		long now = System.currentTimeMillis();
		if (runtimeLdapClientFactory != null && now < this.circuitOpenUntilMs) {
			return null;
		}
		try {
			String displayNameAttribute = safeAttributeName(config.displayNameAttribute(), "displayName");
			SearchControls controls = new SearchControls();
			controls.setSearchScope(SearchControls.SUBTREE_SCOPE);
			controls.setCountLimit(1);
			controls.setReturningAttributes(new String[] {
					"sAMAccountName",
					"userPrincipalName",
					displayNameAttribute,
					config.fueroAttribute(),
					"distinguishedName",
					"description",
					"physicalDeliveryOfficeName"
			});
			String base = resolveRelativeSearchBase(config.userSearchBase(), config.baseDn());
			List<UsuarioDominio> results = operations.search(
					base,
					buildExactUserFilter(clean, config),
					controls,
					(AttributesMapper<UsuarioDominio>) attrs -> toUsuarioDominio(attrs, config));
			if (results.isEmpty()) {
				fueroUsuarioCache.put(clean, SIN_FUERO_SENTINEL);
				return null;
			}
			cacheUsuarios(results);
			String fuero = results.get(0).fuero();
			if (StringUtils.hasText(fuero) && !"Sin fuero informado".equalsIgnoreCase(fuero)) {
				fueroUsuarioCache.put(clean, fuero);
				return fuero;
			}
			fueroUsuarioCache.put(clean, SIN_FUERO_SENTINEL);
			return null;
		} catch (RuntimeException exception) {
			if (runtimeLdapClientFactory != null) {
				this.circuitOpenUntilMs = now + CIRCUIT_BREAKER_COOLDOWN_MS;
			}
			LOGGER.warn("No se pudo consultar fuero de usuario {} en Active Directory: {}", username, exception.getMessage());
			return null;
		}
	}

	/**
	 * Obtiene todas las Unidades Organizativas (OUs) de Active Directory que representan fueros, juzgados y áreas.
	 * En la misma única consulta LDAP reconstruye también la jerarquía padre -> subdependencias (ej. Juzgado de Familia -> Vocalía 7, 8, 9).
	 */
	public List<String> listarFuerosDesdeAd() {
		long now = System.currentTimeMillis();
		if (this.cachedOusAd != null && now < this.cachedOusAdUntilMs) {
			return this.cachedOusAd;
		}
		LdapRuntimeConfig config = currentConfig();
		LdapOperations operations = currentOperations(config);
		if (!config.enabled() || operations == null) {
			return List.of();
		}
		if (runtimeLdapClientFactory != null && now < this.circuitOpenUntilMs) {
			return List.of();
		}
		try {
			SearchControls controls = new SearchControls();
			controls.setSearchScope(SearchControls.SUBTREE_SCOPE);
			controls.setReturningAttributes(new String[] { "ou", "name", "distinguishedName" });
			List<String[]> rawEntries = operations.search(
					"",
					"(objectClass=organizationalUnit)",
					controls,
					(AttributesMapper<String[]>) attrs -> {
						Attribute ouAttr = attrs.get("ou");
						if (ouAttr == null || ouAttr.get() == null) {
							ouAttr = attrs.get("name");
						}
						String name = ouAttr != null && ouAttr.get() != null ? String.valueOf(ouAttr.get()).trim() : null;
						String dn = firstText(attrs, "distinguishedName", null);
						return new String[] { name, dn };
					});

			List<String> ous = new ArrayList<>();
			Map<String, List<String>> jerarquia = new HashMap<>();

			for (String[] entry : rawEntries) {
				String ouName = entry[0];
				String dn = entry[1];
				if (StringUtils.hasText(ouName) && !OUS_IGNORADAS.contains(ouName.toUpperCase())) {
					ous.add(ouName);
				}
				if (StringUtils.hasText(dn)) {
					List<String> ruta = extraerRutaJerarquicaDesdeDn(dn);
					if (!ruta.isEmpty()) {
						String fueroPadre = ruta.get(0);
						String subDep = ruta.size() > 1
								? String.join(" - ", ruta.subList(1, ruta.size()))
								: "";
						List<String> par = List.of(fueroPadre, subDep);
						String hoja = ruta.get(ruta.size() - 1).toLowerCase();
						jerarquia.putIfAbsent(hoja, par);
						String rutaCompleta = String.join(" - ", ruta).toLowerCase();
						jerarquia.put(rutaCompleta, par);
					}
				}
			}

			List<String> result = ous.stream()
					.distinct()
					.sorted(String.CASE_INSENSITIVE_ORDER)
					.toList();
			this.cachedOusAd = result;
			this.cachedJerarquiaOus = Map.copyOf(jerarquia);
			this.cachedOusAdUntilMs = now + LISTAR_FUEROS_AD_CACHE_TTL_MS;
			return result;
		} catch (RuntimeException exception) {
			if (runtimeLdapClientFactory != null) {
				this.circuitOpenUntilMs = now + CIRCUIT_BREAKER_COOLDOWN_MS;
			}
			LOGGER.warn("No se pudieron consultar las Unidades Organizativas (OUs) en Active Directory: {}", exception.getMessage());
			return List.of();
		}
	}

	/**
	 * Devuelve la jerarquía cacheada de OUs de Active Directory (clave normalizada -> [fueroPadre, subDependencia]).
	 * No dispara nuevas consultas al AD si el caché de 4 horas ya está vigente.
	 */
	public Map<String, List<String>> obtenerJerarquiaOusDesdeAd() {
		long now = System.currentTimeMillis();
		if (this.cachedOusAd == null || now >= this.cachedOusAdUntilMs) {
			listarFuerosDesdeAd();
		}
		return this.cachedJerarquiaOus != null ? this.cachedJerarquiaOus : Map.of();
	}

	/**
	 * Fuerza una única recarga manual de la estructura jerárquica de OUs/Fueros desde Active Directory.
	 */
	public Map<String, List<String>> forzarRecargaJerarquiaOus() {
		this.cachedOusAd = null;
		this.cachedJerarquiaOus = Map.of();
		this.cachedOusAdUntilMs = 0L;
		this.circuitOpenUntilMs = 0L;
		listarFuerosDesdeAd();
		return this.cachedJerarquiaOus != null ? this.cachedJerarquiaOus : Map.of();
	}

	/**
	 * Extrae la lista ordenada de OUs (de padre general a hijo específico) desde un distinguishedName.
	 */
	public static List<String> extraerRutaJerarquicaDesdeDn(String dn) {
		if (!StringUtils.hasText(dn)) {
			return List.of();
		}
		String[] parts = dn.split(",");
		List<String> ous = new ArrayList<>();
		for (String part : parts) {
			String p = part.trim();
			if (p.toUpperCase().startsWith("OU=")) {
				String ouName = p.substring(3).trim();
				if (!OUS_IGNORADAS.contains(ouName.toUpperCase())) {
					ous.add(ouName);
				}
			}
		}
		java.util.Collections.reverse(ous);
		return ous;
	}

	/**
	 * Busca una computadora en AD por su nombre y deduce su Fuero jerárquico a partir de las OUs de su distinguishedName.
	 */
	public String obtenerFueroDeEquipo(String nombreEquipo) {
		LdapRuntimeConfig config = currentConfig();
		LdapOperations operations = currentOperations(config);
		if (!config.enabled() || operations == null || !StringUtils.hasText(nombreEquipo)) {
			return null;
		}
		long now = System.currentTimeMillis();
		if (runtimeLdapClientFactory != null && now < this.circuitOpenUntilMs) {
			return null;
		}
		try {
			String cleanName = encodeLdapFilterValue(nombreEquipo.trim());
			SearchControls controls = new SearchControls();
			controls.setSearchScope(SearchControls.SUBTREE_SCOPE);
			controls.setCountLimit(1);
			controls.setReturningAttributes(new String[] { "distinguishedName" });
			String filter = "(|(sAMAccountName=" + cleanName + "$)(sAMAccountName=" + cleanName + "))";
			List<String> results = operations.search(
					"",
					filter,
					controls,
					(AttributesMapper<String>) attrs -> firstText(attrs, "distinguishedName", null));
			if (results.isEmpty() || !StringUtils.hasText(results.get(0))) {
				return null;
			}
			return parsearFueroDesdeDn(results.get(0));
		} catch (RuntimeException exception) {
			if (runtimeLdapClientFactory != null) {
				this.circuitOpenUntilMs = now + CIRCUIT_BREAKER_COOLDOWN_MS;
			}
			LOGGER.warn("No se pudo consultar el equipo {} en Active Directory: {}", nombreEquipo, exception.getMessage());
			return null;
		}
	}

	/**
	 * Extrae las OUs de un distinguishedName en orden jerárquico general -> específico, ignorando contenedores genéricos.
	 */
	public static String parsearFueroDesdeDn(String dn) {
		if (!StringUtils.hasText(dn)) {
			return null;
		}
		String[] parts = dn.split(",");
		java.util.List<String> ous = new java.util.ArrayList<>();
		for (String part : parts) {
			String p = part.trim();
			if (p.toUpperCase().startsWith("OU=")) {
				String ouName = p.substring(3).trim();
				if (!OUS_IGNORADAS.contains(ouName.toUpperCase())) {
					ous.add(ouName);
				}
			}
		}
		if (ous.isEmpty()) {
			return null;
		}
		java.util.Collections.reverse(ous);
		return String.join(" - ", ous);
	}

	private String buildSearchFilter(String query, String displayNameAttribute, LdapRuntimeConfig config) {
		String encodedQuery = encodeLdapFilterValue(query);
		String baseFilter = config.userSearchFilter();
		if (!StringUtils.hasText(baseFilter)) {
			baseFilter = "(&(objectClass=user)(!(objectClass=computer)))";
		}
		baseFilter = baseFilter.trim();
		if (!baseFilter.startsWith("(") || !baseFilter.endsWith(")")) {
			baseFilter = "(" + baseFilter + ")";
		}
		return "(&"
				+ baseFilter
				+ "(|"
				+ "(sAMAccountName=*" + encodedQuery + "*)"
				+ "(userPrincipalName=*" + encodedQuery + "*)"
				+ "(" + displayNameAttribute + "=*" + encodedQuery + "*)"
				+ "))";
	}

	private String buildExactUserFilter(String username, LdapRuntimeConfig config) {
		Set<String> candidates = normalizedUserCandidates(username, config);
		StringBuilder filter = new StringBuilder("(&")
				.append(config.userSearchFilter())
				.append("(|");
		for (String candidate : candidates) {
			String encoded = encodeLdapFilterValue(candidate);
			filter.append("(sAMAccountName=").append(encoded).append(")")
					.append("(userPrincipalName=").append(encoded).append(")");
		}
		return filter.append("))").toString();
	}

	private Set<String> normalizedUserCandidates(String username, LdapRuntimeConfig config) {
		String clean = username.trim();
		Set<String> candidates = new LinkedHashSet<>();
		candidates.add(clean);
		int slash = clean.indexOf('\\');
		if (slash >= 0 && slash + 1 < clean.length()) {
			candidates.add(clean.substring(slash + 1));
		}
		int at = clean.indexOf('@');
		if (at > 0) {
			candidates.add(clean.substring(0, at));
		} else if (StringUtils.hasText(config.domain()) && !clean.contains("\\")) {
			candidates.add(clean + "@" + config.domain());
		}
		return candidates;
	}

	private String encodeLdapFilterValue(String value) {
		return value
				.replace("\\", "\\5c")
				.replace("*", "\\2a")
				.replace("(", "\\28")
				.replace(")", "\\29")
				.replace("\u0000", "\\00");
	}

	private String safeAttributeName(String attributeName, String fallback) {
		if (StringUtils.hasText(attributeName) && attributeName.matches(ATTRIBUTE_NAME_PATTERN)) {
			return attributeName;
		}
		return fallback;
	}

	private UsuarioDominio toUsuarioDominio(Attributes attributes, LdapRuntimeConfig config) throws NamingException {
		String username = firstText(attributes, "sAMAccountName", "");
		if (!StringUtils.hasText(username)) {
			username = firstText(attributes, "userPrincipalName", "");
		}
		String nombreVisible = firstText(attributes, config.displayNameAttribute(), username);
		String fuero = resolverFuero(attributes, config);
		return new UsuarioDominio(username, nombreVisible, fuero);
	}

	private String resolverFuero(Attributes attributes, LdapRuntimeConfig config) throws NamingException {
		String fueroConfigurado = firstText(attributes, config.fueroAttribute(), null);
		if (StringUtils.hasText(fueroConfigurado)) {
			return fueroConfigurado;
		}
		String dn = firstText(attributes, "distinguishedName", null);
		if (StringUtils.hasText(dn)) {
			String fueroDn = parsearFueroDesdeDn(dn);
			if (StringUtils.hasText(fueroDn)) {
				return fueroDn;
			}
		}
		String office = firstText(attributes, "physicalDeliveryOfficeName", null);
		if (StringUtils.hasText(office)) {
			return office;
		}
		String desc = firstText(attributes, "description", null);
		if (StringUtils.hasText(desc)) {
			return desc;
		}
		return "Sin fuero informado";
	}

	private LdapRuntimeConfig currentConfig() {
		return ldapConfigurationService != null ? ldapConfigurationService.current()
				: new LdapRuntimeConfig(
						properties.isEnabled(),
						properties.getUrl(),
						properties.getDomain(),
						properties.getBaseDn(),
						properties.getDisplayNameAttribute(),
						properties.getFueroAttribute(),
						properties.getReadOnlyUserDn(),
						properties.getReadOnlyPassword(),
						properties.getUserSearchBase(),
						properties.getUserSearchFilter(),
						properties.getUserSearchLimit(),
						false);
	}

	private LdapOperations currentOperations(LdapRuntimeConfig config) {
		if (runtimeLdapClientFactory != null && config.enabled()) {
			return runtimeLdapClientFactory.createOperations(config);
		}
		return ldapOperations;
	}

	private String firstText(Attributes attributes, String attributeName, String fallback) throws NamingException {
		if (!StringUtils.hasText(attributeName)) {
			return fallback;
		}
		Attribute attribute = attributes.get(attributeName);
		if (attribute == null || attribute.get() == null) {
			return fallback;
		}
		String value = String.valueOf(attribute.get()).trim();
		return StringUtils.hasText(value) ? value : fallback;
	}

	private boolean esCuentaAdministrativa(String username) {
		return StringUtils.hasText(username) && username.toUpperCase().contains("_ADM");
	}

	public record DominioUsuarios(
			boolean disponible,
			boolean consultaRealizada,
			String query,
			String mensaje,
			List<UsuarioDominio> usuarios) {

		static DominioUsuarios disponible(List<UsuarioDominio> usuarios, String query) {
			return new DominioUsuarios(true, true, query, "Active Directory disponible.", usuarios);
		}

		static DominioUsuarios noDisponible(String mensaje, String query) {
			return new DominioUsuarios(false, true, query, mensaje, List.of());
		}

		static DominioUsuarios esperandoBusqueda(String mensaje) {
			return new DominioUsuarios(false, false, "", mensaje, List.of());
		}
	}

	public record UsuarioDominio(String username, String nombreVisible, String fuero) {
	}
	/**
	 * Invalida todos los caches en memoria de Active Directory para forzar una sincronizacion fresca.
	 */
	public synchronized void invalidarCache() {
		this.cachedUsuariosTareas = null;
		this.cachedUsuariosTareasUntilMs = 0L;
		this.cachedOusAd = null;
		this.cachedJerarquiaOus = Map.of();
		this.cachedOusAdUntilMs = 0L;
		this.circuitOpenUntilMs = 0L;
		this.fueroUsuarioCache.clear();
		this.nombreVisibleCache.clear();
	}

	/**
	 * Fuerza la sincronizacion y recarga inmediata de usuarios/solicitantes desde Active Directory.
	 */
	public DominioUsuarios forzarRecargaUsuariosParaTareas() {
		invalidarCache();
		return listarUsuariosParaTareas();
	}
}
