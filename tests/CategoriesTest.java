package ke.kigo.rill;

public final class CategoriesTest {
    public static void main(String[] args) {
        expect("SHELL KAREN", "Fuel");
        expect("Rubis Energy Kenya", "Fuel");
        expect("UBER BV", "Transport");
        expect("NAIVAS LIMITED", "Groceries");
        expect("JAVA HOUSE KIMATHI", "Dining");
        expect("KPLC PREPAID", "Bills");
        expect("NETFLIX.COM", "Subscriptions");
        expect("SPORTPESA LTD", "Betting");
        expect("Fuliza M-PESA", "Loans");
        expect("CITAM CHURCH", "Giving");
        expect("KENYA AIRWAYS", "Travel");
        expect("GOODLIFE PHARMACY", "Health");
        expect("TRIM KINYOZI", "Personal care");
        expect("ABC RENT ACCOUNT", "Rent");
        expect("MARY WANJIKU", "Uncategorized");
        if (!Categories.guess("SHELL", "income").equals("Uncategorized")) throw new AssertionError("income is never categorized");
        for (String name : Categories.NAMES) {
            if (!Categories.builtIn(name)) throw new AssertionError(name);
        }
        System.out.println("CategoriesTest passed");
    }

    private static void expect(String merchant, String category) {
        String got = Categories.guess(merchant, "expense");
        if (!got.equals(category)) throw new AssertionError(merchant + ": expected " + category + ", got " + got);
    }
}
