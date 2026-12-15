# Демонстрация КР2, КР3 и КР4

Проверено 15 декабря 2026 года на этом Mac, коммит исходников `d54a6d9` с исправлениями запуска Android и даты браузерного отчёта. Готовность относится к локальной учебной демонстрации.

## Результаты проверки

| Часть | Свежая проверка | Результат |
| --- | --- | --- |
| КР2 | `bash scripts/test.sh`, `bash scripts/test-ui.sh` | 44 модульных + 13 интеграционных + 2 JavaFX-сценария, без ошибок |
| КР3 | `python3 scripts/kr3-test-api.py` и модульные тесты из общего Maven-прогона | 16 модульных + 16 интеграционных, без ошибок |
| Web | `python3 scripts/kr3-test-browser.py` | 11 сквозных сценариев, без ошибок JavaScript |
| КР4 | `./gradlew clean testDebugUnitTest lintDebug assembleDebug` в `android-client` | 11 модульных тестов; APK собран; Lint: 0 ошибок, 2 предупреждения |
| Android/API | `bash check-api.sh` в `android-client` | Контрактный тест Retrofit с настоящими временными PostgreSQL и Spring Boot прошёл |
| Эмулятор | `ExamCenter_API_35`, установлен свежий debug APK | Процесс работает, сессия восстановилась; открыты главное меню, аналитика и список заявок с сервера |
| Рабочие серверы | `/actuator/health` на 8080 и 8081 | UP |

Интеграционные изменения выполнялись на выделенных тестовых БД. Полный ручной обход каждого Android-экрана в эту проверку не входит: подтверждены сборка, запуск и восстановление сессии, открытие аналитики и списка заявок, логика и контракт API.

Найдено и исправлено: старый инкрементальный APK содержал пропуски в последовательности DEX и падал с ClassNotFoundException при открытии LoginActivity. Чистая сборка восстановила classes2–classes6.dex. `Запустить КР4.command` теперь делает clean assembleDebug и проверяет, что процесс остаётся запущенным. Браузерный отчёт теперь записывает фактическую дату прогона по Москве.

## Подготовка перед показом

1. Откройте Docker Desktop. Проект находится в `~/Desktop/уник/пкс`, прежний путь из чата `~/Documents/ChatGPT/пкс` больше не существует.
2. Для КР2 запустите `Демонстрация КР2.command`: это отдельная демонстрационная база и сервер 8082. `Запустить КР2.command` использует обычную КР2 на 8081.
3. Для КР3 запустите `Запустить КР3.command`, откройте http://localhost:8080/. Используйте действующий пароль, а не первоначальный пароль из `.env`, если его уже меняли.
4. Для КР4 запустите `Запустить КР4.command`. В Android Studio открывайте именно `android-client`, корневой проект Maven открывайте в IntelliJ IDEA. КР4 использует сервер и пользователей КР3.
5. Проверьте вход заранее. Не открывайте `.env`, локальные конфиги БД и токены при показе экрана. Для объяснения настроек используйте `.env.example`.
6. Создавайте собственные записи с префиксом `DEMO-` и будущей датой экзамена. Для завершения экзамена используйте согласованную запись с уже прошедшим временем: будущую завершить нельзя по бизнес-правилам.

## Порядок показа приложения — 10–15 минут

1. КР2: кандидаты и экзаменаторы → создание заявки → проверка неправильного email/балла → сочетание фильтров и сортировки → Excel → статистика. На отдельной demo-базе можно безопасно показать изменение записей.
2. КР3: вход → аналитика → новая заявка → заметка → фильтры → CSV-предпросмотр → архив и восстановление. Затем пользователи/аудит от администратора и ограничения наблюдателя.
3. КР4: восстановление входа → аналитика → список и фильтры → карточка → создание/редактирование заявки → заметки. Созданную запись покажите в вебе: КР3 и КР4 используют один сервер.
4. В конце покажите тесты и health, затем перейдите к коду. Не запускайте тесты с пересозданием тестовой БД во время основной демонстрации.

## Показ кода — какие файлы открыть

### КР2: JavaFX → REST → JDBC → PostgreSQL

