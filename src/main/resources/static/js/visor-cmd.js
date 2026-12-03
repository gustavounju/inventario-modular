/**
 * SPEC-007: Visor de Tareas — Centro de Comando (Bandeja Operativa + Panel Inspector en Vivo)
 * Sincroniza en tiempo real con #kanban-board (alimentado por Thymeleaf, visor-live.js y electoral-bar.js)
 * sin duplicar lógica de negocio ni alterar endpoints del backend.
 */
(function () {
    'use strict';

    const STORAGE_VIEW_KEY = 'visor_layout_mode_v1'; // 'cmd' | 'kanban'

    const state = {
        tab: 'ACTIVAS', // ACTIVAS | PENDIENTE | EN_PROCESO | CERRADA | CANCELADA
        query: '',
        selectedId: null,
        tasks: [],
        mode: 'cmd',
        closeDraftOpen: false
    };

    let syncTimer = null;
    let observer = null;

    function getBaseUrl() {
        const raw = document.body ? (document.body.getAttribute('data-base') || '/') : '/';
        return raw.endsWith('/') ? raw : raw + '/';
    }

    function isAdminUser() {
        return document.body && document.body.getAttribute('data-is-admin') === 'true';
    }

    function getCsrfToken() {
        const input = document.querySelector('input[name="_csrf"]');
        if (input && input.value) return input.value;
        const meta = document.querySelector('meta[name="csrf-token"]');
        return meta ? meta.getAttribute('content') : '';
    }

    function escapeHtml(str) {
        if (!str) return '';
        return String(str)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function postToEndpoint(relativePath, params) {
        const base = getBaseUrl();
        const cleanPath = relativePath.startsWith('/') ? relativePath.slice(1) : relativePath;
        const form = document.createElement('form');
        form.method = 'POST';
        form.action = base + cleanPath;
        form.style.display = 'none';

        const csrf = getCsrfToken();
        if (csrf) {
            const csrfInput = document.createElement('input');
            csrfInput.type = 'hidden';
            csrfInput.name = '_csrf';
            csrfInput.value = csrf;
            form.appendChild(csrfInput);
        }

        Object.keys(params || {}).forEach(function (key) {
            const input = document.createElement('input');
            input.type = 'hidden';
            input.name = key;
            input.value = params[key] == null ? '' : String(params[key]);
            form.appendChild(input);
        });

        document.body.appendChild(form);
        form.submit();
    }

    function parseCommentsForTask(id) {
        const modal = document.getElementById('comments-modal-' + id);
        if (!modal) return [];
        const nodes = modal.querySelectorAll('.kcomment');
        const list = [];
        nodes.forEach(function (node) {
            const author = (node.querySelector('.kcomment-author')?.textContent || 'Técnico').trim();
            const date = (node.querySelector('.kcomment-date')?.textContent || '').trim();
            const text = (node.querySelector('.kcomment-text')?.textContent || '').trim();
            if (text) {
                list.push({ author: author, date: date, text: text });
            }
        });
        return list;
    }

    function parseStockInfo(id, card) {
        const modal = document.getElementById('stock-modal-visor-' + id);
        const badge = card.querySelector('.kcard-badge-btn--stock');
        let count = 0;
        if (modal) {
            count = modal.querySelectorAll('.kstock-item').length;
        } else if (badge) {
            const match = (badge.textContent || '').match(/\d+/);
            count = match ? parseInt(match[0], 10) : 0;
        }
        return {
            hasModal: !!modal,
            count: count
        };
    }

    function extractTasksFromKanban() {
        const board = document.getElementById('kanban-board');
        if (!board) return [];

        const extracted = [];
        const cols = board.querySelectorAll('.kanban-col[data-status]');

        cols.forEach(function (col) {
            const status = col.getAttribute('data-status') || 'PENDIENTE';
            const cards = col.querySelectorAll('.kcard');

            cards.forEach(function (card) {
                // Respetar filtros externos (ej: electoral-bar.js)
                if (card.style.display === 'none' || card.classList.contains('is-filtered-out')) {
                    return;
                }

                const id = card.getAttribute('data-id') || (card.id || '').replace('kcard-', '');
                if (!id) return;

                const title = (card.querySelector('.kcard-title')?.textContent || 'Sin título').trim();
                const desc = (card.querySelector('.kcard-desc')?.textContent || '').trim();

                // Tipo y prioridad
                let tipo = 'Incidente';
                const badges = card.querySelectorAll('.kcard-header .kbadge');
                badges.forEach(function (b) {
                    if (!b.classList.contains('kbadge--priority') &&
                        !b.classList.contains('kbadge--done') &&
                        !b.classList.contains('kbadge--cancelled')) {
                        const txt = (b.textContent || '').trim();
                        if (txt && txt !== 'PC Disponible') {
                            tipo = txt;
                        }
                    }
                });

                const prioEl = card.querySelector('.kbadge--priority');
                let prioridad = 'MEDIA';
                if (prioEl) {
                    const pTxt = (prioEl.textContent || '').trim().toUpperCase();
                    if (pTxt === 'ALTA' || pTxt === 'BAJA' || pTxt === 'MEDIA') {
                        prioridad = pTxt;
                    }
                }

                // Metadatos
                const metaItems = card.querySelectorAll('.kcard-meta-item');
                const equipo = metaItems.length > 0 ? (metaItems[0].textContent || 'PC genérica').trim() : 'PC genérica';
                const solicitanteEl = card.querySelector('.kcard-meta-item--solicitante');
                const solicitante = (solicitanteEl?.textContent || card.getAttribute('data-usuario') || '—').trim();
                const fueroEl = card.querySelector('.kcard-meta-item--fuero');
                const fuero = (fueroEl?.textContent || card.getAttribute('data-fuero') || 'Sin fuero').trim();
                const assigneeEl = card.querySelector('.kcard-meta-item--assignee');
                const rawResp = (card.getAttribute('data-responsable') || '').trim();
                const responsable = rawResp || (assigneeEl ? assigneeEl.textContent.replace(/^→\s*/, '').trim() : '');
                const dateEl = card.querySelector('.kcard-meta-item--date');
                const fecha = (dateEl?.textContent || '').trim();

                const comments = parseCommentsForTask(id);
                const stock = parseStockInfo(id, card);

                extracted.push({
                    id: String(id),
                    status: status,
                    title: title,
                    desc: desc,
                    tipo: tipo,
                    prioridad: prioridad,
                    equipo: equipo,
                    solicitante: solicitante,
                    fuero: fuero,
                    responsable: responsable,
                    fecha: fecha,
                    comments: comments,
                    stock: stock
                });
            });
        });

        return extracted;
    }

    function getCounts(tasks) {
        let pendientes = 0;
        let enProceso = 0;
        let cerradas = 0;
        let canceladas = 0;
        tasks.forEach(function (t) {
            if (t.status === 'PENDIENTE') pendientes++;
            else if (t.status === 'EN_PROCESO') enProceso++;
            else if (t.status === 'CERRADA') cerradas++;
            else if (t.status === 'CANCELADA') canceladas++;
        });
        return {
            ACTIVAS: pendientes + enProceso,
            PENDIENTE: pendientes,
            EN_PROCESO: enProceso,
            CERRADA: cerradas,
            CANCELADA: canceladas
        };
    }

    function getFilteredTasks() {
        const q = state.query.trim().toLowerCase();
        return state.tasks.filter(function (t) {
            if (state.tab === 'ACTIVAS') {
                if (t.status !== 'PENDIENTE' && t.status !== 'EN_PROCESO') return false;
            } else if (t.status !== state.tab) {
                return false;
            }

            if (!q) return true;
            const hay = (
                '#' + t.id + ' ' +
                t.title + ' ' +
                t.desc + ' ' +
                t.solicitante + ' ' +
                t.fuero + ' ' +
                t.equipo + ' ' +
                t.responsable + ' ' +
                t.tipo
            ).toLowerCase();
            return hay.indexOf(q) !== -1;
        });
    }

    function statusMeta(status) {
        switch (status) {
            case 'PENDIENTE':
                return { label: '🟠 Nueva', cls: 'cmd-state--nueva' };
            case 'EN_PROCESO':
                return { label: '🔵 En Proceso', cls: 'cmd-state--proceso' };
            case 'CERRADA':
                return { label: '🟢 Terminada', cls: 'cmd-state--terminada' };
            case 'CANCELADA':
                return { label: '⚫ Cancelada', cls: 'cmd-state--cancelada' };
            default:
                return { label: status, cls: 'cmd-state--proceso' };
        }
    }

    function priorityClass(prio) {
        if (prio === 'ALTA') return 'cmd-prio--alta';
        if (prio === 'BAJA') return 'cmd-prio--baja';
        return 'cmd-prio--media';
    }

    function updateTabCounts() {
        const counts = getCounts(state.tasks);
        Object.keys(counts).forEach(function (key) {
            const el = document.getElementById('cmd-cnt-' + key);
            if (el) el.textContent = String(counts[key]);
        });
    }

    function renderList() {
        const listEl = document.getElementById('cmd-task-list');
        if (!listEl) return;

        const items = getFilteredTasks();

        // Asegurar que haya una tarea seleccionada válida
        if (items.length > 0) {
            const existsInFiltered = items.some(function (t) { return t.id === state.selectedId; });
            if (!existsInFiltered) {
                state.selectedId = items[0].id;
                state.closeDraftOpen = false;
            }
        } else {
            // Si la seleccionada ya no existe en absoluto, limpiar
            const existsAnywhere = state.tasks.some(function (t) { return t.id === state.selectedId; });
            if (!existsAnywhere) {
                state.selectedId = null;
            }
        }

        if (items.length === 0) {
            const emptyMsg = state.query.trim()
                ? 'No se encontraron tareas que coincidan con "' + escapeHtml(state.query.trim()) + '".'
                : 'No hay tareas en esta bandeja.';
            listEl.innerHTML =
                '<div class="cmd-empty-state">' +
                    '<div class="cmd-empty-icon">📋</div>' +
                    '<p class="cmd-empty-title">' + emptyMsg + '</p>' +
                    '<p class="cmd-empty-sub">Puede cambiar de pestaña arriba o usar <strong>🔍 Filtros</strong> para ver otras fechas.</p>' +
                '</div>';
            renderInspector();
            return;
        }

        const html = items.map(function (t) {
            const st = statusMeta(t.status);
            const selectedCls = t.id === state.selectedId ? ' is-selected' : '';
            const techHtml = t.responsable
                ? '<span class="cmd-tech-pill">👤 ' + escapeHtml(t.responsable) + '</span>'
                : '<span class="cmd-tech-pill cmd-tech-pill--unassigned">Sin asignar</span>';
            const extraBadges = [];
            if (t.comments.length > 0) {
                extraBadges.push('<span class="cmd-mini-chip" title="Comentarios">💬 ' + t.comments.length + '</span>');
            }
            if (t.stock.count > 0) {
                extraBadges.push('<span class="cmd-mini-chip" title="Stock asociado">📦 ' + t.stock.count + '</span>');
            }

            return (
                '<div class="cmd-task-row' + selectedCls + '" role="button" tabindex="0" data-task-id="' + escapeHtml(t.id) + '">' +
                    '<div class="cmd-prio-bar ' + priorityClass(t.prioridad) + '" title="Prioridad ' + escapeHtml(t.prioridad) + '"></div>' +
                    '<div class="cmd-task-id">#' + escapeHtml(t.id) + '</div>' +
                    '<div class="cmd-task-main">' +
                        '<div class="cmd-task-title" title="' + escapeHtml(t.title) + '">' + escapeHtml(t.title) + '</div>' +
                        '<div class="cmd-task-meta">' +
                            '<span class="cmd-meta-chip">🏛️ ' + escapeHtml(t.fuero) + '</span>' +
                            '<span class="cmd-meta-text">👤 ' + escapeHtml(t.solicitante) + '</span>' +
                            '<span class="cmd-meta-text">💻 ' + escapeHtml(t.equipo) + '</span>' +
                            (t.fecha ? '<span class="cmd-meta-text">🕒 ' + escapeHtml(t.fecha) + '</span>' : '') +
                            extraBadges.join('') +
                        '</div>' +
                    '</div>' +
                    '<div class="cmd-task-right">' +
                        '<span class="cmd-state-pill ' + st.cls + '">' + st.label + '</span>' +
                        techHtml +
                    '</div>' +
                '</div>'
            );
        }).join('');

        listEl.innerHTML = html;
        renderInspector();
    }

    function renderInspector() {
        const panel = document.getElementById('cmd-inspector');
        if (!panel) return;

        // Evitar destruir el input si el usuario está escribiendo activamente en el inspector
        const activeEl = document.activeElement;
        const isTypingInInspector = activeEl && panel.contains(activeEl) &&
            (activeEl.tagName === 'INPUT' || activeEl.tagName === 'TEXTAREA');

        const task = state.tasks.find(function (t) { return t.id === state.selectedId; });

        if (!task) {
            panel.innerHTML =
                '<div class="cmd-insp-empty">' +
                    '<div class="cmd-empty-icon">🧭</div>' +
                    '<h3>Seleccione una tarea</h3>' +
                    '<p>Haga clic en cualquier fila de la bandeja izquierda para ver el detalle completo, historial de comentarios y acciones directas.</p>' +
                '</div>';
            return;
        }

        // Si el usuario está escribiendo en la misma tarea, no re-renderizar encima de su foco
        if (isTypingInInspector && panel.getAttribute('data-rendered-id') === task.id) {
            return;
        }

        panel.setAttribute('data-rendered-id', task.id);

        const st = statusMeta(task.status);
        const admin = isAdminUser();

        // Botones de acción según estado y permisos
        let actionsHtml = '';
        if (admin) {
            if (task.status === 'PENDIENTE') {
                actionsHtml += '<button type="button" class="cmd-btn cmd-btn--primary" data-cmd-action="tomar" data-id="' + escapeHtml(task.id) + '">▶ Tomar tarea</button>';
                actionsHtml += '<button type="button" class="cmd-btn cmd-btn--ok" data-cmd-action="toggle-close" data-id="' + escapeHtml(task.id) + '">✓ Finalizar</button>';
                actionsHtml += '<button type="button" class="cmd-btn cmd-btn--danger" data-cmd-action="cancelar" data-id="' + escapeHtml(task.id) + '">✕ Cancelar</button>';
            } else if (task.status === 'EN_PROCESO') {
                actionsHtml += '<button type="button" class="cmd-btn cmd-btn--ok" data-cmd-action="toggle-close" data-id="' + escapeHtml(task.id) + '">✓ Finalizar tarea</button>';
                actionsHtml += '<button type="button" class="cmd-btn" data-cmd-action="soltar" data-id="' + escapeHtml(task.id) + '">⏏ Soltar</button>';
                if (task.stock.hasModal) {
                    actionsHtml += '<button type="button" class="cmd-btn" data-cmd-action="stock" data-id="' + escapeHtml(task.id) + '">📦 Stock (' + task.stock.count + ')</button>';
                }
                actionsHtml += '<button type="button" class="cmd-btn cmd-btn--danger" data-cmd-action="cancelar" data-id="' + escapeHtml(task.id) + '">✕ Cancelar</button>';
            } else {
                actionsHtml += '<button type="button" class="cmd-btn cmd-btn--primary" data-cmd-action="reabrir" data-id="' + escapeHtml(task.id) + '">↺ Reabrir en Proceso</button>';
                if (task.stock.hasModal) {
                    actionsHtml += '<button type="button" class="cmd-btn" data-cmd-action="stock" data-id="' + escapeHtml(task.id) + '">📦 Ver Stock (' + task.stock.count + ')</button>';
                }
            }
        } else if (task.stock.hasModal) {
            actionsHtml += '<button type="button" class="cmd-btn" data-cmd-action="stock" data-id="' + escapeHtml(task.id) + '">📦 Ver Stock (' + task.stock.count + ')</button>';
        }

        // Panel inline opcional para nota de cierre
        const closeBoxHtml = (admin && state.closeDraftOpen && (task.status === 'EN_PROCESO' || task.status === 'PENDIENTE'))
            ? '<form class="cmd-close-inline" data-cmd-close-form="' + escapeHtml(task.id) + '">' +
                  '<input type="text" name="observacionesCierre" maxlength="200" placeholder="Nota de cierre opcional (ej: se cambió fuente y se probó)…">' +
                  '<button type="submit" class="cmd-btn cmd-btn--ok">Confirmar cierre</button>' +
                  '<button type="button" class="cmd-btn" data-cmd-action="cancel-close-draft">Cancelar</button>' +
              '</form>'
            : '';

        const descLabel = (task.status === 'CERRADA')
            ? 'Nota de cierre'
            : (task.status === 'CANCELADA' ? 'Motivo de cancelación' : 'Detalle del incidente');

        const descText = task.desc || 'Sin descripción adicional registrada.';

        const commentsHtml = task.comments.length > 0
            ? task.comments.map(function (c) {
                return (
                    '<div class="cmd-comment-bubble">' +
                        '<div class="cmd-comment-head">' +
                            '<strong>' + escapeHtml(c.author) + '</strong>' +
                            '<small>' + escapeHtml(c.date) + '</small>' +
                        '</div>' +
                        '<p>' + escapeHtml(c.text) + '</p>' +
                    '</div>'
                );
            }).join('')
            : '<p class="cmd-no-comments">Sin comentarios registrados todavía.</p>';

        const replyBoxHtml = admin
            ? '<form class="cmd-reply-box" data-cmd-comment-form="' + escapeHtml(task.id) + '">' +
                  '<input type="text" name="comentario" maxlength="1000" required placeholder="Escribir comentario o avance técnico…">' +
                  '<button type="submit" class="cmd-btn cmd-btn--primary">Enviar</button>' +
              '</form>'
            : '';

        panel.innerHTML =
            '<div class="cmd-insp-header">' +
                '<div class="cmd-insp-top-meta">' +
                    '<div class="cmd-insp-badges">' +
                        '<span class="cmd-task-id">#' + escapeHtml(task.id) + '</span>' +
                        '<span class="cmd-type-badge">' + escapeHtml(task.tipo) + '</span>' +
                        '<span class="cmd-prio-pill ' + priorityClass(task.prioridad) + '">' + escapeHtml(task.prioridad) + '</span>' +
                    '</div>' +
                    '<span class="cmd-state-pill ' + st.cls + '">' + st.label + '</span>' +
                '</div>' +
                '<h3 class="cmd-insp-title">' + escapeHtml(task.title) + '</h3>' +
            '</div>' +
            (actionsHtml ? '<div class="cmd-insp-actions">' + actionsHtml + '</div>' : '') +
            closeBoxHtml +
            '<div class="cmd-insp-body">' +
                '<div class="cmd-info-grid">' +
                    '<div class="cmd-info-item"><label>Solicitante</label><span>' + escapeHtml(task.solicitante) + '</span></div>' +
                    '<div class="cmd-info-item"><label>Técnico Asignado</label><span>' + escapeHtml(task.responsable || 'Sin asignar') + '</span></div>' +
                    '<div class="cmd-info-item"><label>Fuero / Oficina</label><span>' + escapeHtml(task.fuero) + '</span></div>' +
                    '<div class="cmd-info-item"><label>Equipo</label><span>' + escapeHtml(task.equipo) + '</span></div>' +
                '</div>' +
                '<div class="cmd-section">' +
                    '<div class="cmd-section-title">' + descLabel + '</div>' +
                    '<div class="cmd-desc-box">' + escapeHtml(descText) + '</div>' +
                '</div>' +
                '<div class="cmd-section">' +
                    '<div class="cmd-section-title">Historial de Comentarios (' + task.comments.length + ')</div>' +
                    '<div class="cmd-comments-list">' + commentsHtml + '</div>' +
                '</div>' +
            '</div>' +
            replyBoxHtml;
    }

    function syncFromDom() {
        state.tasks = extractTasksFromKanban();
        updateTabCounts();
        renderList();
    }

    function scheduleSync() {
        if (syncTimer) clearTimeout(syncTimer);
        syncTimer = setTimeout(syncFromDom, 80);
    }

    function applyLayoutMode(mode) {
        const workspace = document.getElementById('cmd-workspace');
        const board = document.getElementById('kanban-board');
        const toggleBtn = document.getElementById('btn-toggle-visor-mode');
        if (!workspace || !board) return;

        state.mode = mode === 'kanban' ? 'kanban' : 'cmd';
        try {
            localStorage.setItem(STORAGE_VIEW_KEY, state.mode);
        } catch (_) {}

        if (state.mode === 'cmd') {
            workspace.classList.remove('is-hidden');
            board.classList.add('is-hidden-by-cmd');
            if (toggleBtn) {
                toggleBtn.innerHTML = '📋 Vista Kanban';
                toggleBtn.title = 'Cambiar temporalmente al tablero clásico de 4 columnas';
            }
            syncFromDom();
        } else {
            workspace.classList.add('is-hidden');
            board.classList.remove('is-hidden-by-cmd');
            if (toggleBtn) {
                toggleBtn.innerHTML = '⚡ Vista Comando';
                toggleBtn.title = 'Volver al Centro de Comando (Bandeja + Inspector)';
            }
        }
    }

    function bindEvents() {
        const workspace = document.getElementById('cmd-workspace');
        if (!workspace) return;

        // Tabs de estado
        const tabsContainer = document.getElementById('cmd-status-tabs');
        if (tabsContainer) {
            tabsContainer.addEventListener('click', function (e) {
                const btn = e.target.closest('.cmd-stab[data-tab]');
                if (!btn) return;
                const tab = btn.getAttribute('data-tab');
                if (!tab) return;
                state.tab = tab;
                state.closeDraftOpen = false;
                tabsContainer.querySelectorAll('.cmd-stab').forEach(function (b) {
                    b.classList.toggle('is-active', b === btn);
                });
                renderList();
            });
        }

        // Búsqueda instantánea
        const searchInput = document.getElementById('cmd-quick-search');
        if (searchInput) {
            searchInput.addEventListener('input', function () {
                state.query = searchInput.value || '';
                renderList();
            });
        }

        // Selección de fila en la bandeja
        const listEl = document.getElementById('cmd-task-list');
        if (listEl) {
            listEl.addEventListener('click', function (e) {
                const row = e.target.closest('.cmd-task-row[data-task-id]');
                if (!row) return;
                const id = row.getAttribute('data-task-id');
                if (id && id !== state.selectedId) {
                    state.selectedId = id;
                    state.closeDraftOpen = false;
                    listEl.querySelectorAll('.cmd-task-row').forEach(function (r) {
                        r.classList.toggle('is-selected', r.getAttribute('data-task-id') === id);
                    });
                    renderInspector();
                }
            });
            listEl.addEventListener('keydown', function (e) {
                if (e.key === 'Enter' || e.key === ' ') {
                    const row = e.target.closest('.cmd-task-row[data-task-id]');
                    if (row) {
                        e.preventDefault();
                        row.click();
                    }
                }
            });
        }

        // Acciones del Panel Inspector
        const inspector = document.getElementById('cmd-inspector');
        if (inspector) {
            inspector.addEventListener('click', function (e) {
                const btn = e.target.closest('[data-cmd-action]');
                if (!btn) return;
                const action = btn.getAttribute('data-cmd-action');
                const id = btn.getAttribute('data-id');

                if (action === 'tomar' && id) {
                    postToEndpoint('/admin/tareas/' + id + '/tomar', { origen: 'visor' });
                } else if (action === 'soltar' && id) {
                    postToEndpoint('/admin/tareas/' + id + '/soltar', { origen: 'visor' });
                } else if (action === 'toggle-close') {
                    state.closeDraftOpen = !state.closeDraftOpen;
                    inspector.removeAttribute('data-rendered-id');
                    renderInspector();
                    if (state.closeDraftOpen) {
                        const input = inspector.querySelector('.cmd-close-inline input');
                        if (input) input.focus();
                    }
                } else if (action === 'cancel-close-draft') {
                    state.closeDraftOpen = false;
                    inspector.removeAttribute('data-rendered-id');
                    renderInspector();
                } else if (action === 'cancelar' && id) {
                    const motivo = window.prompt('Motivo de cancelación de la tarea #' + id + ' (opcional):', '');
                    if (motivo === null) return;
                    postToEndpoint('/admin/tareas/' + id + '/estado', {
                        origen: 'visor',
                        estado: 'CANCELADA',
                        observacionesCierre: motivo
                    });
                } else if (action === 'reabrir' && id) {
                    postToEndpoint('/admin/tareas/' + id + '/estado', {
                        origen: 'visor',
                        estado: 'EN_PROCESO',
                        observacionesCierre: ''
                    });
                } else if (action === 'stock' && id) {
                    const modal = document.getElementById('stock-modal-visor-' + id);
                    if (modal && typeof modal.showModal === 'function') {
                        modal.showModal();
                    }
                }
            });

            inspector.addEventListener('submit', function (e) {
                const closeForm = e.target.closest('form[data-cmd-close-form]');
                if (closeForm) {
                    e.preventDefault();
                    const id = closeForm.getAttribute('data-cmd-close-form');
                    const nota = closeForm.querySelector('input[name="observacionesCierre"]')?.value || '';
                    postToEndpoint('/admin/tareas/' + id + '/estado', {
                        origen: 'visor',
                        estado: 'CERRADA',
                        observacionesCierre: nota
                    });
                    return;
                }

                const commentForm = e.target.closest('form[data-cmd-comment-form]');
                if (commentForm) {
                    e.preventDefault();
                    const id = commentForm.getAttribute('data-cmd-comment-form');
                    const txt = (commentForm.querySelector('input[name="comentario"]')?.value || '').trim();
                    if (!txt) return;
                    postToEndpoint('/admin/tareas/' + id + '/comentarios', {
                        origen: 'visor',
                        comentario: txt
                    });
                }
            });
        }

        // Botón para alternar Vista Comando / Vista Kanban
        const toggleBtn = document.getElementById('btn-toggle-visor-mode');
        if (toggleBtn) {
            toggleBtn.addEventListener('click', function () {
                applyLayoutMode(state.mode === 'cmd' ? 'kanban' : 'cmd');
            });
        }
    }

    function startObserver() {
        const board = document.getElementById('kanban-board');
        if (!board || typeof MutationObserver === 'undefined') return;

        observer = new MutationObserver(function () {
            if (state.mode === 'cmd') {
                scheduleSync();
            }
        });
        observer.observe(board, {
            childList: true,
            subtree: true,
            attributes: true,
            attributeFilter: ['style', 'class']
        });
    }

    function init() {
        if (!document.getElementById('cmd-workspace') || !document.getElementById('kanban-board')) {
            return;
        }
        bindEvents();
        startObserver();

        let savedMode = 'cmd';
        try {
            const stored = localStorage.getItem(STORAGE_VIEW_KEY);
            if (stored === 'kanban' || stored === 'cmd') {
                savedMode = stored;
            }
        } catch (_) {}

        applyLayoutMode(savedMode);
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init);
    } else {
        init();
    }
})();
