package in.gov.health104.crm.repository;

import in.gov.health104.crm.domain.AppUser;
import in.gov.health104.crm.domain.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

/** Data access for users. Spring Data generates parameterised SQL (no SQL injection). */
public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByUsername(String username);
    List<AppUser> findByRoleAndActiveTrue(Role role);
    List<AppUser> findByRoleAndDistrictAndActiveTrue(Role role, String district);

    /** Every extension already given to a user (used to pick the next free softphone extension). */
    @Query("select u.extensionNo from AppUser u where u.extensionNo is not null")
    List<String> findAllExtensionNos();
}
