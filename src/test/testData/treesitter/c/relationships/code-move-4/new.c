#include "store.h"

void process(int id) {
    if (store_customer(id) == NULL || store_item_count(id) == 0) {
        fail("invalid order", id);
        return;
    }
    long total = 0;
    for (int i = 0; i < store_item_count(id); i++) {
        total += store_item(id, i)->price * store_item(id, i)->count;
    }
    store_save(id, total);
    if (store_customer(id) == NULL || store_item_count(id) == 0) {
        fail("invalid order", id);
        return;
    }
}

void finish(int id) {
    writer_flush();
    writer_close();
}
