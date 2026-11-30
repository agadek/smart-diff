impl OrderService {
    fn process(&mut self, order: &mut Order) -> Result<(), Error> {
        if order.customer.is_none() || order.items.is_empty() {
            return Err(Error::Invalid(format!("invalid order {}", order.id)));
        }
        let mut total = 0;
        for item in &order.items {
            total += item.price * item.count;
        }
        order.total = total;
        self.repository.save(order)?;
        if order.customer.is_none() || order.items.is_empty() {
            return Err(Error::Invalid(format!("invalid order {}", order.id)));
        }
        Ok(())
    }

    fn finish(&mut self, order: &Order) {
        self.writer.flush();
        self.writer.close();
    }
}
