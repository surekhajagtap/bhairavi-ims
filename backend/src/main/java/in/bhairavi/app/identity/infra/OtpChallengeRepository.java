package in.bhairavi.app.identity.infra;

import java.util.UUID;

import in.bhairavi.app.identity.domain.OtpChallenge;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OtpChallengeRepository extends JpaRepository<OtpChallenge, UUID> {
}
