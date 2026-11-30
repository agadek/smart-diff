#include "store.h"

void process(int id) {
    if (store.customer(id).empty() || store.items(id).empty()) {
        throw std::invalid_argument("invalid order " + std::to_string(id));
    }
    double total = 0;
    for (const auto& item : store.items(id)) {
        total += item.price() * item.count();
    }
    store.save(id, total);
    if (store.customer(id).empty() || store.items(id).empty()) {
        throw std::invalid_argument("invalid order " + std::to_string(id));
    }
}

void finish(int id) {
    writer.flush();
    writer.close();
}
