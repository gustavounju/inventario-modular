package ar.gov.justiciajujuy.sanpedro.inventario.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import java.util.List;

import javax.naming.directory.BasicAttribute;
import javax.naming.directory.BasicAttributes;
import javax.naming.directory.SearchControls;

import ar.gov.justiciajujuy.sanpedro.inventario.config.ActiveDirectoryProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ldap.core.AttributesMapper;
import org.springframework.ldap.core.LdapOperations;

class ActiveDirectoryDomainServiceTests {

	@Test
	void noConsultaLdapCuandoEstaDesactivado() {
		ActiveDirectoryProperties properties = new ActiveDirectoryProperties();
		LdapOperations ldapOperations = mock(LdapOperations.class);
		ActiveDirectoryDomainService service = new ActiveDirectoryDomainService(properties, ldapOperations);

		ActiveDirectoryDomainService.DominioUsuarios resultado = service.buscarUsuarios("gm");

		assertThat(resultado.disponible()).isFalse();
		assertThat(resultado.consultaRealizada()).isTrue();
		assertThat(resultado.query()).isEqualTo("gm");
		assertThat(resultado.mensaje()).isEqualTo("LDAP esta desactivado en este entorno.");
		assertThat(resultado.usuarios()).isEmpty();
	}

	@Test
	void noConsultaLdapSinBusquedaExplicita() {
		ActiveDirectoryProperties properties = new ActiveDirectoryProperties();
		properties.setEnabled(true);
		LdapOperations ldapOperations = mock(LdapOperations.class);
		ActiveDirectoryDomainService service = new ActiveDirectoryDomainService(properties, ldapOperations);

		ActiveDirectoryDomainService.DominioUsuarios resultado = service.listarUsuarios();

		assertThat(resultado.disponible()).isFalse();
		assertThat(resultado.consultaRealizada()).isFalse();
		assertThat(resultado.mensaje()).isEqualTo("Ingrese al menos 2 caracteres para buscar usuarios de dominio.");
		verify(ldapOperations, never()).search(any(String.class), any(String.class), any(SearchControls.class),
				any(AttributesMapper.class));
	}

	@Test
	void informaCuentaLectoraIncompletaSinConsultarLdap() {
		ActiveDirectoryProperties properties = new ActiveDirectoryProperties();
		properties.setEnabled(true);
		properties.setReadOnlyUserDn("CN=lector-inventario,OU=Servicios,DC=podjudsp,DC=local");
		LdapOperations ldapOperations = mock(LdapOperations.class);
		ActiveDirectoryDomainService service = new ActiveDirectoryDomainService(properties, ldapOperations);

		ActiveDirectoryDomainService.DominioUsuarios resultado = service.buscarUsuarios("usuario.tecnico");

		assertThat(resultado.disponible()).isFalse();
		assertThat(resultado.consultaRealizada()).isTrue();
		assertThat(resultado.mensaje()).isEqualTo("La cuenta LDAP lectora no tiene clave configurada.");
		verify(ldapOperations, never()).search(any(String.class), any(String.class), any(SearchControls.class),
				any(AttributesMapper.class));
	}

	@Test
	@SuppressWarnings("unchecked")
	void mapeaUsuariosDelDirectorioSinClavesNiAtributosSensibles() throws Exception {
		ActiveDirectoryProperties properties = new ActiveDirectoryProperties();
		properties.setEnabled(true);
		properties.setUserSearchBase("OU=Usuarios");
		properties.setUserSearchFilter("(objectClass=user)");
		LdapOperations ldapOperations = mock(LdapOperations.class);
		BasicAttributes attributes = new BasicAttributes();
		attributes.put(new BasicAttribute("sAMAccountName", "usuario.tecnico"));
		attributes.put(new BasicAttribute("displayName", "Usuario Tecnico"));
		attributes.put(new BasicAttribute("department", "Informatica"));

		when(ldapOperations.search(
				eq("OU=Usuarios"),
				any(String.class),
				any(SearchControls.class),
				any(AttributesMapper.class)))
			.thenAnswer(invocation -> List.of(
					((AttributesMapper<ActiveDirectoryDomainService.UsuarioDominio>) invocation.getArgument(3))
							.mapFromAttributes(attributes)));

		ActiveDirectoryDomainService service = new ActiveDirectoryDomainService(properties, ldapOperations);

		ActiveDirectoryDomainService.DominioUsuarios resultado = service.buscarUsuarios("usuario.tecnico");

		assertThat(resultado.disponible()).isTrue();
		assertThat(resultado.query()).isEqualTo("usuario.tecnico");
		assertThat(resultado.usuarios()).containsExactly(
				new ActiveDirectoryDomainService.UsuarioDominio("usuario.tecnico", "Usuario Tecnico", "Informatica"));
	}

