class OrderFormatter {
  def totalOf(items: List[Item]): BigDecimal = {
    var total = BigDecimal(0)
    for (item <- items) {
      total = total + item.price * item.quantity
    }
    total
  }

  def region: String = "region"
}
