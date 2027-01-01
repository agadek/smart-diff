trait InvoiceCounter {
  def countOverdue(invoices: List[Invoice], today: LocalDate): Int
}