	@Test
	@SuppressWarnings("unchecked")
	void validaExistenciaExactaDeUsuarioAceptandoDominioWindows() throws Exception {
		ActiveDirectoryProperties properties = new ActiveDirectoryProperties();
		properties.setEnabled(true);
		properties.setDomain("podjudsp.local");
		properties.setUserSearchBase("OU=Usuarios");
		properties.setUserSearchFilter("(objectClass=user)");
		LdapOperations ldapOperations = mock(LdapOperations.class);
		BasicAttributes attributes = new BasicAttributes();
		attributes.put(new BasicAttribute("sAMAccountName", "gmurad"));

		when(ldapOperations.search(
				eq("OU=Usuarios"),
				any(String.class),
				any(SearchControls.class),
				any(AttributesMapper.class)))
			.thenAnswer(invocation -> List.of(
					((AttributesMapper<String>) invocation.getArgument(3)).mapFromAttributes(attributes)));

		ActiveDirectoryDomainService service = new ActiveDirectoryDomainService(properties, ldapOperations);

		assertThat(service.existeUsuario("PODJUDSP\\gmurad")).isTrue();
		ArgumentCaptor<String> filterCaptor = ArgumentCaptor.forClass(String.class);
		verify(ldapOperations).search(any(String.class), filterCaptor.capture(), any(SearchControls.class),
				any(AttributesMapper.class));
		assertThat(filterCaptor.getValue()).contains("(sAMAccountName=gmurad)");
	}

	@Test
	void validaExistenciaExactaRetornaFalseSiLdapEstaDesactivado() {
		ActiveDirectoryDomainService service = new ActiveDirectoryDomainService(
				new ActiveDirectoryProperties(), (LdapOperations) null);

		assertThat(service.existeUsuario("gmurad")).isFalse();
	}

	@Test
	@SuppressWarnings("unchecked")
	void listaSolicitantesDeTareasExcluyendoCuentasAdm() throws Exception {
		ActiveDirectoryProperties properties = new ActiveDirectoryProperties();
		properties.setEnabled(true);
		properties.setUserSearchBase("OU=Usuarios");
		properties.setUserSearchFilter("(objectClass=user)");
		LdapOperations ldapOperations = mock(LdapOperations.class);
		BasicAttributes usuarioComun = new BasicAttributes();
		usuarioComun.put(new BasicAttribute("sAMAccountName", "mesa.entrada"));
		usuarioComun.put(new BasicAttribute("displayName", "Mesa de Entrada"));
		usuarioComun.put(new BasicAttribute("department", "Mesa de ayuda"));
		BasicAttributes usuarioAdm = new BasicAttributes();
		usuarioAdm.put(new BasicAttribute("sAMAccountName", "mesa_ADM"));
		usuarioAdm.put(new BasicAttribute("displayName", "Mesa Administrador"));
		usuarioAdm.put(new BasicAttribute("department", "Mesa de ayuda"));

		when(ldapOperations.search(
				eq("OU=Usuarios"),
				eq("(objectClass=user)"),
				any(SearchControls.class),
				any(AttributesMapper.class)))
			.thenAnswer(invocation -> List.of(
					((AttributesMapper<ActiveDirectoryDomainService.UsuarioDominio>) invocation.getArgument(3))
							.mapFromAttributes(usuarioComun),
					((AttributesMapper<ActiveDirectoryDomainService.UsuarioDominio>) invocation.getArgument(3))
							.mapFromAttributes(usuarioAdm)));

		ActiveDirectoryDomainService service = new ActiveDirectoryDomainService(properties, ldapOperations);

		ActiveDirectoryDomainService.DominioUsuarios resultado = service.listarUsuariosParaTareas();

		assertThat(resultado.disponible()).isTrue();
		assertThat(resultado.usuarios()).containsExactly(
				new ActiveDirectoryDomainService.UsuarioDominio("mesa.entrada", "Mesa de Entrada", "Mesa de ayuda"));
	}

