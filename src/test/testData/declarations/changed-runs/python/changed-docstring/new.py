class Cart:
    def total(self):
        """Return the total sum of the item
        prices.

        Discounts are not applied."""
        return sum(item.price for item in self.items)
