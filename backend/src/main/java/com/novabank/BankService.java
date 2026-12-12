package com.novabank;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novabank.BankRepository.Account;
import com.novabank.BankRepository.Txn;
import com.novabank.Dto.AccountResponse;
import com.novabank.Dto.CreateAccountRequest;
import com.novabank.Dto.MoneyRequest;
import com.novabank.Dto.SummaryResponse;
import com.novabank.Dto.TransactionResponse;
import com.novabank.Dto.TransferRequest;
import com.novabank.Dto.TransferResponse;

/**
 * Business rules. Every method that moves money is @Transactional:
 * the balance update and the ledger entry are saved together or not at all.
 */
@Service
public class BankService {

    private static final Set<String> ACCOUNT_TYPES = Set.of("savings", "current");

    private final BankRepository repo;

    public BankService(BankRepository repo) {
        this.repo = repo;
    }

    // ---------- Reads ----------

    public List<AccountResponse> listAccounts() {
        return repo.findAllAccounts().stream().map(BankService::toResponse).toList();
    }

    public AccountResponse getAccount(int id) {
        return toResponse(repo.findAccount(id).orElseThrow(() -> ApiException.notFound("Account not found")));
    }

    public List<TransactionResponse> listTransactions(int accountId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return repo.findTransactions(accountId, safeLimit).stream().map(BankService::toResponse).toList();
    }

    public SummaryResponse summary() {
        return new SummaryResponse(repo.countAccounts(), Money.toRupees(repo.totalBalancePaise()),
                repo.countTransactions());
    }

    // ---------- Writes ----------

    @Transactional
    public AccountResponse openAccount(CreateAccountRequest req) {
        String name = clean(req.holderName(), 100);
        if (name.length() < 2) {
            throw ApiException.badRequest("Account holder name is required");
        }
        if (req.accountType() == null || !ACCOUNT_TYPES.contains(req.accountType())) {
            throw ApiException.badRequest("Account type must be savings or current");
        }
        long initial = (req.initialDeposit() == null || req.initialDeposit().signum() == 0)
                ? 0 : Money.toPaise(req.initialDeposit());

        Account acc = repo.createAccount(name, req.accountType(), initial);
        if (initial > 0) {
            repo.addTransaction(acc.id(), "deposit", initial, initial, null, "Initial deposit");
        }
        return toResponse(acc);
    }

    @Transactional
    public AccountResponse deposit(int accountId, MoneyRequest req) {
        long amount = Money.toPaise(req.amount());
        String desc = orDefault(req.description(), "Cash deposit");

        Account acc = lock(accountId);
        long newBalance = acc.balancePaise() + amount;
        repo.updateBalance(acc.id(), newBalance);
        repo.addTransaction(acc.id(), "deposit", amount, newBalance, null, desc);
        return toResponse(withBalance(acc, newBalance));
    }

    @Transactional
    public AccountResponse withdraw(int accountId, MoneyRequest req) {
        long amount = Money.toPaise(req.amount());
        String desc = orDefault(req.description(), "Cash withdrawal");

        Account acc = lock(accountId);
        if (acc.balancePaise() < amount) {
            throw ApiException.insufficientFunds();
        }
        long newBalance = acc.balancePaise() - amount;
        repo.updateBalance(acc.id(), newBalance);
        repo.addTransaction(acc.id(), "withdrawal", amount, newBalance, null, desc);
        return toResponse(withBalance(acc, newBalance));
    }

    @Transactional
    public TransferResponse transfer(TransferRequest req) {
        long amount = Money.toPaise(req.amount());
        String desc = orDefault(req.description(), "Fund transfer");
        if (req.fromAccountId() == null) {
            throw ApiException.badRequest("Source account is required");
        }
        String toNumber = clean(req.toAccountNumber(), 20).toUpperCase();
        if (toNumber.isEmpty()) {
            throw ApiException.badRequest("Destination account number is required");
        }

        int fromId = req.fromAccountId();
        int toId = repo.findAccountByNumber(toNumber)
                .orElseThrow(() -> ApiException.notFound("Destination account not found")).id();
        if (fromId == toId) {
            throw ApiException.badRequest("Cannot transfer to the same account");
        }

        // Always lock the lower id first, so two opposite transfers can't deadlock.
        Account first = lock(Math.min(fromId, toId));
        Account second = lock(Math.max(fromId, toId));
        Account from = first.id() == fromId ? first : second;
        Account to = first.id() == fromId ? second : first;

        if (from.balancePaise() < amount) {
            throw ApiException.insufficientFunds();
        }
        long fromBalance = from.balancePaise() - amount;
        long toBalance = to.balancePaise() + amount;

        repo.updateBalance(from.id(), fromBalance);
        repo.updateBalance(to.id(), toBalance);
        repo.addTransaction(from.id(), "transfer_out", amount, fromBalance, to.accountNumber(), desc);
        repo.addTransaction(to.id(), "transfer_in", amount, toBalance, from.accountNumber(), desc);

        return new TransferResponse(toResponse(withBalance(from, fromBalance)), toResponse(withBalance(to, toBalance)));
    }

    // ---------- Helpers ----------

    private Account lock(int id) {
        return repo.lockAccount(id).orElseThrow(() -> ApiException.notFound("Account not found"));
    }

    private static Account withBalance(Account a, long balancePaise) {
        return new Account(a.id(), a.accountNumber(), a.holderName(), a.accountType(), balancePaise, a.createdAt());
    }

    private static String clean(String s, int max) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    private static String orDefault(String description, String fallback) {
        String d = clean(description, 140);
        return d.isEmpty() ? fallback : d;
    }

    private static AccountResponse toResponse(Account a) {
        return new AccountResponse(a.id(), a.accountNumber(), a.holderName(), a.accountType(),
                Money.toRupees(a.balancePaise()), a.createdAt());
    }

    private static TransactionResponse toResponse(Txn t) {
        return new TransactionResponse(t.id(), t.type(), Money.toRupees(t.amountPaise()),
                Money.toRupees(t.balanceAfterPaise()), t.counterpartyAccount(), t.description(), t.createdAt());
    }
}
