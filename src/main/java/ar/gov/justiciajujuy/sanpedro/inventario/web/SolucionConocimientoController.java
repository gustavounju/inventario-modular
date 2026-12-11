package ar.gov.justiciajujuy.sanpedro.inventario.web;

import java.util.List;
import java.util.Map;

import ar.gov.justiciajujuy.sanpedro.inventario.security.AuthorizationService;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.CategoriaSolucion;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.SolucionConocimientoService;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.SolucionConocimientoService.GuardarSolucionCommand;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.SolucionConocimientoService.HistorialResueltoItem;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.SolucionConocimientoService.SolucionDetalle;
import ar.gov.justiciajujuy.sanpedro.inventario.tareas.SolucionConocimientoService.SolucionNoEncontradaException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * SPEC-013: Controlador MVC (/admin/soluciones) y API REST (/api/v1/soluciones)
 * para la Base de Conocimiento y Buscador de Soluciones del Taller.
 */
@Controller
public class SolucionConocimientoController {

	private static final String MODULO_TAREAS = "TAREAS";

	private final AuthorizationService authorizationService;
	private final SolucionConocimientoService solucionService;

	public SolucionConocimientoController(
			AuthorizationService authorizationService,
			SolucionConocimientoService solucionService) {
		this.authorizationService = authorizationService;
		this.solucionService = solucionService;
	}

	@GetMapping("/admin/soluciones")
	public String vistaSoluciones(
			@AuthenticationPrincipal UserDetails userDetails,
			@RequestParam(required = false) String q,
			@RequestParam(required = false) CategoriaSolucion categoria,
			Model model) {
		exigirPermisoVer(userDetails);
		boolean puedeEditar = puedeGestionarSoluciones(userDetails);
		model.addAttribute("activeNav", "soluciones");
		model.addAttribute("categorias", CategoriaSolucion.values());
		model.addAttribute("filtroQ", q == null ? "" : q);
		model.addAttribute("filtroCategoria", categoria != null ? categoria.name() : "");
		model.addAttribute("puedeEditar", puedeEditar);
		model.addAttribute("puedeEliminar", authorizationService.tienePermiso(userDetails, MODULO_TAREAS, "EDITAR"));
		model.addAttribute("solucionesIniciales", solucionService.buscarSoluciones(q, categoria));
		return "admin/soluciones";
	}

	@GetMapping("/api/v1/soluciones")
	@ResponseBody
	public List<SolucionDetalle> listarSoluciones(
			@AuthenticationPrincipal UserDetails userDetails,
			@RequestParam(required = false) String q,
			@RequestParam(required = false) CategoriaSolucion categoria) {
		exigirPermisoVer(userDetails);
		return solucionService.buscarSoluciones(q, categoria);
	}

	@GetMapping("/api/v1/soluciones/historial")
	@ResponseBody
	public List<HistorialResueltoItem> buscarHistorial(
			@AuthenticationPrincipal UserDetails userDetails,
			@RequestParam(required = false) String q) {
		exigirPermisoVer(userDetails);
		return solucionService.buscarHistorialResuelto(q);
	}

	@PostMapping("/api/v1/soluciones")
	@ResponseBody
	@ResponseStatus(HttpStatus.CREATED)
	public SolucionDetalle crear(
			@AuthenticationPrincipal UserDetails userDetails,
			@Valid @RequestBody GuardarSolucionRequest request) {
		exigirPermisoGestion(userDetails);
		return solucionService.crear(request.toCommand(), userDetails.getUsername());
	}

	@PutMapping("/api/v1/soluciones/{id}")
	@ResponseBody
	public SolucionDetalle actualizar(
			@AuthenticationPrincipal UserDetails userDetails,
			@PathVariable Long id,
			@Valid @RequestBody GuardarSolucionRequest request) {
		exigirPermisoGestion(userDetails);
		return solucionService.actualizar(id, request.toCommand(), userDetails.getUsername());
	}

	@PostMapping("/api/v1/soluciones/{id}/util")
	@ResponseBody
	public SolucionDetalle marcarUtil(
			@AuthenticationPrincipal UserDetails userDetails,
			@PathVariable Long id) {
		exigirPermisoVer(userDetails);
		return solucionService.marcarUtil(id);
	}

	@DeleteMapping("/api/v1/soluciones/{id}")
	@ResponseBody
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void eliminar(
			@AuthenticationPrincipal UserDetails userDetails,
			@PathVariable Long id) {
		if (!authorizationService.tienePermiso(userDetails, MODULO_TAREAS, "EDITAR")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tiene permisos para eliminar soluciones.");
		}
		solucionService.eliminar(id, userDetails.getUsername());
	}

	@ExceptionHandler(SolucionNoEncontradaException.class)
	@ResponseBody
	@ResponseStatus(HttpStatus.NOT_FOUND)
	public Map<String, String> handleNotFound(SolucionNoEncontradaException ex) {
		return Map.of("error", ex.getMessage());
	}

	@ExceptionHandler(IllegalArgumentException.class)
	@ResponseBody
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public Map<String, String> handleBadRequest(IllegalArgumentException ex) {
		return Map.of("error", ex.getMessage());
	}

	private void exigirPermisoVer(UserDetails userDetails) {
		if (!authorizationService.tienePermiso(userDetails, MODULO_TAREAS, "VER")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tiene permisos para consultar soluciones.");
		}
	}

	private void exigirPermisoGestion(UserDetails userDetails) {
		if (!puedeGestionarSoluciones(userDetails)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tiene permisos para cargar o editar soluciones.");
		}
	}

	private boolean puedeGestionarSoluciones(UserDetails userDetails) {
		return authorizationService.tienePermiso(userDetails, MODULO_TAREAS, "EDITAR")
				|| authorizationService.tienePermiso(userDetails, MODULO_TAREAS, "CREAR");
	}

	public record GuardarSolucionRequest(
			@NotBlank @Size(max = 180) String titulo,
			CategoriaSolucion categoria,
			@NotBlank @Size(max = 1000) String sintoma,
			@NotBlank @Size(max = 3000) String solucion,
			@Size(max = 300) String etiquetas,
			Long tareaOrigenId) {

		GuardarSolucionCommand toCommand() {
			return new GuardarSolucionCommand(titulo, categoria, sintoma, solucion, etiquetas, tareaOrigenId);
		}
	}
}
