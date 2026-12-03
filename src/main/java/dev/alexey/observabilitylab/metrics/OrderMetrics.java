package dev.alexey.observabilitylab.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Ручные (кастомные) метрики сервиса заказов.
 *
 * <p>Три типа метра из четырёх, которые реально нужны на практике:
 * <ul>
 *   <li>{@link Counter} — «сколько всего произошло». Только растёт, в PromQL к нему
 *       всегда применяют rate()/increase().</li>
 *   <li>{@link Timer} — «как долго» + счётчик + гистограмма одним объектом.</li>
 *   <li>{@link DistributionSummary} — «какие значения», когда это не время
 *       (сумма заказа, размер ответа).</li>
 *   <li>{@link Gauge} — «сколько прямо сейчас» (глубина очереди, размер кэша).
 *       Живёт в приложении, а не в Prometheus: пока приложение не опросили,
 *       значение нигде не хранится.</li>
 * </ul>
 */
@Component
public class OrderMetrics {

    private final Counter placed;
    private final Counter failed;
    private final Timer processing;
    private final DistributionSummary amount;

    /** Значение gauge живёт здесь, в JVM. Prometheus лишь периодически его считывает. */
    private final AtomicInteger pending = new AtomicInteger();

    public OrderMetrics(MeterRegistry registry) {
        // ИМЯ КОНТЕРА - ЛОВУШКА. Метрика называлась "orders.created", и в экспозиции
        // она появилась как orders_total: Micrometer вырезает суффикс "created",
        // потому что в OpenMetrics он зарезервирован под серию времени создания метра
        // (<name>_created). В итоге имя не совпадало с тем, что ищешь в PromQL.
        // Правило: не заканчивай имя метра словом "created".
        this.placed = Counter.builder("orders.placed")
                .description("Заказы, успешно созданные через API")
                .tag("source", "api")
                .register(registry);

        this.failed = Counter.builder("orders.failed")
                .description("Заказы, на которых создание упало")
                .tag("reason", "validation")
                .register(registry);

        this.processing = Timer.builder("orders.processing")
                .description("Длительность обработки заказа")
                // Явные границы вместо экспоненциальных: 4 бакета вместо ~70.
                .serviceLevelObjectives(
                        Duration.ofMillis(100),
                        Duration.ofMillis(250),
                        Duration.ofMillis(500),
                        Duration.ofMillis(1000))
                // publishPercentiles() тут НЕ работает: проверено, у таймера с SLO
                // клиентские перцентили в экспозицию не попадают. Считаем p95/p99
                // через histogram_quantile() по orders_processing_seconds_bucket.
                .register(registry);

        this.amount = DistributionSummary.builder("orders.amount")
                .description("Сумма заказа")
                .baseUnit("rub")
                // Суммы в рублях: осмысленные границы вместо 1e0..1e18.
                .serviceLevelObjectives(500, 1_000, 5_000, 10_000, 50_000)
                .register(registry);

        Gauge.builder("orders.pending", pending, AtomicInteger::doubleValue)
                .description("Заказы в очереди на обработку")
                .register(registry);
    }

    public void orderCreated() {
        placed.increment();
    }

    public void orderFailed() {
        failed.increment();
    }

    public void recordAmount(BigDecimal value) {
        amount.record(value.doubleValue());
    }

    public void orderQueued() {
        pending.incrementAndGet();
    }

    public void orderDequeued() {
        pending.decrementAndGet();
    }

    /** Замеряет длительность куска кода в уже зарегистрированный Timer. */
    public void recordProcessing(Runnable work) {
        processing.record(work);
    }
}