	@Test
	@SuppressWarnings("unchecked")
	void escapaLaBusquedaAntesDeArmarElFiltroLdap() {
		ActiveDirectoryProperties properties = new ActiveDirectoryProperties();
		properties.setEnabled(true);
		LdapOperations ldapOperations = mock(LdapOperations.class);
		when(ldapOperations.search(
				any(String.class),
				any(String.class),
				any(SearchControls.class),
				any(AttributesMapper.class)))
			.thenReturn(List.of());
		ActiveDirectoryDomainService service = new ActiveDirectoryDomainService(properties, ldapOperations);

		service.buscarUsuarios("gm*)(admin");

		ArgumentCaptor<String> filterCaptor = ArgumentCaptor.forClass(String.class);
		verify(ldapOperations).search(any(String.class), filterCaptor.capture(), any(SearchControls.class),
				any(AttributesMapper.class));
		assertThat(filterCaptor.getValue()).contains("gm\\2a\\29\\28admin");
	}

	@Test
	void parseaFueroCorrectamenteDesdeDistinguishedName() {
		ActiveDirectoryDomainService service = new ActiveDirectoryDomainService(new ActiveDirectoryProperties(), (LdapOperations) null);

		String dn = "CN=TTSIVVOC100002,OU=Vocalia 10,OU=Sala IV,OU=Tribunal de Trabajo,OU=EQUIPOS,OU=PODJUDSP,DC=podjudsp,DC=local";
		String fuero = service.parsearFueroDesdeDn(dn);

		assertThat(fuero).isEqualTo("Tribunal de Trabajo - Sala IV - Vocalia 10");
	}

	@Test
	void parseaFueroRetornaNullSiSoloHayContenedoresIgnorados() {
		ActiveDirectoryDomainService service = new ActiveDirectoryDomainService(new ActiveDirectoryProperties(), (LdapOperations) null);

		String dn = "CN=PC-01,OU=EQUIPOS,OU=PODJUDSP,DC=podjudsp,DC=local";
		String fuero = ActiveDirectoryDomainService.parsearFueroDesdeDn(dn);

		assertThat(fuero).isNull();
	}

	@Test
	@SuppressWarnings("unchecked")
	void mapeaUsuariosDeduciendoFueroDesdeDistinguishedNameCuandoDepartmentEstaVacio() throws Exception {
		ActiveDirectoryProperties properties = new ActiveDirectoryProperties();
		properties.setEnabled(true);
		properties.setUserSearchBase("OU=USUARIOS,OU=PODJUDSP");
		properties.setUserSearchFilter("(objectClass=user)");
		LdapOperations ldapOperations = mock(LdapOperations.class);
		BasicAttributes attributes = new BasicAttributes();
		attributes.put(new BasicAttribute("sAMAccountName", "iconde"));
		attributes.put(new BasicAttribute("displayName", "Ines Conde"));
		attributes.put(new BasicAttribute("distinguishedName",
				"CN=Ines Conde,OU=Vocalia 7,OU=Sala III,OU=Tribunal de Familias,OU=USUARIOS,OU=PODJUDSP,DC=podjudsp,DC=local"));

		when(ldapOperations.search(
				eq("OU=USUARIOS,OU=PODJUDSP"),
				any(String.class),
				any(SearchControls.class),
				any(AttributesMapper.class)))
			.thenAnswer(invocation -> List.of(
					((AttributesMapper<ActiveDirectoryDomainService.UsuarioDominio>) invocation.getArgument(3))
							.mapFromAttributes(attributes)));

		ActiveDirectoryDomainService service = new ActiveDirectoryDomainService(properties, ldapOperations);

		ActiveDirectoryDomainService.DominioUsuarios resultado = service.buscarUsuarios("conde");

		assertThat(resultado.disponible()).isTrue();
		assertThat(resultado.usuarios()).containsExactly(
				new ActiveDirectoryDomainService.UsuarioDominio("iconde", "Ines Conde",
						"Tribunal de Familias - Sala III - Vocalia 7"));
	}

