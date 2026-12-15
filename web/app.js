import {session, clearSession, login, logout, refresh, api, query, download, downloadBlob} from './api.js';

const $ = (s, root = document) => root.querySelector(s);
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, c => ({
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#39;'
}[c]));
const statusNames = {
    NEW: 'Новая',
    APPROVED: 'Согласована',
    COMPLETED: 'Завершена',
    CANCELLED: 'Отменена',
    ACTIVE: 'Активен',
    BLOCKED: 'Заблокирован',
    INACTIVE: 'Неактивен'
};
const riskNames = {
    LOW: 'Низкий',
    MEDIUM: 'Средний',
    HIGH: 'Высокий',
    CRITICAL: 'Критический',
    NOT_APPLICABLE: 'Не применяется'
};
const roleNames = {VIEWER: 'Наблюдатель', OPERATOR: 'Оператор', ADMIN: 'Администратор'};
const nav = [['dashboard', 'Обзор', '◫'], ['applications', 'Заявки на экзамены', '▤'], ['applicants', 'Кандидаты', '♙'], ['examiners', 'Экзаменаторы', '♧'], ['disciplines', 'Дисциплины', '▦'], ['csv', 'Импорт и экспорт', '⇅'], ['users', 'Пользователи', '♧', true], ['audit', 'Журнал аудита', '≡', true], ['profile', 'Мой профиль', '○']];
const subtitles = {
    dashboard: 'Картина работы центра: заявки, подготовка и результаты.',
    applications: 'Назначайте экзамены и следите за подготовкой кандидатов.',
    applicants: 'Контакты кандидатов и доступ к записи на экзамены.',
    examiners: 'Сотрудники центра и их предметы.',
    disciplines: 'Справочник экзаменационных дисциплин.',
    csv: 'Проверка данных перед загрузкой и выгрузка нужной выборки.',
    users: 'Учетные записи, роли и доступ к системе.',
    audit: 'История входов и значимых действий сотрудников.',
    profile: 'Данные вашей учетной записи и безопасность.'
};
const filters = {
    page: 0,
    size: 10,
    sort: 'scheduledAt,asc',
    q: '',
    disciplineId: '',
    status: '',
    documentsVerified: '',
    risk: '',
    tag: '',
    archive: 'ACTIVE',
    preparationOp: '',
    preparationValue: ''
};
const pages = {applicants: 0, examiners: 0, users: 0, audit: 0};
const lists = {};
let route = 'dashboard';
let renderNumber = 0;
let importPreview = null;
const admin = () => session.user?.roles.includes('ADMIN');
const edit = () => admin() || session.user?.roles.includes('OPERATOR');
const date = (s) => s ? new Intl.DateTimeFormat('ru-RU', {
    dateStyle: 'medium',
    timeStyle: 'short',
    timeZone: 'Europe/Moscow'
}).format(new Date(/Z$|[+-]\d\d:\d\d$/.test(s) ? s : s + '+03:00')) : '—';
const badge = (s, labels = statusNames) => `<span class="badge ${esc(String(s).toLowerCase())}">${esc(labels[s] || s)}</span>`;
const options = (values, chosen, blank) => (blank !== undefined ? `<option value="">${esc(blank)}</option>` : '') + Object.entries(values).map(([v, label]) => `<option value="${esc(v)}"${String(v) === String(chosen) ? ' selected' : ''}>${esc(label)}</option>`).join('');
const input = (name, label, value = '', attrs = '', type = 'text') => `<label class="field">${label}<input name="${name}" value="${esc(value)}" type="${type}" ${attrs}></label>`;
const select = (name, label, values, value, blank) => `<label class="field">${label}<select name="${name}" aria-label="${esc(label)}">${options(values, value, blank)}</select></label>`;

function toast(message, bad = false) {
    const el = document.createElement('div');
    el.className = `toast${bad ? ' bad' : ''}`;
    el.textContent = message;
    $('#notifications').append(el);
    setTimeout(() => el.remove(), bad ? 12000 : 6000);
}

function message(e) {
    return e.message + (e.correlationId ? ` · Код обращения: ${e.correlationId}` : '');
}

function action(fn) {
    return async (e) => {
        try {
            await fn(e);
        } catch (err) {
            toast(message(err), true);
        }
    };
}

function on(s, event, fn, root = document) {
    const el = $(s, root);
    if (el) el.addEventListener(event, action(fn));
}

function empty(title = 'Записей пока нет', description = 'Измените фильтры или добавьте новую запись.') {
    return `<div class="empty"><strong>${esc(title)}</strong>${esc(description)}</div>`;
}

function currentPath() {
    return '/api/applications?' + query(filters);
}

function loginView(error = '') {
    renderNumber++;
    document.querySelectorAll('dialog').forEach(d => d.remove());
    $('#app').innerHTML = `<div class="login-layout"><section class="login-story"><div class="brand">Экзаменационный<br>центр<span>Управление экзаменами</span></div><div><p class="eyebrow">Всё готово к следующему шагу</p><h1>От первой заявки<br>до результата.</h1><p>Кандидаты, расписание и подготовка — в одном рабочем пространстве.</p></div><div class="login-mark">Рабочее пространство экзаменационного центра</div></section><main class="login-panel"><div class="login-card"><p class="eyebrow">С возвращением</p><h2>Вход в систему</h2><p class="sub">Используйте учетную запись сотрудника.</p><form id="login-form">${input('email', 'Email', '', 'required maxlength="254" autocomplete="username"', 'email')}${input('password', 'Пароль', '', 'required maxlength="72" autocomplete="current-password"', 'password')}<div class="error" id="login-error">${esc(error)}</div><button class="primary" type="submit">Войти</button></form><p class="login-foot">При первом входе потребуется заменить временный пароль. Права доступа определяются вашей ролью.</p></div></main></div>`;
    $('#login-form').addEventListener('submit', async e => {
        e.preventDefault();
        const f = new FormData(e.target);
        const b = $('button[type=submit]', e.target);
        b.disabled = true;
        $('#login-error').textContent = '';
        try {
            await login(f.get('email'), f.get('password'));
            e.target.reset();
            history.replaceState(null, '', '#dashboard');
            await enter();
        } catch (err) {
            $('#login-error').textContent = message(err);
            b.disabled = false;
        }
    });
}

