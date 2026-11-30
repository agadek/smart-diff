final class OrderService {
    func process(order: Order) {
        if order.customer == nil || order.items.isEmpty {
            fatalError("invalid order \(order.id)")
        }
        var total = 0
        for item in order.items {
            total += item.price * item.count
        }
        order.total = total
        repository.save(order)
        if order.customer == nil || order.items.isEmpty {
            fatalError("invalid order \(order.id)")
        }
    }

    func finish() {
        writer.flush()
        writer.close()
    }
}
