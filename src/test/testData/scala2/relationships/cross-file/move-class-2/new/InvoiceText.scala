class InvoiceText {
  def describe(invoice: Invoice): String = {
    val text = new StringBuilder()
    text.append(invoice.number).append(" for ").append(invoice.customer)
    if (invoice.paid) text.append(" (paid)")
    text.toString()
  }

  def office: String = "office"
}
