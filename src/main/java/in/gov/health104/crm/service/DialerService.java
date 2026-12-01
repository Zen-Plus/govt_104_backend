package in.gov.health104.crm.service;

import in.gov.health104.crm.config.ApiException;
import in.gov.health104.crm.domain.AppUser;
import in.gov.health104.crm.repository.AppUserRepository;
import in.gov.health104.crm.web.dto.DialerDtos.DialerCredentials;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;

/**
 * Gives every CRM user a softphone login, so the dialer works with the normal CRM sign-in.
 *
 * Extensions: each user gets one extension from the configured range (default 1000-1999). It is
 * stored in app_user.extension_no, assigned on first use, and the same user always gets the same one.
 *
 * Passwords: the SIP password is NOT the CRM password (that is stored only as a BCrypt hash, which
 * Asterisk cannot check). It is derived from DIALER_SECRET:
 *
 *     password = first 32 hex chars of HMAC-SHA256(key = DIALER_SECRET, message = extension)
 *
 * The Asterisk server runs dialer-server/generate-pjsip-users.mjs with the same secret, so both sides
 * agree without copying passwords around. Changing DIALER_SECRET means re-running that script.
 */
@Service
public class DialerService {

    private static final int PASSWORD_HEX_CHARS = 32;
    private static final int ASSIGN_ATTEMPTS = 5;

    private final AppUserRepository users;
    private final AuditService audit;
    private final String secret;
    private final int extStart;
    private final int extEnd;
    private final Set<String> roles;
    private final String wsUrl;
    private final String domain;

    public DialerService(AppUserRepository users, AuditService audit,
                         @Value("${app.dialer.secret:}") String secret,
                         @Value("${app.dialer.ext-start:1000}") int extStart,
                         @Value("${app.dialer.ext-end:1999}") int extEnd,
                         @Value("${app.dialer.roles:ADMIN,AGENT,SUPERVISOR}") String roles,
                         @Value("${app.dialer.ws-url:}") String wsUrl,
                         @Value("${app.dialer.domain:}") String domain) {
        if (extStart > extEnd) throw new IllegalArgumentException("app.dialer.ext-start must be <= ext-end");
        this.users = users;
        this.audit = audit;
        this.secret = secret == null ? "" : secret.trim();
        this.extStart = extStart;
        this.extEnd = extEnd;
        this.roles = new HashSet<>(Arrays.stream(roles.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList());
        this.wsUrl = blankToNull(wsUrl);
        this.domain = blankToNull(domain);
    }

    /** Softphone login for the signed-in user. */
    public DialerCredentials credentialsFor(String username) {
        if (secret.length() < 16) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The phone system is not configured on the server (DIALER_SECRET is missing)");
        }
        AppUser user = users.findByUsername(username)
                .filter(AppUser::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "User is not active"));
        if (user.getRole() == null || !roles.contains(user.getRole().name())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Your role does not use the softphone");
        }
        String extension = extensionFor(user);
        return new DialerCredentials(extension, sipPassword(extension), wsUrl, domain);
    }

    /** Same formula as dialer-server/generate-pjsip-users.mjs. Keep the two in step. */
    public String sipPassword(String extension) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(extension.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, PASSWORD_HEX_CHARS);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    /** Keeps an existing in-range extension, otherwise assigns the lowest free one. */
    private String extensionFor(AppUser user) {
        if (inRange(user.getExtensionNo())) return user.getExtensionNo().trim();

        for (int attempt = 1; attempt <= ASSIGN_ATTEMPTS; attempt++) {
            String free = lowestFreeExtension();
            String previous = user.getExtensionNo();
            user.setExtensionNo(free);
            try {
                users.saveAndFlush(user);
                audit.record(user.getUsername(), "DIALER_EXTENSION_ASSIGNED", "User", user.getId(),
                        Map.of("extension", free, "previous", previous == null ? "" : previous));
                return free;
            } catch (DataIntegrityViolationException taken) {
                // Another user took the same extension at the same moment: reload and try the next one.
                user = users.findById(user.getId()).orElseThrow();
                if (inRange(user.getExtensionNo())) return user.getExtensionNo().trim();
            }
        }
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Could not assign a phone extension. Please try again.");
    }

    private String lowestFreeExtension() {
        Set<String> used = new HashSet<>();
        for (String e : users.findAllExtensionNos()) if (e != null) used.add(e.trim());
        for (int n = extStart; n <= extEnd; n++) {
            String candidate = String.valueOf(n);
            if (!used.contains(candidate)) return candidate;
        }
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                "No free phone extension is left (" + extStart + "-" + extEnd + "). Ask an administrator to raise the range.");
    }

    private boolean inRange(String extension) {
        if (extension == null || !extension.trim().matches("\\d{1,9}")) return false;
        int n = Integer.parseInt(extension.trim());
        return n >= extStart && n <= extEnd;
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }
}
