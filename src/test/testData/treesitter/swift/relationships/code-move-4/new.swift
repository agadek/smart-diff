func process(id: Int) {
    if store.customer(for: id) == nil || store.items(for: id).isEmpty {
        fatalError("invalid order \(id)")
    }
    var total = 0
    for item in store.items(for: id) {
        total += item.price * item.count
    }
    store.save(total, for: id)
    if store.customer(for: id) == nil || store.items(for: id).isEmpty {
        fatalError("invalid order \(id)")
    }
}

func finish(id: Int) {
    writer.flush()
    writer.close()
}
