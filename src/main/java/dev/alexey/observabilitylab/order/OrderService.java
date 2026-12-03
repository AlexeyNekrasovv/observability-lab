package dev.alexey.observabilitylab.order;

import dev.alexey.observabilitylab.metrics.OrderMetrics;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class OrderService {

    private final OrderRepository repository;
    private final OrderMetrics metrics;
    private final OrderProcessor processor;

    public OrderService(OrderRepository repository, OrderMetrics metrics, OrderProcessor processor) {
        this.repository = repository;
        this.metrics = metrics;
        this.processor = processor;
    }

    @Transactional
    public Order create(String item, int quantity, BigDecimal amount) {
        try {
            Order saved = repository.save(new Order(item, quantity, amount));
            metrics.orderCreated();
            metrics.recordAmount(amount);
            return saved;
        } catch (RuntimeException e) {
            metrics.orderFailed();
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public Order get(Long id) {
        return repository.findById(id).orElseThrow(() -> new OrderNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public List<Order> list(int page, int size) {
        return repository
                .findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")))
                .getContent();
    }

    /**
     * Ставит заказ в асинхронную обработку. Здесь одновременно видно три вещи:
     * растёт gauge {@code orders.pending}, занимается пул {@code order_executor_*},
     * а по завершении пишется {@code orders.processing_seconds}.
     *
     * <p><b>Ловушка gauge:</b> если очередь пула переполнена, {@code submit()} бросает
     * {@link java.util.concurrent.RejectedExecutionException}, задача никогда не
     * выполнится — и без обработки исключения {@code orderDequeued()} не вызовется
     * никогда. Gauge остаётся завышенным навсегда и врёт на всех панелях до
     * перезапуска приложения. Поэтому декремент обязателен при отказе.
     */
    public Order requestProcessing(Long id) {
        Order order = get(id);
        order.setStatus(OrderStatus.PROCESSING);
        Order saved = repository.save(order);

        metrics.orderQueued();
        try {
            processor.submit(() -> completeProcessing(id));
        } catch (RuntimeException rejected) {
            // задача не принята пулом -> сразу возвращаем gauge назад
            metrics.orderDequeued();
            throw rejected;
        }
        return saved;
    }

    private void completeProcessing(Long id) {
        try {
            metrics.recordProcessing(() -> {
                sleepQuietly(ThreadLocalRandom.current().nextInt(80, 700));
                repository.findById(id).ifPresent(order -> {
                    order.setStatus(OrderStatus.DONE);
                    repository.save(order);
                });
            });
        } finally {
            metrics.orderDequeued();
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