function initialPasswordView() {
    $('#app').innerHTML = `<main class="login-panel loading-screen"><div class="login-card"><p class="eyebrow">Безопасность учетной записи</p><h2>Замените временный пароль</h2><p class="sub">Это обязательный шаг перед началом работы.</p><form id="initial-password">${input('password', 'Новый пароль', '', 'required minlength="12" maxlength="72" autocomplete="new-password"', 'password')}${input('confirm', 'Повторите пароль', '', 'required autocomplete="new-password"', 'password')}<p class="hint">От 12 символов: большая и маленькая буквы, цифра и специальный символ. Не более 72 байт UTF-8. Без логина.</p><div class="error" id="initial-error"></div><button type="submit" class="primary">Сохранить пароль</button><button type="button" id="initial-exit">Выйти</button></form></div></main>`;
    $('#initial-password').addEventListener('submit', async e => {
        e.preventDefault();
        const f = new FormData(e.target);
        const b = $('button[type=submit]', e.target);
        b.disabled = true;
        try {
            if (f.get('password') !== f.get('confirm')) throw new Error('Пароли не совпадают');
            await api('/api/auth/change-initial-password', {method: 'POST', body: {newPassword: f.get('password')}});
            await logout();
            loginView();
            toast('Пароль заменен. Войдите с новым паролем.');
        } catch (err) {
            $('#initial-error').textContent = message(err);
            b.disabled = false;
        }
    });
    on('#initial-exit', 'click', async () => {
        await logout();
        loginView();
    });
}

function shell() {
    const role = admin() ? 'ADMIN' : edit() ? 'OPERATOR' : 'VIEWER';
    $('#app').innerHTML = `<div class="layout"><aside class="sidebar"><div class="brand">Экзаменационный<br>центр<span>Рабочее пространство</span></div><nav class="nav" aria-label="Главное меню">${nav.filter(n => !n[3] || admin()).map(([id, label, icon]) => `<a href="#${id}" data-route="${id}"><span class="symbol" aria-hidden="true">${icon}</span>${label}</a>`).join('')}</nav><div class="sidebar-foot"><div><strong>${esc(session.user.displayName)}</strong><span class="role-name">${roleNames[role]}</span></div><button type="button" class="small ghost" id="logout">Выйти</button></div></aside><main class="workspace"><header class="topbar"><div><p class="eyebrow">Экзаменационный центр</p><h1 id="page-title"></h1><p id="page-subtitle" class="sub"></p></div><div class="actions" id="page-actions"></div></header><div id="content"></div></main></div>`;
    on('#logout', 'click', async () => {
        await logout();
        loginView();
    });
}

async function enter() {
    if (session.user.passwordChangeRequired) {
        initialPasswordView();
        return;
    }
    shell();
    await renderRoute();
}

window.addEventListener('hashchange', () => {
    if (session.user && !session.user.passwordChangeRequired) action(renderRoute)();
});
window.addEventListener('session-expired', () => loginView('Сессия завершена. Войдите снова.'));

async function renderRoute() {
    route = location.hash.slice(1) || 'dashboard';
    if (!nav.some(n => n[0] === route) || (['users', 'audit'].includes(route) && !admin())) route = 'dashboard';
    const n = ++renderNumber;
    document.querySelectorAll('[data-route]').forEach(a => a.classList.toggle('active', a.dataset.route === route));
    $('#page-title').textContent = nav.find(v => v[0] === route)[1];
    $('#page-subtitle').textContent = subtitles[route];
    $('#page-actions').innerHTML = '';
    $('#content').innerHTML = '<div class="loading-screen" role="status">Загружаем данные…</div>';
    try {
        const view = await ({
            dashboard,
            applications,
            applicants: peopleView,
            examiners: peopleView,
            disciplines: disciplinesView,
            csv: csvView,
            users: usersView,
            audit: auditView,
            profile: profileView
        }[route])(n);
        if (n !== renderNumber || !view) return;
        $('#content').innerHTML = view.html;
        $('#page-actions').innerHTML = view.actions || '';
        view.bind?.();
    } catch (e) {
        if (n === renderNumber && $('#content')) $('#content').innerHTML = `<div class="error">${esc(message(e))}</div><p><button id="retry">Повторить загрузку</button></p>`;
        on('#retry', 'click', renderRoute);
    }
}

async function dashboard() {
    const a = await api('/api/analytics/summary');
    const chart = (title, values, labels = {}) => `<section class="paper"><h2>${title}</h2>${values.length ? values.map(v => `<div class="chart-row"><div class="chart-label"><span>${esc(labels[v.name] || v.name)}</span><strong>${v.count}</strong></div><meter min="0" max="${Math.max(a.total, 1)}" value="${v.count}" aria-label="${esc(labels[v.name] || v.name)}"></meter></div>`).join('') : '<p class="sub">Данных пока нет</p>'}</section>`;
    return {
        html: `<div class="stats">${[[a.total, 'Всего заявок'], [a.active, 'Активных записей'], [a.archived, 'В архиве'], [a.documentsVerified, 'Документы проверены']].map(([v, l]) => `<div class="stat"><span class="caption">${l}</span><span class="number">${v}</span></div>`).join('')}</div><section class="paper"><div class="section-intro"><h2>Подготовка к экзаменам</h2><strong>${a.averagePreparation == null ? '—' : a.averagePreparation.toFixed(1) + '%'}</strong></div><p class="sub">Средняя готовность по всем заявкам, включая архивные. Активные записи — записи вне архива.</p></section><div class="charts">${chart('По дисциплинам', a.byDiscipline)}${chart('По статусам', a.byStatus, statusNames)}${chart('По уровню риска', a.byRisk, riskNames)}</div><div class="notice">Риск рассчитывается автоматически по готовности и проверке документов. Для завершенных и отмененных экзаменов он не применяется.</div>`,
        actions: '<button id="refresh-overview">Обновить</button>',
        bind() {
            on('#refresh-overview', 'click', renderRoute);
        }
    };
}

