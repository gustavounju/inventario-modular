package ar.gov.justiciajujuy.sanpedro.inventario.tareas;

public enum CategoriaSolucion {
	IMPRESORAS("Impresoras y Escáneres"),
	FIRMA_SIGJ("SIGJ / Firma Digital / Tokens"),
	RED_INTERNET("Red, IPs y Conectividad"),
	HARDWARE_PC("Hardware / PC / Monitores"),
	SOFTWARE_SO("Windows, Office y Software"),
	USUARIOS_AD("Active Directory / Accesos"),
	TELEFONIA("Telefonía / Central"),
	OTROS("Otros");

	private final String etiqueta;

	CategoriaSolucion(String etiqueta) {
		this.etiqueta = etiqueta;
	}

	public String getEtiqueta() {
		return etiqueta;
	}
}
