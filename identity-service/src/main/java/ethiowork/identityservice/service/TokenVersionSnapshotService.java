package ethiowork.identityservice.service;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import ethiowork.identityservice.dto.TokenVersionEntry;
import ethiowork.identityservice.dto.TokenVersionSnapshotResponse;
import ethiowork.identityservice.repository.UserAccountRepository;

@Service
public class TokenVersionSnapshotService {

    private final UserAccountRepository userAccountRepository;

    public TokenVersionSnapshotService(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TokenVersionSnapshotResponse getCurrentSnapshot() {
        List<TokenVersionEntry> accounts = userAccountRepository.findAllTokenVersionEntries();
        return new TokenVersionSnapshotResponse(
                Instant.now(),
                accounts.size(),
                List.copyOf(accounts)
        );
    }
}