function pager(data) {
    return `<div class="pagination"><span>Страница ${data.page + 1} из ${Math.max(data.totalPages, 1)} · Всего: ${data.totalElements}</span><div class="actions"><button class="small" id="previous" ${data.first ? 'disabled' : ''}>Назад</button><button class="small" id="next" ${data.last ? 'disabled' : ''}>Далее</button></div></div>`;
}

function bindPager(data, update) {
    on('#previous', 'click', () => {
        update(data.page - 1);
        return renderRoute();
    });
    on('#next', 'click', () => {
        update(data.page + 1);
        return renderRoute();
    });
}

async function applications() {
    const [data, ds] = await Promise.all([api(currentPath()), api('/api/disciplines')]);
    lists.applications = data.content;
    const html = `<form class="paper filters" id="filters">${input('q', 'Поиск', filters.q, 'maxlength="500" placeholder="Код, кандидат, дисциплина"')}${select('disciplineId', 'Дисциплина', Object.fromEntries(ds.map(d => [d.id, d.name])), filters.disciplineId, 'Все дисциплины')}${select('status', 'Статус', statusNamesSubset(), filters.status, 'Все статусы')}${select('documentsVerified', 'Документы проверены', {
        true: 'Да',
        false: 'Нет'
    }, filters.documentsVerified, 'Не важно')}${select('risk', 'Уровень риска', riskNames, filters.risk, 'Любой риск')}${input('tag', 'Тег', filters.tag, 'maxlength="50"')}${select('archive', 'Архив', {
        ACTIVE: 'Активные',
        ARCHIVED: 'Архивные',
        ALL: 'Все записи'
    }, filters.archive)}${select('preparationOp', 'Готовность: сравнение', {
        LT: 'Меньше',
        LTE: 'Меньше или равно',
        EQ: 'Равно',
        GTE: 'Больше или равно',
        GT: 'Больше'
    }, filters.preparationOp, 'Без сравнения')}${input('preparationValue', 'Готовность, %', filters.preparationValue, 'min="0" max="100" step="1"', 'number')}${select('sort', 'Сортировка', {
        'scheduledAt,asc': 'Дата: сначала ранние',
        'scheduledAt,desc': 'Дата: сначала поздние',
        'externalId,asc': 'Код заявки',
        'applicantName,asc': 'Имя кандидата',
        'preparationPercent,desc': 'Готовность: по убыванию',
        'status,asc': 'Статус',
        'updatedAt,desc': 'Недавно измененные'
    }, filters.sort)}${select('size', 'На странице', {
        10: '10 записей',
        25: '25 записей',
        50: '50 записей',
        100: '100 записей'
    }, filters.size)}<div class="filter-actions"><button class="primary" type="submit">Применить</button><button type="button" id="reset-filters">Сбросить</button></div></form><section class="paper flush"><div class="table-top"><span>Найдено ${data.totalElements} заявок</span><div class="actions">${edit() ? '<span id="selected-count">Выбрано: 0</span><button id="bulk" class="small" disabled>Массовое действие</button>' : ''}<button class="small" id="export-filter">Экспорт CSV</button></div></div>${data.content.length ? `<div class="table-wrap"><table><thead><tr>${edit() ? '<th><input id="select-all" type="checkbox" aria-label="Выбрать все заявки на странице"></th>' : ''}<th>Заявка / кандидат</th><th>Дисциплина / дата</th><th>Статус</th><th>Готовность</th><th>Риск</th><th>Действия</th></tr></thead><tbody>${data.content.map(a => `<tr>${edit() ? `<td><input type="checkbox" class="select-row" value="${a.id}" aria-label="Выбрать ${esc(a.externalId)}"></td>` : ''}<td><span class="cell-primary">${esc(a.externalId)}</span>${a.archived ? ' <span class="badge">Архив</span>' : ''}<span class="cell-secondary">${esc(a.applicantName)}</span>${a.tags.map(t => `<span class="tag">${esc(t)}</span>`).join('')}</td><td>${esc(a.disciplineName)}<span class="cell-secondary">${date(a.scheduledAt)}</span></td><td>${badge(a.status)}${a.score != null ? `<span class="cell-secondary">Результат: ${a.score}/100</span>` : ''}</td><td>${a.preparationPercent}%<span class="cell-secondary">Документы: ${a.documentsVerified ? 'проверены' : 'не проверены'}</span></td><td>${badge(a.riskLevel, riskNames)}</td><td><div class="row-actions"><button class="small open-application" data-id="${a.id}">Карточка</button>${edit() ? `<button class="small archive-application" data-id="${a.id}">${a.archived ? 'Восстановить' : 'В архив'}</button>` : ''}</div></td></tr>`).join('')}</tbody></table></div>` : empty()}${pager(data)}</section>`;
    return {
        html, actions: edit() ? '<button class="primary" id="new-application">+ Новая заявка</button>' : '', bind() {
            on('#filters', 'submit', e => {
                e.preventDefault();
                Object.assign(filters, Object.fromEntries(new FormData(e.target)), {page: 0});
                return renderRoute();
            });
            on('#reset-filters', 'click', () => {
                Object.assign(filters, {
                    q: '',
                    disciplineId: '',
                    status: '',
                    documentsVerified: '',
                    risk: '',
                    tag: '',
                    archive: 'ACTIVE',
                    preparationOp: '',
                    preparationValue: '',
                    page: 0
                });
                return renderRoute();
            });
            on('#new-application', 'click', () => applicationForm());
            on('#export-filter', 'click', () => download('/api/applications/export?' + query(filters), 'exam-applications.csv'));
            document.querySelectorAll('.open-application').forEach(b => b.addEventListener('click', action(() => applicationCard(b.dataset.id))));
            document.querySelectorAll('.archive-application').forEach(b => b.addEventListener('click', action(() => archiveApplication(data.content.find(a => a.id === b.dataset.id)))));
            const selected = () => [...document.querySelectorAll('.select-row:checked')].map(c => data.content.find(a => a.id === c.value));
            const count = () => {
                $('#selected-count').textContent = `Выбрано: ${selected().length}`;
                $('#bulk').disabled = !selected().length;
            };
            document.querySelectorAll('.select-row').forEach(c => c.addEventListener('change', count));
            on('#select-all', 'change', e => {
                document.querySelectorAll('.select-row').forEach(c => {
                    c.checked = e.target.checked;
                });
                count();
            });
            on('#bulk', 'click', () => bulkForm(selected()));
            bindPager(data, p => {
                filters.page = p;
            });
        }
    };
}

