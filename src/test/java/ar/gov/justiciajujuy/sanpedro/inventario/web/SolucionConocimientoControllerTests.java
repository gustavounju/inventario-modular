package ar.gov.justiciajujuy.sanpedro.inventario.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Sql(scripts = "/sql/limpiar-seguridad-modular-test.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = "/sql/seguridad-modular-test.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class SolucionConocimientoControllerTests {

	@Autowired
	private MockMvc mockMvc;

	private final ObjectMapper objectMapper = new ObjectMapper();

	@Test
	void debeRenderizarVistaSolucionesYPermitirCicloCompletoCrudYBusqueda() throws Exception {
		// 1. Vista MVC /admin/soluciones
		mockMvc.perform(get("/admin/soluciones").with(user("admin.local")))
				.andExpect(status().isOk());

		// 2. Crear nueva solución
		String payload = """
				{
				  "titulo": "Error certificado firma digital en Chrome",
				  "categoria": "FIRMA_SIGJ",
				  "sintoma": "Al firmar en SIGJ aparece error de certificado expirado",
				  "solucion": "Instalar cadena de certificados raíz de AC ONTI y reiniciar navegador",
				  "etiquetas": "firma, chrome, onti, sigj"
				}
				""";

		MvcResult created = mockMvc.perform(post("/api/v1/soluciones")
						.with(user("admin.local"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(payload))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.titulo").value("Error certificado firma digital en Chrome"))
				.andReturn();

		JsonNode json = objectMapper.readTree(created.getResponse().getContentAsString());
		long id = json.get("id").asLong();

		// 3. Buscar por palabra clave
		mockMvc.perform(get("/api/v1/soluciones")
						.param("q", "certificado onti")
						.with(user("admin.local")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(id));

		// 4. Marcar como útil (+1)
		mockMvc.perform(post("/api/v1/soluciones/{id}/util", id)
						.with(user("admin.local"))
						.with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.vecesUtil").value(1));

		// 5. Consultar historial de tareas cerradas
		mockMvc.perform(get("/api/v1/soluciones/historial")
						.with(user("admin.local")))
				.andExpect(status().isOk());

		// 6. Eliminar solución
		mockMvc.perform(delete("/api/v1/soluciones/{id}", id)
						.with(user("admin.local"))
						.with(csrf()))
				.andExpect(status().isNoContent());
	}
}
