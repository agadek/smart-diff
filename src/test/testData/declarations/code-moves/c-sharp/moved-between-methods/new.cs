class OrderService
{
    void Process(Order order)
    {
        decimal total = 0;
        foreach (var item in order.Items)
        {
            total += item.Price * item.Count;
        }
        order.Total = total;
        repository.Save(order);
    }

    void Finish()
    {
        writer.Flush();
        foreach (var item in order.Items)
        {
            logger.Info("processed item " + item.Id + " for " + order.Customer);
        }
        writer.Close();
    }
}