function statusNamesSubset() {
    return Object.fromEntries(['NEW', 'APPROVED', 'COMPLETED', 'CANCELLED'].map(k => [k, statusNames[k]]));
}

function dialog(title, body, footer = '') {
    document.querySelectorAll('dialog').forEach(d => d.remove());
    const d = document.createElement('dialog');
    d.setAttribute('aria-labelledby', 'dialog-title');
    d.innerHTML = `<div class="dialog-head"><h2 id="dialog-title">${esc(title)}</h2><button type="button" class="close-dialog" aria-label="Закрыть">×</button></div>${body}${footer}`;
    document.body.append(d);
    $('.close-dialog', d).onclick = () => d.close();
    d.addEventListener('close', () => d.remove());
    d.showModal();
    return d;
}

function formDialog(title, fields, save, {button = 'Сохранить', after} = {}) {
    const d = dialog(title, `<form id="dialog-form"><div class="form-grid">${fields}</div><div class="error modal-error"></div><div class="dialog-footer"><button type="button" class="cancel-dialog">Отмена</button><button class="primary" type="submit">${button}</button></div></form>`);
    $('.cancel-dialog', d).onclick = () => d.close();
    $('form', d).addEventListener('submit', async e => {
        e.preventDefault();
        const b = $('button[type=submit]', d);
        b.disabled = true;
        $('.modal-error', d).textContent = '';
        try {
            await save(Object.fromEntries(new FormData(e.target)), e.target);
            d.close();
            if (after) await after(); else await renderRoute();
        } catch (err) {
            if (d.isConnected) {
                $('.modal-error', d).textContent = message(err);
                b.disabled = false;
            } else toast(message(err), true);
        }
    });
    return d;
}

async function allApplicants() {
    let result = [], p = 0, data;
    do {
        data = await api('/api/applicants?' + query({page: p++, size: 100}));
        result.push(...data.content);
    } while (!data.last);
    return result;
}

function futureLocal() {
    return new Date(Date.now() + 7 * 86400000).toLocaleString('sv-SE', {timeZone: 'Europe/Moscow'}).replace(' ', 'T').slice(0, 16);
}

async function applicationForm(a = null) {
    const [people, ds] = await Promise.all([allApplicants(), api('/api/disciplines')]);
    if (!people.some(p => p.status === 'ACTIVE') || !ds.some(d => d.active)) {
        toast('Сначала добавьте активного кандидата и дисциплину.', true);
        return;
    }
    const states = a ? Object.fromEntries((a.status === 'NEW' ? ['NEW', 'APPROVED', 'CANCELLED'] : ['APPROVED', 'COMPLETED', 'CANCELLED']).map(s => [s, statusNames[s]])) : {NEW: 'Новая'};
    formDialog(a ? `Изменить ${a.externalId}` : 'Новая заявка', `${input('externalId', 'Код заявки', a?.externalId || '', 'required maxlength="100" placeholder="Например, EX-2026-001"')}${select('applicantId', 'Кандидат', Object.fromEntries(people.filter(p => p.status === 'ACTIVE' || p.id === a?.applicantId).map(p => [p.id, p.fullName + (p.status !== 'ACTIVE' ? ' · заблокирован' : '')])), a?.applicantId)}${select('disciplineId', 'Дисциплина', Object.fromEntries(ds.filter(d => d.active || d.id === a?.disciplineId).map(d => [d.id, d.name + (!d.active ? ' · отключена' : '')])), a?.disciplineId)}${input('scheduledAt', 'Дата и время (Москва)', a?.scheduledAt?.slice(0, 16) || futureLocal(), 'required', 'datetime-local')}${select('status', 'Статус', states, a?.status || 'NEW')}${input('score', 'Результат экзамена, 0–100', a?.score ?? '', 'min="0" max="100" step="1" placeholder="Только для завершенной заявки"', 'number')}${input('preparationPercent', 'Готовность, %', a?.preparationPercent ?? 0, 'required min="0" max="100" step="1"', 'number')}${select('documentsVerified', 'Документы проверены', {
        false: 'Нет',
        true: 'Да'
    }, a?.documentsVerified ?? false)}${input('tags', 'Теги через запятую', a?.tags.join(', ') || '', 'maxlength="509"')}<p class="hint field full">Не более 10 тегов по 50 символов. Новая дата — в будущем. Завершение — после времени экзамена, с баллом 0–100.</p>`, async f => {
        await api('/api/applications' + (a ? '/' + a.id : ''), {
            method: a ? 'PUT' : 'POST',
            body: {
                ...f,
                score: f.score === '' ? null : Number(f.score),
                preparationPercent: Number(f.preparationPercent),
                documentsVerified: f.documentsVerified === 'true',
                tags: [...new Set(f.tags.split(',').map(v => v.trim()).filter(Boolean))],
                version: a?.version ?? null
            }
        });
        toast('Заявка сохранена');
    });
}

