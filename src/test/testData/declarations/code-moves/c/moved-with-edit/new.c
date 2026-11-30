#include "order.h"

void process(struct order *order) {
    if (order->customer == NULL || order->item_count == 0) {
        fail("order is invalid", order->id);
        return;
    }
    long total = 0;
    for (size_t i = 0; i < order->item_count; i++) {
        total += order->items[i].price * order->items[i].count;
    }
    order->total = total;
    repository_save(order);
}

void finish(struct order *order) {
    writer_flush(order);
    writer_close(order);
}
