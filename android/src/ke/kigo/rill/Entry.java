package ke.kigo.rill;

record Entry(String source, String reference, long time, String merchant, long cents,
             long feeCents, String kind, String category) {}
