import assert from 'node:assert/strict';
import {createRequire} from 'node:module';
import fs from 'node:fs/promises';
import path from 'node:path';
import os from 'node:os';

const require = createRequire(import.meta.url);
let chromium;
try {
    ({chromium} = require('../web/node_modules/playwright'));
} catch {
    ({chromium} = require(path.join(os.homedir(), '.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules/playwright')));
}
const url = process.env.KR3_TEST_WEB_URL;
if (!url || process.env.KR3_ALLOW_TEST_MUTATIONS !== '1') throw new Error('Run via scripts/kr3-test-browser.py against its isolated test backend');
const qa = path.resolve('docs/kr3/qa');
await fs.mkdir(qa, {recursive: true});
const executable = process.env.KR3_BROWSER_EXECUTABLE || (await fs.access('/Applications/Yandex.app/Contents/MacOS/Yandex').then(() => '/Applications/Yandex.app/Contents/MacOS/Yandex').catch(() => undefined));
const browser = await chromium.launch({executablePath: executable, headless: true});
const context = await browser.newContext({
    viewport: {width: 1440, height: 1000},
    locale: 'ru-RU',
    timezoneId: 'Europe/Moscow'
});
const page = await context.newPage();
page.setDefaultTimeout(12000);
const errors = [];
page.on('pageerror', e => errors.push(e.message));
const results = [];
const dialog = () => page.getByRole('dialog');

async function test(name, fn) {
    try {
        await fn();
        results.push({name, status: 'PASS'});
        console.log('PASS ' + name);
    } catch (e) {
        results.push({name, status: 'FAIL', message: e.message});
        await page.screenshot({path: path.join(qa, 'failure.png'), fullPage: true});
        throw e;
    }
}

async function goto(label, heading = label) {
    await page.getByRole('link', {name: label, exact: true}).click();
    await page.getByRole('heading', {name: heading, exact: true}).waitFor();
    await page.locator('#content .loading-screen').waitFor({state: 'detached'});
}

async function signIn(email, password) {
    await page.getByLabel('Email', {exact: true}).fill(email);
    await page.getByLabel('Пароль', {exact: true}).fill(password);
    await page.getByRole('button', {name: 'Войти', exact: true}).click();
}

async function save() {
    const previous = await dialog().elementHandle();
    await dialog().getByRole('button', {name: 'Сохранить', exact: true}).click();
    await page.waitForFunction(el => !el.isConnected, previous);
}

async function filterCode(code) {
    await page.locator('#filters input[name=q]').fill(code);
    await page.locator('#filters').getByRole('button', {name: 'Применить', exact: true}).click();
    await page.locator('#content .loading-screen').waitFor({state: 'detached'});
    await page.locator('tbody').getByText(code, {exact: true}).waitFor();
}

async function close() {
    await dialog().getByRole('button', {name: 'Закрыть', exact: true}).click();
}

async function makeUser(email, name, role) {
    await goto('Пользователи');
    await page.getByRole('button', {name: '+ Новый пользователь', exact: true}).click();
    await dialog().getByLabel('Имя', {exact: true}).fill(name);
    await dialog().getByLabel('Email', {exact: true}).fill(email);
    await dialog().getByLabel('Роль', {exact: true}).selectOption(role);
    await dialog().getByLabel('Временный пароль', {exact: true}).fill('Temp1!BrowserSession');
    await save();
    await page.getByText(email, {exact: true}).waitFor();
}

async function setInitial() {
    await page.getByRole('heading', {name: 'Замените временный пароль'}).waitFor();
    await page.getByLabel('Новый пароль', {exact: true}).fill('After2!BrowserSession');
    await page.getByLabel('Повторите пароль', {exact: true}).fill('After2!BrowserSession');
    await page.getByRole('button', {name: 'Сохранить пароль', exact: true}).click();
    await page.getByRole('heading', {name: 'Вход в систему'}).waitFor();
}

