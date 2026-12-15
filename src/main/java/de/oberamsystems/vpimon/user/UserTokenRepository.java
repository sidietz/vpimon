package de.oberamsystems.vpimon.user;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserTokenRepository extends JpaRepository<UserToken, UUID> {

    Optional<UserToken> findByTokenHashAndTokenType(String tokenHash, TokenType tokenType);

    List<UserToken> findByUserIdAndTokenTypeAndUsedAtIsNull(UUID userId, TokenType tokenType);
}