async function applicationCard(id) {
    const a = await api('/api/applications/' + id);
    const mutable = edit() && !a.archived && !['COMPLETED', 'CANCELLED'].includes(a.status);
    const values = [['Кандидат', a.applicantName], ['Дисциплина', a.disciplineName], ['Назначено (Москва)', date(a.scheduledAt)], ['Статус', statusNames[a.status]], ['Результат', a.score == null ? 'Пока не выставлен' : a.score + '/100'], ['Готовность', a.preparationPercent + '%'], ['Документы', a.documentsVerified ? 'Проверены' : 'Не проверены'], ['Риск', riskNames[a.riskLevel]], ['Создано', date(a.createdAt)], ['Обновлено', date(a.updatedAt)], ['Версия', a.version], ['Архив', a.archived ? 'Да' : 'Нет']];
    const d = dialog(a.externalId, `<dl class="details">${values.map(([k, v]) => `<div><dt>${k}</dt><dd>${esc(v)}</dd></div>`).join('')}<div class="detail-span"><dt>Теги</dt><dd>${a.tags.map(t => `<span class="tag">${esc(t)}</span>`).join('') || '—'}</dd></div><div class="detail-span"><dt>UUID заявки</dt><dd class="mono">${a.id}</dd></div></dl>`, `<div class="actions"><button id="open-notes">Заметки</button>${mutable ? '<button class="primary" id="edit-application">Изменить</button>' : ''}${admin() && a.archived ? '<button class="danger" id="permanent-delete">Удалить окончательно</button>' : ''}</div>`);
    on('#open-notes', 'click', () => notesView(a), d);
    on('#edit-application', 'click', () => applicationForm(a), d);
    on('#permanent-delete', 'click', () => formDialog('Окончательное удаление', `<p class="field full sub">Заявка и её заметки будут удалены. Для подтверждения введите код ${esc(a.externalId)}.</p>${input('confirmation', 'Код заявки', '', 'required')}`, async f => {
        await api(`/api/applications/${a.id}/permanent?version=${a.version}`, {
            method: 'DELETE',
            headers: {'X-Confirm-Delete': f.confirmation}
        });
        toast('Заявка окончательно удалена');
    }, {button: 'Удалить окончательно'}), d);
}

function archiveApplication(a) {
    return formDialog(a.archived ? 'Восстановить заявку' : 'Архивировать заявку', `<p class="field full sub">${esc(a.externalId)} · ${esc(a.applicantName)}<br>${a.archived ? 'Запись снова появится в активном списке.' : 'Запись сохранится в архиве вместе с заметками. Её можно будет восстановить.'}</p>`, async () => {
        await api(`/api/applications/${a.id}${a.archived ? '/restore' : ''}?version=${a.version}`, {method: a.archived ? 'POST' : 'DELETE'});
        toast(a.archived ? 'Заявка восстановлена' : 'Заявка перенесена в архив');
    }, {button: a.archived ? 'Восстановить' : 'В архив'});
}

function bulkForm(selected) {
    formDialog('Массовое действие', `<p class="field full sub">Выбрано заявок: ${selected.length}. Результат будет показан отдельно для каждой ошибки.</p>${select('action', 'Действие', {
        ARCHIVE: 'Архивировать',
        RESTORE: 'Восстановить',
        STATUS: 'Изменить статус',
        ADD_TAG: 'Добавить тег',
        REMOVE_TAG: 'Удалить тег'
    }, 'ARCHIVE')}${select('status', 'Новый статус (для смены статуса)', statusNamesSubset(), 'APPROVED')}${input('score', 'Балл (только при завершении)', '', 'min="0" max="100" step="1"', 'number')}${input('tag', 'Тег (для операций с тегами)', '', 'maxlength="50"')}`, async f => {
        const r = await api('/api/applications/bulk', {
            method: 'POST',
            body: {
                ids: selected.map(a => a.id),
                versions: Object.fromEntries(selected.map(a => [a.id, a.version])),
                action: f.action,
                status: f.action === 'STATUS' ? f.status : null,
                score: f.action === 'STATUS' && f.score !== '' ? Number(f.score) : null,
                tag: f.tag || null
            }
        });
        await renderRoute();
        dialog('Результат массового действия', `<div class="success">Успешно: ${r.successful.length}. Ошибок: ${r.errors.length}.</div>${r.errors.map(e => `<p class="error">${esc(selected.find(a => a.id === e.id)?.externalId || e.id)}: ${esc(e.message)} (${e.status})</p>`).join('')}`);
    }, {
        button: 'Выполнить', after: async () => {
        }
    });
}

async function notesView(a) {
    const notes = await api(`/api/applications/${a.id}/notes`);
    const d = dialog('Заметки · ' + a.externalId, notes.length ? notes.map(n => `<article class="note"><div class="note-meta"><strong>${n.pinned ? 'Закреплено · ' : ''}${esc(n.authorName)}</strong><span>${date(n.updatedAt)}</span></div><p>${esc(n.body)}</p>${edit() && (admin() || n.authorId === session.user.id) ? `<div class="actions"><button class="small edit-note" data-id="${n.id}">Изменить заметку</button><button class="small danger delete-note" data-id="${n.id}">Удалить заметку</button></div>` : ''}</article>`).join('') : empty('Заметок пока нет', 'Здесь появится история комментариев к заявке.'), edit() ? '<button class="primary" id="new-note">+ Добавить заметку</button>' : '');
    const noteForm = n => formDialog(n ? 'Изменить заметку' : 'Новая заметка', `<label class="field full">Текст заметки<textarea name="body" aria-label="Текст заметки" required maxlength="4000">${esc(n?.body || '')}</textarea></label>${select('pinned', 'Закрепить заметку', {
        false: 'Нет',
        true: 'Да'
    }, n?.pinned ?? false)}`, async f => {
        await api(`/api/applications/${a.id}/notes${n ? '/' + n.id : ''}`, {
            method: n ? 'PUT' : 'POST',
            body: {body: f.body, pinned: f.pinned === 'true', version: n?.version ?? null}
        });
    }, {after: () => notesView(a)});
    on('#new-note', 'click', () => noteForm(null), d);
    d.querySelectorAll('.edit-note').forEach(b => b.addEventListener('click', action(() => noteForm(notes.find(n => n.id === b.dataset.id)))));
    d.querySelectorAll('.delete-note').forEach(b => b.addEventListener('click', action(() => {
        const n = notes.find(n => n.id === b.dataset.id);
        formDialog('Удалить заметку', '<p class="field full sub">Удаление заметки необратимо.</p>', () => api(`/api/applications/${a.id}/notes/${n.id}?version=${n.version}`, {method: 'DELETE'}), {
            button: 'Удалить',
            after: () => notesView(a)
        });
    })));
}

