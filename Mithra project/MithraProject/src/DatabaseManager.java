import java.sql.*;
import java.util.Random;
import java.math.BigDecimal;

public class DatabaseManager {

    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DBConfig.DB_URL, DBConfig.DB_USER, DBConfig.DB_PASS);
    }

    // --- Authentication ---
    // Returns a live ResultSet; resource closing is handled by the caller (BankMenu)
    public ResultSet authenticateUser(String username, String password) throws SQLException {
        Connection conn = getConnection(); 
        String sql = "SELECT id, role, name FROM users WHERE username = ? AND password = ?";
        PreparedStatement ps = conn.prepareStatement(sql);
        ps.setString(1, username);
        ps.setString(2, password);
        return ps.executeQuery();
    }
    
    // --- Registration ---
    public int registerUser(String username, String password, String name) throws SQLException {
        String insertUser = "INSERT INTO users (username, password, role, name) VALUES (?, ?, 'USER', ?)";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(insertUser, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, username);
            ps.setString(2, password);
            ps.setString(3, name);
            if (ps.executeUpdate() > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) return keys.getInt(1); 
                }
            }
            return -1;
        }
    }

    // --- Account Management ---
    public boolean createAccountForUser(int userId, String type) throws SQLException {
        String accountNo = generateAccountNo();
        String insertAcc = "INSERT INTO accounts (user_id, account_no, balance, acc_type) VALUES (?, ?, ?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(insertAcc)) {
            ps.setInt(1, userId);
            ps.setString(2, accountNo);
            ps.setBigDecimal(3, new BigDecimal("0.00"));
            ps.setString(4, type);
            if (ps.executeUpdate() > 0) {
                System.out.println("Account created. Account No: " + accountNo);
                return true;
            }
            return false;
        }
    }
    
    private String generateAccountNo() {
        Random r = new Random();
        long num = Math.abs(r.nextLong() % 1000000000000L);
        return String.format("%012d", num);
    }

    public Integer getAccountIdIfOwned(String accNo, int userId) throws SQLException {
        String q = "SELECT id FROM accounts WHERE account_no = ? AND user_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(q)) {
            ps.setString(1, accNo);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt("id");
            }
        }
        return null;
    }

    public Integer getAccountId(String accNo) throws SQLException {
        String q = "SELECT id FROM accounts WHERE account_no = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(q)) {
            ps.setString(1, accNo);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt("id");
            }
        }
        return null;
    }

    public BigDecimal getBalanceByAccountId(int accId) throws SQLException {
        String q = "SELECT balance FROM accounts WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(q)) {
            ps.setInt(1, accId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getBigDecimal("balance");
            }
        }
        return BigDecimal.ZERO;
    }

    // --- Transactions (Logging) ---
    // For non-transactional logs (Deposit/Withdraw)
    public void logTransaction(Integer fromId, Integer toId, BigDecimal amt, String type, String desc) throws SQLException {
        String ins = "INSERT INTO transactions (account_from, account_to, amount, type, description) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = getConnection(); 
             PreparedStatement ps = conn.prepareStatement(ins)) {
            if (fromId == null) ps.setNull(1, java.sql.Types.INTEGER); else ps.setInt(1, fromId);
            if (toId == null) ps.setNull(2, java.sql.Types.INTEGER); else ps.setInt(2, toId);
            ps.setBigDecimal(3, amt);
            ps.setString(4, type);
            ps.setString(5, desc);
            ps.executeUpdate();
        }
    }
    
    // For transactional logs (Transfer)
    public void logTransaction(Connection conn, Integer fromId, Integer toId, BigDecimal amt, String type, String desc) throws SQLException {
         String ins = "INSERT INTO transactions (account_from, account_to, amount, type, description) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(ins)) {
            if (fromId == null) ps.setNull(1, java.sql.Types.INTEGER); else ps.setInt(1, fromId);
            if (toId == null) ps.setNull(2, java.sql.Types.INTEGER); else ps.setInt(2, toId);
            ps.setBigDecimal(3, amt);
            ps.setString(4, type);
            ps.setString(5, desc);
            ps.executeUpdate();
        }
    }

    public boolean updateBalance(int accId, BigDecimal amount, boolean isDeposit) throws SQLException {
        String operator = isDeposit ? "+" : "-";
        String upd = "UPDATE accounts SET balance = balance " + operator + " ? WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(upd)) {
            ps.setBigDecimal(1, amount);
            ps.setInt(2, accId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean performTransfer(int fromId, int toId, BigDecimal amt) throws SQLException {
        Connection conn = getConnection();
        try {
            conn.setAutoCommit(false);
            
            BigDecimal fromBal = getBalanceByAccountId(conn, fromId);
            if (fromBal.compareTo(amt) < 0) {
                conn.rollback();
                System.out.println("Insufficient funds.");
                return false;
            }
            
            String dec = "UPDATE accounts SET balance = balance - ? WHERE id = ?";
            try (PreparedStatement ps1 = conn.prepareStatement(dec)) {
                ps1.setBigDecimal(1, amt);
                ps1.setInt(2, fromId);
                ps1.executeUpdate();
            }

            String inc = "UPDATE accounts SET balance = balance + ? WHERE id = ?";
            try (PreparedStatement ps2 = conn.prepareStatement(inc)) {
                ps2.setBigDecimal(1, amt);
                ps2.setInt(2, toId);
                ps2.executeUpdate();
            }

            logTransaction(conn, fromId, toId, amt, "TRANSFER", "User transfer");
            conn.commit();
            return true;
            
        } catch (SQLException txEx) {
            conn.rollback();
            throw txEx;
        } finally {
            try { conn.setAutoCommit(true); } catch (SQLException e) { }
            try { conn.close(); } catch (SQLException e) { }
        }
    }

    // Helper for Transfer
    private BigDecimal getBalanceByAccountId(Connection conn, int accId) throws SQLException {
        String q = "SELECT balance FROM accounts WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(q)) {
            ps.setInt(1, accId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getBigDecimal("balance");
            }
        }
        return BigDecimal.ZERO;
    }

    // --- View/Reports (Remaining view methods are correct and omitted for brevity) ---
    public void viewAllAccounts() throws SQLException {
        String q = "SELECT a.id, a.account_no, a.balance, a.acc_type, u.username, u.name FROM accounts a JOIN users u ON a.user_id = u.id";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(q); 
             ResultSet rs = ps.executeQuery()) {
            System.out.println("All accounts:");
            while (rs.next()) {
                System.out.printf("AccNo: %s | Bal: %s | Type: %s | User: %s (%s)\n",
                    rs.getString("account_no"), rs.getBigDecimal("balance").toPlainString(),
                    rs.getString("acc_type"), rs.getString("username"), rs.getString("name"));
            }
        }
    }
    
    public void viewAllTransactions() throws SQLException {
        String q = "SELECT t.id, t.type, t.amount, t.description, t.created_at, af.account_no as from_acc, at.account_no as to_acc " +
                   "FROM transactions t LEFT JOIN accounts af ON t.account_from = af.id LEFT JOIN accounts at ON t.account_to = at.id ORDER BY t.created_at DESC";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(q); 
             ResultSet rs = ps.executeQuery()) {
            System.out.println("Transactions:");
            while (rs.next()) {
                System.out.printf("[%s] %s | %s | %s -> %s | %s\n",
                    rs.getTimestamp("created_at"), rs.getString("type"), rs.getBigDecimal("amount").toPlainString(),
                    rs.getString("from_acc"), rs.getString("to_acc"), rs.getString("description"));
            }
        }
    }
    
    public void viewTransactionsForUser(int userId) throws SQLException {
        String q = "SELECT t.id, t.type, t.amount, t.description, t.created_at, af.account_no as from_acc, at.account_no as to_acc " +
                   "FROM transactions t " +
                   "LEFT JOIN accounts af ON t.account_from = af.id " +
                   "LEFT JOIN accounts at ON t.account_to = at.id " +
                   "WHERE (af.user_id = ? OR at.user_id = ?) ORDER BY t.created_at DESC";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(q)) {
            ps.setInt(1, userId); ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                System.out.println("Your transactions:");
                while (rs.next()) {
                    System.out.printf("[%s] %s | %s | %s -> %s | %s\n",
                        rs.getTimestamp("created_at"), rs.getString("type"), rs.getBigDecimal("amount").toPlainString(),
                        rs.getString("from_acc"), rs.getString("to_acc"), rs.getString("description"));
                }
            }
        }
    }

    public void viewBalancesForUser(int userId) throws SQLException {
        String q = "SELECT account_no, balance, acc_type FROM accounts WHERE user_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(q)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                System.out.println("Your accounts:");
                while (rs.next()) {
                    System.out.printf("AccNo: %s | Bal: %s | Type: %s\n",
                        rs.getString("account_no"), rs.getBigDecimal("balance").toPlainString(), rs.getString("acc_type"));
                }
            }
        }
    }
}