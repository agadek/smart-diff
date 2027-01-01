class OrderFormatter {
    fun totalOf(items: List<Item>): BigDecimal {
        var total = BigDecimal.ZERO
        for (item in items) {
            total = total.add(item.price.multiply(BigDecimal.valueOf(item.quantity.toLong())))
        }
        return total
    }

    fun region(): String = "region"
}
