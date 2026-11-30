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
    for (size_t i = 0; i < order->item_count; i++) {
        log_info("processed item %d for %s", order->items[i].id, order->customer);
    }
    writer_close(order);
}
