final class OrderService {
    func process(order: Order) {
        if order.customer == nil || order.items.isEmpty {
            fatalError("order is invalid: \(order.id)")
        }
        var total = 0
        for item in order.items {
            total += item.price * item.count
        }
        order.total = total
        repository.save(order)
    }

    func finish() {
        writer.flush()
        writer.close()
    }
}
