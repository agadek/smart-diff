impl OrderService {
    fn process(&mut self, order: &mut Order) -> Result<(), Error> {
        let mut total = 0;
        for item in &order.items {
            total += item.price * item.count;
        }
        order.total = total;
        self.repository.save(order)?;
        Ok(())
    }

    fn finish(&mut self, order: &Order) {
        self.writer.flush();
        for item in &order.items {
            log::info!("processed item {} for {:?}", item.id, order.customer);
        }
        self.writer.close();
    }
}
