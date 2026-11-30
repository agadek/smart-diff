#include "order_service.h"

void OrderService::process(Order& order) {
    double total = 0;
    for (const auto& item : order.items()) {
        total += item.price() * item.count();
    }
    order.set_total(total);
    repository_.save(order);
    for (const auto& item : order.items()) {
        logger_.info("processed item " + item.id() + " for " + order.customer());
    }
}

void OrderService::finish(Order& order) {
    writer_.flush();
    writer_.close();
}
