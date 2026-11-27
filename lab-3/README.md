# Лабораторная работа №3: web и тесты

## Вариант 17

Сущность из ЛР2 — `Game`: `id (int)`, `title (String)`, `score (double)`.

[Задание](https://gitlab.com/VladKarandashov/java-backend-course-demo/-/blob/main/assignments/3-web-tests/README.md).

## Реализация

```text
HTTP → GameController → GameService → GameRepository → PostgreSQL
                           ↓               ↓
                    DefaultGameService  JdbcGameRepository
```

- В отдельный модуль скопированы сущность, JDBC-репозиторий, исключение репозитория и SQL-миграция из ЛР2. Зависимости на модуль `lab-2` нет.
- `DefaultGameService` реализует все шесть методов `GameService`. Репозиторий передаётся через конструктор и хранится в `private final` поле.
- `findById`, `findByField` и `update` бросают собственное runtime-исключение `GameNotFoundException`, если записи нет. Перед обновлением сервис ищет игру по ID; если запись удалена между проверкой и UPDATE, результат `false` также превращается в исключение.
- `deleteById` идемпотентен: повторное удаление отсутствующей игры успешно.
- Spring Boot 4.1.2 поднимает REST API и связывает компоненты. Используется `spring-boot-starter-webmvc` — специализированный MVC-стартер Spring Boot 4.
- `RepositoryConfig` создаёт JDBC-репозиторий. Настройку и закрытие HikariCP, запуск миграций Flyway выполняет Spring Boot.
- `GameRequestDto` отделяет входной JSON от сущности: ID при создании выдаёт БД, при обновлении он берётся из URL.
- `ApiExceptionHandler` возвращает HTTP-ошибки в формате `application/problem+json`. Подробности ошибок БД пишутся в серверный лог, но не выдаются клиенту.

Название обязательно, не может состоять только из пробелов и должно содержать не более 255 Java-символов. Оценка обязательна и должна быть конечным числом; `0` допустим. Диапазон `0–10` заданием не установлен, поэтому отрицательные оценки и оценки больше 10 тоже разрешены. ID должен быть положительным.

Поиск по названию точный, с учётом регистра и пробелов. Если названия повторяются, возвращается игра с наименьшим ID. Список всех игр отсортирован по ID.

## Сборка и запуск

Нужны полный JDK 21, Maven и Docker с Compose либо Podman с Compose-провайдером.
Все команды ниже выполняются из каталога `lab-3`, если не указано иное.

### Docker

```bash
docker compose up -d
mvn clean package
java -jar target/lab-3-1.0.0.jar
```

Перед запуском приложения дождитесь состояния `healthy` у PostgreSQL в `docker compose ps`.

По умолчанию API слушает `http://127.0.0.1:8080`, PostgreSQL — `127.0.0.1:15433`. Отдельный порт и отдельный Compose-том позволяют запускать ЛР2 и ЛР3 без смешивания данных.

### Podman на Linux

Для Testcontainers нужен Docker-совместимый сокет. Настройки действуют в текущем терминале:

```bash
systemctl --user start podman.socket
export DOCKER_HOST="unix://${XDG_RUNTIME_DIR}/podman/podman.sock"
export TESTCONTAINERS_RYUK_DISABLED=true

podman compose up -d
mvn clean package
java -jar target/lab-3-1.0.0.jar
```

Перед `java -jar` дождитесь состояния `healthy` у `lab-3-postgres` в `podman ps`.
Запускайте Compose именно из каталога `lab-3`: это также обходит проблему относительных путей `-f` в `podman-compose 1.3.0`.

Если после ЛР2 в терминале остались переменные `DB_URL`, `DB_PORT`, `DB_NAME` или `DB_SCHEMA`, уберите ненужные переопределения перед запуском, чтобы случайно не подключиться к её БД:

```bash
unset DB_URL DB_PORT DB_NAME DB_SCHEMA
```

Остановка БД с сохранением данных:

```bash
docker compose down
# либо:
podman compose down
```

Добавление `-v` удалит том и все данные БД ЛР3. Приложение останавливается через `Ctrl+C`.

### Из корня репозитория

```bash
mvn -pl lab-3 -am clean package
java -jar lab-3/target/lab-3-1.0.0.jar
```

PostgreSQL должен быть предварительно запущен командами из разделов выше.

## REST API

| Метод | URL | Результат |
|---|---|---|
| `POST` | `/api/games` | `201 Created`, JSON `{"id":1}` и заголовок `Location` |
| `GET` | `/api/games` | `200 OK`, массив игр, в том числе пустой `[]` |
| `GET` | `/api/games/{id}` | `200 OK`, игра; `404`, если её нет |
| `GET` | `/api/games/search?title=...` | `200 OK`, игра; `404`, если название не найдено |
| `PUT` | `/api/games/{id}` | `204 No Content`; `404`, если игры нет |
| `DELETE` | `/api/games/{id}` | `204 No Content`, в том числе при повторном удалении |

Тело POST и PUT:

```json
{"title":"Disco Elysium","score":9.6}
```

Ошибки входных данных дают `400 Bad Request`, ошибки репозитория — `500 Internal Server Error`. Неподдерживаемый HTTP-метод возвращает `405`, неверный тип содержимого — `415`.

### Пример проверки через curl

```bash
curl -i -X POST http://localhost:8080/api/games \
  -H 'Content-Type: application/json' \
  -d '{"title":"Disco Elysium","score":9.6}'

curl -i http://localhost:8080/api/games
curl -i http://localhost:8080/api/games/1
curl -i -G http://localhost:8080/api/games/search \
  --data-urlencode 'title=Disco Elysium'

curl -i -X PUT http://localhost:8080/api/games/1 \
  -H 'Content-Type: application/json' \
  -d '{"title":"Disco Elysium: The Final Cut","score":9.8}'

curl -i -X DELETE http://localhost:8080/api/games/1
curl -i -X DELETE http://localhost:8080/api/games/1
curl -i http://localhost:8080/api/games/1
```

Вместо `1` подставьте ID, возвращённый POST. Последний GET после удаления вернёт `404`.

## Тесты

Все тесты:

```bash
mvn test
```

- `DefaultGameServiceTest`: unit-тесты каждого метода сервиса с JUnit Assertions и Mockito. Проверяются успешные операции, отсутствие записи, некорректные аргументы, крайние значения, ошибки репозитория и удаление записи между проверкой и обновлением. Ни Spring, ни БД не запускаются.
- `GameControllerTest`: `@SpringBootTest` + MockMvc с настоящими контроллером и сервисом, но замоканным репозиторием. Проверяются JSON, статусы, `Location`, валидация и обработка ошибок. DataSource и Flyway отключены, PostgreSQL не нужен.
- `GameControllerIntegrationTest`: Testcontainers поднимает PostgreSQL 18, Spring Boot запускает настоящий HTTP-сервер на случайном порту, запросы выполняет Java HttpClient. Проверяется весь путь от HTTP до БД: CRUD, отсутствие записей, порядок и точный поиск, SQL-подобные и Unicode-названия, отклонение неверных данных, повторное применение миграций. Перед каждым тестом таблица очищается в изолированной тестовой БД.

Только unit- и MVC-тесты, без Docker/Podman:

```bash
mvn -Dtest=DefaultGameServiceTest,GameControllerTest test
```

Только интеграционные тесты:

```bash
mvn -Dtest=GameControllerIntegrationTest test
```

Контейнер из Compose для тестов не требуется: Testcontainers создаёт отдельную БД со случайным портом. Если Docker-совместимое окружение недоступно, интеграционные тесты **пропускаются**. Проверяйте `Tests run` и `Skipped`: `BUILD SUCCESS` сам по себе не подтверждает проверку PostgreSQL. При аварийном завершении тестов с отключённым Ryuk оставшиеся тестовые контейнеры может понадобиться удалить вручную.

## Конфигурация

Настройки находятся в `src/main/resources/application.properties`.

| Переменная | По умолчанию | Назначение |
|---|---|---|
| `SERVER_ADDRESS` | `127.0.0.1` | Адрес HTTP-сервера |
| `SERVER_PORT` | `8080` | Порт HTTP-сервера |
| `DB_PORT` | `15433` | Порт PostgreSQL на хосте: для Compose и стандартного JDBC URL |
| `DB_NAME` | `game_database` | Имя БД: для Compose и стандартного JDBC URL |
| `DB_URL` | `jdbc:postgresql://localhost:15433/game_database` | Полная замена JDBC URL, имеет приоритет над `DB_PORT` и `DB_NAME` |
| `DB_USERNAME` | `game_app` | Пользователь БД |
| `DB_PASSWORD` | `game_password` | Пароль локальной учебной БД |
| `DB_SCHEMA` | `game_catalog` | Схема JDBC и Flyway |
| `DB_POOL_MAX_SIZE` | `10` | Максимальный размер пула |
| `DB_POOL_MIN_IDLE` | `2` | Минимум свободных соединений |
| `DB_CONNECTION_TIMEOUT_MS` | `10000` | Таймаут получения соединения, мс |

Данные доступа в конфигурации предназначены только для локальной демонстрации. HTTP и порт БД по умолчанию доступны только на loopback-интерфейсе; аутентификация в этой лабораторной не реализуется.

При повторном запуске Flyway проверяет контрольные суммы и применяет только новые миграции: уже сохранённые игры не удаляются. Изменение `POSTGRES_*` через Compose не меняет пользователя и пароль в ранее созданном томе PostgreSQL.
