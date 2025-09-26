import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.Scanner;

/**
 * Single-file APEX Online Banking System example.
 * Save as src\BankApp.java
 */
public class BankApp {

    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);
        Bank bank = new Bank(); // loads accounts from data/accounts.ser if exists

        while (true) {
            System.out.println("\n--- APEX Online Banking System ---");
            System.out.println("1. Create account");
            System.out.println("2. Login");
            System.out.println("3. Exit");
            System.out.print("Enter choice: ");
            String choice = sc.nextLine().trim();

            switch (choice) {
                case "1":
                    createAccountFlow(sc, bank);
                    break;
                case "2":
                    loginFlow(sc, bank);
                    break;
                case "3":
                    bank.save(); // ensure saved
                    System.out.println("Exiting APEX. Goodbye!");
                    sc.close();
                    return;
                default:
                    System.out.println("Invalid choice — try 1, 2 or 3.");
            }
        }
    }

    // ---------- UI flows ----------
    private static void createAccountFlow(Scanner sc, Bank bank) {
        System.out.println("\n--- Create Account ---");
        System.out.print("Choose username: ");
        String username = sc.nextLine().trim();
        if (username.isEmpty()) {
            System.out.println("Username cannot be empty.");
            return;
        }

        if (bank.exists(username)) {
            System.out.println("Username already taken. Try another.");
            return;
        }

        System.out.print("Choose password: ");
        String password = sc.nextLine();

        System.out.print("Initial deposit (number): ");
        double initial = readDoubleSafe(sc);

        boolean created = bank.createAccount(username, password, initial);
        if (created) System.out.println("Account created successfully for " + username + ".");
        else System.out.println("Failed to create account.");
    }

    private static void loginFlow(Scanner sc, Bank bank) {
        System.out.println("\n--- Login ---");
        System.out.print("Username: ");
        String username = sc.nextLine().trim();
        System.out.print("Password: ");
        String password = sc.nextLine();

        Account account = bank.login(username, password);
        if (account == null) {
            System.out.println("Invalid username or password.");
            return;
        }

        System.out.println("Welcome, " + username + "!");
        while (true) {
            System.out.println("\nAccount menu for " + username + ":");
            System.out.println("1. Deposit");
            System.out.println("2. Withdraw");
            System.out.println("3. Check balance");
            System.out.println("4. Transfer to another user");
            System.out.println("5. Change password");
            System.out.println("6. Delete account");
            System.out.println("7. Logout");
            System.out.print("Choice: ");
            String c = sc.nextLine().trim();

            switch (c) {
                case "1":
                    System.out.print("Amount to deposit: ");
                    double dep = readDoubleSafe(sc);
                    boolean dOk = bank.deposit(username, dep);
                    if (dOk) System.out.println("Deposited " + dep);
                    else System.out.println("Deposit failed.");
                    break;
                case "2":
                    System.out.print("Amount to withdraw: ");
                    double w = readDoubleSafe(sc);
                    boolean wOk = bank.withdraw(username, w);
                    if (wOk) System.out.println("Withdrew " + w);
                    else System.out.println("Withdrawal failed (insufficient funds?).");
                    break;
                case "3":
                    System.out.printf("Balance: %.2f%n", bank.getBalance(username));
                    break;
                case "4":
                    System.out.print("Recipient username: ");
                    String to = sc.nextLine().trim();
                    System.out.print("Amount to transfer: ");
                    double t = readDoubleSafe(sc);
                    boolean tr = bank.transfer(username, to, t);
                    if (tr) System.out.println("Transferred " + t + " to " + to);
                    else System.out.println("Transfer failed (check recipient and balance).");
                    break;
                case "5":
                    System.out.print("New password: ");
                    String newPass = sc.nextLine();
                    boolean ch = bank.changePassword(username, newPass);
                    if (ch) System.out.println("Password changed.");
                    else System.out.println("Password change failed.");
                    break;
                case "6":
                    System.out.print("Are you sure you want to DELETE your account? Type 'YES' to confirm: ");
                    String confirm = sc.nextLine().trim();
                    if ("YES".equals(confirm)) {
                        boolean del = bank.deleteAccount(username);
                        if (del) {
                            System.out.println("Account deleted. Goodbye!");
                            return;
                        } else System.out.println("Deletion failed.");
                    } else {
                        System.out.println("Delete cancelled.");
                    }
                    break;
                case "7":
                    System.out.println("Logged out.");
                    return;
                default:
                    System.out.println("Invalid choice.");
            }
        }
    }

    private static double readDoubleSafe(Scanner sc) {
        String s = sc.nextLine().trim();
        try {
            return Double.parseDouble(s);
        } catch (Exception e) {
            System.out.println("Invalid number, using 0.0");
            return 0.0;
        }
    }

    // ---------- Bank (persistence & operations) ----------
    static class Bank {
        private final File dataDir = new File("data");
        private final File dataFile = new File(dataDir, "accounts.ser");
        private Map<String, Account> accounts = new HashMap<>();

        @SuppressWarnings("unchecked")
        Bank() {
            // ensure data folder exists
            if (!dataDir.exists()) dataDir.mkdirs();
            if (dataFile.exists()) {
                try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(dataFile))) {
                    Object o = ois.readObject();
                    if (o instanceof Map) accounts = (Map<String, Account>) o;
                } catch (Exception e) {
                    System.out.println("Could not load accounts file — starting fresh. (" + e.getMessage() + ")");
                    accounts = new HashMap<>();
                }
            }
        }

        synchronized void save() {
            try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(dataFile))) {
                oos.writeObject(accounts);
            } catch (Exception e) {
                System.out.println("Error saving accounts: " + e.getMessage());
            }
        }

        boolean exists(String username) {
            return accounts.containsKey(username);
        }

        boolean createAccount(String username, String password, double initialDeposit) {
            if (accounts.containsKey(username)) return false;
            Account a = new Account(username, hash(password), initialDeposit);
            accounts.put(username, a);
            save();
            return true;
        }

        Account login(String username, String password) {
            Account a = accounts.get(username);
            if (a == null) return null;
            if (a.verifyPassword(hash(password))) return a;
            return null;
        }

        boolean deposit(String username, double amount) {
            if (amount <= 0) return false;
            Account a = accounts.get(username);
            if (a == null) return false;
            a.deposit(amount);
            save();
            return true;
        }

        boolean withdraw(String username, double amount) {
            if (amount <= 0) return false;
            Account a = accounts.get(username);
            if (a == null) return false;
            boolean ok = a.withdraw(amount);
            if (ok) save();
            return ok;
        }

        double getBalance(String username) {
            Account a = accounts.get(username);
            return a == null ? 0.0 : a.getBalance();
        }

        boolean transfer(String fromUser, String toUser, double amount) {
            if (amount <= 0) return false;
            if (fromUser.equals(toUser)) return false;
            Account from = accounts.get(fromUser);
            Account to = accounts.get(toUser);
            if (from == null || to == null) return false;
            synchronized (this) {
                if (!from.withdraw(amount)) return false;
                to.deposit(amount);
                save();
                return true;
            }
        }

        boolean changePassword(String username, String newPassword) {
            Account a = accounts.get(username);
            if (a == null) return false;
            a.setPasswordHash(hash(newPassword));
            save();
            return true;
        }

        boolean deleteAccount(String username) {
            if (!accounts.containsKey(username)) return false;
            accounts.remove(username);
            save();
            return true;
        }
    }

    // ---------- Account ----------
    static class Account implements Serializable {
        private static final long serialVersionUID = 1L;
        private final String username;
        private String passwordHash;
        private double balance;

        Account(String username, String passwordHash, double balance) {
            this.username = username;
            this.passwordHash = passwordHash;
            this.balance = balance;
        }

        String getUsername() { return username; }

        double getBalance() { return balance; }

        void deposit(double amount) {
            if (amount > 0) balance += amount;
        }

        boolean withdraw(double amount) {
            if (amount <= 0) return false;
            if (amount > balance) return false;
            balance -= amount;
            return true;
        }

        boolean verifyPassword(String hashedPassword) {
            return this.passwordHash != null && this.passwordHash.equals(hashedPassword);
        }

        void setPasswordHash(String newHash) { this.passwordHash = newHash; }
    }

    // ---------- Utilities ----------
    private static String hash(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(bytes);
        } catch (Exception e) {
            throw new RuntimeException("Hashing error", e);
        }
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b & 0xff));
        }
        return sb.toString();
    }
}
