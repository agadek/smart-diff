class OrderService {
  def label: String = "label"

  def summary(orders: List[Order], customer: String): String = {
    val found = repository.findByCustomer(orders, customer)
    "Summary: " + found
  }
}
