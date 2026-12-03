# observability-lab

Учебный стенд: Spring Boot → Actuator + Micrometer → Prometheus → Grafana.

Приложение — сервис заказов (`orders-service`), намеренно «нашпигованный» метриками
и искусственными проблемами, чтобы на графиках было что смотреть.

## Стек

| Компонент | Версия | Порт |
|---|---|---|
| Spring Boot (Java 23) | 3.5.16 | **8080** |
| Micrometer | 1.15.12 | — |
| Prometheus | v3.16.0 (Docker) | **9090** |
| Grafana | 13.3.2 (Docker) | **3000** (admin / admin) |
| H2 + HikariCP | in-memory | /h2-console |

## Запуск

```bash
# 1. приложение (из корня проекта)
export JAVA_HOME='C:\JAVA\jdk23'
cmd.exe /c "C:\JAVA\apache-mavan\bin\mvn.cmd -B -DskipTests clean package"
/c/JAVA/jdk23/bin/java -jar target/observability-lab-0.0.1-SNAPSHOT.jar

# 2. Prometheus + Grafana
docker compose up -d          # первый раз качает ~600 МБ образов
docker compose logs -f prometheus
docker compose down           # остановить (данные в volume остаются)
docker compose down -v        # остановить и удалить данные
```

Проверка, что всё связано:

- http://localhost:8080/actuator/health — `{"status":"UP"}`
- http://localhost:8080/actuator/prometheus — сырая экспозиция (текст)
- http://localhost:9090/targets — оба таргета должны быть `UP`
- http://localhost:3000 — дашборд `Lab / Orders Service — Overview`

## Эндпоинты приложения

| Метод | Путь | Что делает | Зачем в лаборатории |
|---|---|---|---|
| POST | `/api/orders` | создать заказ | counter `orders_placed_total`, сумма в `orders_amount_rub` |
| GET | `/api/orders/{id}` | получить заказ | 404 при отсутствии → метка `status="404"` |
| GET | `/api/orders?page=&size=` | список | обычный «здоровый» трафик |
| POST | `/api/orders/{id}/process` | асинхронная обработка | gauge `orders_pending`, `executor_*`, `orders_processing_seconds` |
| GET | `/api/slow?ms=800` | искусственная задержка | сдвигает p95/p99, не меняя error rate |
| GET | `/api/flaky` | ~30% ответов 500 | панель error rate и алерты |
| GET | `/api/timed` | демо `@Timed` | работает только с `spring-boot-starter-aop` |

Валидация: `item` не пустой, `quantity` 1..1000, `amount` > 0.01 → иначе 400.

Кириллица в теле запроса: git-bash отдаёт cp866/cp1251, поэтому `curl -d '{"item":"монитор"}'`
сломается — в логе приложения это видно как
`HttpMessageNotReadableException: JSON parse error: Invalid UTF-8 middle byte 0xeb`
(0xeb — это `л` в cp1251). Кладите тело в UTF-8 файл и используйте `--data-binary @file`.

## Карта метрик

| Метрика | Тип | Откуда |
|---|---|---|
| `orders_placed_total` | Counter | ручная, `OrderMetrics` |
| `orders_failed_total` | Counter | ручная |
| `orders_pending` | Gauge | ручная, `AtomicInteger` в JVM |
| `orders_processing_seconds_*` | Timer | ручная, 4 SLO-бакета |
| `orders_amount_rub_*` | DistributionSummary | ручная, 5 SLO-бакетов + `baseUnit("rub")` |
| `http_server_requests_seconds_*` | Timer | авто (Spring MVC) |
| `executor_*{name="orderExecutor"}` | Gauge/Counter | авто (Boot инструментирует бин пула) |
| `hikaricp_connections_*` | Gauge | авто (пул H2) |
| `jvm_*`, `process_*`, `system_*` | разные | авто (JVM) |
| `up`, `scrape_duration_seconds` | Gauge | сам Prometheus |

## Пять грабель, на которые мы уже наступили (проверено, не из книжки)

1. **Имя метрики не должно заканчиваться на `created`.** Метрика `orders.created`
   попала в экспозицию как `orders_total`: Prometheus резервирует суффиксы
   `_created/_total/_bucket/_info` (константа `RESERVED_METRIC_NAME_SUFFIXES`
   в `io.prometheus.metrics.model.snapshots.PrometheusNaming`). Переименовали в
   `orders.placed` → `orders_placed_total`.
2. **Не бинди метрики пула вручную.** Ручной `ExecutorServiceMetrics.monitor(...)`
   на `ThreadPoolTaskExecutor` дал второй набор `executor_*{name="order.executor"}`
   со значениями `NaN`. Boot уже инструментирует бин сам.
3. **`percentiles-histogram: true` + `slo` = взрыв кардинальности.**
   Первый прогон: 75 бакетов на метрику и **1718 серий** на игрушечный сервис.
   Только `slo` → 7 бакетов и **≈140–215 серий** (в 8 раз меньше).
4. **Клиентские перцентили не работают / утекают.** На этом стеке у метра с
   SLO-бакетами `publishPercentiles` не публикуется, зато `quantile`-серии
   появляются у постороннего `http_server_requests_active_seconds{uri="UNKNOWN"}`.
   Правильный путь — `histogram_quantile()` по `*_bucket`.
5. **`baseUnit("rub")` меняет имя метрики.** `orders.amount` → `orders_amount_rub_*`.
   Ищи в экспозиции единицу измерения в имени, а не только базу.
6. **Gauge «протёк» при отказе пула.** Нагрузка (200 одновременных `/process`)
   переполнила очередь: `executor_queued_tasks` = 50, часть задач отклонена с
   `RejectedExecutionException`. `orders_pending` инкрементился **до** `submit()`,
   а декремент стоял только в обработчике задачи — отклонённые задачи никогда не
   выполнялись, и gauge навсегда остался завышенным (56 при пустой очереди).
   Лечение: `try/catch` вокруг `submit()` с декрементом при отказе. Проверено:
   после разгребания `orders_pending` = 0 на трёх прогонах подряд.
   Правило: **инкремент и декремент gauge — всегда парой, включая пути с ошибкой.**
7. **500 — неправильный код для перегрузки.** Отказ переполненного пула теперь
   `503 Service Unavailable` + `Retry-After: 1`: на дашбордах временная перегрузка
   не смешивается с настоящими багами (`status="503"` против `status="500"`).
8. **Метрики — сэмплы, а не события.** При `scrape_interval: 5s` пик очереди 50
   наблюдался как 46: мгновение между скрейпами Prometheus не видит. Для честного
   пика нужен либо меньший интервал, либо max, посчитанный внутри приложения.

## Структура

```
├── docker-compose.yml                 Prometheus + Grafana
├── ops/
│   ├── prometheus/prometheus.yml      scrape-конфиг, 5s интервал
│   └── grafana/
│       ├── provisioning/              datasource + провайдер дашбордов
│       └── dashboards/orders-overview.json   дашборд как код
├── requests/order-ru.json             UTF-8 тело запроса
└── src/main/java/dev/alexey/observabilitylab/
    ├── order/    сущность, репозиторий, сервис, контроллер, асинхронная обработка
    ├── metrics/  OrderMetrics — ручные метрики
    ├── config/   ExecutorConfig — пул под нагрузку
    └── web/      DemoController (/slow, /flaky, /timed) и обработчик ошибок
```

## Ограничения стенда

- Grafana открыта с `admin/admin` и без TLS — только для localhost.
- Prometheus без аутентификации, retention 15 дней, данные в docker volume.
- H2 in-memory: перезапуск приложения обнуляет данные (и счётчики в JVM).
