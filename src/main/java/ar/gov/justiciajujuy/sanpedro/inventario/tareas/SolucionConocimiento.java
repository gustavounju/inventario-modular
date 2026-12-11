package ar.gov.justiciajujuy.sanpedro.inventario.tareas;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "base_conocimiento_soluciones")
public class SolucionConocimiento {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 180)
	private String titulo;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 40)
	private CategoriaSolucion categoria = CategoriaSolucion.OTROS;

	@Column(nullable = false, length = 1000)
	private String sintoma;

	@Column(nullable = false, length = 3000)
	private String solucion;

	@Column(length = 300)
	private String etiquetas;

	@Column(name = "tarea_origen_id")
	private Long tareaOrigenId;

	@Column(name = "creado_por", nullable = false, length = 120)
	private String creadoPor;

	@Column(name = "actualizado_por", length = 120)
	private String actualizadoPor;

	@Column(name = "veces_util", nullable = false)
	private int vecesUtil = 0;

	@Column(name = "creado_en", nullable = false, updatable = false)
	private LocalDateTime creadoEn;

	@Column(name = "actualizado_en", nullable = false)
	private LocalDateTime actualizadoEn;

	protected SolucionConocimiento() {
	}

	public SolucionConocimiento(String titulo, CategoriaSolucion categoria, String sintoma, String solucion,
			String etiquetas, Long tareaOrigenId, String creadoPor) {
		this.titulo = titulo;
		this.categoria = categoria == null ? CategoriaSolucion.OTROS : categoria;
		this.sintoma = sintoma;
		this.solucion = solucion;
		this.etiquetas = etiquetas;
		this.tareaOrigenId = tareaOrigenId;
		this.creadoPor = creadoPor;
		this.actualizadoPor = creadoPor;
	}

	@PrePersist
	void prePersist() {
		LocalDateTime ahora = LocalDateTime.now();
		if (this.creadoEn == null) {
			this.creadoEn = ahora;
		}
		if (this.actualizadoEn == null) {
			this.actualizadoEn = ahora;
		}
	}

	@PreUpdate
	void preUpdate() {
		this.actualizadoEn = LocalDateTime.now();
	}

	public void actualizar(String titulo, CategoriaSolucion categoria, String sintoma, String solucion,
			String etiquetas, String actualizadoPor) {
		this.titulo = titulo;
		this.categoria = categoria == null ? CategoriaSolucion.OTROS : categoria;
		this.sintoma = sintoma;
		this.solucion = solucion;
		this.etiquetas = etiquetas;
		this.actualizadoPor = actualizadoPor;
	}

	public void registrarUtil() {
		this.vecesUtil++;
	}

	public Long getId() {
		return id;
	}

	public String getTitulo() {
		return titulo;
	}

	public CategoriaSolucion getCategoria() {
		return categoria;
	}

	public String getSintoma() {
		return sintoma;
	}

	public String getSolucion() {
		return solucion;
	}

	public String getEtiquetas() {
		return etiquetas;
	}

	public Long getTareaOrigenId() {
		return tareaOrigenId;
	}

	public String getCreadoPor() {
		return creadoPor;
	}

	public String getActualizadoPor() {
		return actualizadoPor;
	}

	public int getVecesUtil() {
		return vecesUtil;
	}

	public LocalDateTime getCreadoEn() {
		return creadoEn;
	}

	public LocalDateTime getActualizadoEn() {
		return actualizadoEn;
	}
}
