package ar.gov.justiciajujuy.sanpedro.inventario.web;

import ar.gov.justiciajujuy.sanpedro.inventario.reportes.DashboardAnualService;
import ar.gov.justiciajujuy.sanpedro.inventario.reportes.DashboardAnualService.DashboardAnualResponse;
import ar.gov.justiciajujuy.sanpedro.inventario.reportes.DashboardAnualService.FiltrosDashboardAnual;
import ar.gov.justiciajujuy.sanpedro.inventario.security.AuthorizationService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

/**
 * SPEC-014: Controlador MVC (/admin/reportes/anual) y API REST (/api/v1/reportes/anual)
 * para el Dashboard Interactivo Anual de Trabajo por Tecnico, Fuero y Usuario.
 */
@Controller
public class DashboardAnualController {

	private static final String MODULO_REPORTES = "REPORTES";
	private static final String MODULO_TAREAS = "TAREAS";
	private static final String PERMISO_VER = "VER";
	private static final String PERMISO_EXPORTAR = "EXPORTAR";

	private final AuthorizationService authorizationService;
	private final DashboardAnualService dashboardAnualService;

	public DashboardAnualController(
			AuthorizationService authorizationService,
			DashboardAnualService dashboardAnualService) {
		this.authorizationService = authorizationService;
		this.dashboardAnualService = dashboardAnualService;
	}

	@GetMapping("/admin/reportes/anual")
	public String vistaDashboardAnual(
			@AuthenticationPrincipal UserDetails userDetails,
			@RequestParam(required = false) String anio,
			Model model) {
		exigirPermisoVer(userDetails);
		model.addAttribute("anioInicial", anio == null ? "" : anio.trim());
		model.addAttribute("puedeExportar", puedeExportar(userDetails));
		return "admin/dashboard-anual";
	}

	@GetMapping("/api/v1/reportes/anual")
	@ResponseBody
	public DashboardAnualResponse datosAnuales(
			@AuthenticationPrincipal UserDetails userDetails,
			@RequestParam(required = false) String anio,
			@RequestParam(required = false) Integer mes,
			@RequestParam(required = false) String tecnico,
			@RequestParam(required = false) String fuero,
			@RequestParam(required = false) String solicitante,
			@RequestParam(required = false) String estado,
			@RequestParam(required = false) String tipo,
			@RequestParam(required = false) String q) {
		exigirPermisoVer(userDetails);
		return dashboardAnualService.consultar(new FiltrosDashboardAnual(
				anio, mes, tecnico, fuero, solicitante, estado, tipo, q));
	}

	@GetMapping(value = "/api/v1/reportes/anual.csv", produces = "text/csv")
	@ResponseBody
	public ResponseEntity<String> exportarCsv(
			@AuthenticationPrincipal UserDetails userDetails,
			@RequestParam(required = false) String anio,
			@RequestParam(required = false) Integer mes,
			@RequestParam(required = false) String tecnico,
			@RequestParam(required = false) String fuero,
			@RequestParam(required = false) String solicitante,
			@RequestParam(required = false) String estado,
			@RequestParam(required = false) String tipo,
			@RequestParam(required = false) String q) {
		if (!puedeExportar(userDetails)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tiene permiso para exportar reportes anuales.");
		}
		String sufijo = (anio != null && !anio.isBlank()) ? anio.trim().toLowerCase() : "actual";
		String nombre = "trabajo-anual-" + sufijo.replaceAll("[^a-z0-9_-]", "") + ".csv";
		String contenido = dashboardAnualService.exportarCsv(new FiltrosDashboardAnual(
				anio, mes, tecnico, fuero, solicitante, estado, tipo, q));
		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + nombre + "\"")
				.body(contenido);
	}

	private void exigirPermisoVer(UserDetails userDetails) {
		boolean puede = authorizationService.tienePermiso(userDetails, MODULO_REPORTES, PERMISO_VER)
				|| authorizationService.tienePermiso(userDetails, MODULO_TAREAS, PERMISO_VER);
		if (!puede) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tiene permiso para consultar el dashboard anual.");
		}
	}

	private boolean puedeExportar(UserDetails userDetails) {
		return authorizationService.tienePermiso(userDetails, MODULO_REPORTES, PERMISO_EXPORTAR)
				|| authorizationService.tienePermiso(userDetails, MODULO_TAREAS, PERMISO_VER);
	}
}