- `desktop/src/main/resources/ru/mirea/examcenter/fx/application-form.fxml` — разметка формы.
- `desktop/src/main/java/ru/mirea/examcenter/fx/controller/ApplicationFormController.java` — работа формы и проверка ввода.
- `desktop/src/main/java/ru/mirea/examcenter/client/ApplicationClient.java` и `ApiClient.java` — HTTP-запрос.
- `backend/src/main/java/ru/mirea/examcenter/server/ApiController.java` → `ExamCenterFacade.java` — серверный вход.
- `backend/src/main/java/ru/mirea/examcenter/service/ExamApplicationService.java` → `repository/ExamApplicationRepository.java` — бизнес-правила и SQL.
- `common/src/main/java/ru/mirea/examcenter/service/Rules.java`, `StatisticsService.java`, `export/XlsxExporter.java` — валидация, статистика и Excel.
- `backend/src/test/java/ru/mirea/examcenter/FxScenarioIT.java` — проверка настоящего интерфейса.

КР2 здесь работает через REST: JDBC находится на сервере. Это зафиксированное отступление от исходного требования о прямом JDBC из JavaFX; при защите нужно объяснить его преподавателю. КР2 не содержит авторизации и ролей КР3.

### КР3: браузер → Controller → Service → Repository/JPA

Базовый пакет: `web-backend/src/main/java/ru/mirea/examcenter/kr3/`.

- `web/index.html`, `web/app.js`, `web/api.js` — разметка, события и обращения к серверу.
- `controller/ApplicationController.java` — HTTP-маршруты, DTO и права `@PreAuthorize`.
- `service/ApplicationService.java`, `service/ExamRules.java` — транзакции и правила изменения заявки.
- `domain/ExamApplication.java`, `repository/ExamApplicationRepository.java` — JPA-сущность, связи и версия записи.
- `filter/ApplicationSpecifications.java`, `web/PageableFactory.java` — поиск, фильтры, страницы и разрешённая сортировка.
- `config/SecurityConfig.java`, `service/AuthService.java`, `security/JwtService.java` — вход, роли, access/refresh и ротация.
- `service/CsvApplicationService.java` — отдельные этапы проверки и применения CSV.
- `web-backend/src/main/resources/db/migration/` — история схемы Flyway.
- `web-backend/src/test/java/ru/mirea/examcenter/kr3/FullApiIT.java` — интеграционные примеры запросов и отказов.

Объясните разницу DTO и сущности, серверной и клиентской проверки, HTTP 400/401/403/404/409, `@Transactional`, optimistic locking, архивирования и окончательного удаления. Веб написан на обычном JavaScript, без React.

### КР4: Activity → Retrofit → тот же сервер КР3

Базовый пакет: `android-client/app/src/main/java/ru/mirea/examcenter/android/`.

- `ui/LoginActivity.java`, `ui/ApplicationsActivity.java`, `ui/EditActivity.java` — экраны и жизненный цикл.
- `ui/Screen.java` — общая работа экранов, фоновых запросов и ошибок.
- `net/ExamCenterApi.java`, `model/ExamDtos.java` — Retrofit-маршруты и JSON-контракт.
- `net/Client.java` — JWT, восстановление сессии, обновление токенов и повтор запроса.
- `security/EncryptedTokenStore.java` — AES/GCM и Android Keystore; access-токен в памяти.
- `util/Rules.java` — клиентские проверки; окончательное решение принимает сервер.
- `android-client/app/src/test/` — модульные тесты; `src/contractTest/` — проверка совместимости с backend.

Android не подключается напрямую к PostgreSQL. Адрес `10.0.2.2` означает Mac со стороны Android Emulator. Для демонстрации используется debug APK; release требует собственного HTTPS-сервера и подписи.

## Что ещё учитывать

- Android Lint сообщает только о доступной новой версии зависимости и вложенных весах разметки. Это не ошибки сборки. Gradle предупреждает о будущей несовместимости с Gradle 9; текущий wrapper 8.13 работает.
- Старые отчёты в `docs/testing.md` и `docs/kr3/testing.md` описывают прошлые прогоны; текущие результаты приведены здесь.
- Windows, внешний HTTPS-сервер, release Android и нагрузочное тестирование в этот прогон не входят.
