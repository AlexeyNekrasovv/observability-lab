package dev.alexey.observabilitylab.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class ExecutorConfig {

    /**
     * Пул для асинхронной обработки заказов.
     *
     * <p>Маленький пул с маленькой очередью выбран специально: его легко переполнить
     * нагрузкой, и тогда на графиках видно, как растёт {@code queued} и падает
     * {@code completed} — это и есть «приложение под нагрузкой», а не абстракция.
     */
    @Bean(name = "orderExecutor")
    public ThreadPoolTaskExecutor orderExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("order-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.initialize();

        // Ничего вручную биндить НЕ НУЖНО: Spring Boot сам инструментирует бин
        // ThreadPoolTaskExecutor (TaskExecutorMetricsAutoConfiguration) и отдаёт
        // executor_*{name="orderExecutor"}.
        // Проверено: ручной ExecutorServiceMetrics.monitor(...) на
        // executor.getThreadPoolExecutor() давал ВТОРОЙ набор серий
        // executor_*{name="order.executor"} со значением NaN - мусор в экспозиции.
        return executor;
    }
}
