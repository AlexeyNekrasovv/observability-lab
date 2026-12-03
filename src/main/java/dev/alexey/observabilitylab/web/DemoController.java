package dev.alexey.observabilitylab.web;

import io.micrometer.core.annotation.Timed;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * «Педагогические» эндпоинты: без них на графиках нечего смотреть.
 * Каждый из них создаёт ровно один вид проблемы, которую мы потом ищем в PromQL.
 */
@RestController
@RequestMapping("/api")
public class DemoController {

    /** Управляемая задержка: сдвигает p95/p99, не меняя долю ошибок. */
    @GetMapping("/slow")
    public Map<String, Object> slow(@RequestParam(defaultValue = "300") long ms) {
        long bounded = Math.max(0, Math.min(ms, 5000));
        sleep(bounded);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("slept_ms", bounded);
        return body;
    }

    /** Демонстрация аннотации: работает только при наличии spring-boot-starter-aop. */
    @Timed(value = "demo.timed", description = "Демонстрация @Timed")
    @GetMapping("/timed")
    public Map<String, Object> timed() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ok", true);
        return body;
    }

    /** ~30% запросов падают в 500: даёт материал для панели error rate и алертов. */
    @GetMapping("/flaky")
    public Map<String, Object> flaky() {
        if (ThreadLocalRandom.current().nextDouble() < 0.3) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Искусственная ошибка (30%)");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ok", true);
        return body;
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
