func process(id: Int) {
    var total = 0
    for item in store.items(for: id) {
        total += item.price * item.count
    }
    store.save(total, for: id)
}

func finish(id: Int) {
    writer.flush()
    for item in store.items(for: id) {
        logger.info("processed item \(item.id) for order \(id)")
    }
    writer.close()
}
