import java.sql.*;
import java.util.Scanner;
import java.math.BigDecimal;

public class BankMenu {

    private final Scanner sc;
    private final DatabaseManager dbManager;

    public BankMenu(DatabaseManager dbManager) {
        this.sc = new Scanner(System.in);
        this.dbManager = dbManager;
    }

    public void start() {
        System.out.println("=== Safe Bank: Secure Account & Transaction Management ===");
        while (true) {
            System.out.println("\nMain Menu:");
            System.out.println("1. Login");
            System.out.println("2. Register (create user + account)");
            System.out.println("3. Exit");
            System.out.print("Choose: ");
            String ch = sc.nextLine().trim();
            
            if (ch.equals("1")) loginFlow();
            else if (ch.equals("2")) registerFlow();
            else if (ch.equals("3")) { System.out.println("Bye!"); break; }
            else System.out.println("Invalid choice.");
        }
    }

    // --- Login Flow (Handles closing the resources returned by DatabaseManager) ---
    private void loginFlow() {
        System.out.print("Username: "); String username = sc.nextLine().trim();
        System.out.print("Password: "); String password = sc.nextLine().trim();
        
        ResultSet rs = null;
        Connection conn = null;
        Statement stmt = null;

        try {
            rs = dbManager.authenticateUser(username, password);
            stmt = rs.getStatement();
            conn = stmt.getConnection();

            if (rs.next()) {
                int userId = rs.getInt("id");
                String role = rs.getString("role");
                String name = rs.getString("name");
                System.out.println("Welcome, " + name + " (" + role + ")");
                
                if ("ADMIN".equalsIgnoreCase(role)) adminMenu();
                else userMenu(userId);
            } else {
                System.out.println("Invalid credentials.");
            }
        } catch (SQLException e) {
            System.out.println("DB Error: " + e.getMessage());
        } finally {
            try { if (rs != null) rs.close(); } catch (SQLException ignored) {}
            try { if (stmt != null) stmt.close(); } catch (SQLException ignored) {}
            try { if (conn != null) conn.close(); } catch (SQLException ignored) {}
        }
    }

    // --- Registration Flow ---
    private void registerFlow() {
        try {
            System.out.println("Register new USER:");
            System.out.print("username: "); String username = sc.nextLine().trim();
            System.out.print("password: "); String password = sc.nextLine().trim();
            System.out.print("your name: "); String name = sc.nextLine().trim();

            int userId = dbManager.registerUser(username, password, name);
            if (userId > 0) {
                System.out.println("User created with id: " + userId);
                System.out.println("Creating initial bank account...");
                System.out.print("Account type (SAVINGS/CURRENT): ");
                String type = sc.nextLine().trim().toUpperCase();
                dbManager.createAccountForUser(userId, type);
            } else {
                System.out.println("User creation failed (Username might be taken).");
            }
        } catch (SQLException e) {
            System.out.println("DB Error during registration: " + e.getMessage());
        }
    }
    
    // --- Admin Menu ---
    private void adminMenu() {
        while (true) {
            System.out.println("\nADMIN Menu:");
            System.out.println("1. Create account for existing user");
            System.out.println("2. View all accounts");
            System.out.println("3. View transactions");
            System.out.println("4. Logout");
            System.out.print("Choose: ");
            String ch = sc.nextLine().trim();
            
            try {
                if (ch.equals("1")) {
                    System.out.print("Enter user id to create account for: ");
                    int uid = Integer.parseInt(sc.nextLine().trim());
                    System.out.print("Account type (SAVINGS/CURRENT): ");
                    String type = sc.nextLine().trim().toUpperCase();
                    dbManager.createAccountForUser(uid, type);
                } else if (ch.equals("2")) {
                    dbManager.viewAllAccounts();
                } else if (ch.equals("3")) {
                    dbManager.viewAllTransactions();
                } else if (ch.equals("4")) break;
                else System.out.println("Invalid choice.");
            } catch (NumberFormatException nfe) {
                System.out.println("Invalid ID or amount format.");
            } catch (SQLException e) {
                System.out.println("DB Error: " + e.getMessage());
            }
        }
    }

