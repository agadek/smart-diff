trait OrderLookup {
  def findByCustomer(orders: List[Order], customer: String): List[Order]
}
