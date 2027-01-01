class OrderService:
  def label: String = "label"

  def findByCustomer(orders: List[Order], customer: String): List[Order] =
    val found = scala.collection.mutable.ListBuffer[Order]()
    for order <- orders do
      if order.customer == customer then found += order
    found.toList

class OrderFormatter:
  def totalOf(items: List[Item]): BigDecimal =
    var total = BigDecimal(0)
    for item <- items do
      total = total + item.price * item.quantity
    total

  def region: String = "region"
