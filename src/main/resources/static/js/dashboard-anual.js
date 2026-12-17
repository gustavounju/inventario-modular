(function () {
	'use strict';

	const root = document.getElementById('da-root');
	if (!root) return;

	const state = {
		anio: root.dataset.anioInicial || '',
		mes: null,
		tecnico: '',
		fuero: '',
		solicitante: '',
		estado: 'TODAS',
		tipo: '',
		q: '',
		page: 1,
		pageSize: 25,
		data: null,
		filtroSolicitanteLocal: ''
	};

	const MESES_NOMBRES = [
		'', 'Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio',
		'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre'
	];

	const elAnio = document.getElementById('da-anio');
	const elTecnico = document.getElementById('da-tecnico');
	const elFuero = document.getElementById('da-fuero');
	const elSolicitante = document.getElementById('da-solicitante');
	const elEstado = document.getElementById('da-estado');
	const elQ = document.getElementById('da-q');
	const elBtnLimpiar = document.getElementById('da-btn-limpiar');
	const elBtnCsv = document.getElementById('da-btn-csv');
	const elChips = document.getElementById('da-chips');
	const elBuscarSol = document.getElementById('da-buscar-solicitante');
	const elPrevPage = document.getElementById('da-prev-page');
	const elNextPage = document.getElementById('da-next-page');

	let debounceTimer = null;

	function esc(str) {
		if (str == null) return '';
		return String(str)
			.replace(/&/g, '&amp;')
			.replace(/</g, '&lt;')
			.replace(/>/g, '&gt;')
			.replace(/"/g, '&quot;');
	}

	function buildQueryParams() {
		const params = new URLSearchParams();
		if (state.anio) params.set('anio', state.anio);
		if (state.mes) params.set('mes', String(state.mes));
		if (state.tecnico) params.set('tecnico', state.tecnico);
		if (state.fuero) params.set('fuero', state.fuero);
		if (state.solicitante) params.set('solicitante', state.solicitante);
		if (state.estado && state.estado !== 'TODAS') params.set('estado', state.estado);
		if (state.tipo) params.set('tipo', state.tipo);
		if (state.q) params.set('q', state.q);
		return params.toString();
	}

	function updateCsvLink() {
		if (!elBtnCsv) return;
		const qs = buildQueryParams();
		elBtnCsv.href = '/api/v1/reportes/anual.csv' + (qs ? '?' + qs : '');
	}

	async function cargarDatos() {
		updateCsvLink();
		const qs = buildQueryParams();
		const url = '/api/v1/reportes/anual' + (qs ? '?' + qs : '');
		try {
			const resp = await fetch(url, { headers: { 'Accept': 'application/json' } });
			if (!resp.ok) throw new Error('HTTP ' + resp.status);
			const data = await resp.json();
			state.data = data;
			state.anio = data.anioSeleccionado || state.anio;
			state.page = 1;
			renderAll(data);
		} catch (err) {
			console.error('Error cargando dashboard anual:', err);
			const tbody = document.getElementById('da-tabla-body');
			if (tbody) {
				tbody.innerHTML = '<tr><td colspan="9" class="da-empty">No se pudieron cargar los datos del dashboard anual.</td></tr>';
			}
		}
	}

	function renderAll(data) {
		renderSelects(data);
		renderChips(data);
		renderKpis(data);
		renderMonthsChart(data.porMes || []);
		renderRanking('rank-tecnicos', data.porTecnico || [], state.tecnico, 'tecnico', 'badge-count-tecnicos');
		renderRanking('rank-fueros', data.porFuero || [], state.fuero, 'fuero', 'badge-count-fueros');
		renderSolicitantesRanking(data.porSolicitante || []);
		renderRanking('rank-tipos', data.porTipo || [], state.tipo, 'tipo', null);
		renderRanking('rank-prioridades', data.porPrioridad || [], '', null, null);
		renderTabla(data.tareas || []);
		updateCsvLink();
	}

	function renderSelects(data) {
		const anios = data.aniosDisponibles || [];
		elAnio.innerHTML = '';
		anios.forEach(a => {
			const opt = document.createElement('option');
			opt.value = String(a);
			opt.textContent = String(a);
			if (String(a) === String(data.anioSeleccionado)) opt.selected = true;
			elAnio.appendChild(opt);
		});
		const optTodos = document.createElement('option');
		optTodos.value = 'TODOS';
		optTodos.textContent = 'Todos los años (Histórico)';
		if (data.anioSeleccionado === 'TODOS') optTodos.selected = true;
		elAnio.appendChild(optTodos);

		populateSelect(elTecnico, 'Todos los técnicos', data.tecnicosDisponibles || [], state.tecnico, true);
		populateSelect(elFuero, 'Todos los fueros', (data.fuerosDisponibles || []).map(f => ({ clave: f, etiqueta: f })), state.fuero, false);
		populateSelect(elSolicitante, 'Todos los solicitantes', data.solicitantesDisponibles || [], state.solicitante, true);
		elEstado.value = state.estado || 'TODAS';
	}

	function populateSelect(selectEl, placeholder, items, currentVal, caseInsensitive) {
		selectEl.innerHTML = '';
		const first = document.createElement('option');
		first.value = '';
		first.textContent = placeholder;
		selectEl.appendChild(first);
		items.forEach(item => {
			const opt = document.createElement('option');
			opt.value = item.clave;
			opt.textContent = item.etiqueta;
			const match = caseInsensitive
				? (currentVal && item.clave.toLowerCase() === currentVal.toLowerCase())
				: (currentVal && item.clave === currentVal);
			if (match) opt.selected = true;
			selectEl.appendChild(opt);
		});
	}

	function renderChips(data) {
		const chips = [];
		if (state.mes) {
			chips.push({ label: 'Mes: ' + MESES_NOMBRES[state.mes], clear: () => { state.mes = null; } });
		}
		if (state.tecnico) {
			const found = (data.tecnicosDisponibles || []).find(t => t.clave.toLowerCase() === state.tecnico.toLowerCase());
			chips.push({ label: 'Técnico: ' + (found ? found.etiqueta : state.tecnico), clear: () => { state.tecnico = ''; } });
		}
		if (state.fuero) {
			chips.push({ label: 'Fuero: ' + state.fuero, clear: () => { state.fuero = ''; } });
		}
		if (state.solicitante) {
			const found = (data.solicitantesDisponibles || []).find(s => s.clave.toLowerCase() === state.solicitante.toLowerCase());
			chips.push({ label: 'Solicitante: ' + (found ? found.etiqueta : state.solicitante), clear: () => { state.solicitante = ''; } });
		}
		if (state.estado && state.estado !== 'TODAS') {
			chips.push({ label: 'Estado: ' + state.estado, clear: () => { state.estado = 'TODAS'; } });
		}
		if (state.tipo) {
			chips.push({ label: 'Tipo: ' + state.tipo, clear: () => { state.tipo = ''; } });
		}
		if (state.q) {
			chips.push({ label: 'Búsqueda: "' + state.q + '"', clear: () => { state.q = ''; elQ.value = ''; } });
		}

		if (chips.length === 0) {
			elChips.style.display = 'none';
			elChips.innerHTML = '';
			return;
		}
		elChips.style.display = 'flex';
		elChips.innerHTML = '<span style="font-size:11.5px; font-weight:700; color:var(--text-secondary,#365666);">Filtros activos:</span>';
		chips.forEach(ch => {
			const span = document.createElement('span');
			span.className = 'da-chip';
			span.innerHTML = esc(ch.label) + ' <button type="button" aria-label="Quitar filtro">×</button>';
			span.querySelector('button').addEventListener('click', () => {
				ch.clear();
				cargarDatos();
			});
			elChips.appendChild(span);
		});
	}

	function renderKpis(data) {
		const k = data.kpis || {};
		document.getElementById('kpi-total').textContent = k.total ?? 0;
		document.getElementById('kpi-anio-sub').textContent = data.anioSeleccionado === 'TODOS'
			? 'Histórico completo'
			: ('Año ' + data.anioSeleccionado + (state.mes ? ' · ' + MESES_NOMBRES[state.mes] : ''));
		document.getElementById('kpi-cerradas').textContent = k.cerradas ?? 0;
		document.getElementById('kpi-pct-resolucion').textContent = (k.porcentajeResolucion ?? 0) + '% de resolución';
		const abiertas = (k.pendientes || 0) + (k.enProceso || 0);
		document.getElementById('kpi-abiertas').textContent = abiertas;
		document.getElementById('kpi-abiertas-sub').textContent = (k.pendientes || 0) + ' pend. · ' + (k.enProceso || 0) + ' en proceso';
		document.getElementById('kpi-canceladas').textContent = k.canceladas ?? 0;
		document.getElementById('kpi-prom-mes').textContent = k.promedioMensual ?? 0;

		const tiempoEl = document.getElementById('kpi-tiempo-medio');
		if (k.tiempoPromedioHoras == null) {
			tiempoEl.textContent = '—';
		} else if (k.tiempoPromedioHoras >= 48) {
			tiempoEl.textContent = (k.tiempoPromedioHoras / 24).toFixed(1) + ' d';
		} else {
			tiempoEl.textContent = k.tiempoPromedioHoras + ' h';
		}
	}

	function renderMonthsChart(meses) {
		const container = document.getElementById('da-months-chart');
		container.innerHTML = '';
		const maxVal = Math.max(1, ...meses.map(m => m.total || 0));

		meses.forEach(m => {
			const col = document.createElement('div');
			col.className = 'da-month-col' + (state.mes === m.mes ? ' is-selected' : '');
			col.title = m.etiqueta + ': ' + m.total + ' total (' + m.cerradas + ' resueltas, ' + m.abiertas + ' abiertas, ' + m.canceladas + ' canceladas)';

			const hCerr = Math.round(((m.cerradas || 0) / maxVal) * 100);
			const hAb = Math.round(((m.abiertas || 0) / maxVal) * 100);
			const hCanc = Math.round(((m.canceladas || 0) / maxVal) * 100);

			col.innerHTML =
				'<span class="da-month-total">' + (m.total > 0 ? m.total : '') + '</span>' +
				'<div class="da-month-bar-wrap">' +
					(hCanc > 0 ? '<div class="da-bar-seg" style="height:' + hCanc + '%; background:#94a3b8;"></div>' : '') +
					(hAb > 0 ? '<div class="da-bar-seg" style="height:' + hAb + '%; background:#f59e0b;"></div>' : '') +
					(hCerr > 0 ? '<div class="da-bar-seg" style="height:' + hCerr + '%; background:#10b981;"></div>' : '') +
				'</div>' +
				'<span class="da-month-label">' + esc(m.etiqueta) + '</span>';

			col.addEventListener('click', () => {
				state.mes = (state.mes === m.mes) ? null : m.mes;
				cargarDatos();
			});
			container.appendChild(col);
		});
	}

	function renderSolicitantesRanking(items) {
		const qLocal = (state.filtroSolicitanteLocal || '').trim().toLowerCase();
		const filtered = qLocal
			? items.filter(it => (it.etiqueta || '').toLowerCase().includes(qLocal) || (it.subetiqueta || '').toLowerCase().includes(qLocal))
			: items;
		renderRanking('rank-solicitantes', filtered, state.solicitante, 'solicitante', 'badge-count-solicitantes', items.length);
	}

	function renderRanking(containerId, items, activeKey, filterField, badgeId, totalOverride) {
		const container = document.getElementById(containerId);
		if (badgeId) {
			const badge = document.getElementById(badgeId);
			if (badge) badge.textContent = String(totalOverride != null ? totalOverride : items.length);
		}
		container.innerHTML = '';
		if (!items || items.length === 0) {
			container.innerHTML = '<div class="da-empty">Sin datos para este filtro</div>';
			return;
		}
		const maxCount = Math.max(1, ...items.map(i => i.total || 0));

		items.forEach(item => {
			const isSelected = activeKey && item.clave.toLowerCase() === activeKey.toLowerCase();
			const btn = document.createElement('button');
			btn.type = 'button';
			btn.className = 'da-rank-item' + (isSelected ? ' is-selected' : '');
			if (!filterField) btn.style.cursor = 'default';

			const widthPct = Math.max(3, Math.round((item.total / maxCount) * 100));
			btn.innerHTML =
				'<div class="da-rank-top">' +
					'<span class="da-rank-name" title="' + esc(item.etiqueta) + '">' +
						esc(item.etiqueta) +
						(item.subetiqueta ? '<span class="da-rank-sub">' + esc(item.subetiqueta) + '</span>' : '') +
					'</span>' +
					'<span class="da-rank-stats">' + item.total + ' <span style="font-weight:500;opacity:0.75;">(' + item.porcentaje + '%)</span></span>' +
				'</div>' +
				'<div class="da-rank-bar-bg">' +
					'<div class="da-rank-bar-fill" style="width:' + widthPct + '%; background:' + esc(item.color || '#006f99') + ';"></div>' +
				'</div>' +
				'<div class="da-rank-meta">' +
					'<span>✓ ' + item.cerradas + ' resueltas</span>' +
					'<span>' + (item.pendientes > 0 ? ('⏳ ' + item.pendientes + ' abiertas') : '') + '</span>' +
				'</div>';

			if (filterField) {
				btn.addEventListener('click', () => {
					state[filterField] = isSelected ? '' : item.clave;
					cargarDatos();
				});
			}
			container.appendChild(btn);
		});
	}

	function renderTabla(tareas) {
		const tbody = document.getElementById('da-tabla-body');
		const badge = document.getElementById('badge-count-tareas');
		const pageInfo = document.getElementById('da-page-info');
		if (badge) badge.textContent = tareas.length + (tareas.length === 1 ? ' tarea' : ' tareas');

		if (!tareas || tareas.length === 0) {
			tbody.innerHTML = '<tr><td colspan="9" class="da-empty">No hay tareas que coincidan con los filtros seleccionados.</td></tr>';
			if (pageInfo) pageInfo.textContent = '0 resultados';
			elPrevPage.disabled = true;
			elNextPage.disabled = true;
			return;
		}

		const totalPages = Math.max(1, Math.ceil(tareas.length / state.pageSize));
		if (state.page > totalPages) state.page = totalPages;
		const start = (state.page - 1) * state.pageSize;
		const slice = tareas.slice(start, start + state.pageSize);

		tbody.innerHTML = '';
		slice.forEach(t => {
			const tr = document.createElement('tr');
			const obs = t.observacionesCierre
				? '<div style="font-size:11px; color:var(--text-secondary,#537080); margin-top:2px;">✓ ' + esc(t.observacionesCierre.slice(0, 140)) + (t.observacionesCierre.length > 140 ? '…' : '') + '</div>'
				: '';
			tr.innerHTML =
				'<td><strong>#' + esc(t.id) + '</strong></td>' +
				'<td style="white-space:nowrap;">' + esc(t.fecha) + '</td>' +
				'<td><strong>' + esc(t.titulo) + '</strong>' + obs + '</td>' +
				'<td><button type="button" class="da-link-pill" data-filter-tecnico="' + esc(t.tecnicoClave) + '">' + esc(t.tecnicoNombre) + '</button></td>' +
				'<td><button type="button" class="da-link-pill" data-filter-solicitante="' + esc(t.solicitanteClave) + '">' + esc(t.solicitanteNombre) + '</button></td>' +
				'<td><button type="button" class="da-link-pill" data-filter-fuero="' + esc(t.fuero) + '">' + esc(t.fuero) + '</button></td>' +
				'<td style="white-space:nowrap;">' + esc(t.equipo) + '</td>' +
				'<td>' + esc(t.tipoEtiqueta) + '</td>' +
				'<td><span class="da-badge da-badge-' + esc(t.estado) + '">' + esc(t.estado) + '</span></td>';

			tr.querySelector('[data-filter-tecnico]').addEventListener('click', () => {
				state.tecnico = t.tecnicoClave;
				cargarDatos();
			});
			tr.querySelector('[data-filter-solicitante]').addEventListener('click', () => {
				state.solicitante = t.solicitanteClave;
				cargarDatos();
			});
			tr.querySelector('[data-filter-fuero]').addEventListener('click', () => {
				state.fuero = t.fuero;
				cargarDatos();
			});
			tbody.appendChild(tr);
		});

		if (pageInfo) {
			pageInfo.textContent = 'Mostrando ' + (start + 1) + '–' + (start + slice.length) + ' de ' + tareas.length + ' · Página ' + state.page + ' de ' + totalPages;
		}
		elPrevPage.disabled = state.page <= 1;
		elNextPage.disabled = state.page >= totalPages;
	}

	// Event listeners
	elAnio.addEventListener('change', () => {
		state.anio = elAnio.value;
		state.mes = null;
		cargarDatos();
	});
	elTecnico.addEventListener('change', () => {
		state.tecnico = elTecnico.value;
		cargarDatos();
	});
	elFuero.addEventListener('change', () => {
		state.fuero = elFuero.value;
		cargarDatos();
	});
	elSolicitante.addEventListener('change', () => {
		state.solicitante = elSolicitante.value;
		cargarDatos();
	});
	elEstado.addEventListener('change', () => {
		state.estado = elEstado.value;
		cargarDatos();
	});
	elQ.addEventListener('input', () => {
		clearTimeout(debounceTimer);
		debounceTimer = setTimeout(() => {
			state.q = elQ.value.trim();
			cargarDatos();
		}, 280);
	});
	elBtnLimpiar.addEventListener('click', () => {
		state.mes = null;
		state.tecnico = '';
		state.fuero = '';
		state.solicitante = '';
		state.estado = 'TODAS';
		state.tipo = '';
		state.q = '';
		state.filtroSolicitanteLocal = '';
		elQ.value = '';
		if (elBuscarSol) elBuscarSol.value = '';
		cargarDatos();
	});
	if (elBuscarSol) {
		elBuscarSol.addEventListener('input', () => {
			state.filtroSolicitanteLocal = elBuscarSol.value;
			if (state.data) {
				renderSolicitantesRanking(state.data.porSolicitante || []);
			}
		});
	}
	elPrevPage.addEventListener('click', () => {
		if (state.page > 1 && state.data) {
			state.page--;
			renderTabla(state.data.tareas || []);
		}
	});
	elNextPage.addEventListener('click', () => {
		if (state.data) {
			const totalPages = Math.ceil((state.data.tareas || []).length / state.pageSize);
			if (state.page < totalPages) {
				state.page++;
				renderTabla(state.data.tareas || []);
			}
		}
	});

	// Tema claro/nocturno y Pantalla Completa nativa del navegador
	const elBtnTheme = document.getElementById('da-btn-theme');
	const elThemeIcon = document.getElementById('da-theme-icon');
	const elThemeLabel = document.getElementById('da-theme-label');
	const elBtnFs = document.getElementById('da-btn-fullscreen');

	function syncThemeUi() {
		const current = document.documentElement.getAttribute('data-theme') || 'light';
		if (elThemeIcon && elThemeLabel) {
			if (current === 'dark') {
				elThemeIcon.textContent = '🌙';
				elThemeLabel.textContent = 'Tema Nocturno';
			} else {
				elThemeIcon.textContent = '☀️';
				elThemeLabel.textContent = 'Tema Claro';
			}
		}
	}

	if (elBtnTheme) {
		syncThemeUi();
		elBtnTheme.addEventListener('click', () => {
			const current = document.documentElement.getAttribute('data-theme') || 'light';
			const next = current === 'dark' ? 'light' : 'dark';
			document.documentElement.setAttribute('data-theme', next);
			try { localStorage.setItem('modular-app-theme-v3', next); } catch (e) {}
			syncThemeUi();
		});
	}

	if (elBtnFs) {
		function syncFsUi() {
			elBtnFs.textContent = document.fullscreenElement ? '✕ Salir pantalla completa' : '⛶ Pantalla completa';
		}
		elBtnFs.addEventListener('click', () => {
			if (!document.fullscreenElement) {
				if (document.documentElement.requestFullscreen) {
					document.documentElement.requestFullscreen().catch(() => {});
				}
			} else if (document.exitFullscreen) {
				document.exitFullscreen().catch(() => {});
			}
		});
		document.addEventListener('fullscreenchange', syncFsUi);
		syncFsUi();
	}

	cargarDatos();
})();
