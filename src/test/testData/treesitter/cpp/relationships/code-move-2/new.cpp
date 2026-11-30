#include "store.h"

void process(int id) {
    double total = 0;
    for (const auto& item : store.items(id)) {
        total += item.price() * item.count();
    }
    store.save(id, total);
}

void finish(int id) {
    writer.flush();
    for (const auto& item : store.items(id)) {
        logger.info("processed item " + item.id() + " for order " + std::to_string(id));
    }
    writer.close();
}
