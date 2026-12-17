package ar.gov.justiciajujuy.sanpedro.inventario.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Sql(scripts = "/sql/limpiar-seguridad-modular-test.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = "/sql/seguridad-modular-test.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class DashboardAnualControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void debeRenderizarVistaYResponderApiYExportacionCsvParaUsuarioAutorizado() throws Exception {
		mockMvc.perform(get("/admin/reportes/anual").with(user("admin.local")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Dashboard Anual de Trabajo")));

		mockMvc.perform(get("/api/v1/reportes/anual")
						.param("anio", "2026")
						.with(user("admin.local")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.anioSeleccionado").value("2026"))
				.andExpect(jsonPath("$.porMes.length()").value(12))
				.andExpect(jsonPath("$.kpis.total").isNumber());

		mockMvc.perform(get("/api/v1/reportes/anual.csv")
						.param("anio", "2026")
						.with(user("admin.local")))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Disposition", containsString("trabajo-anual-2026.csv")))
				.andExpect(content().string(containsString("id,fecha,anio,mes,titulo,tecnico,solicitante,fuero")));
	}

	@Test
	void debeRechazarUsuarioSinPermisosCon403() throws Exception {
		mockMvc.perform(get("/api/v1/reportes/anual").with(user("usuario.inexistente")))
				.andExpect(status().isForbidden());
	}
}
