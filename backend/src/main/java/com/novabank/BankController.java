package com.novabank;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novabank.Dto.AccountResponse;
import com.novabank.Dto.CreateAccountRequest;
import com.novabank.Dto.InfoResponse;
import com.novabank.Dto.MoneyRequest;
import com.novabank.Dto.SummaryResponse;
import com.novabank.Dto.TransactionResponse;
import com.novabank.Dto.TransferRequest;
import com.novabank.Dto.TransferResponse;

/** REST endpoints under /api. */
@RestController
@RequestMapping("/api")
public class BankController {

    private final BankService service;
    private final BankRepository repo;

    public BankController(BankService service, BankRepository repo) {
        this.service = service;
        this.repo = repo;
    }

    @GetMapping("/accounts")
    public List<AccountResponse> listAccounts() {
        return service.listAccounts();
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse openAccount(@RequestBody CreateAccountRequest req) {
        return service.openAccount(req);
    }

    @GetMapping("/accounts/{id}")
    public AccountResponse getAccount(@PathVariable int id) {
        return service.getAccount(id);
    }

    @GetMapping("/accounts/{id}/transactions")
    public List<TransactionResponse> transactions(@PathVariable int id,
                                                  @RequestParam(defaultValue = "50") int limit) {
        return service.listTransactions(id, limit);
    }

    @PostMapping("/accounts/{id}/deposit")
    public AccountResponse deposit(@PathVariable int id, @RequestBody MoneyRequest req) {
        return service.deposit(id, req);
    }

    @PostMapping("/accounts/{id}/withdraw")
    public AccountResponse withdraw(@PathVariable int id, @RequestBody MoneyRequest req) {
        return service.withdraw(id, req);
    }

    @PostMapping("/transfers")
    public TransferResponse transfer(@RequestBody TransferRequest req) {
        return service.transfer(req);
    }

    @GetMapping("/summary")
    public SummaryResponse summary() {
        return service.summary();
    }

    /** Shown in the UI footer: which pod answered, and the database version. */
    @GetMapping("/info")
    public InfoResponse info() {
        String pod = System.getenv().getOrDefault("HOSTNAME", "local");
        String version = repo.databaseVersion().split(" ")[0];
        return new InfoResponse(pod, "PostgreSQL " + version);
    }
}
