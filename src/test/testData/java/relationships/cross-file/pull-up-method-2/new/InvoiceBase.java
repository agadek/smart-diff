abstract class InvoiceBase {
    String currency() { return "currency"; }

    int countOverdue(List<Invoice> invoices, LocalDate today) {
        int count = 0;
        for (Invoice invoice : invoices) {
            if (!invoice.paid() && invoice.due().isBefore(today)) count++;
        }
        return count;
    }
}