async function peopleView() {
    const kind = route;
    const isApplicant = kind === 'applicants';
    const canEdit = isApplicant ? edit() : admin();
    const data = await api(`/api/${kind}?` + query({page: pages[kind], size: 10, sort: 'fullName,asc'}));
    lists[kind] = data.content;
    return {
        html: `<section class="paper flush">${data.content.length ? `<div class="table-wrap"><table><thead><tr><th>Имя</th><th>Email</th><th>${isApplicant ? 'Телефон' : 'Предмет'}</th><th>Статус</th>${canEdit ? '<th>Действия</th>' : ''}</tr></thead><tbody>${data.content.map(p => `<tr><td class="cell-primary">${esc(p.fullName)}</td><td>${esc(p.email)}</td><td>${esc(isApplicant ? p.phone || '—' : p.subject)}</td><td>${badge(p.status)}</td>${canEdit ? `<td><button class="small edit-person" data-id="${p.id}">Изменить</button></td>` : ''}</tr>`).join('')}</tbody></table></div>` : empty()}${pager(data)}</section><div class="notice">${isApplicant ? 'Блокировка запрещает создавать и редактировать заявки кандидата. Существующая история сохраняется.' : 'Экзаменаторы — отдельный справочник сотрудников, сохраненный из КР1. Назначение экзаменатора заявке в текущую модель не входит.'}</div>`,
        actions: canEdit ? `<button class="primary" id="new-person">+ ${isApplicant ? 'Новый кандидат' : 'Новый экзаменатор'}</button>` : '',
        bind() {
            on('#new-person', 'click', () => personForm(kind));
            document.querySelectorAll('.edit-person').forEach(b => b.addEventListener('click', () => personForm(kind, data.content.find(p => p.id === b.dataset.id))));
            bindPager(data, p => {
                pages[kind] = p;
            });
        }
    };
}

function personForm(kind, p = null) {
    const isApplicant = kind === 'applicants';
    formDialog((p ? 'Изменить ' : 'Добавить ') + (isApplicant ? 'кандидата' : 'экзаменатора'), `${input('fullName', 'ФИО', p?.fullName, 'required minlength="2" maxlength="120"')}${input('email', 'Email', p?.email, 'required maxlength="254"', 'email')}${input(isApplicant ? 'phone' : 'subject', isApplicant ? 'Телефон' : 'Предмет', isApplicant ? p?.phone : p?.subject, isApplicant ? 'maxlength="30"' : 'required minlength="2" maxlength="120"')}${select('status', 'Статус', isApplicant ? {
        ACTIVE: 'Активен',
        BLOCKED: 'Заблокирован'
    } : {ACTIVE: 'Активен', INACTIVE: 'Неактивен'}, p?.status || 'ACTIVE')}`, async f => {
        await api(`/api/${kind}${p ? '/' + p.id : ''}`, {
            method: p ? 'PUT' : 'POST',
            body: {...f, version: p?.version ?? null}
        });
        toast('Запись сохранена');
    });
}

async function disciplinesView() {
    const ds = await api('/api/disciplines');
    return {
        html: `<section class="paper flush">${ds.length ? `<div class="table-wrap"><table><thead><tr><th>Код</th><th>Дисциплина</th><th>Доступна для новых заявок</th>${admin() ? '<th>Действия</th>' : ''}</tr></thead><tbody>${ds.map(d => `<tr><td class="cell-primary">${esc(d.code)}</td><td>${esc(d.name)}</td><td>${badge(d.active ? 'ACTIVE' : 'INACTIVE')}</td>${admin() ? `<td class="row-actions"><button class="small edit-discipline" data-id="${d.id}">Изменить</button><button class="small toggle-discipline" data-id="${d.id}">${d.active ? 'Отключить' : 'Включить'}</button></td>` : ''}</tr>`).join('')}</tbody></table></div>` : empty()}</section><div class="notice">Отключение дисциплины сохраняет уже созданные заявки. Создавать новые заявки по отключенной дисциплине нельзя. Изменять справочник может администратор.</div>`,
        actions: admin() ? '<button class="primary" id="new-discipline">+ Новая дисциплина</button>' : '',
        bind() {
            const form = d => formDialog(d ? 'Изменить дисциплину' : 'Новая дисциплина', `${input('code', 'Код', d?.code, 'required maxlength="50"')}${input('name', 'Название', d?.name, 'required minlength="2" maxlength="120"')}${select('active', 'Активность', {
                true: 'Активна',
                false: 'Отключена'
            }, d?.active ?? true)}`, async f => {
                await api('/api/disciplines' + (d ? '/' + d.id : ''), {
                    method: d ? 'PUT' : 'POST',
                    body: {...f, active: f.active === 'true', version: d?.version ?? null}
                });
                toast('Дисциплина сохранена');
            });
            on('#new-discipline', 'click', () => form(null));
            document.querySelectorAll('.edit-discipline').forEach(b => b.addEventListener('click', () => form(ds.find(d => d.id === b.dataset.id))));
            document.querySelectorAll('.toggle-discipline').forEach(b => b.addEventListener('click', action(async () => {
                const d = ds.find(d => d.id === b.dataset.id);
                await api(`/api/disciplines/${d.id}/active?` + query({
                    active: !d.active,
                    version: d.version
                }), {method: 'PATCH'});
                await renderRoute();
            })));
        }
    };
}

