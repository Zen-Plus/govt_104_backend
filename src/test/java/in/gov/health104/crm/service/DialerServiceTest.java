package in.gov.health104.crm.service;

import in.gov.health104.crm.config.ApiException;
import in.gov.health104.crm.domain.AppUser;
import in.gov.health104.crm.domain.Role;
import in.gov.health104.crm.repository.AppUserRepository;
import in.gov.health104.crm.web.dto.DialerDtos.DialerCredentials;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DialerServiceTest {

    private static final String SECRET = "test-secret-0123456789abcdef";

    @Mock private AppUserRepository users;
    @Mock private AuditService audit;

    private DialerService service(int start, int end) {
        return new DialerService(users, audit, SECRET, start, end, "ADMIN,AGENT,SUPERVISOR", "", "");
    }

    private static AppUser user(long id, String name, Role role, String ext) {
        AppUser u = new AppUser();
        u.setId(id); u.setUsername(name); u.setRole(role); u.setExtensionNo(ext);
        return u;
    }

    @Test
    void passwordMatchesTheAsteriskGeneratorFormula() {
        // Same value that dialer-server/generate-pjsip-users.mjs prints for this secret and extension.
        assertEquals("a809a108981da27a5038844deb1b0b04", service(1000, 1999).sipPassword("1000"));
        assertEquals("ac3d5db5bd9a02354bfe54a06e915321", service(1000, 1999).sipPassword("1001"));
        assertNotEquals(service(1000, 1999).sipPassword("1000"), service(1000, 1999).sipPassword("1001"));
    }

    @Test
    void keepsAnExistingExtensionInRange() {
        when(users.findByUsername("agent01")).thenReturn(Optional.of(user(1, "agent01", Role.AGENT, "1010")));
        DialerCredentials c = service(1000, 1999).credentialsFor("agent01");
        assertEquals("1010", c.extension());
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void assignsTheLowestFreeExtension() {
        AppUser u = user(2, "agent02", Role.AGENT, null);
        when(users.findByUsername("agent02")).thenReturn(Optional.of(u));
        when(users.findAllExtensionNos()).thenReturn(List.of("1000", "1001", "1003"));
        DialerCredentials c = service(1000, 1999).credentialsFor("agent02");
        assertEquals("1002", c.extension());
        assertEquals("1002", u.getExtensionNo());
        verify(users).saveAndFlush(u);
    }

    @Test
    void replacesAnExtensionOutsideTheRange() {
        AppUser u = user(3, "supervisor01", Role.SUPERVISOR, "2001");
        when(users.findByUsername("supervisor01")).thenReturn(Optional.of(u));
        when(users.findAllExtensionNos()).thenReturn(List.of("2001"));
        assertEquals("1000", service(1000, 1999).credentialsFor("supervisor01").extension());
    }

    @Test
    void fullRangeReturns503() {
        when(users.findByUsername("agent03")).thenReturn(Optional.of(user(4, "agent03", Role.AGENT, null)));
        when(users.findAllExtensionNos()).thenReturn(List.of("1000", "1001"));
        ApiException e = assertThrows(ApiException.class, () -> service(1000, 1001).credentialsFor("agent03"));
        assertEquals(503, e.getStatus().value());
    }

    @Test
    void rolesWithoutSoftphoneAreRefused() {
        when(users.findByUsername("cmho01")).thenReturn(Optional.of(user(5, "cmho01", Role.DISTRICT_OFFICER, null)));
        ApiException e = assertThrows(ApiException.class, () -> service(1000, 1999).credentialsFor("cmho01"));
        assertEquals(403, e.getStatus().value());
    }
}
