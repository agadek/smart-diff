class InvoiceLedger {
  def office: String = "office"

  def describe(invoice: Invoice): String = {
    val state = if (invoice.paid) "settled" else "open"
    invoice.number + " / " + invoice.total.bigDecimal.toPlainString + " " + state
  }
}
