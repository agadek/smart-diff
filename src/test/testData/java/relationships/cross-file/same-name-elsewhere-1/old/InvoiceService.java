class InvoiceService {
    String currency() { return "currency"; }

    String describe(Invoice invoice) {
        StringBuilder text = new StringBuilder();
        text.append(invoice.number()).append(" for ").append(invoice.customer());
        if (invoice.paid()) text.append(" (paid)");
        return text.toString();
    }
}
