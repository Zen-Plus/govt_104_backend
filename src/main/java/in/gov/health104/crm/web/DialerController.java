package in.gov.health104.crm.web;

import in.gov.health104.crm.security.CurrentUser;
import in.gov.health104.crm.service.DialerService;
import in.gov.health104.crm.web.dto.DialerDtos.DialerCredentials;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/dialer/credentials - the signed-in user's softphone extension and SIP password.
 * Requires a valid JWT (SecurityConfig: everything except /api/auth/login is authenticated).
 * The user comes from the token, never from the request, so nobody can ask for another user's extension.
 */
@RestController
@RequestMapping("/api/dialer")
public class DialerController {
    private final DialerService dialer;
    public DialerController(DialerService dialer) { this.dialer = dialer; }

    @GetMapping("/credentials")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<DialerCredentials> credentials() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore()) // contains a password: never cache
                .body(dialer.credentialsFor(CurrentUser.username()));
    }
}
