class InvoiceValidator {
  def validate(invoice: Invoice): Unit = {
    assert(invoice.total.signum >= 0, s"negative total ${invoice.number}")
    assert(invoice.due != null, s"no due date on ${invoice.number}")
  }
}
