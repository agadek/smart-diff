#include "order_service.h"

void OrderService::process(Order& order) {
    if (order.customer().empty() || order.items().empty()) {
        throw std::invalid_argument("invalid order " + order.id());
    }
    double total = 0;
    for (const auto& item : order.items()) {
        total += item.price() * item.count();
    }
    order.set_total(total);
    repository_.save(order);
    if (order.customer().empty() || order.items().empty()) {
        throw std::invalid_argument("invalid order " + order.id());
    }
}

void OrderService::finish(Order& order) {
    writer_.flush();
    writer_.close();
}
