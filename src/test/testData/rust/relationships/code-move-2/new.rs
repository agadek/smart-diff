impl Orders {
    fn process(&self, id: u32) {
        let mut total = 0;
        for item in self.store.items(id) {
            total += item.price * item.count;
        }
        self.store.save(id, total);
    }

    fn finish(&self, id: u32) {
        self.writer.flush();
        for item in self.store.items(id) {
            log::info!("processed item {} for order {}", item.id, id);
        }
        self.writer.close();
    }
}
