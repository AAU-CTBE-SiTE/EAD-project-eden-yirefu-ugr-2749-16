package ethiowork.identityservice.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ethiowork.identityservice.dto.ManagerSummaryInternalResponse;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.exception.AccountNotFoundException;
import ethiowork.identityservice.repository.UserAccountRepository;

@RestController
@RequestMapping("/internal/accounts/managers")
public class InternalManagerAccountController {

    private final UserAccountRepository userAccountRepository;

    public InternalManagerAccountController(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @GetMapping("/{managerId}")
    public ManagerSummaryInternalResponse getAccountSummary(@PathVariable UUID managerId) {
        UserAccount account = userAccountRepository.findById(managerId)
                .orElseThrow(() -> new AccountNotFoundException("Manager account not found."));
        return ManagerSummaryInternalResponse.from(account);
    }
}
