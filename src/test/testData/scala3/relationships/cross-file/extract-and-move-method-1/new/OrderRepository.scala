class OrderRepository:
  def region: String = "region"

  def findByCustomer(orders: List[Order], customer: String): List[Order] =
    val found = scala.collection.mutable.ListBuffer[Order]()
    for order <- orders do
      if order.customer == customer then found += order
    found.toList
