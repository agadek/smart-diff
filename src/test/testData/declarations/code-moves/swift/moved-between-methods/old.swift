final class OrderService {
    func process(order: Order) {
        var total = 0
        for item in order.items {
            total += item.price * item.count
        }
        order.total = total
        repository.save(order)
        for item in order.items {
            logger.info("processed item \(item.id) for \(order.customer)")
        }
    }

    func finish() {
        writer.flush()
        writer.close()
    }
}
