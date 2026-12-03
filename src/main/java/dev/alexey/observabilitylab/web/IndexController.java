package dev.alexey.observabilitylab.web;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Индексная страница стенда: без неё корень "/" отдаёт Whitelabel Error Page (404),
 * потому что у приложения есть только /api/** и /actuator/**.
 *
 * <p>Полезно и pedagogически: этот эндпоинт появляется в метриках как
 * {@code http_server_requests_seconds_count{uri="/"}}, в отличие от несуществующих
 * путей, которые схлопываются в {@code uri="/**"}.
 */
@RestController
public class IndexController {

    @GetMapping(value = "/", produces = MediaType.TEXT_HTML_VALUE)
    public String index() {
        return """
                <!doctype html>
                <html lang="ru">
                <head>
                  <meta charset="utf-8">
                  <title>observability-lab</title>
                  <style>
                    body { font: 15px/1.5 system-ui, sans-serif; margin: 2rem auto; max-width: 46rem;
                           color: #1f2328; background: #fff; }
                    h1 { font-size: 1.3rem; margin-bottom: .25rem; }
                    p.sub { color: #656d76; margin-top: 0; }
                    h2 { font-size: .95rem; text-transform: uppercase; letter-spacing: .04em;
                         color: #656d76; margin-top: 1.75rem; }
                    ul { padding-left: 1.1rem; }
                    li { margin: .35rem 0; }
                    code { background: #f6f8fa; padding: .1rem .3rem; border-radius: 4px; font-size: .9em; }
                    a { color: #0969da; text-decoration: none; }
                    a:hover { text-decoration: underline; }
                    .note { background: #fff8c5; border: 1px solid #d4a72c; border-radius: 6px;
                            padding: .6rem .8rem; font-size: .9rem; margin-top: 1.5rem; }
                  </style>
                </head>
                <body>
                  <h1>observability-lab — сервис заказов</h1>
                  <p class="sub">Spring Boot 3.5.16 · Java 23 · Actuator + Micrometer · Prometheus · Grafana</p>

                  <h2>Приложение</h2>
                  <ul>
                    <li><a href="/actuator/health">/actuator/health</a> — состояние (H2, диск, liveness, readiness)</li>
                    <li><a href="/actuator/prometheus">/actuator/prometheus</a> — сырая экспозиция, её скрейпит Prometheus</li>
                    <li><a href="/api/orders">/api/orders</a> — список заказов (JSON)</li>
                    <li><code>POST /api/orders</code> — создать заказ</li>
                    <li><code>POST /api/orders/{id}/process</code> — асинхронная обработка</li>
                    <li><a href="/api/slow?ms=800">/api/slow?ms=800</a> — искусственная задержка (сдвигает p95/p99)</li>
                    <li><a href="/api/flaky">/api/flaky</a> — ~30% ответов 500 (для панели ошибок)</li>
                    <li><a href="/api/timed">/api/timed</a> — демонстрация <code>@Timed</code></li>
                    <li><a href="/h2-console">/h2-console</a> — консоль H2 (JDBC URL: <code>jdbc:h2:mem:orders</code>, user <code>sa</code>)</li>
                  </ul>

                  <h2>Стенд</h2>
                  <ul>
                    <li><a href="http://127.0.0.1:9090/targets">Prometheus → /targets</a> — кто скрейпится и жив ли</li>
                    <li><a href="http://127.0.0.1:9090/graph">Prometheus → /graph</a> — песочница PromQL</li>
                    <li><a href="http://127.0.0.1:3000">Grafana</a> — дашборд «Lab / Orders Service — Overview» (admin / admin)</li>
                  </ul>

                  <div class="note">
                    Grafana открывай по <b>127.0.0.1:3000</b>, а не по <code>localhost:3000</code>.
                    Этот корень раньше отдавал Whitelabel Error Page — у приложения просто не было
                    маппинга на <code>/</code>, это штатный 404, а не сбой.
                  </div>
                </body>
                </html>
                """;
    }
}