async function csvView() {
    importPreview = null;
    return {
        html: `<div class="csv-grid"><section class="paper"><h2>Импорт заявок</h2>${edit() ? `<p class="sub">Сначала проверьте файл. В базу попадут только корректные строки. Проверка действует 15 минут и применяется один раз.</p><form class="stack" id="csv-preview"><label class="field">CSV-файл (UTF-8, до 2 МБ)<input type="file" name="file" accept=".csv,text/csv" required></label>${select('mode', 'Режим импорта', {
            CREATE_ONLY: 'Только новые записи',
            UPSERT: 'Новые и обновление по коду'
        }, 'CREATE_ONLY')}<button class="primary" type="submit">Проверить файл</button></form><div id="preview-result"></div>` : '<p class="sub">Импорт доступен оператору и администратору. Вашей роли доступен экспорт.</p>'}</section><section class="paper"><h2>Экспорт и образец</h2><p class="sub">Экспорт учитывает все фильтры, заданные на странице заявок, и включает все найденные строки, независимо от страницы.</p><div class="stack"><button id="csv-export">Экспортировать текущую выборку</button><button id="csv-template">Скачать образец CSV</button></div><p class="hint">Колонки: externalId, applicantEmail, disciplineCode, scheduledAt, status, score, preparationPercent, documentsVerified, tags.</p><p class="hint">Дата: 2026-12-20T10:00. Логическое значение: true или false. Теги разделяются знаком |. Кандидат и дисциплина должны уже существовать.</p></section></div>`,
        bind() {
            on('#csv-export', 'click', () => download('/api/applications/export?' + query(filters), 'exam-applications.csv'));
            on('#csv-template', 'click', async () => {
                const [ps, ds] = await Promise.all([allApplicants(), api('/api/disciplines?activeOnly=true')]);
                const p = ps.find(p => p.status === 'ACTIVE');
                const d = ds[0];
                const quote = v => '"' + String(v ?? '').replaceAll('"', '""') + '"';
                const headers = 'externalId,applicantEmail,disciplineCode,scheduledAt,status,score,preparationPercent,documentsVerified,tags';
                const row = ['IMPORT-' + Date.now(), p?.email || 'candidate@example.org', d?.code || 'MATH', futureLocal(), 'NEW', '', 50, false, 'импорт'].map(quote).join(',');
                downloadBlob(new Blob(['\uFEFF' + headers + '\r\n' + row + '\r\n'], {type: 'text/csv;charset=utf-8'}), 'exam-import-example.csv');
            });
            on('#csv-preview', 'change', () => {
                importPreview = null;
                $('#preview-result').innerHTML = '';
            });
            on('#csv-preview', 'submit', async e => {
                e.preventDefault();
                const f = new FormData(e.target);
                const body = new FormData();
                body.set('file', f.get('file'));
                importPreview = null;
                const b = $('button[type=submit]', e.target);
                b.disabled = true;
                try {
                    const r = await api('/api/applications/import/preview?mode=' + f.get('mode'), {
                        method: 'POST',
                        body
                    });
                    importPreview = r;
                    $('#preview-result').innerHTML = `<div class="notice">Корректных строк: ${r.validRows}. Ошибочных: ${r.errorRows}.<br>Применить до ${date(r.expiresAt)}.</div>${r.errors.map(v => `<p class="error">Строка ${v.row}: ${esc(v.message)}</p>`).join('')}<button class="primary" id="apply-import" ${!r.validRows ? 'disabled' : ''}>Применить корректные строки</button>`;
                    on('#apply-import', 'click', async e => {
                        e.target.disabled = true;
                        try {
                            const result = await api('/api/applications/import/apply', {
                                method: 'POST',
                                body: {previewId: importPreview.previewId}
                            });
                            importPreview = null;
                            $('#preview-result').innerHTML = `<div class="success">Импорт завершен. Создано: ${result.created}. Обновлено: ${result.updated}. Ошибок: ${result.failed}.</div>${result.errors.map(v => `<p class="error">Строка ${v.row}: ${esc(v.message)}</p>`).join('')}`;
                        } catch (err) {
                            importPreview = null;
                            $('#preview-result').innerHTML = `<p class="error">${esc(message(err))}. Выполните проверку заново.</p>`;
                        }
                    });
                } finally {
                    b.disabled = false;
                }
            });
        }
    };
}