    // --- User Menu ---
    private void userMenu(int userId) {
        while (true) {
            System.out.println("\nUSER Menu:");
            System.out.println("1. Create another account");
            System.out.println("2. Deposit");
            System.out.println("3. Withdraw");
            System.out.println("4. Fund Transfer");
            System.out.println("5. Transaction history (my accounts)");
            System.out.println("6. Balance enquiry (my accounts)");
            System.out.println("7. Logout");
            System.out.print("Choose: ");
            String ch = sc.nextLine().trim();
            
            if (ch.equals("1")) {
                System.out.print("Account type (SAVINGS/CURRENT): ");
                String type = sc.nextLine().trim().toUpperCase();
                try { dbManager.createAccountForUser(userId, type); } 
                catch (SQLException e) { System.out.println("Error: " + e.getMessage()); }
            }
            else if (ch.equals("2")) depositFlow(userId);
            else if (ch.equals("3")) withdrawFlow(userId);
            else if (ch.equals("4")) transferFlow(userId);
            else if (ch.equals("5")) { 
                try { dbManager.viewTransactionsForUser(userId); } 
                catch (SQLException e) { System.out.println("Error: " + e.getMessage()); }
            }
            else if (ch.equals("6")) { 
                try { dbManager.viewBalancesForUser(userId); } 
                catch (SQLException e) { System.out.println("Error: " + e.getMessage()); }
            }
            else if (ch.equals("7")) break;
            else System.out.println("Invalid choice.");
        }
    }

    // --- Transaction Flows ---
    private void depositFlow(int userId) {
        try {
            System.out.print("Enter your account no: "); String accNo = sc.nextLine().trim();
            Integer accId = dbManager.getAccountIdIfOwned(accNo, userId);
            if (accId == null) { System.out.println("Account not found or not owned by you."); return; }
            
            System.out.print("Amount to deposit: "); BigDecimal amt = new BigDecimal(sc.nextLine().trim());
            if (amt.compareTo(BigDecimal.ZERO) <= 0) { System.out.println("Invalid amount."); return; }
            
            if (dbManager.updateBalance(accId, amt, true)) {
                 dbManager.logTransaction(null, accId, amt, "DEPOSIT", "Deposit by user");
                System.out.println("Deposit successful.");
            }
        } catch (Exception ex) {
            System.out.println("Error processing deposit: " + ex.getMessage());
        }
    }

    private void withdrawFlow(int userId) {
        try {
            System.out.print("Enter your account no: "); String accNo = sc.nextLine().trim();
            Integer accId = dbManager.getAccountIdIfOwned(accNo, userId);
            if (accId == null) { System.out.println("Account not found or not owned by you."); return; }
            
            System.out.print("Amount to withdraw: "); BigDecimal amt = new BigDecimal(sc.nextLine().trim());
            if (amt.compareTo(BigDecimal.ZERO) <= 0) { System.out.println("Invalid amount."); return; }
            
            BigDecimal bal = dbManager.getBalanceByAccountId(accId);
            if (bal.compareTo(amt) < 0) { System.out.println("Insufficient funds."); return; }
            
            if (dbManager.updateBalance(accId, amt, false)) {
                dbManager.logTransaction(accId, null, amt, "WITHDRAW", "Withdrawal by user");
                System.out.println("Withdraw successful.");
            }
        } catch (Exception ex) {
            System.out.println("Error processing withdrawal: " + ex.getMessage());
        }
    }

    private void transferFlow(int userId) {
        try {
            System.out.print("From account no (yours): "); String fromAccNo = sc.nextLine().trim();
            Integer fromId = dbManager.getAccountIdIfOwned(fromAccNo, userId);
            if (fromId == null) { System.out.println("From account not found or not owned by you."); return; }

            System.out.print("To account no: "); String toAccNo = sc.nextLine().trim();
            Integer toId = dbManager.getAccountId(toAccNo);
            if (toId == null) { System.out.println("To account not found."); return; }
            
            if (fromId.equals(toId)) { System.out.println("Cannot transfer to the same account."); return; }

            System.out.print("Amount to transfer: "); BigDecimal amt = new BigDecimal(sc.nextLine().trim());
            if (amt.compareTo(BigDecimal.ZERO) <= 0) { System.out.println("Invalid amount."); return; }

            if (dbManager.performTransfer(fromId, toId, amt)) {
                System.out.println("Transfer successful.");
            }
            
        } catch (Exception ex) {
            System.out.println("Error processing transfer: " + ex.getMessage());
        }
    }
}