	@Test
	@SuppressWarnings("unchecked")
	void obtieneFueroDeUsuarioYLoCachea() throws Exception {
		ActiveDirectoryProperties properties = new ActiveDirectoryProperties();
		properties.setEnabled(true);
		properties.setUserSearchBase("OU=USUARIOS,OU=PODJUDSP");
		properties.setUserSearchFilter("(objectClass=user)");
		LdapOperations ldapOperations = mock(LdapOperations.class);
		BasicAttributes attributes = new BasicAttributes();
		attributes.put(new BasicAttribute("sAMAccountName", "gmurad"));
		attributes.put(new BasicAttribute("displayName", "Gustavo Murad"));
		attributes.put(new BasicAttribute("distinguishedName",
				"CN=Gustavo Murad,OU=Sistemas,OU=USUARIOS,OU=PODJUDSP,DC=podjudsp,DC=local"));

		when(ldapOperations.search(
				eq("OU=USUARIOS,OU=PODJUDSP"),
				any(String.class),
				any(SearchControls.class),
				any(AttributesMapper.class)))
			.thenAnswer(invocation -> List.of(
					((AttributesMapper<ActiveDirectoryDomainService.UsuarioDominio>) invocation.getArgument(3))
							.mapFromAttributes(attributes)));

		ActiveDirectoryDomainService service = new ActiveDirectoryDomainService(properties, ldapOperations);

		String fuero = service.obtenerFueroDeUsuario("gmurad");
		assertThat(fuero).isEqualTo("Sistemas");

		// Segunda llamada debe salir de cache sin consultar de nuevo LDAP
		String fueroCacheado = service.obtenerFueroDeUsuario("gmurad");
		assertThat(fueroCacheado).isEqualTo("Sistemas");
		verify(ldapOperations, org.mockito.Mockito.times(1)).search(any(String.class), any(String.class),
				any(SearchControls.class), any(AttributesMapper.class));
	}

	@Test
	@SuppressWarnings("unchecked")
	void debeCachearConsultaNegativaYNoConsultarLdapEnModoSoloCache() {
		ActiveDirectoryProperties properties = new ActiveDirectoryProperties();
		properties.setEnabled(true);
		properties.setBaseDn("DC=podjudsp,DC=local");
		properties.setUserSearchBase("OU=USUARIOS,OU=PODJUDSP,DC=podjudsp,DC=local");
		properties.setUserSearchFilter("(objectClass=user)");
		LdapOperations ldapOperations = mock(LdapOperations.class);

		when(ldapOperations.search(
				eq("OU=USUARIOS,OU=PODJUDSP"),
				any(String.class),
				any(SearchControls.class),
				any(AttributesMapper.class)))
			.thenReturn(List.of());

		ActiveDirectoryDomainService service = new ActiveDirectoryDomainService(properties, ldapOperations);

		// Lectura solo de caché nunca debe disparar consultas LDAP
		assertThat(service.obtenerFueroDeUsuarioEnCache("usuario.inexistente")).isNull();
		verify(ldapOperations, org.mockito.Mockito.never()).search(any(String.class), any(String.class),
				any(SearchControls.class), any(AttributesMapper.class));

		// Dos llamadas reales para un usuario sin resultado en AD solo deben consultar LDAP una vez (caché negativo)
		assertThat(service.obtenerFueroDeUsuario("usuario.inexistente")).isNull();
		assertThat(service.obtenerFueroDeUsuario("usuario.inexistente")).isNull();
		verify(ldapOperations, org.mockito.Mockito.times(1)).search(any(String.class), any(String.class),
				any(SearchControls.class), any(AttributesMapper.class));
	}
}

