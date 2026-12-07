#include "store.h"

void process(int id) {
    long total = 0;
    for (int i = 0; i < store_item_count(id); i++) {
        total += store_item(id, i)->price * store_item(id, i)->count;
    }
    store_save(id, total);
}

void finish(int id) {
    writer_flush();
    for (int i = 0; i < store_item_count(id); i++) {
        log_info("processed item %d for order %d", store_item(id, i)->id, id);
    }
    writer_close();
}
