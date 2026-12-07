#include "order.h"

void process(struct order *order) {
    long total = 0;
    for (size_t i = 0; i < order->item_count; i++) {
        total += order->items[i].price * order->items[i].count;
    }
    order->total = total;
    repository_save(order);
}

void finish(struct order *order) {
    writer_flush(order);
    audit_record(order->id, order->customer, order->total, "processed");
#define AUDITED 1
    metrics_count(order->id, order->customer, order->item_count, "orders");
    writer_close(order);
}
