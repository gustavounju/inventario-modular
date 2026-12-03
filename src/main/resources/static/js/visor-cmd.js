/**
 * SPEC-008: Visor Compacto de Tareas — Pendientes de Hoy + Consulta y Estadísticas por Usuario/Técnico
 * Sincroniza en tiempo real con #kanban-board (alimentado por Thymeleaf, visor-live.js y electoral-bar.js)
 * sin alterar endpoints del backend ni lógica de permisos/CSRF.
 */
(function () {
    'use strict';

    const STORAGE_VIEW_KEY = 'visor_layout_mode_v2'; // 'compact' | 'kanban'

    const state = {
        mode: 'compact',        // 'compact' | 'kanban'
        scope: 'PENDIENTES',    // 'PENDIENTES' | 'TODAS'
        selectedUser: '',       // '' | 'TECH:<nombre>' | 'SOL:<nombre>'
        query: '',
        expandedId: null,
        closeDraftId: null,
        doneOpen: false,
        cancelledOpen: false,
        statsDrawerOpen: false,
        tasks: []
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
        if (str == null) return '';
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
        const list = [];
        modal.querySelectorAll('.kcomment').forEach(function (node) {
            const author = (node.querySelector('.kcomment-author')?.textContent || 'Técnico').trim();
            const date = (node.querySelector('.kcomment-date')?.textContent || '').trim();
            const text = (node.querySelector('.kcomment-text')?.textContent || '').trim();
            if (text) list.push({ author: author, date: date, text: text });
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
        return { hasModal: !!modal, count: count };
    }

    function extractTasksFromKanban() {
        const board = document.getElementById('kanban-board');
        if (!board) return [];

        const extracted = [];
        board.querySelectorAll('.kanban-col[data-status]').forEach(function (col) {
            const status = col.getAttribute('data-status') || 'PENDIENTE';
            col.querySelectorAll('.kcard').forEach(function (card) {
                if (card.style.display === 'none' || card.classList.contains('is-filtered-out')) {
                    return;
                }
                const id = card.getAttribute('data-id') || (card.id || '').replace('kcard-', '');
                if (!id) return;

                const title = (card.querySelector('.kcard-title')?.textContent || 'Sin título').trim();
                const desc = (card.querySelector('.kcard-desc')?.textContent || '').trim();

                let tipo = 'Incidente';
                card.querySelectorAll('.kcard-header .kbadge').forEach(function (b) {
                    if (!b.classList.contains('kbadge--priority') &&
                        !b.classList.contains('kbadge--done') &&
                        !b.classList.contains('kbadge--cancelled')) {
                        const txt = (b.textContent || '').trim();
                        if (txt && txt !== 'PC Disponible') tipo = txt;
                    }
                });

                const prioEl = card.querySelector('.kbadge--priority');
                let prioridad = 'MEDIA';
                if (prioEl) {
                    const pTxt = (prioEl.textContent || '').trim().toUpperCase();
                    if (pTxt === 'ALTA' || pTxt === 'BAJA' || pTxt === 'MEDIA') prioridad = pTxt;
                }

                const metaItems = card.querySelectorAll('.kcard-meta-item');
                const equipo = metaItems.length > 0 ? (metaItems[0].textContent || 'PC genérica').trim() : 'PC genérica';
                const solicitanteEl = card.querySelector('.kcard-meta-item--solicitante');
                const solicitante = (solicitanteEl?.textContent || card.getAttribute('data-usuario') || 'Sin solicitante').trim();
                const fueroEl = card.querySelector('.kcard-meta-item--fuero');
                const fuero = (fueroEl?.textContent || card.getAttribute('data-fuero') || 'Sin fuero').trim();
                const assigneeEl = card.querySelector('.kcard-meta-item--assignee');
                const rawResp = (card.getAttribute('data-responsable') || '').trim();
                const responsable = rawResp || (assigneeEl ? assigneeEl.textContent.replace(/^→\s*/, '').trim() : '');
                const dateEl = card.querySelector('.kcard-meta-item--date');
                const fecha = (dateEl?.textContent || '').trim();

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
                    comments: parseCommentsForTask(id),
                    stock: parseStockInfo(id, card)
                });
            });
        });

        return extracted;
    }

    function populateUserDropdown() {
        const select = document.getElementById('vc-user-select');
        if (!select) return;

        const techSet = new Set();
        const solSet = new Set();

        state.tasks.forEach(function (t) {
            if (t.responsable) techSet.add(t.responsable);
            if (t.solicitante && t.solicitante !== '—' && t.solicitante !== 'Sin solicitante') {
                solSet.add(t.solicitante);
            }
        });

        const techs = Array.from(techSet).sort(function (a, b) { return a.localeCompare(b, 'es'); });
        const sols = Array.from(solSet).sort(function (a, b) { return a.localeCompare(b, 'es'); });

        let html = '<option value="">👤 Consultar por Usuario o Técnico…</option>';
        if (techs.length > 0) {
            html += '<optgroup label="Técnicos del Taller">';
            techs.forEach(function (name) {
                html += '<option value="TECH:' + escapeHtml(name) + '">🔧 ' + escapeHtml(name) + '</option>';
            });
            html += '</optgroup>';
        }
        if (sols.length > 0) {
            html += '<optgroup label="Usuarios Solicitantes">';
            sols.forEach(function (name) {
                html += '<option value="SOL:' + escapeHtml(name) + '">🏛️ ' + escapeHtml(name) + '</option>';
            });
            html += '</optgroup>';
        }

        select.innerHTML = html;
        select.value = state.selectedUser;
    }

    function getFilteredBaseTasks() {
        const q = state.query.trim().toLowerCase();
        return state.tasks.filter(function (t) {
            if (state.selectedUser) {
                const idx = state.selectedUser.indexOf(':');
                const kind = state.selectedUser.slice(0, idx);
                const name = state.selectedUser.slice(idx + 1);
                if (kind === 'TECH' && t.responsable !== name) return false;
                if (kind === 'SOL' && t.solicitante !== name) return false;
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

    function renderStatsDrawer() {
        const drawer = document.getElementById('vc-stats-drawer');
        const colsEl = document.getElementById('vc-stats-cols');
        if (!drawer || !colsEl) return;

        drawer.classList.toggle('is-open', state.statsDrawerOpen);
        if (!state.statsDrawerOpen) return;

        const byTech = {};
        const bySol = {};

        state.tasks.forEach(function (t) {
            const tk = t.responsable || 'Sin asignar';
            if (!byTech[tk]) byTech[tk] = { total: 0, pend: 0, done: 0 };
            byTech[tk].total++;
            if (t.status === 'CERRADA') byTech[tk].done++;
            else if (t.status === 'PENDIENTE' || t.status === 'EN_PROCESO') byTech[tk].pend++;

            const sol = t.solicitante || 'Sin solicitante';
            if (!bySol[sol]) bySol[sol] = { total: 0, pend: 0, done: 0, fuero: t.fuero };
            bySol[sol].total++;
            if (t.status === 'CERRADA') bySol[sol].done++;
            else if (t.status === 'PENDIENTE' || t.status === 'EN_PROCESO') bySol[sol].pend++;
        });

        const techRows = Object.entries(byTech)
            .sort(function (a, b) { return b[1].total - a[1].total; })
            .map(function (entry) {
                const name = entry[0];
                const s = entry[1];
                const val = name === 'Sin asignar' ? '' : 'TECH:' + name;
                return (
                    '<div class="vc-stat-row" data-select-user="' + escapeHtml(val) + '">' +
                        '<span class="vc-stat-name">🔧 ' + escapeHtml(name) + '</span>' +
                        '<span class="vc-stat-nums">Total: <strong>' + s.total + '</strong> · Pend: <strong class="vc-num-warn">' + s.pend + '</strong> · Resueltas: <strong class="vc-num-ok">' + s.done + '</strong></span>' +
                    '</div>'
                );
            }).join('');

        const solRows = Object.entries(bySol)
            .sort(function (a, b) { return b[1].total - a[1].total; })
            .slice(0, 25)
            .map(function (entry) {
                const name = entry[0];
                const s = entry[1];
                const val = 'SOL:' + name;
                return (
                    '<div class="vc-stat-row" data-select-user="' + escapeHtml(val) + '">' +
                        '<span class="vc-stat-name">🏛️ ' + escapeHtml(name) + ' <small>(' + escapeHtml(s.fuero) + ')</small></span>' +
                        '<span class="vc-stat-nums">Total: <strong>' + s.total + '</strong> · Pend: <strong class="vc-num-warn">' + s.pend + '</strong> · Resueltas: <strong class="vc-num-ok">' + s.done + '</strong></span>' +
                    '</div>'
                );
            }).join('');

        colsEl.innerHTML =
            '<div class="vc-stat-col">' +
                '<div class="vc-stat-col-title">Por Técnico del Taller</div>' +
                (techRows || '<p class="vc-empty-inline">Sin datos.</p>') +
            '</div>' +
            '<div class="vc-stat-col">' +
                '<div class="vc-stat-col-title">Por Usuario Solicitante</div>' +
                (solRows || '<p class="vc-empty-inline">Sin datos.</p>') +
            '</div>';
    }

    function renderUserStatsCard(filteredBase) {
        const card = document.getElementById('vc-user-stats-card');
        if (!card) return;

        if (!state.selectedUser) {
            card.classList.remove('is-visible');
            card.innerHTML = '';
            return;
        }

        const idx = state.selectedUser.indexOf(':');
        const kind = state.selectedUser.slice(0, idx);
        const name = state.selectedUser.slice(idx + 1);

        const total = filteredBase.length;
        const pendientes = filteredBase.filter(function (t) { return t.status === 'PENDIENTE' || t.status === 'EN_PROCESO'; }).length;
        const terminadas = filteredBase.filter(function (t) { return t.status === 'CERRADA'; }).length;
        const canceladas = filteredBase.filter(function (t) { return t.status === 'CANCELADA'; }).length;
        const pct = state.tasks.length > 0 ? Math.round((total / state.tasks.length) * 100) : 0;

        const initials = name.split(/\s+/).filter(Boolean).map(function (w) { return w[0]; }).slice(0, 2).join('').toUpperCase() || '?';

        card.classList.add('is-visible');
        card.innerHTML =
            '<div class="vc-us-left">' +
                '<div class="vc-us-avatar">' + escapeHtml(initials) + '</div>' +
                '<div>' +
                    '<div class="vc-us-name">' + escapeHtml(name) + '</div>' +
                    '<div class="vc-us-role">' + (kind === 'TECH' ? 'Estadísticas como Técnico del Taller' : 'Estadísticas como Usuario Solicitante') + ' · ' + pct + '% de las tareas cargadas</div>' +
                '</div>' +
            '</div>' +
            '<div class="vc-us-metrics">' +
                '<div class="vc-us-metric"><strong>' + total + '</strong><span>Total</span></div>' +
                '<div class="vc-us-metric"><strong class="vc-num-warn">' + pendientes + '</strong><span>Pendientes</span></div>' +
                '<div class="vc-us-metric"><strong class="vc-num-ok">' + terminadas + '</strong><span>Terminadas</span></div>' +
                (canceladas > 0 ? '<div class="vc-us-metric"><strong>' + canceladas + '</strong><span>Canceladas</span></div>' : '') +
                '<button type="button" class="vc-btn-xs" data-vc-action="clear-user">Quitar filtro ✕</button>' +
            '</div>';
    }

    function buildDetailRowHtml(t, colSpan) {
        const admin = isAdminUser();
        const isClosing = state.closeDraftId === t.id;

        const commentsHtml = t.comments.length > 0
            ? '<div class="vc-detail-comments">' +
                t.comments.map(function (c) {
                    return '<div class="vc-comment-line"><strong>' + escapeHtml(c.author) + '</strong> <small>(' + escapeHtml(c.date) + ')</small>: ' + escapeHtml(c.text) + '</div>';
                }).join('') +
              '</div>'
            : '';

        const closeFormHtml = (admin && isClosing && (t.status === 'PENDIENTE' || t.status === 'EN_PROCESO'))
            ? '<form class="vc-inline-form vc-inline-form--close" data-vc-close-form="' + escapeHtml(t.id) + '">' +
                  '<input type="text" name="observacionesCierre" maxlength="200" placeholder="Nota de cierre opcional…">' +
                  '<button type="submit" class="vc-btn-xs vc-btn-xs--ok">Confirmar cierre</button>' +
                  '<button type="button" class="vc-btn-xs" data-vc-action="cancel-close">Cancelar</button>' +
              '</form>'
            : '';

        const replyFormHtml = admin
            ? '<form class="vc-inline-form" data-vc-comment-form="' + escapeHtml(t.id) + '">' +
                  '<input type="text" name="comentario" maxlength="1000" required placeholder="Agregar comentario rápido…">' +
                  '<button type="submit" class="vc-btn-xs vc-btn-xs--primary">Enviar</button>' +
              '</form>'
            : '';

        const extraAdminBtns = admin
            ? (t.status === 'EN_PROCESO'
                ? '<button type="button" class="vc-btn-xs" data-vc-action="soltar" data-id="' + escapeHtml(t.id) + '">⏏ Soltar</button>' +
                  '<button type="button" class="vc-btn-xs vc-btn-xs--danger" data-vc-action="cancelar" data-id="' + escapeHtml(t.id) + '">✕ Cancelar</button>'
                : (t.status === 'PENDIENTE'
                    ? '<button type="button" class="vc-btn-xs vc-btn-xs--danger" data-vc-action="cancelar" data-id="' + escapeHtml(t.id) + '">✕ Cancelar</button>'
                    : '<button type="button" class="vc-btn-xs vc-btn-xs--primary" data-vc-action="reabrir" data-id="' + escapeHtml(t.id) + '">↺ Reabrir</button>'))
            : '';

        return (
            '<tr class="vc-row-detail">' +
                '<td colspan="' + colSpan + '">' +
                    '<div class="vc-detail-wrap">' +
                        '<div class="vc-detail-info">' +
                            '<div><strong>Detalle:</strong> ' + escapeHtml(t.desc || 'Sin descripción adicional.') + '</div>' +
                            commentsHtml +
                        '</div>' +
                        '<div class="vc-detail-controls">' +
                            closeFormHtml +
                            replyFormHtml +
                            (extraAdminBtns ? '<div class="vc-detail-extra">' + extraAdminBtns + '</div>' : '') +
                        '</div>' +
                    '</div>' +
                '</td>' +
            '</tr>'
        );
    }

    function renderTables() {
        const container = document.getElementById('visor-compact-workspace');
        if (!container) return;

        // No destruir el input si el usuario está escribiendo dentro de una fila expandida
        const activeEl = document.activeElement;
        if (activeEl && container.contains(activeEl) &&
            (activeEl.closest('.vc-row-detail') && (activeEl.tagName === 'INPUT' || activeEl.tagName === 'TEXTAREA'))) {
            return;
        }

        const admin = isAdminUser();
        const base = getFilteredBaseTasks();

        const totalPendientes = state.tasks.filter(function (t) { return t.status === 'PENDIENTE' || t.status === 'EN_PROCESO'; }).length;
        const cntPendEl = document.getElementById('vc-cnt-pendientes');
        const cntTodasEl = document.getElementById('vc-cnt-todas');
        if (cntPendEl) cntPendEl.textContent = String(totalPendientes);
        if (cntTodasEl) cntTodasEl.textContent = String(state.tasks.length);

        renderUserStatsCard(base);
        renderStatsDrawer();

        const pending = base.filter(function (t) { return t.status === 'PENDIENTE' || t.status === 'EN_PROCESO'; });
        const done = base.filter(function (t) { return t.status === 'CERRADA'; });
        const cancelled = base.filter(function (t) { return t.status === 'CANCELADA'; });

        // 1. Tabla Pendientes (Nuevas + En Proceso)
        const lblPend = document.getElementById('vc-lbl-pending-count');
        if (lblPend) lblPend.textContent = pending.length + (pending.length === 1 ? ' pendiente' : ' pendientes');

        const tbodyPending = document.getElementById('vc-tbody-pending');
        if (tbodyPending) {
            if (pending.length === 0) {
                tbodyPending.innerHTML = '<tr><td colspan="7" class="vc-empty-cell">✔ Sin tareas pendientes para este filtro.</td></tr>';
            } else {
                tbodyPending.innerHTML = pending.map(function (t) {
                    const stPill = t.status === 'PENDIENTE'
                        ? '<span class="vc-st-pill vc-st--nueva">Nueva</span>'
                        : '<span class="vc-st-pill vc-st--proceso">En Proceso</span>';

                    const solBtn = (t.solicitante && t.solicitante !== '—')
                        ? '<button type="button" class="vc-user-link" data-select-user="SOL:' + escapeHtml(t.solicitante) + '">' + escapeHtml(t.solicitante) + '</button>'
                        : '<span>—</span>';

                    const techCell = t.responsable
                        ? '<button type="button" class="vc-user-link" data-select-user="TECH:' + escapeHtml(t.responsable) + '">' + escapeHtml(t.responsable) + '</button>'
                        : '<span class="vc-unassigned">Sin asignar</span>';

                    let acts = '';
                    if (admin) {
                        if (t.status === 'PENDIENTE') {
                            acts += '<button type="button" class="vc-btn-xs vc-btn-xs--primary" data-vc-action="tomar" data-id="' + escapeHtml(t.id) + '">▶ Tomar</button> ';
                            acts += '<button type="button" class="vc-btn-xs vc-btn-xs--ok" data-vc-action="open-close" data-id="' + escapeHtml(t.id) + '" title="Finalizar tarea">✓</button> ';
                        } else {
                            acts += '<button type="button" class="vc-btn-xs vc-btn-xs--ok" data-vc-action="open-close" data-id="' + escapeHtml(t.id) + '">✓ Cerrar</button> ';
                        }
                    }
                    acts += '<button type="button" class="vc-btn-xs" data-vc-action="toggle-expand" data-id="' + escapeHtml(t.id) + '" title="Comentarios / Detalle">💬 ' + t.comments.length + '</button>';
                    if (t.stock.hasModal) {
                        acts += ' <button type="button" class="vc-btn-xs" data-vc-action="stock" data-id="' + escapeHtml(t.id) + '" title="Stock asociado">📦 ' + t.stock.count + '</button>';
                    }

                    const isExpanded = state.expandedId === t.id;
                    return (
                        '<tr class="vc-row-main' + (isExpanded ? ' is-expanded' : '') + '" data-row-id="' + escapeHtml(t.id) + '">' +
                            '<td class="vc-nowrap"><span class="vc-prio-dot vc-p--' + escapeHtml(t.prioridad) + '" title="Prioridad ' + escapeHtml(t.prioridad) + '"></span><span class="vc-id-tag">#' + escapeHtml(t.id) + '</span></td>' +
                            '<td>' + stPill + '</td>' +
                            '<td><div class="vc-t-title">' + escapeHtml(t.title) + '</div><div class="vc-t-sub">💻 ' + escapeHtml(t.equipo) + ' · ' + escapeHtml(t.tipo) + '</div></td>' +
                            '<td>' + solBtn + '<div class="vc-t-sub">' + escapeHtml(t.fuero) + '</div></td>' +
                            '<td>' + techCell + '</td>' +
                            '<td class="vc-nowrap vc-muted">' + escapeHtml(t.fecha) + '</td>' +
                            '<td class="vc-actions-cell">' + acts + '</td>' +
                        '</tr>' +
                        (isExpanded ? buildDetailRowHtml(t, 7) : '')
                    );
                }).join('');
            }
        }

        // 2. Tabla Terminadas (plegable)
        const showDone = state.doneOpen || state.scope === 'TODAS' || !!state.selectedUser;
        const lblDone = document.getElementById('vc-lbl-done-count');
        const wrapDone = document.getElementById('vc-wrap-done');
        if (lblDone) lblDone.textContent = done.length + (done.length === 1 ? ' terminada ' : ' terminadas ') + (showDone ? '▾' : '▸');
        if (wrapDone) wrapDone.style.display = showDone ? 'block' : 'none';

        const tbodyDone = document.getElementById('vc-tbody-done');
        if (tbodyDone && showDone) {
            if (done.length === 0) {
                tbodyDone.innerHTML = '<tr><td colspan="7" class="vc-empty-cell">Sin tareas terminadas para este filtro.</td></tr>';
            } else {
                tbodyDone.innerHTML = done.map(function (t) {
                    const isExpanded = state.expandedId === t.id;
                    const solBtn = (t.solicitante && t.solicitante !== '—')
                        ? '<button type="button" class="vc-user-link" data-select-user="SOL:' + escapeHtml(t.solicitante) + '">' + escapeHtml(t.solicitante) + '</button>'
                        : '<span>—</span>';
                    const techBtn = t.responsable
                        ? '<button type="button" class="vc-user-link" data-select-user="TECH:' + escapeHtml(t.responsable) + '">' + escapeHtml(t.responsable) + '</button>'
                        : '<span class="vc-muted">—</span>';

                    let infoBtns = '<button type="button" class="vc-btn-xs" data-vc-action="toggle-expand" data-id="' + escapeHtml(t.id) + '">💬 ' + t.comments.length + '</button>';
                    if (t.stock.hasModal) {
                        infoBtns += ' <button type="button" class="vc-btn-xs" data-vc-action="stock" data-id="' + escapeHtml(t.id) + '">📦 ' + t.stock.count + '</button>';
                    }

                    return (
                        '<tr class="vc-row-main' + (isExpanded ? ' is-expanded' : '') + '" data-row-id="' + escapeHtml(t.id) + '">' +
                            '<td class="vc-nowrap"><span class="vc-id-tag">#' + escapeHtml(t.id) + '</span></td>' +
                            '<td><div class="vc-t-title">' + escapeHtml(t.title) + '</div>' + (t.desc ? '<div class="vc-t-sub">✔ ' + escapeHtml(t.desc) + '</div>' : '') + '</td>' +
                            '<td>' + solBtn + '<div class="vc-t-sub">' + escapeHtml(t.fuero) + '</div></td>' +
                            '<td class="vc-nowrap">💻 ' + escapeHtml(t.equipo) + '</td>' +
                            '<td>' + techBtn + '</td>' +
                            '<td class="vc-nowrap vc-done-date">' + escapeHtml(t.fecha) + '</td>' +
                            '<td class="vc-actions-cell">' + infoBtns + '</td>' +
                        '</tr>' +
                        (isExpanded ? buildDetailRowHtml(t, 7) : '')
                    );
                }).join('');
            }
        }

        // 3. Tabla Canceladas (solo visible si hay tareas canceladas)
        const secCancel = document.getElementById('vc-sec-cancelled');
        const lblCancel = document.getElementById('vc-lbl-cancelled-count');
        const wrapCancel = document.getElementById('vc-wrap-cancelled');
        const tbodyCancel = document.getElementById('vc-tbody-cancelled');
        if (secCancel) {
            secCancel.style.display = cancelled.length > 0 ? 'block' : 'none';
            if (cancelled.length > 0) {
                const showCancel = state.cancelledOpen || !!state.selectedUser;
                if (lblCancel) lblCancel.textContent = cancelled.length + ' canceladas ' + (showCancel ? '▾' : '▸');
                if (wrapCancel) wrapCancel.style.display = showCancel ? 'block' : 'none';
                if (tbodyCancel && showCancel) {
                    tbodyCancel.innerHTML = cancelled.map(function (t) {
                        const isExpanded = state.expandedId === t.id;
                        return (
                            '<tr class="vc-row-main' + (isExpanded ? ' is-expanded' : '') + '" data-row-id="' + escapeHtml(t.id) + '">' +
                                '<td class="vc-nowrap"><span class="vc-id-tag">#' + escapeHtml(t.id) + '</span></td>' +
                                '<td><div class="vc-t-title">' + escapeHtml(t.title) + '</div>' + (t.desc ? '<div class="vc-t-sub">✕ ' + escapeHtml(t.desc) + '</div>' : '') + '</td>' +
                                '<td class="vc-nowrap">💻 ' + escapeHtml(t.equipo) + '</td>' +
                                '<td class="vc-nowrap vc-muted">' + escapeHtml(t.fecha) + '</td>' +
                                '<td class="vc-actions-cell"><button type="button" class="vc-btn-xs" data-vc-action="toggle-expand" data-id="' + escapeHtml(t.id) + '">Detalle</button></td>' +
                            '</tr>' +
                            (isExpanded ? buildDetailRowHtml(t, 5) : '')
                        );
                    }).join('');
                }
            }
        }
    }

    function selectUser(val) {
        state.selectedUser = val || '';
        const sel = document.getElementById('vc-user-select');
        if (sel) sel.value = state.selectedUser;
        if (state.selectedUser) {
            state.doneOpen = true;
        }
        renderTables();
    }

    function syncFromDom() {
        state.tasks = extractTasksFromKanban();
        populateUserDropdown();
        renderTables();
    }

    function scheduleSync() {
        if (syncTimer) clearTimeout(syncTimer);
        syncTimer = setTimeout(syncFromDom, 80);
    }

    function applyLayoutMode(mode) {
        const workspace = document.getElementById('visor-compact-workspace');
        const board = document.getElementById('kanban-board');
        const toggleBtn = document.getElementById('btn-toggle-visor-mode');
        if (!workspace || !board) return;

        state.mode = mode === 'kanban' ? 'kanban' : 'compact';
        try { localStorage.setItem(STORAGE_VIEW_KEY, state.mode); } catch (_) {}

        if (state.mode === 'compact') {
            workspace.classList.remove('is-hidden');
            board.classList.add('is-hidden-by-cmd');
            if (toggleBtn) {
                toggleBtn.innerHTML = '<span>📋</span><span>Cambiar a Vista Kanban</span>';
                toggleBtn.title = 'Cambiar temporalmente al tablero clásico de 4 columnas';
            }
            syncFromDom();
        } else {
            workspace.classList.add('is-hidden');
            board.classList.remove('is-hidden-by-cmd');
            if (toggleBtn) {
                toggleBtn.innerHTML = '<span>⚡</span><span>Volver a Vista Compacta</span>';
                toggleBtn.title = 'Volver a la vista compacta de pendientes y estadísticas';
            }
        }
    }

    function bindEvents() {
        const ws = document.getElementById('visor-compact-workspace');
        if (!ws) return;

        // Scope buttons (Pendientes Hoy / Todas) & Ranking toggle
        ws.addEventListener('click', function (e) {
            const scopeBtn = e.target.closest('[data-vc-scope]');
            if (scopeBtn) {
                const sc = scopeBtn.getAttribute('data-vc-scope');
                state.scope = sc;
                state.doneOpen = (sc === 'TODAS');
                ws.querySelectorAll('[data-vc-scope]').forEach(function (b) {
                    b.classList.toggle('is-active', b === scopeBtn);
                });
                renderTables();
                return;
            }

            if (e.target.closest('[data-vc-toggle-ranking]')) {
                state.statsDrawerOpen = !state.statsDrawerOpen;
                const btn = document.getElementById('vc-btn-ranking');
                if (btn) btn.classList.toggle('is-active', state.statsDrawerOpen);
                renderStatsDrawer();
                return;
            }

            if (e.target.closest('#vc-head-done')) {
                if (state.scope === 'TODAS') {
                    state.scope = 'PENDIENTES';
                    ws.querySelectorAll('[data-vc-scope]').forEach(function (b) {
                        b.classList.toggle('is-active', b.getAttribute('data-vc-scope') === 'PENDIENTES');
                    });
                    state.doneOpen = false;
                } else {
                    state.doneOpen = !state.doneOpen;
                }
                renderTables();
                return;
            }

            if (e.target.closest('#vc-head-cancelled')) {
                state.cancelledOpen = !state.cancelledOpen;
                renderTables();
                return;
            }

            // Selección rápida de usuario/técnico desde nombre o ranking
            const userTrigger = e.target.closest('[data-select-user]');
            if (userTrigger) {
                e.stopPropagation();
                selectUser(userTrigger.getAttribute('data-select-user'));
                return;
            }

            // Acciones en botones
            const actBtn = e.target.closest('[data-vc-action]');
            if (actBtn) {
                e.stopPropagation();
                const action = actBtn.getAttribute('data-vc-action');
                const id = actBtn.getAttribute('data-id');

                if (action === 'clear-user') {
                    selectUser('');
                } else if (action === 'tomar' && id) {
                    postToEndpoint('/admin/tareas/' + id + '/tomar', { origen: 'visor' });
                } else if (action === 'soltar' && id) {
                    postToEndpoint('/admin/tareas/' + id + '/soltar', { origen: 'visor' });
                } else if (action === 'open-close' && id) {
                    state.expandedId = id;
                    state.closeDraftId = (state.closeDraftId === id) ? null : id;
                    renderTables();
                    const inp = ws.querySelector('.vc-inline-form--close input');
                    if (inp) inp.focus();
                } else if (action === 'cancel-close') {
                    state.closeDraftId = null;
                    renderTables();
                } else if (action === 'toggle-expand' && id) {
                    state.expandedId = (state.expandedId === id) ? null : id;
                    if (state.expandedId !== id) state.closeDraftId = null;
                    renderTables();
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
                    if (modal && typeof modal.showModal === 'function') modal.showModal();
                }
                return;
            }

            // Clic en la fila principal para expandir/plegar detalle
            const mainRow = e.target.closest('tr.vc-row-main[data-row-id]');
            if (mainRow) {
                const id = mainRow.getAttribute('data-row-id');
                state.expandedId = (state.expandedId === id) ? null : id;
                if (state.expandedId !== id) state.closeDraftId = null;
                renderTables();
            }
        });

        // Submit de formularios inline (comentario y cierre)
        ws.addEventListener('submit', function (e) {
            const closeForm = e.target.closest('form[data-vc-close-form]');
            if (closeForm) {
                e.preventDefault();
                const id = closeForm.getAttribute('data-vc-close-form');
                const nota = closeForm.querySelector('input[name="observacionesCierre"]')?.value || '';
                postToEndpoint('/admin/tareas/' + id + '/estado', {
                    origen: 'visor',
                    estado: 'CERRADA',
                    observacionesCierre: nota
                });
                return;
            }

            const commentForm = e.target.closest('form[data-vc-comment-form]');
            if (commentForm) {
                e.preventDefault();
                const id = commentForm.getAttribute('data-vc-comment-form');
                const txt = (commentForm.querySelector('input[name="comentario"]')?.value || '').trim();
                if (!txt) return;
                postToEndpoint('/admin/tareas/' + id + '/comentarios', {
                    origen: 'visor',
                    comentario: txt
                });
            }
        });

        // Desplegable de usuario/técnico
        const userSelect = document.getElementById('vc-user-select');
        if (userSelect) {
            userSelect.addEventListener('change', function () {
                selectUser(userSelect.value);
            });
        }

        // Búsqueda instantánea
        const searchInput = document.getElementById('vc-quick-search');
        if (searchInput) {
            searchInput.addEventListener('input', function () {
                state.query = searchInput.value || '';
                renderTables();
            });
        }

        // Toggle Vista Compacta / Vista Kanban
        const toggleBtn = document.getElementById('btn-toggle-visor-mode');
        if (toggleBtn) {
            toggleBtn.addEventListener('click', function () {
                applyLayoutMode(state.mode === 'compact' ? 'kanban' : 'compact');
            });
        }
    }

    function startObserver() {
        const board = document.getElementById('kanban-board');
        if (!board || typeof MutationObserver === 'undefined') return;
        observer = new MutationObserver(function () {
            if (state.mode === 'compact') scheduleSync();
        });
        observer.observe(board, {
            childList: true,
            subtree: true,
            attributes: true,
            attributeFilter: ['style', 'class']
        });
    }

    function init() {
        if (!document.getElementById('visor-compact-workspace') || !document.getElementById('kanban-board')) {
            return;
        }
        bindEvents();
        startObserver();

        let savedMode = 'compact';
        try {
            const stored = localStorage.getItem(STORAGE_VIEW_KEY);
            if (stored === 'kanban' || stored === 'compact') savedMode = stored;
        } catch (_) {}

        applyLayoutMode(savedMode);
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init);
    } else {
        init();
    }
})();
