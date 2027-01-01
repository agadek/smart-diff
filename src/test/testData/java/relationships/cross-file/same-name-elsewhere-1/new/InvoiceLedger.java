class InvoiceLedger {
    String office() { return "office"; }

    String describe(Invoice invoice) {
        String state = invoice.paid() ? "settled" : "open";
        return invoice.number() + " / " + invoice.total().toPlainString() + " " + state;
    }
}
