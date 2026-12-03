package dev.alexey.observabilitylab.order;

public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(Long id) {
        super("Заказ " + id + " не найден");
    }
}
