class InvoiceService {
    String currency() { return "currency"; }

    int countOverdue(List<Invoice> invoices, LocalDate today) {
        int count = 0;
        for (Invoice invoice : invoices) {
            if (!invoice.paid() && invoice.due().isBefore(today)) count++;
        }
        return count;
    }

    class InvoiceText {
        String describe(Invoice invoice) {
            StringBuilder text = new StringBuilder();
            text.append(invoice.number()).append(" for ").append(invoice.customer());
            if (invoice.paid()) text.append(" (paid)");
            return text.toString();
        }

        String office() { return "office"; }
    }
}
