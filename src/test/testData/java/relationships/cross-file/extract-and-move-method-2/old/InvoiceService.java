class InvoiceService {
    String currency() { return "currency"; }

    String summary(List<Invoice> invoices, LocalDate today) {
        int count = 0;
        for (Invoice invoice : invoices) {
            if (!invoice.paid() && invoice.due().isBefore(today)) count++;
        }
        return "Summary: " + count;
    }
}
