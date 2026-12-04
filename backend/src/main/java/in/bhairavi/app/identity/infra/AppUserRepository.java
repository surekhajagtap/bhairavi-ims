package in.bhairavi.app.identity.infra;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.bhairavi.app.identity.domain.AppUser;
import in.bhairavi.app.identity.domain.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    @Query("select u from AppUser u where u.mobile = :mobile and u.deletedAt is null")
    Optional<AppUser> findByMobile(String mobile);

    @Query("select u from AppUser u where lower(u.email) = lower(:email) and u.deletedAt is null")
    Optional<AppUser> findByEmail(String email);

    @Query("select u from AppUser u where u.deletedAt is null order by u.name")
    List<AppUser> findAllActiveRecords();

    @Query("select u.id from AppUser u where u.reportsTo = :managerId and u.deletedAt is null")
    List<UUID> findTeamIds(UUID managerId);

    boolean existsByRoleAndDeletedAtIsNull(Role role);
}
