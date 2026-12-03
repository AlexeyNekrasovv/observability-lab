package dev.alexey.observabilitylab.order;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

@Component
public class OrderProcessor {

    private final ThreadPoolTaskExecutor executor;

    public OrderProcessor(@Qualifier("orderExecutor") ThreadPoolTaskExecutor executor) {
        this.executor = executor;
    }

    public void submit(Runnable task) {
        executor.execute(task);
    }
}