async function usersView() {
    const data = await api('/api/admin/users?' + query({page: pages.users, size: 10}));
    return {
        html: `<section class="paper flush">${data.content.length ? `<div class="table-wrap"><table><thead><tr><th>Пользователь</th><th>Роли</th><th>Состояние</th><th>Действия</th></tr></thead><tbody>${data.content.map(u => `<tr><td><span class="cell-primary">${esc(u.displayName)}</span><span class="cell-secondary">${esc(u.email)}</span></td><td>${u.roles.map(r => esc(roleNames[r])).join(', ')}</td><td>${badge(u.enabled ? 'ACTIVE' : 'INACTIVE')}${u.passwordChangeRequired ? '<span class="cell-secondary">Временный пароль</span>' : ''}${u.lockedUntil && new Date(u.lockedUntil) > new Date() ? `<span class="cell-secondary">Заблокирован до ${date(u.lockedUntil)}</span>` : ''}</td><td><div class="row-actions"><button class="small edit-user" data-id="${u.id}">Изменить</button><button class="small reset-password" data-id="${u.id}">Сбросить пароль</button></div></td></tr>`).join('')}</tbody></table></div>` : empty()}${pager(data)}</section><div class="notice">Наблюдатель читает данные. Оператор работает с заявками, кандидатами и заметками. Администратор также управляет справочниками, пользователями, аудитом и окончательным удалением.</div>`,
        actions: '<button class="primary" id="new-user">+ Новый пользователь</button>',
        bind() {
            const form = u => formDialog(u ? 'Изменить пользователя' : 'Новый пользователь', `${input('displayName', 'Имя', u?.displayName, 'required maxlength="160"')}${input('email', 'Email', u?.email, 'required maxlength="254"', 'email')}${select('role', 'Роль', roleNames, u?.roles.includes('ADMIN') ? 'ADMIN' : u?.roles.includes('OPERATOR') ? 'OPERATOR' : 'VIEWER')}${u ? select('enabled', 'Учетная запись', {
                true: 'Активна',
                false: 'Отключена'
            }, u.enabled) : input('temporaryPassword', 'Временный пароль', '', 'required minlength="12" maxlength="72" autocomplete="new-password"', 'password')}<p class="hint field full">Пароль: от 12 символов, буквы двух регистров, цифра и спецсимвол. Его нужно передать пользователю, при входе он заменит его своим. Сервер пароль не возвращает.</p>`, async f => {
                const body = {
                    email: f.email,
                    displayName: f.displayName,
                    roles: [f.role], ...(u ? {
                        enabled: f.enabled === 'true',
                        version: u.version
                    } : {temporaryPassword: f.temporaryPassword})
                };
                await api('/api/admin/users' + (u ? '/' + u.id : ''), {method: u ? 'PUT' : 'POST', body});
                toast('Пользователь сохранен');
            });
            on('#new-user', 'click', () => form(null));
            document.querySelectorAll('.edit-user').forEach(b => b.addEventListener('click', () => form(data.content.find(u => u.id === b.dataset.id))));
            document.querySelectorAll('.reset-password').forEach(b => b.addEventListener('click', () => {
                const u = data.content.find(u => u.id === b.dataset.id);
                formDialog('Сбросить пароль · ' + u.displayName, `${input('temporaryPassword', 'Новый временный пароль', '', 'required minlength="12" maxlength="72" autocomplete="new-password"', 'password')}<p class="hint field full">Прежние сессии будут отозваны. Пользователь обязан заменить этот пароль при входе.</p>`, async f => {
                    await api(`/api/admin/users/${u.id}/reset-password`, {method: 'POST', body: f});
                    toast('Временный пароль установлен');
                });
            }));
            bindPager(data, p => {
                pages.users = p;
            });
        }
    };
}

let auditQuery = '';
let auditSort = 'occurred,desc';

async function auditView() {
    const data = await api('/api/admin/audit?' + query({q: auditQuery, page: pages.audit, size: 15, sort: auditSort}));
    return {
        html: `<form class="paper filters" id="audit-filters">${input('q', 'Поиск по журналу', auditQuery, 'maxlength="500" placeholder="Событие, сотрудник, код обращения"')}${select('sort', 'Сортировка', {
            'occurred,desc': 'Сначала новые',
            'occurred,asc': 'Сначала старые',
            'eventType,asc': 'По типу события',
            'actorEmail,asc': 'По сотруднику'
        }, auditSort)}<div class="filter-actions"><button class="primary" type="submit">Найти</button></div></form><section class="paper flush">${data.content.length ? `<div class="table-wrap"><table><thead><tr><th>Время</th><th>Сотрудник</th><th>Событие</th><th>Описание</th><th>Код обращения</th></tr></thead><tbody>${data.content.map(a => `<tr><td>${date(a.occurredAt)}</td><td>${esc(a.actorEmail || 'Система / неизвестный пользователь')}</td><td>${esc(a.eventType)}<span class="cell-secondary">${esc(a.entityType || '')}</span></td><td class="wrap-text">${esc(a.summary)}</td><td class="mono">${esc(a.correlationId || '—')}</td></tr>`).join('')}</tbody></table></div>` : empty('События не найдены', 'Измените поисковый запрос.')}${pager(data)}</section>`,
        bind() {
            on('#audit-filters', 'submit', e => {
                e.preventDefault();
                const f = new FormData(e.target);
                auditQuery = f.get('q');
                auditSort = f.get('sort');
                pages.audit = 0;
                return renderRoute();
            });
            bindPager(data, p => {
                pages.audit = p;
            });
        }
    };
}

async function profileView() {
    const u = await api('/api/auth/me');
    session.user = u;
    return {
        html: `<section class="paper"><h2>${esc(u.displayName)}</h2><p class="sub">${esc(u.email)}</p><p>${u.roles.map(r => `<span class="tag">${esc(roleNames[r])}</span>`).join('')}</p></section><section class="paper"><h2>Изменить пароль</h2><form id="change-password" class="form-grid">${input('currentPassword', 'Текущий пароль', '', 'required autocomplete="current-password" maxlength="72"', 'password')}${input('newPassword', 'Новый пароль', '', 'required minlength="12" maxlength="72" autocomplete="new-password"', 'password')}${input('confirm', 'Повторите новый пароль', '', 'required autocomplete="new-password"', 'password')}<p class="hint field full">От 12 символов: буквы двух регистров, цифра и специальный символ. После смены все сессии завершаются, потребуется повторный вход.</p><div><button class="primary" type="submit">Изменить пароль</button></div></form></section>${admin() ? '<section class="paper"><h2>Документация API</h2><p class="sub">Swagger доступен администратору с постоянным паролем. Для выполнения запросов в Swagger укажите access JWT через Authorize.</p><p><a href="/swagger-ui.html" target="_blank" rel="noopener">Открыть Swagger UI ↗</a></p></section>' : ''}`,
        bind() {
            on('#change-password', 'submit', async e => {
                e.preventDefault();
                const f = new FormData(e.target);
                if (f.get('newPassword') !== f.get('confirm')) throw new Error('Пароли не совпадают');
                await api('/api/auth/change-password', {
                    method: 'POST',
                    body: {currentPassword: f.get('currentPassword'), newPassword: f.get('newPassword')}
                });
                await logout();
                loginView();
                toast('Пароль изменен. Войдите снова.');
            });
        }
    };
}

try {
    await refresh();
    await enter();
} catch {
    clearSession();
    loginView();
}
