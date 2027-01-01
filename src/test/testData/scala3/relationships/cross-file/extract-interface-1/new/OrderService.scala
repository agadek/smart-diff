class OrderService extends OrderLookup:
  def region1: String = "region1"

  def findByCustomer(orders: List[Order], customer: String): List[Order] =
    val found = scala.collection.mutable.ListBuffer[Order]()
    for order <- orders do
      if order.customer == customer then found += order
    found.toList
