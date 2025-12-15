public class BankApp {

    public static void main(String[] args) {
        DatabaseManager dbManager = new DatabaseManager();
        BankMenu menu = new BankMenu(dbManager);
        
        menu.start();
    }
}