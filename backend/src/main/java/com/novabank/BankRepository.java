package com.novabank;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** All SQL lives here. Amounts are in paise. */
@Repository
public class BankRepository {

    /** One row of the accounts table. */
    public record Account(int id, String accountNumber, String holderName, String accountType,
                          long balancePaise, OffsetDateTime createdAt) {
    }

    /** One row of the transactions table. */
    public record Txn(long id, String type, long amountPaise, long balanceAfterPaise,
                      String counterpartyAccount, String description, OffsetDateTime createdAt) {
    }

    private static final RowMapper<Account> ACCOUNT = (rs, i) -> new Account(
            rs.getInt("id"),
            rs.getString("account_number"),
            rs.getString("holder_name"),
            rs.getString("account_type"),
            rs.getLong("balance_paise"),
            rs.getObject("created_at", OffsetDateTime.class));

    private static final RowMapper<Txn> TXN = (rs, i) -> new Txn(
            rs.getLong("id"),
            rs.getString("type"),
            rs.getLong("amount_paise"),
            rs.getLong("balance_after_paise"),
            rs.getString("counterparty_account"),
            rs.getString("description"),
            rs.getObject("created_at", OffsetDateTime.class));

    private final JdbcTemplate jdbc;

    public BankRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Account> findAllAccounts() {
        return jdbc.query("SELECT * FROM accounts ORDER BY id", ACCOUNT);
    }

    public Optional<Account> findAccount(int id) {
        return jdbc.query("SELECT * FROM accounts WHERE id = ?", ACCOUNT, id).stream().findFirst();
    }

    public Optional<Account> findAccountByNumber(String accountNumber) {
        return jdbc.query("SELECT * FROM accounts WHERE account_number = ?", ACCOUNT, accountNumber)
                .stream().findFirst();
    }

    /** Reads an account and locks its row until the transaction ends, so no one else can change it meanwhile. */
    public Optional<Account> lockAccount(int id) {
        return jdbc.query("SELECT * FROM accounts WHERE id = ? FOR UPDATE", ACCOUNT, id).stream().findFirst();
    }

    public Account createAccount(String holderName, String accountType, long balancePaise) {
        return jdbc.queryForObject(
                "INSERT INTO accounts (holder_name, account_type, balance_paise) VALUES (?, ?, ?) RETURNING *",
                ACCOUNT, holderName, accountType, balancePaise);
    }

    public void updateBalance(int accountId, long balancePaise) {
        jdbc.update("UPDATE accounts SET balance_paise = ? WHERE id = ?", balancePaise, accountId);
    }

    public void addTransaction(int accountId, String type, long amountPaise, long balanceAfterPaise,
                               String counterpartyAccount, String description) {
        jdbc.update("""
                INSERT INTO transactions
                    (account_id, type, amount_paise, balance_after_paise, counterparty_account, description)
                VALUES (?, ?, ?, ?, ?, ?)""",
                accountId, type, amountPaise, balanceAfterPaise, counterpartyAccount, description);
    }

    public List<Txn> findTransactions(int accountId, int limit) {
        return jdbc.query(
                "SELECT * FROM transactions WHERE account_id = ? ORDER BY created_at DESC, id DESC LIMIT ?",
                TXN, accountId, limit);
    }

    public long countAccounts() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM accounts", Long.class);
    }

    public long totalBalancePaise() {
        return jdbc.queryForObject("SELECT COALESCE(SUM(balance_paise), 0) FROM accounts", Long.class);
    }

    public long countTransactions() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM transactions", Long.class);
    }

    public String databaseVersion() {
        return jdbc.queryForObject("SHOW server_version", String.class);
    }
}
