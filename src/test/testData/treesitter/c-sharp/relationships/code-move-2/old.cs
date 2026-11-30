class Orders
{
    void Process(int id)
    {
        decimal total = 0;
        foreach (var item in store.Items(id))
        {
            total += item.Price * item.Count;
        }
        store.Save(id, total);
        foreach (var item in store.Items(id))
        {
            logger.Info("processed item " + item.Id + " for order " + id);
        }
    }

    void Finish(int id)
    {
        writer.Flush();
        writer.Close();
    }
}