let adminPassword = 'After2!BrowserSession';
try {
    await test('Login, mandatory password replacement, cookie security and refresh after reload', async () => {
        await page.goto(url);
        await page.getByRole('heading', {name: 'Вход в систему'}).waitFor();
        await page.screenshot({path: path.join(qa, '01-login.png')});
        await signIn('admin@example.org', 'Start1!BrowserSession');
        await setInitial();
        await signIn('admin@example.org', adminPassword);
        await page.getByRole('heading', {name: 'Обзор', exact: true}).waitFor();
        await page.reload();
        await page.getByRole('heading', {name: 'Обзор', exact: true}).waitFor();
        const cookies = await context.cookies();
        assert(cookies.find(c => c.name === 'examcenter_refresh')?.httpOnly);
        assert.equal(await page.evaluate(() => localStorage.length + sessionStorage.length), 0);
        await page.locator('.stats').waitFor();
        await page.screenshot({path: path.join(qa, '02-overview.png'), fullPage: true});
    });
    await test('User creation with viewer and operator roles', async () => {
        await makeUser('operator-ui@example.org', 'Оператор Тест', 'OPERATOR');
        await makeUser('viewer-ui@example.org', 'Наблюдатель Тест', 'VIEWER');
    });
    await test('Candidate, examiner and discipline create and edit', async () => {
        await goto('Кандидаты');
        await page.getByRole('button', {name: '+ Новый кандидат', exact: true}).click();
        await dialog().getByLabel('ФИО', {exact: true}).fill('Кандидат Браузерный');
        await dialog().getByLabel('Email', {exact: true}).fill('candidate-ui@example.org');
        await dialog().getByLabel('Телефон', {exact: true}).fill('+79001234567');
        await save();
        let row = page.getByRole('row').filter({hasText: 'candidate-ui@example.org'});
        await row.getByRole('button', {name: 'Изменить', exact: true}).click();
        await dialog().getByLabel('Телефон', {exact: true}).fill('+79007654321');
        await save();
        await page.getByText('+79007654321', {exact: true}).waitFor();
        await goto('Экзаменаторы');
        await page.getByRole('button', {name: '+ Новый экзаменатор', exact: true}).click();
        await dialog().getByLabel('ФИО', {exact: true}).fill('Экзаменатор Браузерный');
        await dialog().getByLabel('Email', {exact: true}).fill('examiner-ui@example.org');
        await dialog().getByLabel('Предмет', {exact: true}).fill('Информатика');
        await save();
        await goto('Дисциплины');
        await page.getByRole('button', {name: '+ Новая дисциплина', exact: true}).click();
        await dialog().getByLabel('Код', {exact: true}).fill('WEB-EXAM');
        await dialog().getByLabel('Название', {exact: true}).fill('Браузерная информатика');
        await save();
        row = page.getByRole('row').filter({hasText: 'WEB-EXAM'});
        await row.getByRole('button', {name: 'Отключить', exact: true}).click();
        await row.getByRole('button', {name: 'Включить', exact: true}).waitFor();
        await row.getByRole('button', {name: 'Включить', exact: true}).click();
        await row.getByRole('button', {name: 'Отключить', exact: true}).waitFor();
    });
    await test('Application create, update, combined filters and CSV download', async () => {
        await goto('Заявки на экзамены');
        await page.getByRole('button', {name: '+ Новая заявка', exact: true}).click();
        await dialog().getByLabel('Код заявки', {exact: true}).fill('WEB-001');
        await dialog().getByLabel('Кандидат', {exact: true}).selectOption({label: 'Кандидат Браузерный'});
        await dialog().getByLabel('Дисциплина', {exact: true}).selectOption({label: 'Браузерная информатика'});
        await dialog().getByLabel('Готовность, %', {exact: true}).fill('90');
        await dialog().getByLabel('Документы проверены', {exact: true}).selectOption('true');
        await dialog().getByLabel('Теги через запятую', {exact: true}).fill('браузер,важное');
        await save();
        await filterCode('WEB-001');
        await page.getByRole('button', {name: 'Карточка', exact: true}).click();
        await dialog().getByRole('button', {name: 'Изменить', exact: true}).click();
        await dialog().getByLabel('Готовность, %', {exact: true}).fill('60');
        await save();
        await page.locator('#filters select[name=risk]').selectOption('MEDIUM');
        await page.locator('#filters input[name=tag]').fill('важное');
        await page.locator('#filters select[name=preparationOp]').selectOption('GTE');
        await page.locator('#filters input[name=preparationValue]').fill('60');
        await page.locator('#filters').getByRole('button', {name: 'Применить', exact: true}).click();
        await page.getByText('Найдено 1 заявок', {exact: true}).waitFor();
        const download = page.waitForEvent('download');
        await page.getByRole('button', {name: 'Экспорт CSV', exact: true}).click();
        const file = await download;
        const content = await fs.readFile(await file.path(), 'utf8');
        assert(content.includes('WEB-001'));
        assert(!content.includes('DEMO-001'));
        await page.screenshot({path: path.join(qa, '03-applications.png'), fullPage: true});
    });
    await test('Pinned notes create, escaped HTML, edit and delete', async () => {
        await page.getByRole('button', {name: 'Карточка', exact: true}).click();
        await dialog().getByRole('button', {name: 'Заметки', exact: true}).click();
        await dialog().getByRole('button', {name: '+ Добавить заметку', exact: true}).click();
        await dialog().getByLabel('Текст заметки', {exact: true}).fill('<script>window.bad=1</script> Проверить документы');
        await dialog().getByLabel('Закрепить заметку', {exact: true}).selectOption('true');
        await save();
        await dialog().getByText('<script>window.bad=1</script> Проверить документы', {exact: true}).waitFor();
        assert.equal(await page.evaluate(() => window.bad), undefined);
        await dialog().getByRole('button', {name: 'Изменить заметку', exact: true}).click();
        await dialog().getByLabel('Текст заметки', {exact: true}).fill('Документы проверены');
        await save();
        await dialog().getByText('Документы проверены', {exact: true}).waitFor();
        await page.screenshot({path: path.join(qa, '04-notes.png')});
        await dialog().getByRole('button', {name: 'Удалить заметку', exact: true}).click();
        await dialog().getByRole('button', {name: 'Удалить', exact: true}).click();
        await dialog().getByText('Заметок пока нет', {exact: true}).waitFor();
        await close();
    });
    await test('Bulk tagging, archive, restore and permanent deletion', async () => {
        await page.getByRole('checkbox', {name: 'Выбрать WEB-001', exact: true}).check();
        await page.getByRole('button', {name: 'Массовое действие', exact: true}).click();
        await dialog().getByLabel('Действие', {exact: true}).selectOption('ADD_TAG');
        await dialog().getByLabel('Тег (для операций с тегами)', {exact: true}).fill('пакет');
        await dialog().getByRole('button', {name: 'Выполнить', exact: true}).click();
        await dialog().getByText('Успешно: 1. Ошибок: 0.', {exact: true}).waitFor();
        await close();
        await page.getByRole('button', {name: 'В архив', exact: true}).click();
        await dialog().getByRole('button', {name: 'В архив', exact: true}).click();
        await dialog().waitFor({state: 'detached'});
        await page.locator('#filters select[name=archive]').selectOption('ARCHIVED');
        await page.locator('#filters').getByRole('button', {name: 'Применить', exact: true}).click();
        await page.getByRole('button', {name: 'Восстановить', exact: true}).click();
        await dialog().getByRole('button', {name: 'Восстановить', exact: true}).click();
        await dialog().waitFor({state: 'detached'});
        await page.locator('#filters select[name=archive]').selectOption('ACTIVE');
        await page.locator('#filters').getByRole('button', {name: 'Применить', exact: true}).click();
        await page.getByRole('button', {name: 'В архив', exact: true}).click();
        await dialog().getByRole('button', {name: 'В архив', exact: true}).click();
        await dialog().waitFor({state: 'detached'});
        await page.locator('#filters select[name=archive]').selectOption('ARCHIVED');
        await page.locator('#filters').getByRole('button', {name: 'Применить', exact: true}).click();
        await page.getByRole('button', {name: 'Карточка', exact: true}).click();
        await dialog().getByRole('button', {name: 'Удалить окончательно', exact: true}).click();
        await dialog().getByLabel('Код заявки', {exact: true}).fill('WEB-001');
        await dialog().getByRole('button', {name: 'Удалить окончательно', exact: true}).click();
        await dialog().waitFor({state: 'detached'});
        await page.getByText('Записей пока нет', {exact: true}).waitFor();
    });
    await test('CSV preview, invalid rows, import, UPSERT and sample download', async () => {
        await goto('Импорт и экспорт');
        let source = 'externalId,applicantEmail,disciplineCode,scheduledAt,status,score,preparationPercent,documentsVerified,tags\r\nWEB-CSV,candidate-ui@example.org,WEB-EXAM,2031-01-20T10:00,NEW,,75,true,импорт\r\nBAD,unknown@example.org,WEB-EXAM,broken,NEW,,200,false,x\r\n';
        await page.getByLabel('CSV-файл (UTF-8, до 2 МБ)', {exact: true}).setInputFiles({
            name: 'test.csv',
            mimeType: 'text/csv',
            buffer: Buffer.from(source)
        });
        await page.getByRole('button', {name: 'Проверить файл', exact: true}).click();
        await page.getByText('Корректных строк: 1. Ошибочных: 1.', {exact: false}).waitFor();
        await page.getByRole('button', {name: 'Применить корректные строки', exact: true}).click();
        await page.getByText('Импорт завершен. Создано: 1. Обновлено: 0. Ошибок: 0.', {exact: true}).waitFor();
        source = source.split('\r\n').slice(0, 2).join('\r\n').replace('75,true', '95,true') + '\r\n';
        await page.getByLabel('Режим импорта', {exact: true}).selectOption('UPSERT');
        await page.getByLabel('CSV-файл (UTF-8, до 2 МБ)', {exact: true}).setInputFiles({
            name: 'update.csv',
            mimeType: 'text/csv',
            buffer: Buffer.from(source)
        });
        await page.getByRole('button', {name: 'Проверить файл', exact: true}).click();
        await page.getByRole('button', {name: 'Применить корректные строки', exact: true}).click();
        await page.getByText('Импорт завершен. Создано: 0. Обновлено: 1. Ошибок: 0.', {exact: true}).waitFor();
        const dl = page.waitForEvent('download');
        await page.getByRole('button', {name: 'Скачать образец CSV', exact: true}).click();
        assert((await dl).suggestedFilename().endsWith('.csv'));
        await page.screenshot({path: path.join(qa, '05-csv.png'), fullPage: true});
    });
    await test('Pagination, sorting, network failure and recovery', async () => {
        // Populate only the isolated database to force a second page.
        const data = await page.evaluate(async () => {
            const {api} = await import('/api.js');
            const ps = await api('/api/applicants?size=100');
            const ds = await api('/api/disciplines');
            return {
                p: ps.content.find(p => p.email === 'candidate-ui@example.org').id,
                d: ds.find(d => d.code === 'WEB-EXAM').id
            };
        });
        await page.evaluate(async data => {
            const {api} = await import('/api.js');
            for (let i = 0; i < 11; i++) await api('/api/applications', {
                method: 'POST',
                body: {
                    externalId: 'PAGE-' + i,
                    applicantId: data.p,
                    disciplineId: data.d,
                    scheduledAt: `2032-01-${String(i + 1).padStart(2, '0')}T12:00`,
                    status: 'NEW',
                    score: null,
                    preparationPercent: 80,
                    documentsVerified: true,
                    tags: [],
                    version: null
                }
            });
        }, data);
        await goto('Заявки на экзамены');
        await page.getByRole('button', {name: 'Сбросить', exact: true}).click();
        await page.getByRole('button', {name: 'Далее', exact: true}).click();
        await page.getByText(/Страница 2 из/).waitFor();
        await page.getByRole('button', {name: 'Назад', exact: true}).click();
        await page.locator('#filters select[name=sort]').selectOption('applicantName,asc');
        await page.locator('#filters').getByRole('button', {name: 'Применить', exact: true}).click();
        await page.locator('tbody tr').first().waitFor();
        await page.route('**/api/applications?**', r => r.abort());
        await page.locator('#filters').getByRole('button', {name: 'Применить', exact: true}).click();
        await page.getByRole('button', {name: 'Повторить загрузку', exact: true}).waitFor();
        await page.unroute('**/api/applications?**');
        await page.getByRole('button', {name: 'Повторить загрузку', exact: true}).click();
        await page.locator('tbody tr').first().waitFor();
    });
    await test('Audit search, analytics, Swagger and responsive layout', async () => {
        await goto('Журнал аудита');
        await page.getByLabel('Поиск по журналу', {exact: true}).fill('APPLICATION_CREATED');
        await page.getByRole('button', {name: 'Найти', exact: true}).click();
        await page.locator('tbody tr').first().waitFor();
        assert((await page.locator('tbody').innerText()).includes('APPLICATION_CREATED'));
        await page.screenshot({path: path.join(qa, '06-audit.png'), fullPage: true});
        await goto('Мой профиль');
        const popupPromise = context.waitForEvent('page');
        await page.getByRole('link', {name: 'Открыть Swagger UI ↗', exact: true}).click();
        const popup = await popupPromise;
        await popup.waitForLoadState();
        await popup.getByText('Экзаменационный центр REST API', {exact: false}).first().waitFor();
        await popup.close();
        await goto('Обзор');
        await page.setViewportSize({width: 390, height: 844});
        await page.locator('.stats').waitFor();
        assert(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
        await page.screenshot({path: path.join(qa, '07-mobile.png'), fullPage: true});
        await page.setViewportSize({width: 1440, height: 1000});
    });
    await test('Viewer restrictions and operator permissions in real browser', async () => {
        await page.getByRole('button', {name: 'Выйти', exact: true}).click();
        await signIn('viewer-ui@example.org', 'Temp1!BrowserSession');
        await setInitial();
        await signIn('viewer-ui@example.org', 'After2!BrowserSession');
        await page.getByRole('heading', {name: 'Обзор', exact: true}).waitFor();
        assert.equal(await page.getByRole('link', {name: 'Пользователи', exact: true}).count(), 0);
        await goto('Заявки на экзамены');
        assert.equal(await page.getByRole('button', {name: '+ Новая заявка', exact: true}).count(), 0);
        assert.equal(await page.getByRole('button', {name: 'В архив', exact: true}).count(), 0);
        await page.getByRole('button', {name: 'Выйти', exact: true}).click();
        await signIn('operator-ui@example.org', 'Temp1!BrowserSession');
        await setInitial();
        await signIn('operator-ui@example.org', 'After2!BrowserSession');
        await page.getByRole('heading', {name: 'Обзор', exact: true}).waitFor();
        await goto('Заявки на экзамены');
        assert.equal(await page.getByRole('button', {name: '+ Новая заявка', exact: true}).count(), 1);
        await goto('Дисциплины');
        assert.equal(await page.getByRole('button', {name: '+ Новая дисциплина', exact: true}).count(), 0);
    });
    await test('User reset and disable; profile password change', async () => {
        await page.getByRole('button', {name: 'Выйти', exact: true}).click();
        await signIn('admin@example.org', adminPassword);
        await page.getByRole('heading', {name: 'Обзор', exact: true}).waitFor();
        await goto('Пользователи');
        let row = page.getByRole('row').filter({hasText: 'viewer-ui@example.org'});
        await row.getByRole('button', {name: 'Сбросить пароль', exact: true}).click();
        await dialog().getByLabel('Новый временный пароль', {exact: true}).fill('Reset3!BrowserSession');
        await save();
        row = page.getByRole('row').filter({hasText: 'viewer-ui@example.org'});
        await row.getByRole('button', {name: 'Изменить', exact: true}).click();
        await dialog().getByLabel('Учетная запись', {exact: true}).selectOption('false');
        await save();
        await goto('Мой профиль');
        await page.getByLabel('Текущий пароль', {exact: true}).fill(adminPassword);
        await page.getByLabel('Новый пароль', {exact: true}).fill('Newer4!BrowserSession');
        await page.getByLabel('Повторите новый пароль', {exact: true}).fill('Newer4!BrowserSession');
        await page.getByRole('button', {name: 'Изменить пароль', exact: true}).click();
        await page.getByRole('heading', {name: 'Вход в систему'}).waitFor();
        adminPassword = 'Newer4!BrowserSession';
        await signIn('admin@example.org', adminPassword);
        await page.getByRole('heading', {name: 'Обзор', exact: true}).waitFor();
    });
    assert.deepEqual(errors, [], 'Unhandled browser JavaScript errors');
} catch (e) {
    console.error(e.message);
    process.exitCode = 1;
} finally {
    await fs.writeFile(path.join(qa, 'browser-results.json'), JSON.stringify({
        date: new Date().toLocaleDateString('en-CA', {timeZone: 'Europe/Moscow'}),
        browser: 'Chromium (Yandex)',
        results,
        unhandledJavaScriptErrors: errors
    }, null, 2));
    await browser.close();
}
