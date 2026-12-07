impl Orders {
    fn process(&self, id: u32) {
        if self.store.customer(id).is_none() || self.store.items(id).is_empty() {
            panic!("invalid order {}", id);
        }
        let mut total = 0;
        for item in self.store.items(id) {
            total += item.price * item.count;
        }
        self.store.save(id, total);
        if self.store.customer(id).is_none() || self.store.items(id).is_empty() {
            panic!("invalid order {}", id);
        }
    }

    fn finish(&self, id: u32) {
        self.writer.flush();
        self.writer.close();
    }
}
