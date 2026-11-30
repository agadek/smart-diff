func process(id: Int) {
    var total = 0
    for item in store.items(for: id) {
        total += item.price * item.count
    }
    store.save(total, for: id)
    for item in store.items(for: id) {
        logger.info("processed item \(item.id) for order \(id)")
    }
}

func finish(id: Int) {
    writer.flush()
    writer.close()
}
